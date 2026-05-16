# 03 — Repo Structure

## Layout

Single-module Gradle project under `/Users/pk/Documents/MyApps/ai-sre/catalog-ingestion-service/`. Monorepo-ready: later milestones will add sibling directories (`agent-service/`, `infra/`, `frontend/`) at the `ai-sre/` root.

```text
catalog-ingestion-service/
├── README.md                          Quickstart, controlled-failure guide, sample curl recipes
├── settings.gradle.kts
├── build.gradle.kts
├── gradle/
│   └── wrapper/
├── gradlew
├── gradlew.bat
├── .editorconfig
├── .gitignore
├── docker-compose.yml                 Postgres + pgAdmin for local dev
├── docs/
│   └── plan/                          THIS blueprint
├── config/
│   ├── service-catalog.yaml           PRD-12 service catalog (source of truth)
│   ├── owasp-suppressions.xml         OWASP dependency-check suppression rules (empty placeholder at T-001)
│   └── samples/
│       ├── mapping-default.json       Sample mapping spec referenced by README
│       ├── supplier-products-good.csv          Happy path seed
│       ├── supplier-products-bad-price.csv     PRICE_PARSE_FAILED
│       ├── supplier-products-missing-field.csv MISSING_REQUIRED_FIELD
│       ├── supplier-products-null-image.csv    NULL_IMAGE
│       ├── supplier-products-unknown-cat.csv   UNKNOWN_CATEGORY
│       ├── supplier-products-duplicate-sku.csv DUPLICATE_SKU
│       └── supplier-products-bad-format.txt    UNSUPPORTED_FORMAT
├── .github/
│   └── workflows/
│       └── ci.yml                     PR + main builds
├── src/
│   ├── main/
│   │   ├── java/com/aisre/catalog/
│   │   │   ├── CatalogIngestionApplication.java
│   │   │   ├── common/
│   │   │   │   ├── correlation/      CorrelationIdFilter, MdcTaskDecorator
│   │   │   │   ├── logging/          LogFields, StructuredLogger helpers
│   │   │   │   ├── errors/           ApiException, ApiExceptionHandler, error codes enum
│   │   │   │   ├── storage/          FileStorage interface + LocalFileStorage
│   │   │   │   ├── async/            AsyncConfig (ThreadPoolTaskExecutor + TaskDecorator)
│   │   │   │   └── catalog/          ServiceCatalog loader + records
│   │   │   ├── supplier/             Supplier entity, repo, controller, service, DTOs
│   │   │   ├── mapping/              Mapping + MappingVersion entities, repo, controller, service, MappingEngine, preview
│   │   │   ├── ingestion/            IngestionJob, ValidationError, controller, service, async IngestionWorker, CsvParser
│   │   │   ├── product/              Product entity, repo, search controller/service
│   │   │   ├── publish/              CatalogPublishJob entity, repo, controller, service, async PublishWorker
│   │   │   └── incident/             IncidentRecord entity + repo (no controllers in this milestone)
│   │   └── resources/
│   │       ├── application.yml       Defaults
│   │       ├── application-local.yml Local dev overrides (datasource → docker-compose)
│   │       ├── application-test.yml  Test overrides
│   │       ├── logback-spring.xml    JSON encoder config
│   │       └── db/migration/         V1__baseline.sql, V2__suppliers.sql, etc.
│   └── test/
│       ├── java/com/aisre/catalog/
│       │   ├── common/               Filter/decorator/logger unit tests
│       │   ├── supplier/...          Per-feature unit tests
│       │   ├── ingestion/            MappingEngine + worker unit tests, controlled-failure scenarios
│       │   └── integration/          @SpringBootTest end-to-end tests using RestAssured + Testcontainers
│       └── resources/
│           ├── application-test.yml
│           └── fixtures/             CSV fixtures referenced by tests
└── data/                             gitignored; local file storage root
    └── uploads/                      Created at runtime
```

## What goes where

- `config/service-catalog.yaml` — single source of truth per PRD-12. Loaded at startup. Editing this file is the way to add a new service for AI-SRE.
- `config/samples/` — seed CSVs and a default mapping spec. README points the user at these.
- `src/main/java/com/aisre/catalog/common/` — cross-cutting concerns. Anything that's not feature-specific lives here.
- Each feature package (`supplier/`, `mapping/`, etc.) owns its controller, service, repository, entities, and DTOs. No layered packages (`controllers/`, `services/`) — feature-first organization keeps related code colocated.
- `src/main/resources/db/migration/` — Flyway migrations, numbered sequentially. Each migration is checked in with the task that introduces the table.
- `src/test/java/.../integration/` — full-stack tests with a real Postgres container. Slow tests; tagged `@Tag("integration")` so a developer can skip them locally with `./gradlew test -PskipIntegration`.
- `data/` — gitignored. `LocalFileStorage` writes here.

## Shared concerns

- **Contracts / DTOs** — no separate package today; DTOs live with the feature that exposes them. A `contracts/` package may emerge later if the agent service needs to import them.
- **Docs** — this `docs/plan/` is authoritative. The repo root `README.md` is a user-facing quickstart, not a design doc.
- **CI config** — `.github/workflows/ci.yml` is the only workflow this milestone owns. Future milestones may add deploy workflows.
