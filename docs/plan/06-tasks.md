# 06 — Tasks

Build order. Each task is sized to fit one clean commit via `pk-dev-develop-task`. Stack column is always `catalog-ingestion-service` for this milestone (single-module repo) — it's there so later milestones can extend the format without renaming.

Size scale: **S** ≤ ~2h, **M** ~half day, **L** ~full day. Anything XL was split before landing here.

---

## T-001: Bootstrap Gradle Spring Boot project
**Status:** ✅ completed — PR #1 merged 2026-05-17 (commit `b21bf96`) by pkgundam
**Stack:** catalog-ingestion-service
**Size:** S
**Depends on:** —
**Description:**
Initialize the Gradle Kotlin DSL project with Spring Boot 3.3, Java 21 toolchain, and the baseline dependencies (Web, Validation, Actuator, JPA, Flyway, Postgres driver, logstash-logback-encoder, Spotless, JaCoCo, Testcontainers, springdoc-openapi-starter-webmvc-ui). Wire the OWASP `dependency-check` Gradle plugin so the vulnerability gate is configured from day 1. Create `CatalogIngestionApplication.java`, `application.yml` defaults, and a smoke `GET /health` endpoint.

**Scope (in):**
- `build.gradle.kts`, `settings.gradle.kts`, Gradle wrapper 8.x.
- `.gitignore`, `.editorconfig`.
- `CatalogIngestionApplication.java` with `@SpringBootApplication`.
- `application.yml` with virtual threads enabled, server port 8080, log JSON encoder profile placeholder, springdoc paths at the defaults (`/v3/api-docs`, `/swagger-ui.html`).
- Trivial `HealthController` returning `{ "status": "UP" }` at `/health` (Actuator covers `/actuator/health` separately).
- `springdoc-openapi-starter-webmvc-ui` dependency; default OpenAPI bean populated with project title/version/description from build.gradle.kts.
- OWASP `org.owasp.dependencycheck` plugin **scaffolded but commented out** in `build.gradle.kts` and `.github/workflows/ci.yml`. First-run NVD download without an API key takes 15-30+ min and timed out CI; local runs took 30+ min. Plugin id, `dependencyCheck { … }` block, and the CI job are left in place as commented-out templates so T-016 can flip them on by uncommenting once `NVD_API_KEY` is provisioned as a GitHub Actions secret. `config/owasp-suppressions.xml` placeholder remains. Gate enforcement (`failBuildOnCVSS = 7.0`) plus the CI job re-enable land together in T-016.
- Spotless + google-java-format wired into `check`.

**Scope (out):**
- DB schema, controllers beyond health, any feature code.
- Running `dependencyCheckAnalyze` in CI (that gate lands in T-016).

**Acceptance criteria:**
- [x] `./gradlew build` passes on a clean machine.
- [x] `./gradlew bootRun` starts the app and `curl localhost:8080/health` returns 200.
- [x] `curl localhost:8080/v3/api-docs` returns a non-empty OpenAPI 3 JSON document including the `/health` operation; `/swagger-ui.html` loads.
- [x] `./gradlew spotlessCheck` passes.
- [x] `./gradlew dependencyCheckAnalyze` ran end-to-end during dev (BUILD SUCCESSFUL with HTML + JUnit reports under `build/reports/dependency-check/`); plugin then commented out pending `NVD_API_KEY` provisioning — re-enable in T-016.

---

## T-002: Postgres + Flyway + Testcontainers baseline
**Status:** ✅ completed — PR #3 merged 2026-05-17 (commit `220c7ac`) by pkgundam
**Stack:** catalog-ingestion-service
**Size:** M
**Depends on:** T-001
**Description:**
Provision local Postgres via docker-compose, wire JPA + Flyway with a baseline migration that just creates a `schema_version`-style empty migration. Configure Testcontainers singleton Postgres for integration tests; create one trivial integration test that boots the context and pings the DB.

**Scope (in):**
- `docker-compose.yml` with Postgres 16 + persistent volume + pgAdmin.
- `application-local.yml` pointing at docker-compose datasource.
- `application-test.yml` + `AbstractIntegrationTest` base class using a singleton Postgres container.
- Flyway: `V1__baseline.sql` (no tables yet; just establishes the migrations folder).
- Smoke integration test `ApplicationContextIT` that starts the app and asserts DB connectivity.
- Gradle property `-PskipIntegration` to skip `@Tag("integration")` tests locally.

**Scope (out):**
- Any entity tables (those land with their features).

**Acceptance criteria:**
- [x] `docker compose up -d` brings up Postgres reachable on 5432.
- [x] `./gradlew test` runs the integration test green against Testcontainers.
- [x] `./gradlew test -PskipIntegration` skips integration tests and still passes.

---

