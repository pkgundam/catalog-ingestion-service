# Agent Conventions

Read this before making changes.

## Project type

**POC.** Code quality is production-shaped (testable, layered, observable) but feature scope is bounded by the demo narrative. Do not over-engineer.

## Architecture summary

Spring Boot 3 MVC backend. REST controllers (thin) → service layer (transactional, feature-organized) → JPA repositories → PostgreSQL. Async workers (`ThreadPoolTaskExecutor`) process ingestion and publish jobs. `FileStorage` and (future) `JobQueue` interfaces hide local-filesystem and in-process executor implementations so the deferred Azure milestone is a single-class swap, not a rewrite. All requests carry a correlation id propagated through MDC (incl. async via `TaskDecorator`); errors flow through one `@RestControllerAdvice` that also emits the AI-SRE structured log line.

## Tech stack (high level)

- Java 21 · Spring Boot 3.5.x · Gradle 8 (Kotlin DSL)
- PostgreSQL 16 · Flyway migrations · Spring Data JPA (+ JDBC for bulk upsert)
- JUnit 5 · Testcontainers (Postgres) · RestAssured · AssertJ
- Logback + `logstash-logback-encoder` → JSON to stdout
- springdoc-openapi · Actuator (+ Prometheus registry) · Apache Commons CSV
- Spotless (google-java-format) · Error Prone · JaCoCo

## Repo layout

Single Gradle module. Feature-first packages under `com.aisre.catalog.*` (`supplier`, `mapping`, `ingestion`, `product`, `publish`, `incident`). Cross-cutting concerns under `com.aisre.catalog.common.*` (`correlation`, `logging`, `errors`, `storage`, `async`, `catalog`).

## What goes where

- Each feature package owns its controller, service, repository, entities, and DTOs. **No layered packages** (`controllers/`, `services/`).
- `src/main/resources/db/migration/` — Flyway migrations; check in with the task that introduces the table.
- `src/test/java/.../integration/` — full-stack tests with a real Postgres container; tagged `@Tag("integration")`.
- `config/service-catalog.yaml` — single source of truth for the service catalog entry; validated and loaded at startup.
- `data/` — gitignored; `LocalFileStorage` writes here.

## Conventions (hard rules)

- **One task = one branch = one clean commit = one draft PR.** No bundling.
- **Conventional commits**: `feat`, `fix`, `chore`, `docs`, `refactor`, `test`.
- **Trunk-based** from `main`. No long-lived branches.
- **No `--no-verify`**, ever. If a hook fails, fix the underlying cause.
- **No secrets in commits.** gitleaks runs in CI. `.env*` is gitignored (except `.env.example`).
- **Validate at boundaries only.** Trust internal callers. DTOs at the controller use `jakarta.validation`; service layer trusts.
- **Format on save** via Spotless / google-java-format (`./gradlew spotlessApply`).
- **OpenAPI is the contract.** Generate clients from `/v3/api-docs` — never hand-roll DTOs in two places.
- **Every error path emits the AI-SRE structured log line.** That is the single chokepoint the future AI-SRE flow depends on. Use the `LogFields` helper so field names cannot drift.

## Quality gate

Every PR must pass `./gradlew check`:

- `spotlessCheck` — format clean
- Error Prone — no warnings on `compileJava`
- `test` — unit + integration (Testcontainers Postgres)
- `jacocoTestReport` — coverage report uploaded (no hard threshold at POC)

CI runs the same checks plus gitleaks. Local: `./gradlew check` mirrors CI.
