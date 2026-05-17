# catalog-ingestion-service

Spring Boot 3 / Java 21 backend that ingests supplier product CSVs, applies versioned field mappings to a canonical product schema, validates row-by-row, persists to Postgres, and simulates a catalog publish. Target system for later AI-SRE milestones.

## Prerequisites

- Java 21 (Temurin recommended)
- Docker + Docker Compose (for local Postgres)
- Gradle wrapper included — no separate installation needed

## Quickstart

```bash
# 1. Clone and configure environment
cp .env.example .env               # accept defaults for local dev

# 2. Start Postgres
docker compose up -d

# 3. Run the service
./gradlew bootRun

# 4. Verify
curl -s http://localhost:8080/health | jq .
```

Once running:

| URL | Description |
|-----|-------------|
| `http://localhost:8080/swagger-ui.html` | Interactive API explorer |
| `http://localhost:8080/v3/api-docs` | OpenAPI 3 JSON spec |
| `http://localhost:8080/actuator/health` | Spring Boot health (DB, disk, …) |
| `http://localhost:8080/actuator/prometheus` | Prometheus metrics |
| `http://localhost:5050` | pgAdmin (admin@admin.com / admin) |

## Sample Workflow

The full happy path: create a supplier → create a mapping → upload a CSV → poll until complete → search products → publish the catalog.

### 1. Create a supplier

```bash
SUPPLIER=$(curl -s -X POST http://localhost:8080/suppliers \
  -H "Content-Type: application/json" \
  -d '{"code":"acme-001","name":"ACME Corp"}')
SUPPLIER_ID=$(echo "$SUPPLIER" | jq -r '.id')
echo "Supplier ID: $SUPPLIER_ID"
```

### 2. Create a mapping

```bash
MAPPING=$(curl -s -X POST http://localhost:8080/mappings \
  -H "Content-Type: application/json" \
  -d "{
    \"supplierId\": $SUPPLIER_ID,
    \"name\": \"ACME Mapping v1\",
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
echo "Mapping ID: $MAPPING_ID"
```

### 3. Upload a CSV

```bash
INGESTION=$(curl -s -X POST http://localhost:8080/ingestions \
  -F "file=@config/samples/seed_happy_path.csv" \
  -F "supplierId=$SUPPLIER_ID" \
  -F "mappingId=$MAPPING_ID")
JOB_ID=$(echo "$INGESTION" | jq -r '.id')
echo "Job ID: $JOB_ID"
```

### 4. Poll until complete

```bash
while true; do
  STATUS=$(curl -s "http://localhost:8080/ingestions/$JOB_ID" | jq -r '.status')
  echo "Status: $STATUS"
  [[ "$STATUS" != "PENDING" && "$STATUS" != "RUNNING" ]] && break
  sleep 1
done

curl -s "http://localhost:8080/ingestions/$JOB_ID" | jq '{status,totalRows,successCount,errorCount}'
```

### 5. Search products

```bash
curl -s -X POST http://localhost:8080/products/search \
  -H "Content-Type: application/json" \
  -d "{\"supplierId\": $SUPPLIER_ID, \"page\": 0, \"size\": 10}" | jq '.content[].name'
```

### 6. Publish the catalog

```bash
PUBLISH=$(curl -s -X POST http://localhost:8080/catalog/publish)
PUB_JOB_ID=$(echo "$PUBLISH" | jq -r '.id')

# Poll until complete
while true; do
  STATUS=$(curl -s "http://localhost:8080/catalog/publish/$PUB_JOB_ID" | jq -r '.status')
  echo "Publish status: $STATUS"
  [[ "$STATUS" != "PENDING" && "$STATUS" != "RUNNING" ]] && break
  sleep 1
done

curl -s "http://localhost:8080/catalog/publish/$PUB_JOB_ID" | jq '{status,totalProducts,publishedCount}'
```

## Controlled Failures

Eight failure scenarios are implemented for AI-SRE demo purposes. Each produces a structured error log line and (where applicable) a `validation_error` DB row with the listed `errorCode`.

