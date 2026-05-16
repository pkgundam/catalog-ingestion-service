# 01 — Architecture

## System diagram

```text
                ┌──────────────────────────────────────────────┐
                │           catalog-ingestion-service          │
                │                (Spring Boot 3)               │
                │                                              │
   HTTP ───▶  ┌─┴── REST controllers (suppliers, mappings,    │
              │     ingestions, products, catalog, health)    │
              │            │                                  │
              │            ▼                                  │
              │     Service layer  ── async TaskExecutor ──▶  │
              │            │             (ingestion +          │
              │            │              publish workers)     │
              │            ▼                                  │
              │     JPA repositories ──▶  PostgreSQL           │
              │            │                                  │
              │            ├──▶  FileStorage (local FS impl)   │
              │            ├──▶  ServiceCatalog (YAML loader)  │
              │            └──▶  Structured JSON logger        │
              │                  (correlationId, traceId,      │
              │                   eventType, errorCode, ...)   │
              └──────────────────────────────────────────────┘
                       │
                       ▼
                stdout (collected by container runtime in
                later AKS milestone; just terminal locally)
```

## Components

- **REST controllers** — thin HTTP layer; validation via `jakarta.validation`, errors mapped via a global `@RestControllerAdvice`.
- **Service layer** — feature-organized (`SupplierService`, `MappingService`, `IngestionService`, `ProductService`, `CatalogPublishService`). Holds transactional boundaries.
- **Ingestion worker** — `@Async` method (Spring `ThreadPoolTaskExecutor`) that processes an `IngestionJob`: reads file via `FileStorage`, applies the selected `MappingVersion.spec`, persists `Product` rows and `ValidationError` rows, transitions job status. Emits a JSON log line per row failure with the AI-SRE contract.
- **Catalog publish worker** — `@Async` method that walks active products, simulates per-product publish with a configurable per-call delay, occasionally injects a `PublishTimeoutException` (controlled failure).
- **FileStorage interface** — `store(InputStream, fileName) → fileKey`, `read(fileKey) → InputStream`. Implementation `LocalFileStorage` writes under a configurable directory (`storage.local.dir`). The Azure milestone adds `BlobFileStorage`.
- **ServiceCatalog** — `@Component` that loads `config/service-catalog.yaml` at startup, exposes `lookup(serviceId)` returning a typed record. Validates the catalog schema; fails fast on startup if invalid.
- **Logging stack** — Logback with `logstash-logback-encoder` for JSON output. A `CorrelationIdFilter` (servlet `OncePerRequestFilter`) generates or extracts `X-Correlation-Id`, places it in MDC. Async work propagates MDC via a `TaskDecorator`. A `LogFields` helper centralizes the AI-SRE field names so misspellings can't slip in.
- **Migrations** — Flyway, one migration per task that adds tables/columns.

## Data flow

### Successful ingestion
1. `POST /ingestions` with multipart file + supplierId + mappingId.
2. Controller stores file via `FileStorage`, creates an `IngestionJob` row (status=`PENDING`, correlationId set from MDC).
3. Returns 202 with job id; submits async work.
4. Worker loads latest active `MappingVersion`, parses CSV row-by-row, applies the mapping spec to produce canonical product rows, persists `Product` upserts.
5. Job status transitions `PENDING → RUNNING → COMPLETED`; counts populated. Final log line: `eventType=ingestion.completed`.

### Controlled failure ingestion
1. Same as above; worker hits an unexpected condition (e.g., null price).
2. Per-row exception caught; `ValidationError` row written with `errorCode` (e.g., `PRICE_PARSE_FAILED`) and `fieldPath`.
3. JSON log line emitted at ERROR with all required AI-SRE fields (`service`, `correlationId`, `operation=product-ingestion`, `eventType=ingestion.row_failed`, `exceptionType`, `errorCode`, `supplierId`, `mappingId`, `mappingVersion`, `ingestionId`, `fileName`).
4. Job continues to next row. Job completes with status=`COMPLETED_WITH_ERRORS` if any rows failed (or `FAILED` if a fatal exception aborted the whole job).

### Mapping preview
1. `POST /mappings/{id}/preview` with sample rows in body.
2. Service applies the active `MappingVersion.spec` synchronously, returns canonical results + per-row validation errors without persisting.

### Catalog publish (simulated)
1. `POST /catalog/publish` creates a `CatalogPublishJob`, kicks off async work, returns job id.
2. Worker iterates active products with a small per-product delay; injects timeout failure if `simulate=timeout` flag set on the request.
3. Status transitions `PENDING → RUNNING → COMPLETED` / `FAILED`. JSON logs at start/end and on each failure.