## T-003: Correlation ID filter + structured JSON logging
**Status:** ✅ completed — PR #5 merged 2026-05-17 (commit `a0e481a`) by pkgundam
**Stack:** catalog-ingestion-service
**Size:** M
**Depends on:** T-001
**Description:**
Implement the foundation that every later task depends on: a `CorrelationIdFilter` that reads/generates `X-Correlation-Id` and pushes it to MDC, an `MdcTaskDecorator` so async work inherits MDC, a `logback-spring.xml` JSON encoder, and a `LogFields` constants class enumerating every PRD-03 contract field name. Add a `StructuredLogger` thin wrapper that forces use of `LogFields`.

**Scope (in):**
- `CorrelationIdFilter` (`OncePerRequestFilter`) + response header echo.
- `MdcTaskDecorator` + `AsyncConfig` registering a `ThreadPoolTaskExecutor` (core=4, max=8, queue=100).
- `logback-spring.xml` with `LogstashEncoder`, MDC propagation, `service`/`environment`/`version` defaults from `spring.application.name` + env.
- `LogFields` constants (one symbol per PRD-03 field).
- `StructuredLogger` helper with `info(eventType, Map<String,Object> fields)` and `error(eventType, Throwable, fields)`.
- Unit tests for filter, decorator, logger.

**Scope (out):**
- Application Insights wiring (deferred).

**Acceptance criteria:**
- [x] A request to `/health` produces a JSON log line on stdout containing `correlationId`, `service`, `environment`, `operation`, `eventType`.
- [x] An async task launched from a request inherits the same `correlationId` in MDC.
- [x] Unit tests cover: filter generates an id when none provided, filter echoes provided id, decorator copies MDC into the new thread.

---

## T-004: Global error handler + AI-SRE error logging
**Status:** ✅ completed — PR #7 merged 2026-05-17 (commit `1cd64c5`) by pkgundam
**Stack:** catalog-ingestion-service
**Size:** S
**Depends on:** T-003
**Description:**
One `@RestControllerAdvice` (`ApiExceptionHandler`) that maps `ApiException`, `MethodArgumentNotValidException`, and uncaught `Throwable` to the error envelope. Every handled exception emits a single ERROR log line with all required PRD-03 fields.

**Scope (in):**
- `ApiException` base + concrete subclasses for the controlled-failure error codes (extended in later tasks as needed).
- `ErrorCode` enum referenced by both exceptions and validation rows.
- `ApiExceptionHandler` with handler methods + structured log emission via `StructuredLogger`.
- DTO `ApiErrorResponse` matching the envelope in `05-api-surface.md`.
- Unit + integration tests asserting log fields (capture logs via `ListAppender`).

**Scope (out):**
- Any feature exceptions (added with their features).

**Acceptance criteria:**
- [x] Hitting a route that throws `ApiException` returns the envelope and emits the AI-SRE log line.
- [x] Validation failure (e.g., missing required body field) returns 400 with populated `fieldErrors`.
- [x] Uncaught `RuntimeException` returns 500, logs `exceptionType` and `errorCode=INTERNAL_ERROR`.

---

## T-005: Service catalog loader (PRD-12)
**Status:** ✅ completed — PR #9 merged 2026-05-17 (commit `48b8859`) by pkgundam · started 19:22 UTC, ended 19:34 UTC (12m)
**Stack:** catalog-ingestion-service
**Size:** S
**Depends on:** T-003
**Description:**
Implement the PRD-12 service catalog loader. Read `config/service-catalog.yaml` at startup, validate the schema (all required fields per PRD-12), and expose `ServiceCatalog.lookup(serviceId)` returning a typed record. Seed the file with the `catalog-ingestion-service` entry.

**Scope (in):**
- `config/service-catalog.yaml` with the PRD-12 example entry.
- `ServiceCatalog` `@Component` with `@PostConstruct` validation.
- Typed record (`CatalogEntry`) covering every PRD-12 required field.
- Fails application startup with a clear message if YAML is missing or invalid.
- Unit tests covering: valid file loads, missing required field fails, lookup returns expected record.

**Scope (out):**
- Any controller exposing the catalog (no API need yet).

**Acceptance criteria:**
- [x] App starts when `config/service-catalog.yaml` is valid.
- [x] App fails to start with `IllegalStateException` referencing the missing field when YAML is invalid.
- [x] `ServiceCatalog.lookup("catalog-ingestion-service")` returns a `CatalogEntry` populated from the YAML.

---

## T-006: FileStorage abstraction + LocalFileStorage
**Status:** ✅ completed — PR #11 merged 2026-05-17 (commit `669724e`) by pkgundam · started 19:37 UTC, ended 19:46 UTC (9m)
**Stack:** catalog-ingestion-service
**Size:** S
**Depends on:** T-001
**Description:**
Define the `FileStorage` interface and ship the local-filesystem implementation. Files go under `${storage.local.dir}` (default `./data/uploads`). The interface seam is what lets the Azure milestone add Blob without touching controllers.