| # | Failure | How to trigger | `errorCode` |
|---|---------|---------------|------------|
| 1 | Missing required field | Upload `config/samples/seed_missing_required_field.csv` | `MISSING_REQUIRED_FIELD` |
| 2 | Null primary image | Upload `config/samples/seed_null_image.csv` (with an image rule in mapping) | `NULL_IMAGE` |
| 3 | Price parse error | Upload `config/samples/seed_bad_price.csv` | `PRICE_PARSE_FAILED` |
| 4 | Unknown category | Upload `config/samples/seed_unknown_category.csv` | `UNKNOWN_CATEGORY` |
| 5 | Duplicate SKU | Upload `config/samples/seed_duplicate_sku.csv` | `DUPLICATE_SKU` |
| 6 | Bogus mapping version | Add `simulate=bogusMappingVersion` to upload | `BAD_MAPPING_VERSION` |
| 7 | Unsupported format | Add `simulate=unsupportedFormat` to upload | `UNSUPPORTED_FORMAT` |
| 8 | Publish timeout | `POST /catalog/publish?simulate=timeout` | `PUBLISH_TIMEOUT` |

### Example — missing required field

```bash
curl -s -X POST http://localhost:8080/ingestions \
  -F "file=@config/samples/seed_missing_required_field.csv" \
  -F "supplierId=$SUPPLIER_ID" \
  -F "mappingId=$MAPPING_ID" | jq -r '.id'
# poll job, then:
curl -s "http://localhost:8080/ingestions/$JOB_ID/errors" | jq '.content[].errorCode'
```

### Example — publish timeout

```bash
curl -s -X POST "http://localhost:8080/catalog/publish?simulate=timeout" | jq .
```

### Example — bogus mapping version

```bash
curl -s -X POST http://localhost:8080/ingestions \
  -F "file=@config/samples/seed_simulate.csv" \
  -F "supplierId=$SUPPLIER_ID" \
  -F "mappingId=$MAPPING_ID" \
  -F "simulate=bogusMappingVersion" | jq .
```

### Example — retry a failed job

```bash
# Assuming $JOB_ID is in a terminal failed state
curl -s -X POST "http://localhost:8080/ingestions/$JOB_ID/retry" | jq .
```

## OpenAPI / API Explorer

The live OpenAPI spec is the authoritative contract for all request/response shapes. The curl recipes above are illustrative.

- **Swagger UI** (interactive): `http://localhost:8080/swagger-ui.html`
- **JSON spec**: `http://localhost:8080/v3/api-docs`

To generate a typed client from the spec:

```bash
# Example: generate a Java client using the OpenAPI Generator CLI
npx openapi-generator-cli generate \
  -i http://localhost:8080/v3/api-docs \
  -g java \
  -o ./generated-client
```

## Project Layout

```
src/main/java/com/aisre/catalog/
  common/          # cross-cutting (correlation, logging, errors, storage, async)
  supplier/        # POST /suppliers, GET /suppliers
  mapping/         # POST /mappings, PUT /mappings/{id}, POST /mappings/{id}/preview
  ingestion/       # POST /ingestions, GET /ingestions/{id}, retry, errors
  product/         # POST /products/search, GET /products/{productId}
  publish/         # POST /catalog/publish, GET /catalog/publish/{id}
  incident/        # incident_record table (written by AI-SRE milestone)

src/main/resources/db/migration/   # Flyway migrations V1..V10
config/
  samples/         # seed CSVs for each failure scenario
  service-catalog.yaml  # PRD-12 service catalog entry
```

Full package and layer conventions: [AGENTS.md](./AGENTS.md) · [docs/plan/03-repo-structure.md](./docs/plan/03-repo-structure.md)

## Testing

```bash
./gradlew test                       # unit + integration (Testcontainers Postgres)
./gradlew test -PskipIntegration     # unit tests only (no Docker needed)
./gradlew check                      # full gate: format, lint, tests, coverage
```

Integration tests boot a real Postgres container via Testcontainers. The singleton container is shared across all IT classes to keep cold-start overhead to one startup per JVM.

## CI

GitHub Actions runs `./gradlew check` on every PR and push to `main`. The pipeline:

1. Spotless format check
2. ErrorProne static analysis
3. Unit + integration tests (Testcontainers)
4. JaCoCo coverage report uploaded as artifact

Workflow: [.github/workflows/ci.yml](.github/workflows/ci.yml)

## Development Workflow

```text
pk-dev-develop-task <T-NNN>   # one task → one branch → one commit → draft PR
pk-dev-review                 # self-review before tagging humans
pk-dev-fix-review             # apply review feedback
pk-dev-ship-task              # merge + update plan
```

Full backlog: [docs/plan/06-tasks.md](./docs/plan/06-tasks.md)
Architecture: [docs/plan/01-architecture.md](./docs/plan/01-architecture.md)
