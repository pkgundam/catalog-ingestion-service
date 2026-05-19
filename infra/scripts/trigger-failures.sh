#!/usr/bin/env bash
#
# trigger-failures.sh — exercise every controlled failure scenario in the
# deployed catalog-ingestion-service so the AI-SRE agent has fresh training
# data in Azure Log Analytics.
#
# Usage:
#   ./infra/scripts/trigger-failures.sh                  # use deployed Azure URL from terraform output
#   ./infra/scripts/trigger-failures.sh http://localhost:8080  # target a local instance instead
#
# Fires:
#   - 1 happy-path ingestion (baseline)
#   - 5 row-level validation failures (one per failure CSV)
#   - 2 simulate-flag ingestion failures (bogusMappingVersion, unsupportedFormat)
#   - 1 publish timeout
#   - 1 product-search call that triggers the categoryId plant-bug
#
# Each call prints the response; failures are surfaced in the service's
# structured logs (Log Analytics ContainerAppConsoleLogs_CL).

set -euo pipefail

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
REPO_ROOT="$(cd "$SCRIPT_DIR/../.." && pwd)"

# ─── Resolve target URL ───────────────────────────────────────────────────────
if [ "${1:-}" != "" ]; then
  BASE_URL="$1"
else
  BASE_URL=$(terraform -chdir="$REPO_ROOT/infra/terraform" output -raw container_app_fqdn 2>/dev/null \
    | sed 's|/$||')
  if [ -z "$BASE_URL" ]; then
    echo "ERROR: Could not read container_app_fqdn from terraform output." >&2
    echo "Pass a URL explicitly: ./infra/scripts/trigger-failures.sh https://<host>" >&2
    exit 1
  fi
fi

# The terraform output already includes the https://<host> prefix — use it directly.
# Strip a trailing newline / slash just in case.
BASE_URL="${BASE_URL%/}"

echo "→ Target: $BASE_URL"
echo

# ─── 0. Health check ──────────────────────────────────────────────────────────
echo "→ Health"
curl -sf "$BASE_URL/actuator/health" | jq .
echo

# ─── 1. Create supplier ───────────────────────────────────────────────────────
echo "→ POST /suppliers"
SUPPLIER_PAYLOAD='{"code":"trigger-script-'"$(date +%s)"'","name":"AI-SRE Trigger Script"}'
SUPPLIER=$(curl -sf -X POST "$BASE_URL/suppliers" \
  -H "Content-Type: application/json" \
  -d "$SUPPLIER_PAYLOAD")
SUPPLIER_ID=$(echo "$SUPPLIER" | jq -r '.id')
echo "  supplierId=$SUPPLIER_ID"
echo