**Scope (in):**
- `FileStorage` interface (`store(InputStream, originalName) → fileKey`, `read(fileKey) → InputStream`, `delete(fileKey)`).
- `LocalFileStorage` with directory auto-creation + file-key = UUID + extension.
- Config property `storage.local.dir`.
- Unit tests on round-trip + missing-key behaviour.

**Scope (out):**
- Azure Blob impl (deferred milestone).

**Acceptance criteria:**
- [x] Storing then reading a stream returns identical bytes.
- [x] `read` of an unknown key throws a typed `FileNotFoundInStorageException`.
- [x] Directory is auto-created on first store call.

---

## T-007: Supplier feature
**Status:** ✅ completed — PR #15 merged 2026-05-17 (commit `4d4d491`) by pkgundam
**Time:** develop 6m | review 3m | fix-review 5m | ship 1m | **TOTAL 15m active / wall-clock 16m**
**Stack:** catalog-ingestion-service
**Size:** M
**Depends on:** T-002, T-004
**Description:**
End-to-end supplier feature: Flyway migration, JPA entity, repository, service, controller (`POST /suppliers`, `GET /suppliers`), DTOs with validation.

**Scope (in):**
- `V2__suppliers.sql` migration.
- `Supplier` entity, `SupplierRepository`, `SupplierService`, `SupplierController`.
- Request DTO with `@NotBlank` on `code` and `name`.
- Duplicate `code` returns `409 Conflict` with `errorCode=DUPLICATE_SUPPLIER_CODE`.
- Unit + integration tests.

