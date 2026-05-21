#!/usr/bin/env bash
#
# trigger-failures.sh — fire every AI-SRE training scenario in the deployed
# catalog-ingestion-service so the agent has fresh data in Azure Log Analytics.
#
# Thin wrapper over the demo API (T-020) — each scenario is one POST to
# /demo/scenarios/{id}/trigger; the service does the supplier/mapping/upload
# orchestration server-side and returns the correlationId for follow-up KQL.
#
# Usage:
#   ./infra/scripts/trigger-failures.sh                  # use deployed Azure URL from terraform output
#   ./infra/scripts/trigger-failures.sh http://localhost:8080  # target a local instance instead
#
# Prerequisites:
#   - The target service has APP_POC_MODE=true (Terraform sets this for the
#     demo Container App; local devs can `export APP_POC_MODE=true` before
#     ./gradlew bootRun).
#   - `jq` available on PATH for response parsing.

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
BASE_URL="${BASE_URL%/}"

echo "→ Target: $BASE_URL"
echo

# ─── 0. Health check ──────────────────────────────────────────────────────────
echo "→ Health"
curl -sf "$BASE_URL/actuator/health" | jq '.status'
echo

# ─── 1. Discover scenarios ────────────────────────────────────────────────────
echo "→ GET /demo/scenarios"
SCENARIOS_JSON=$(curl -sf "$BASE_URL/demo/scenarios")
if [ -z "$SCENARIOS_JSON" ] || [ "$SCENARIOS_JSON" = "null" ]; then
  echo "ERROR: /demo/scenarios returned empty. Is APP_POC_MODE=true on the target?" >&2
  exit 1
fi
SCENARIO_IDS=$(echo "$SCENARIOS_JSON" | jq -r '.[].id')
echo "  found $(echo "$SCENARIO_IDS" | wc -l | tr -d ' ') scenarios"
echo

# ─── 2. Fire each scenario ────────────────────────────────────────────────────
while IFS= read -r scenario_id; do
  echo "→ POST /demo/scenarios/${scenario_id}/trigger"
  response=$(curl -sf -X POST "$BASE_URL/demo/scenarios/${scenario_id}/trigger")
  echo "$response" | jq -c '{
    scenarioId,
    correlationId,
    expectedClassification,
    silentBug,
    workflowSeedIds,
    expectedLogEvents
  }'
done <<< "$SCENARIO_IDS"

echo
echo "✅ Done. Wait ~30s for logs to ingest, then query Log Analytics:"
echo
cat <<'KQL'
   ContainerAppConsoleLogs_CL
   | where ContainerAppName_s == "catalog-ingestion-service"
   | where TimeGenerated > ago(5m)
   | extend logJson = parse_json(Log_s)
   | where tostring(logJson.correlationId) startswith "demo-"
   | project TimeGenerated,
             correlationId = tostring(logJson.correlationId),
             eventType     = tostring(logJson.eventType),
             errorCode     = tostring(logJson.errorCode),
             exceptionType = tostring(logJson.exceptionType),
             rowNumber     = tostring(logJson.rowNumber),
             ingestionId   = tostring(logJson.ingestionId),
             supplierId    = tostring(logJson.supplierId),
             mappingId     = tostring(logJson.mappingId)
   | order by TimeGenerated desc
KQL