# ─── 2. Create mapping ────────────────────────────────────────────────────────
echo "→ POST /mappings"
MAPPING=$(curl -sf -X POST "$BASE_URL/mappings" \
  -H "Content-Type: application/json" \
  -d "{
    \"supplierId\": $SUPPLIER_ID,
    \"name\": \"AI-SRE Mapping\",
    \"spec\": {
      \"rules\": [
        { \"source\": \"sku\",      \"target\": \"productId\",  \"required\": true },
        { \"source\": \"title\",    \"target\": \"name\",        \"required\": true },
        { \"source\": \"price\",    \"target\": \"price\",       \"required\": true, \"transform\": \"parsePrice\" },
        { \"source\": \"category\", \"target\": \"categoryId\",  \"required\": true, \"transform\": \"lookupCategory\" },
        { \"source\": \"image\",    \"target\": \"media.primaryImage\" }
      ],
      \"allowedCategories\": [\"APPAREL\", \"ELECTRONICS\"]
    }
  }")
MAPPING_ID=$(echo "$MAPPING" | jq -r '.id')
echo "  mappingId=$MAPPING_ID"
echo

# ─── helper: upload a CSV and return the job id ──────────────────────────────
upload_csv() {
  local csv_path="$1"
  local simulate_flag="${2:-}"
  local url="$BASE_URL/ingestions?supplierId=$SUPPLIER_ID&mappingId=$MAPPING_ID"
  if [ -n "$simulate_flag" ]; then
    url="$url&simulate=$simulate_flag"
  fi
  curl -sf -X POST "$url" -F "file=@$csv_path" | jq -r '.id'
}

# ─── 3. Happy path ────────────────────────────────────────────────────────────
echo "→ Happy path"
HAPPY_JOB=$(upload_csv "$REPO_ROOT/config/samples/seed_happy_path.csv")
echo "  jobId=$HAPPY_JOB"
echo

# ─── 4. Row-level validation failures (5 scenarios) ───────────────────────────
declare -a FAILURE_CSVS=(
  "seed_missing_required_field.csv|MISSING_REQUIRED_FIELD"
  "seed_null_image.csv|NULL_IMAGE"
  "seed_bad_price.csv|PRICE_PARSE_FAILED"
  "seed_unknown_category.csv|UNKNOWN_CATEGORY"
  "seed_duplicate_sku.csv|DUPLICATE_SKU"
)

for entry in "${FAILURE_CSVS[@]}"; do
  csv_name="${entry%|*}"
  expected_code="${entry#*|}"
  echo "→ Row-level failure: $expected_code  ($csv_name)"
  job_id=$(upload_csv "$REPO_ROOT/config/samples/$csv_name")
  echo "  jobId=$job_id"
done
echo

# ─── 5. Simulate-flag ingestion failures (2 scenarios) ────────────────────────
echo "→ Simulate: bogusMappingVersion"
BAD_JOB=$(upload_csv "$REPO_ROOT/config/samples/seed_happy_path.csv" "bogusMappingVersion")
echo "  jobId=$BAD_JOB"

echo "→ Simulate: unsupportedFormat"
UNSUP_JOB=$(upload_csv "$REPO_ROOT/config/samples/seed_happy_path.csv" "unsupportedFormat")
echo "  jobId=$UNSUP_JOB"
echo

# ─── 6. Publish timeout ───────────────────────────────────────────────────────
echo "→ POST /catalog/publish?simulate=timeout"
PUBLISH_JOB=$(curl -sf -X POST "$BASE_URL/catalog/publish?simulate=timeout" | jq -r '.id')
echo "  publishJobId=$PUBLISH_JOB"
echo

# ─── 7. Plant-bug B: NullPointerException via missing CSV column ──────────────
# Use a SEPARATE mapping that includes a non-required rule with a transform
# (brand → trim). When the uploaded CSV omits the brand column entirely,
# raw=null, value=null (no default), and the buggy guard in MappingEngine.apply
# only `continue`s for required-and-null. Non-required-and-null falls through
# to applyTransform("trim", null) → NPE. Real bug, real stack trace, real fix:
# move the `continue;` back outside the `if (rule.required())` block.
echo "→ POST /mappings  (NPE-trigger mapping with non-required + transform)"
NPE_MAPPING=$(curl -sf -X POST "$BASE_URL/mappings" \
  -H "Content-Type: application/json" \
  -d "{
    \"supplierId\": $SUPPLIER_ID,
    \"name\": \"AI-SRE NPE Trigger Mapping\",
    \"spec\": {
      \"rules\": [
        { \"source\": \"sku\",      \"target\": \"productId\", \"required\": true },
        { \"source\": \"title\",    \"target\": \"name\",       \"required\": true },
        { \"source\": \"price\",    \"target\": \"price\",      \"required\": true, \"transform\": \"parsePrice\" },
        { \"source\": \"category\", \"target\": \"categoryId\", \"required\": true, \"transform\": \"lookupCategory\" },
        { \"source\": \"brand\",    \"target\": \"brand\",      \"required\": false, \"transform\": \"trim\" },
        { \"source\": \"image\",    \"target\": \"media.primaryImage\" }
      ],
      \"allowedCategories\": [\"APPAREL\", \"ELECTRONICS\"]
    }
  }")
NPE_MAPPING_ID=$(echo "$NPE_MAPPING" | jq -r '.id')
echo "  npeMappingId=$NPE_MAPPING_ID"

echo "→ Upload seed_npe_missing_column.csv against NPE mapping (column \"brand\" absent)"
NPE_JOB=$(curl -sf -X POST \
  "$BASE_URL/ingestions?supplierId=$SUPPLIER_ID&mappingId=$NPE_MAPPING_ID" \
  -F "file=@$REPO_ROOT/config/samples/seed_npe_missing_column.csv" | jq -r '.id')
echo "  npeJobId=$NPE_JOB  (expect: ingestion.row.exception ERROR logs with NPE stack trace)"
echo

# ─── 8. Plant-bug A: product search with categoryId filter ────────────────────
# Wait for the happy-path job to upsert products, then query with a categoryId
# filter. The buggy ProductRepository.search drops the categoryId clause, so
# the response contains products from other categories. The AI-SRE agent's job
# is to detect this mismatch and fix the repository query.
echo "→ Wait briefly for happy-path products to land"
sleep 4

echo "→ POST /products/search  with categoryId=APPAREL  (plant-bug — should return only APPAREL)"
curl -sf -X POST "$BASE_URL/products/search" \
  -H "Content-Type: application/json" \
  -d "{\"supplierId\": $SUPPLIER_ID, \"categoryId\": \"APPAREL\", \"page\": 0, \"pageSize\": 20}" \
  | jq '{totalCount, categoriesReturned: [.content[].categoryId] | unique, sampleProducts: [.content[] | {productId, name, categoryId}] | .[0:3]}'
echo

echo "✅ Done. Wait ~30s for logs to ingest, then query Log Analytics:"
echo
cat <<'KQL'
   ContainerAppConsoleLogs_CL
   | where ContainerAppName_s == "catalog-ingestion-service"
   | where TimeGenerated > ago(5m)
   | extend logJson = parse_json(Log_s)
   | where tostring(logJson.errorCode) != "" or tostring(logJson.eventType) == "validation.failed"
   | project TimeGenerated,
             errorCode    = tostring(logJson.errorCode),
             eventType    = tostring(logJson.eventType),
             ingestionId  = tostring(logJson.ingestionId),
             supplierId   = tostring(logJson.supplierId),
             mappingId    = tostring(logJson.mappingId),
             rowNumber    = tostring(logJson.rowNumber),
             fieldPath    = tostring(logJson.fieldPath),
             correlationId = tostring(logJson.correlationId)
   | order by TimeGenerated desc
KQL