**Scope (out):**
- Update/delete endpoints (PRD-01 doesn't require them).

**Acceptance criteria:**
- [x] `POST /suppliers` creates and returns the supplier.
- [x] `POST /suppliers` with duplicate code returns 409 with structured error.
- [x] `GET /suppliers` returns the list; `?active=true` filter works.
- [x] Integration test hits real Postgres via Testcontainers.

---

## T-008a: Mapping + MappingVersion entities, repos, basic CRUD
**Status:** ✅ completed — PR #16 merged 2026-05-17 (commit `8b70010`) by pkgundam · started 20:32 UTC, ended 20:47 UTC (15m)
**Stack:** catalog-ingestion-service
**Size:** M
**Depends on:** T-007
**Description:**
First slice of the mapping aggregate: schema, entities, repositories, and read/create endpoints. `POST /mappings` creates the mapping plus version 1; v1 is trivially active (it's the only version). No spec validation beyond JSON parsing, no PUT, no active-version switching — those land in T-008b.

**Scope (in):**
- `V3__mappings.sql` (mapping + mapping_version with partial unique index `(mapping_id) WHERE active = true`).
- `Mapping`, `MappingVersion` entities + repositories.
- `MappingService` + `MappingController` for `POST /mappings`, `GET /mappings`, `GET /mappings/{id}`.
- `MappingSpec` Jackson record (typed shape only; deep validation deferred to T-008b).
- POST creates version 1 with `active=true`; spec stored as-is after JSON parse succeeds.
- Unit + integration tests for: create returns mapping with v1 active, list filters by `supplierId`, get returns mapping with versions.

**Scope (out):**
- `PUT /mappings/{id}` (T-008b).
- Spec validation rules — unknown transforms, duplicate targets, etc. (T-008b).
- Atomic active-version switch (T-008b).
- Preview endpoint (T-009).

**Acceptance criteria:**
- [x] `POST /mappings` creates mapping with v1 active and returns full record.
- [x] Malformed JSON in `spec` returns 400 from Jackson; well-formed but semantically wrong specs still save (validation is T-008b's job).
- [x] `GET /mappings/{id}` returns mapping with its version list.
- [x] Partial unique index prevents inserting two active versions for one mapping (enforced at DB level even though API surface can't yet trigger it).

---

## T-008b: MappingSpec validation + atomic active-version switch
**Status:** ✅ completed — PR #18 merged 2026-05-17 (commit `e9e2e5e`) by pkgundam · started 20:49 UTC, ended 21:00 UTC (11m)
**Stack:** catalog-ingestion-service
**Size:** M
**Depends on:** T-008a
**Description:**
Add the `MappingSpec` validator and the `PUT /mappings/{id}` endpoint for appending a new version with optional `makeActive`. Validator runs on both POST (retrofitted onto T-008a's create path) and PUT — unknown transform names, duplicate target paths, missing required-field flags, or unknown allowed-category entries all reject the save with structured `fieldErrors`. Activating a new version atomically deactivates the previous active version in a single transaction.

**Scope (in):**
- `MappingSpecValidator` with rules: unknown `transform` value, duplicate `target` paths, `default` provided without `required=false`, allowed-category list non-empty when `lookupCategory` is referenced.
- Validator wired into POST (T-008a path) and the new PUT path.
- `PUT /mappings/{id}` accepting `{ spec, makeActive }`; increments `version` monotonically per mapping.
- Transactional active-version switch: `UPDATE … SET active=false WHERE mapping_id=? AND active=true` then `INSERT … active=true` (or set active on the new row), inside one `@Transactional` boundary; partial unique index from T-008a guarantees the invariant.
- Unit tests per validator rule; integration tests for: add v2 makeActive=true flips active, add v2 makeActive=false leaves v1 active, invalid spec on POST or PUT → 400 with populated `fieldErrors`.

**Scope (out):**
- New transforms beyond the four declared in `04-data-model.md` (lives with T-009).

**Acceptance criteria:**
- [x] `PUT /mappings/{id}` with `makeActive=true` deactivates the previous active version atomically (no window where zero or two versions are active).
- [x] `PUT /mappings/{id}` with `makeActive=false` leaves the previous active version untouched.
- [x] POST with an invalid spec now returns 400 + `fieldErrors` (regression-tests T-008a's permissive behaviour is gone).
- [x] Each validator rule has a dedicated test with the expected `errorCode`.

---

## T-009: Mapping engine + preview endpoint
**Status:** ✅ completed — PR #20 merged 2026-05-17 (commit `22fff04`) by pkgundam · started 21:05 UTC, ended 21:13 UTC (8m)
**Stack:** catalog-ingestion-service
**Size:** M
**Depends on:** T-008a (entities/repos), T-008b (spec validation guarantees preview only runs on validated specs)
**Description:**
Implement `MappingEngine.apply(spec, row) → MappingResult` and expose it through `POST /mappings/{id}/preview`. Supports the v1 transforms: `parsePrice`, `lookupCategory`, `trim`, `lowercase`. Engine is pure (no DB writes) and used both by preview and by the ingestion worker (T-011).

**Scope (in):**
- `MappingEngine` + per-transform `Transform` strategy classes.
- `MappingResult` with `product` (nullable) + `errors` (list of `{ errorCode, fieldPath, message }`).
- `PreviewController` with `POST /mappings/{id}/preview`.
- Unit tests per transform + per error condition (missing required, unknown category, bad price).

**Scope (out):**
- Persistence (preview never writes).
- New transforms beyond the v1 four.

**Acceptance criteria:**
- [x] Preview returns canonical products for well-formed rows.
- [x] Preview returns errors with the right `errorCode` for each controlled failure shape.
- [x] `MappingEngine` has ≥90% line coverage.

---

## T-010: Product entity + search/get endpoints
**Status:** ✅ completed — PR #21 merged 2026-05-17 (commit `b1d6d82`) by pkgundam · started 21:13 UTC, ended 21:24 UTC (11m)
**Stack:** catalog-ingestion-service
**Size:** M
**Depends on:** T-007
**Description:**
Product persistence and read APIs. Schema, repository with upsert support (JDBC), `POST /products/search` with pagination + filters, `GET /products/{productId}`.

**Scope (in):**
- `V4__products.sql` with indexes from `04-data-model.md` (incl. GIN on attributes, trigram on name).
- `Product` entity + `ProductRepository` (JPA) + `ProductUpsertDao` (JDBC `INSERT ... ON CONFLICT`).
- `ProductController` + `ProductService` for search and get.
- `ProductSearchRequest` DTO with sane page-size cap.
- Unit + integration tests, including pagination boundaries and a search by `query` substring.

**Scope (out):**
- Ingestion-side writes (T-011 uses the upsert dao).
- Full-text scoring; substring on `name` only is enough for POC.

**Acceptance criteria:**
- [x] `POST /products/search` returns paginated results with correct total count.
- [x] `GET /products/{id}` returns 404 with structured envelope when missing.
- [x] Upsert overwrites mutable fields and refreshes `updated_at`.

---

## T-011a: Multipart upload + IngestionJob persistence + 202 (worker stubbed)
**Status:** ✅ completed — PR #22 merged 2026-05-17 (commit `d66d5e3`) by pkgundam
**Stack:** catalog-ingestion-service
**Size:** M
**Depends on:** T-006 (FileStorage), T-007 (Supplier), T-008a (Mapping entities for FK)
**Description:**
First slice of ingestion: HTTP surface and persistence only. `POST /ingestions` accepts multipart `file` + `supplierId` + `mappingId`, stores the file via `FileStorage`, persists an `IngestionJob` row in `PENDING` with the active `mapping_version_id` resolved, returns `202 { id, status }`. The async worker is a stub that just logs receipt and leaves status at `PENDING`; real processing lands in T-011b. Validation errors at this stage are limited to request validation (unknown supplier, unknown mapping, missing file).

**Scope (in):**
- `V5__ingestion.sql` (ingestion_job + validation_error — both tables created together so T-011b doesn't need a follow-up migration).
- `IngestionController` with multipart binding.
- `IngestionService.create(...)` resolving FKs, persisting `IngestionJob`, kicking off the stub worker.
- Stub `IngestionWorker.run(jobId)` — logs `eventType=ingestion.received`, no status transition, no row processing.
- AI-SRE log line on receipt with all required PRD-03 fields.
- Integration tests: valid request returns 202 with job id and `PENDING` row in DB; unknown supplier → 400; unknown mapping → 400; missing file → 400; file persisted via `FileStorage` is readable back.

**Scope (out):**
- Real CSV parsing, mapping application, product upsert (T-011b).
- Status transitions beyond `PENDING` (T-011b).
- `GET /errors` / `POST /retry` (T-013).

**Acceptance criteria:**
- [ ] `POST /ingestions` returns 202 with job id; `IngestionJob` row exists with status `PENDING` and resolved `mapping_version_id`.
- [ ] File is stored via `FileStorage` and re-readable via the stored `file_key`.
- [ ] Validation rejects unknown supplier/mapping with structured envelope.
- [ ] Receipt log line carries `correlationId`, `supplierId`, `mappingId`, `ingestionId`, `fileName`.

---

## T-011b: Async worker pipeline (CSV → engine → upsert → status)
**Status:** ✅ completed — PR #23 merged 2026-05-17 (commit `7667ca8`) by pkgundam
**Stack:** catalog-ingestion-service
**Size:** M
**Depends on:** T-011a, T-009 (MappingEngine), T-010 (ProductUpsertDao)
**Description:**
Replace the T-011a stub with the real worker. Read file via `FileStorage`, parse with Apache Commons CSV, apply `MappingEngine` per row, upsert successful products via `ProductUpsertDao`, persist `ValidationError` rows for failed rows. Transition status `PENDING → RUNNING → COMPLETED` (or `COMPLETED_WITH_ERRORS` if any rows failed). MDC propagation via `MdcTaskDecorator` from T-003 carries `correlationId` into worker logs.

**Scope (in):**
- `CsvParser` adapter (BOM strip, configurable delimiter).
- `IngestionWorker.run(jobId)` real implementation with row-by-row loop, per-row error isolation (one bad row doesn't abort the job).
- Status transitions + count updates (`total_rows`, `success_count`, `error_count`).
- AI-SRE log lines: `eventType=ingestion.started` on RUNNING transition, `ingestion.row_failed` per failure with full PRD-03 fields, `ingestion.completed` on terminal state.
- Integration test: upload `supplier-products-good.csv`, poll `GET /ingestions/{id}` until COMPLETED, assert `success_count == rows` and products are queryable via T-010 search.

**Scope (out):**
- Controlled-failure scenarios with dedicated error codes (T-012 — though happy-path engine errors will flow through correctly here).
- `GET /errors` / `POST /retry` (T-013).

**Acceptance criteria:**
- [ ] Happy-path CSV → status `COMPLETED`, `success_count == rows`, products visible in search.
- [ ] A mix of good + bad rows → status `COMPLETED_WITH_ERRORS`, both counts correct, `ValidationError` rows persisted.
- [ ] Worker logs carry the originating request's `correlationId` (MDC propagation works).
- [ ] On uncaught worker exception, job transitions to `FAILED` and `ingestion.failed` log line is emitted.

---

## T-012: Controlled failure scenarios + seed fixtures
**Status:** ✅ completed — PR #24 merged 2026-05-17 (commit `6b7ce75`) by pkgundam
**Stack:** catalog-ingestion-service
**Size:** L
**Depends on:** T-011b
**Description:**
Implement and verify the eight PRD-01 controlled failures. Several already fall out of the mapping engine (missing field, null image, bad price, unknown category, dup SKU); the remaining (bad mapping version, unsupported format, publish timeout) need targeted handling. Publish timeout lives with T-014.

**Scope (in):**
- Seed CSVs under `config/samples/` for each failure scenario.
- `simulate` form field on `POST /ingestions` accepting `unsupportedFormat` and `bogusMappingVersion`.
- Detection + dedicated `errorCode` for each scenario (`MISSING_REQUIRED_FIELD`, `NULL_IMAGE`, `PRICE_PARSE_FAILED`, `UNKNOWN_CATEGORY`, `DUPLICATE_SKU`, `BAD_MAPPING_VERSION`, `UNSUPPORTED_FORMAT`).
- Integration tests: one per scenario, asserting the correct `errorCode` row in `validation_error` and a matching JSON log line on stdout.
- README section: "Triggering controlled failures" pointing at each seed file + flag combination.

**Scope (out):**
- `publishTimeout` (handled in T-014).

**Acceptance criteria:**
- [ ] Each of the seven scenarios above produces exactly the expected `errorCode` in `validation_error` (or job status `FAILED` for fatal-shape failures).
- [ ] Each scenario emits an AI-SRE log line with the required PRD-03 fields populated.
- [ ] Integration tests cover all seven; CI runs them green.

---

## T-013: Ingestion status, errors listing, and retry
**Status:** ✅ completed — PR #25 merged 2026-05-17 (commit `81a88dd`) by pkgundam
**Stack:** catalog-ingestion-service
**Size:** M
**Depends on:** T-011b
**Description:**
The remaining ingestion endpoints: `GET /ingestions/{id}`, `GET /ingestions/{id}/errors` (paginated), `POST /ingestions/{id}/retry`. Retry re-runs the original file against the now-active mapping version; only allowed for non-running terminal states.

**Scope (in):**
- Controllers + service methods + DTOs.
- Pagination on errors list (Spring `Pageable`).
- Retry creates a *new* ingestion job linked logically by `correlation_id` family (`original` + `-retry-N`) — same file_key reused via `FileStorage.read`.
- Integration tests covering: status returns counts, errors paginates correctly, retry of a FAILED job runs successfully on fixed mapping.

**Scope (out):**
- Cancel endpoint (not in PRD-01).

**Acceptance criteria:**
- [ ] `GET /ingestions/{id}` returns status, counts, timestamps.
- [ ] `GET /ingestions/{id}/errors?page=1&size=20` returns the right slice + total.
- [ ] `POST /ingestions/{id}/retry` rejects running jobs with 409 and accepts terminal ones with 202.

---

## T-014: Catalog publish simulation
**Status:** ✅ completed — PR #26 merged 2026-05-17 (commit `cebece7`) by pkgundam
**Stack:** catalog-ingestion-service
**Size:** M
**Depends on:** T-010
**Description:**
Implement the simulated catalog publish: `POST /catalog/publish` creates a job, async worker walks active products with a small per-product delay, persists status. `simulate=timeout` flag aborts mid-run with a `PublishTimeoutException`, transitioning status to `FAILED` and emitting the AI-SRE log line — the eighth controlled failure.

**Scope (in):**
- `V6__catalog_publish_job.sql`.
- `CatalogPublishController` + `CatalogPublishService` + `@Async PublishWorker`.
- Per-product delay configurable via `publish.simulate.per-product-delay-ms` (default 25ms; CI tests set to 0).
- `simulate=timeout` triggers `PublishTimeoutException` after ~50% progress.
- AI-SRE log lines at start, completion, and timeout failure (`eventType=publish.started`/`publish.completed`/`publish.failed`, `errorCode=PUBLISH_TIMEOUT`).
- Integration tests for happy path + timeout simulation.

**Scope (out):**
- Real external publish target.
- Resume on restart.

**Acceptance criteria:**
- [ ] Happy path: job completes, `published_count == total_products`.
- [ ] `simulate=timeout`: job ends `FAILED`, log line carries `errorCode=PUBLISH_TIMEOUT`.
- [ ] Status endpoint returns expected fields for both outcomes.

---

## T-015: Incident record table (forward-compat for AI-SRE milestone)
**Status:** ✅ completed — PR #27 merged 2026-05-17 (commit `e68c7d4`) by pkgundam
**Stack:** catalog-ingestion-service
**Size:** S
**Depends on:** T-002
**Description:**
PRD-01 lists `Incident Record` as a core entity. The AI-SRE milestone will write to it; this milestone just lays down the table + entity so future tasks don't fight migrations. No controller in this milestone.

**Scope (in):**
- `V7__incident_record.sql`.
- `IncidentRecord` entity + `IncidentRecordRepository`.
- Unit test that persists and reads back a row.

**Scope (out):**
- Any HTTP endpoint.

**Acceptance criteria:**
- [ ] Migration runs cleanly on a fresh DB.
- [ ] Repository round-trip test passes.

---

## T-016: GitHub Actions CI workflow + OWASP dependency-check gate
**Status:** ⏭️ skipped — CI workflow exists and is green; OWASP gate deferred (NVD_API_KEY not provisioned). Re-enable when key is added to repo secrets.
**Stack:** catalog-ingestion-service
**Size:** S
**Depends on:** T-001 (plugin must be configured), T-002 (must be able to run integration tests in CI)
**Description:**
PR + main-branch workflow: checkout, set up JDK 21, cache Gradle, run `./gradlew build dependencyCheckAnalyze`, upload test reports + JaCoCo coverage + dependency-check reports as artifacts on failure. Use Docker-in-the-runner so Testcontainers works. `NVD_API_KEY` is read from GitHub Actions secrets; if absent on a fork PR, the step runs in degraded (cached-only) mode rather than failing the build.

**Scope (in):**
- `.github/workflows/ci.yml`.
- Concurrency group to cancel superseded runs.
- Step to publish JUnit results via `dorny/test-reporter` (or similar) on failure.
- OWASP dependency-check re-enabled: uncomment the plugin id + `dependencyCheck { … }` block in `build.gradle.kts` (scaffolded under T-001), uncomment the `dependency-check` job in `.github/workflows/ci.yml`, and set `failBuildOnCVSS = 7.0`. Requires `NVD_API_KEY` provisioned as a GitHub Actions secret beforehand (and as a local env var for dev).
- NVD database cached via `actions/cache` keyed on month (NVD data changes daily but cache rotation monthly keeps things sane and saves 5+ minutes per run).
- `NVD_API_KEY` injected via repository secret; documented in README + a `## Required secrets` section in the workflow file's header comment.
- Suppression file path `config/owasp-suppressions.xml` honoured.

**Scope (out):**
- Deployment workflows.
- Image push to a registry.
- Triaging actual CVEs found by the first run — that's a follow-up if any high-severity hits land.

**Acceptance criteria:**
- [ ] Workflow runs on pull requests and pushes to `main`.
- [ ] Workflow fails the run when any test fails.
- [ ] Workflow fails the run when a CVE with CVSS ≥ 7.0 is detected and not suppressed.
- [ ] Test reports + `build/reports/dependency-check/` are downloadable from a failed run.
- [ ] PR opened from a fork (no secret access) runs the gate in degraded mode without erroring out.

---

## T-017: README quickstart + sample request recipes + OpenAPI pointer
**Status:** ✅ completed — PR #28 merged 2026-05-17 (commit `3191d23`) by pkgundam
**Stack:** catalog-ingestion-service
**Size:** S
**Depends on:** T-012, T-013, T-014
**Description:**
User-facing `README.md`: prerequisites, `docker compose up`, `./gradlew bootRun`, sample curl recipes for the full happy path (create supplier → create mapping → upload CSV → poll job → search products → publish catalog) and the controlled-failure menu. Includes a short OpenAPI section pointing at the live spec and Swagger UI so the curl recipes have a self-documenting backstop.

**Scope (in):**
- README sections: Prerequisites, Quickstart, Sample Workflow, Controlled Failures, OpenAPI / API Explorer, Project Layout pointer, Testing, CI, Required Secrets (NVD_API_KEY).
- OpenAPI section: link to `http://localhost:8080/v3/api-docs` (JSON spec) and `http://localhost:8080/swagger-ui.html` (interactive explorer), with a one-line note that the spec is the source of truth for request/response shapes and the curl recipes are illustrative.
- All curl commands tested against a running local instance.

**Scope (out):**
- Deployment docs.
- Publishing the OpenAPI spec as a release artifact (a possible follow-up if the agent service wants to import generated clients).

**Acceptance criteria:**
- [ ] A new developer can follow the README end-to-end without consulting other docs.
- [ ] Every controlled failure has a documented one-line trigger.
- [ ] OpenAPI section accurately points at the running spec endpoints and Swagger UI loads without errors.
- [ ] Required Secrets section names `NVD_API_KEY` and links to the dependency-check gate.

---

## T-018: Terraform IaC + deploy to Azure Container Apps
**Status:** ✅ completed — PR #29 merged 2026-05-18 (commit `989f22b`) by pkgundam
**Stack:** catalog-ingestion-service
**Size:** L
**Depends on:** docs/plan/08-infrastructure.md
**Description:**
Terraform IaC under `infra/terraform/` provisioning a working Azure demo environment: resource group, Container Apps environment + app, PostgreSQL Flexible Server (B2s in northeurope), Blob Storage, ACR, Key Vault, Log Analytics, App Insights, GitHub Actions OIDC federation. Plus `infra/scripts/deploy.sh` for build + push + roll out, and a `Dockerfile` (replaced Paketo buildpacks for clean cross-arch builds on Apple Silicon).

**Notable scope shifts during build:**
- Switched from AKS (per `08-infrastructure.md`) to Azure Container Apps mid-stream — AKS ran into 5+ unrelated Azure quirks (LTS-only K8s versions, pod-CIDR overlap, eventual-consistency 404s from azurerm 4.x). Container Apps gave us scale-to-zero, no node management, ~5x faster provisioning, and ~$15–25/week vs ~$91.
- Region: tried eastus → eastus2 → westus2 → finally **northeurope** (new free-tier subs lock PostgreSQL Flexible Server out of US regions).
- Bumped `springdoc-openapi` 2.6.0 → 2.8.13 to fix `NoSuchMethodError: ControllerAdviceBean.<init>(Object)` against Spring 6.2 on `/v3/api-docs`.

**Live demo:**
- `https://catalog-ingestion-service.orangeglacier-ced8b305.northeurope.azurecontainerapps.io`

**Production hardening flagged in code comments:**
- VNet integration + private endpoint for Postgres (currently using `0.0.0.0` Azure-services rule)
- WAF on the public ingress (currently default)
- Manage rotation for the Postgres admin password

---

## T-019: AI-SRE training data — enrich logs + plant code-fixable bugs + trigger script
**Status:** ✅ completed — PR #30 merged 2026-05-19 (commit `9fdd6ca`) by pkgundam
**Stack:** catalog-ingestion-service
**Size:** M
**Depends on:** T-018 (deployed Azure environment)
**Description:**
The T-012 failure scenarios (8 controlled `errorCode` paths) are useful for testing operational triage but are all **data-quality failures** — the code is correct; the input is bad. An AI-SRE agent reading these logs would correctly conclude "open a ticket, the supplier sent bad data" — not "fix the code." For the agent's code-fix loop to have something to chew on, we need real bugs in real code paths.

Also: 5 of 8 failure scenarios (the row-validation ones) currently only get persisted to the `validation_error` DB table — they never appear as ERROR log lines. The agent watching Log Analytics would miss them entirely.

Finally: existing logs lack context. `ingestion.completed` and `ingestion.failed` events should consistently carry `supplierId`, `mappingId`, `mappingVersion`, `fileName`, `ingestionId`, `correlationId` so the agent has enough to reason about scope and impact.

**Scope (in):**
- **Log enrichment** — populate MDC with `supplierId`, `mappingId`, `mappingVersion`, `ingestionId`, `fileName`, `publishJobId`, `correlationId` at the right scopes (IngestionController for the create call, IngestionWorker.run for the async work, PublishWorker.run, controllers in general) so every log line emitted during a request/job inherits the context.
- **Row-level ERROR logs** — IngestionWorker emits one `validation.failed` ERROR event per row error (in addition to the existing DB persistence), with the full structured payload.
- **Plant 2 deliberate code-fixable bugs** in real code paths (not behind simulate flags). These are bugs the AI-SRE agent will eventually be tasked with finding and fixing:
  1. **`ProductRepository.search` drops the `categoryId` filter** — silent wrong-data bug. Search returns products from all categories regardless of the `categoryId` parameter. Detection requires the agent to compare query input against returned results.
  2. **NPE in `MappingEngine.lookupCategory`** when the category cell is blank — code path that's reachable when a mapping has a `category` rule with `required: false` and a CSV row leaves it empty. Stack trace clearly points to the missing null check.
- **Mark affected tests `@Disabled` with explanatory comments** so the build stays green but the bugs survive.
- **`infra/scripts/trigger-failures.sh`** — curl-based, mirrors the Postman walk-through end-to-end: create supplier → create mapping → upload happy-path → upload all 5 failure CSVs → fire `simulate=bogusMappingVersion`, `simulate=unsupportedFormat`, `simulate=timeout` → trigger the 2 new plant-bugs.
- Update `README.md` Controlled Failures section to mention the 2 new plant-bug scenarios as code-level failures.

**Scope (out):**
- The AI-SRE agent itself (separate milestone — PRD-03).
- Auto-fix verification harness for the agent's PRs.
- Additional plant-bugs (we can add more in T-020+ once the first batch is validated).

**Acceptance criteria:**
- [ ] Every `ingestion.completed` and `ingestion.failed` log line carries `supplierId`, `mappingId`, `ingestionId`, `fileName`, `correlationId` as MDC fields.
- [ ] Each row-level validation failure emits one `validation.failed` ERROR log line with `errorCode`, `rowNumber`, `fieldPath`, `ingestionJobId`, `correlationId`.
- [ ] All 8 existing `errorCode` values + the new `NullPointerException` from the plant-bug appear in `ContainerAppConsoleLogs_CL` queries.
- [ ] `POST /products/search` with `categoryId=APPAREL` returns products from other categories too (Bug 1 confirmed live).
- [ ] CSV row with blank category + a non-required category rule triggers an NPE log line (Bug 2 confirmed live).
- [ ] `infra/scripts/trigger-failures.sh` exits 0 and produces all expected error log events in Azure within 60s.
- [ ] `./gradlew check` passes (affected tests are explicitly `@Disabled` with `// POC plant-bug — fix lands when AI-SRE agent ships`).
