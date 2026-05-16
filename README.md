# catalog-ingestion-service

Spring Boot 3 / Java 21 backend that ingests supplier product CSVs, applies versioned mappings to a canonical product schema, validates, persists to Postgres, and simulates a catalog publish. Target system for later AI-SRE milestones.

## Status

**POC.** Production-shaped code (testable, layered, observable) bounded by what the demo narrative needs. See [docs/plan/00-overview.md](./docs/plan/00-overview.md) for goals, non-goals, and success criteria.

## Stack

Java 21 · Spring Boot 3.5.x · Gradle 8 (Kotlin DSL) · PostgreSQL 16 · Flyway · JPA · JUnit 5 · Testcontainers · Logback JSON · springdoc-openapi · Spotless (google-java-format) · Error Prone · JaCoCo · OWASP dependency-check. See [docs/plan/02-tech-stack.md](./docs/plan/02-tech-stack.md).

## Layout

Single Gradle module. Feature-first packages under `com.aisre.catalog.*`. See [docs/plan/03-repo-structure.md](./docs/plan/03-repo-structure.md).

## Getting started

```bash
cp .env.example .env                  # fill in or accept defaults
docker compose up -d                  # postgres + pgadmin
./gradlew bootRun                     # app on :8080
./gradlew test                        # unit + integration (Testcontainers)
./gradlew check                       # full quality gate (format, lint, tests, coverage)
```

Once running:
- Swagger UI: <http://localhost:8080/swagger-ui.html>
- OpenAPI:    <http://localhost:8080/v3/api-docs>
- Actuator:   <http://localhost:8080/actuator>
- pgAdmin:    <http://localhost:5050>

Sample CSVs and a default mapping live under `config/samples/` once T-NNN seeds them.

## Development workflow

This project follows the `pk-dev-*` skill chain:

```text
pk-dev-refine-task <T-NNN>    # sharpen the task spec
pk-dev-develop-task <T-NNN>   # one task → one clean commit + draft PR
pk-dev-review                 # self-review before requesting humans
pk-dev-fix-review             # apply review feedback
```

See [docs/plan/README.md](./docs/plan/README.md) for the full blueprint and [docs/plan/06-tasks.md](./docs/plan/06-tasks.md) for the backlog.

## Conventions

- One task → one branch → one clean commit → one PR
- Conventional commits (`feat`, `fix`, `chore`, `docs`, `refactor`, `test`)
- Trunk-based from `main`, no long-lived branches
- Format on save (Spotless / google-java-format); `./gradlew spotlessApply`
- Tests live alongside code by feature; integration tests under `src/test/java/.../integration/`
- No `--no-verify`. No secrets in commits (gitleaks runs in CI).
- See [AGENTS.md](./AGENTS.md) for full agent conventions.