## Key decisions

### ADR-001: Build tool — Gradle (Kotlin DSL)
**Context:** PRD-01 leaves the build tool open. Gradle vs Maven.
**Options considered:**
- Gradle Kotlin DSL — faster incremental builds, type-safe build scripts, easier custom tasks for seed-data and failure simulation.
- Maven — ubiquitous, lower learning curve, slower builds.
**Decision:** Gradle Kotlin DSL.
**Why:** Build performance compounds over the project lifetime; custom Gradle tasks help with seed loading and failure injection scripts.

### ADR-002: Integration test database — Testcontainers Postgres
**Context:** Need realistic Postgres in CI and local dev without inflating CI runtime too much.
**Options considered:**
- Testcontainers Postgres for integration tests, docker-compose Postgres for local dev.
- H2 for tests, docker-compose for local — fast, but dialect mismatches hide bugs.
- Embedded Postgres — fewer dependencies but slower than H2 and slower than reusing a Testcontainers container.
**Decision:** Testcontainers Postgres + docker-compose for local dev.
**Why:** Highest fidelity to the demo environment. Singleton container pattern keeps CI under 90s.

### ADR-003: Logging — Logback JSON to stdout, defer App Insights SDK
**Context:** PRD-01 mentions Application Insights integration. The Azure infra milestone is deferred.
**Options considered:**
- Logback + `logstash-logback-encoder` to stdout. Wire Application Insights Java agent only when Azure is provisioned.
- Add the App Insights SDK now and disable via env var when running locally — adds a heavy dependency for no current value.
**Decision:** Logback JSON to stdout. No App Insights dependency in this milestone.
**Why:** The user explicitly scoped Azure out of this milestone; the Java agent attaches at runtime without code changes when AKS lands.

### ADR-004: Async work — in-process Spring `TaskExecutor`, defer Service Bus
**Context:** PRD-02 calls for Azure Service Bus for AI-SRE workflow jobs. This backend's own ingestion/publish jobs predate that and don't need an external queue.
**Options considered:**
- `ThreadPoolTaskExecutor` with bounded queue + MDC propagation via `TaskDecorator`.
- Spring `@Scheduled` polling a DB-backed queue — heavier; only worth it if we need restart durability now.
- Service Bus client — out of milestone scope.
**Decision:** `ThreadPoolTaskExecutor`. Job status is persisted, so on restart in-flight jobs become `STALE` and the retry endpoint resumes them.
**Why:** Simplest thing that satisfies POC. The `IngestionService` interface hides the executor, so swapping in Service Bus later is a single-class change.

### ADR-005: File storage — local filesystem behind a `FileStorage` interface
**Context:** Need to accept uploaded CSVs; no Azure Blob yet.
**Decision:** `FileStorage` interface with `LocalFileStorage` impl writing under `${storage.local.dir}` (default `./data/uploads`).
**Why:** Interface seam means the Azure milestone adds `BlobFileStorage` without touching `IngestionController` or `IngestionService`.

### ADR-006: Mapping spec representation — JSON document in `mapping_version.spec`, no separate rules table
**Context:** PRD-01 lists `Mapping`, `MappingVersion`, and `TransformationRule` as core entities.
**Decision:** Store the mapping spec as a `jsonb` document inside `mapping_version.spec`. No separate `transformation_rule` table for v1.
**Why:** Rules are always read together for ingestion; splitting them into a relational table adds joins without query value at POC scale. Schema is documented in `04-data-model.md`.

### ADR-007: Service catalog — checked-in YAML, loaded at startup
**Context:** PRD-12 mandates a service catalog as the source of truth.
**Decision:** `config/service-catalog.yaml` checked into the repo. A `ServiceCatalog` bean loads and validates it at startup; fails fast on schema errors.
**Why:** Matches PRD-12 POC scope exactly. AI-SRE milestone can consume the same file from this repo or move to Backstage later.

### ADR-008: Error model — global `@RestControllerAdvice` + structured log
**Context:** Need consistent HTTP error envelopes and consistent AI-SRE log emission.
**Decision:** One `ApiExceptionHandler` translates exceptions to a `{ errorCode, message, correlationId, fieldErrors? }` envelope; same handler emits an ERROR log line with full AI-SRE fields.
**Why:** Single chokepoint guarantees every failure produces the contract log, which is the foundation the entire AI-SRE flow depends on.
