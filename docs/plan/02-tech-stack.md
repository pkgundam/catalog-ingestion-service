# 02 — Tech Stack

| Concern | Choice | Rationale |
|---|---|---|
| Language | Java 21 (LTS) | PRD-01 allows 17 or 21; 21 unlocks virtual threads and pattern matching used in mapping engine. |
| Framework | Spring Boot 3.3.x | PRD-01 requirement. Latest 3.3 line for active patch support. |
| Build tool | Gradle 8.x with Kotlin DSL | ADR-001. Faster incremental builds and type-safe custom tasks. |
| Web | Spring Web (MVC, not WebFlux) | Reactive isn't justified for POC traffic; MVC keeps controllers simple and JPA-friendly. |
| Validation | Spring Validation + Hibernate Validator | Bean validation on request DTOs and mapping spec. |
| Persistence | Spring Data JPA + Hibernate | PRD-01 allows JPA or JDBC; JPA fits the entity-heavy domain. JDBC where needed for batch upsert. |
| Database (runtime) | PostgreSQL 16 | PRD-01 requirement. Matches Azure Database for PostgreSQL flexible server in PRD-02. |
| DB migrations | Flyway | Versioned migrations under `src/main/resources/db/migration`. |
| Test database | Testcontainers Postgres (singleton pattern) | ADR-002. Real Postgres in CI without per-test container overhead. |
| Local dev DB | docker-compose Postgres + pgAdmin | Single `docker compose up`, persistent volume, port 5432. |
| Logging | Logback + `logstash-logback-encoder` | ADR-003. Structured JSON to stdout matching PRD-03 contract. |
| Telemetry | Spring Boot Actuator (health, info, metrics, prometheus) | Standard; App Insights deferred (ADR-003). |
| CSV parsing | Apache Commons CSV | Stable, fast, well-known. Avoids the heavier OpenCSV / Univocity. |
| YAML loading | Jackson YAML (`jackson-dataformat-yaml`) | Same Jackson stack already pulled in by Spring Boot. |
| Testing — unit | JUnit 5 + AssertJ + Mockito | Spring Boot defaults. |
| Testing — integration | `@SpringBootTest` + Testcontainers + RestAssured | RestAssured reads cleaner than `MockMvc` for end-to-end controller tests. |
| Coverage | JaCoCo | Standard. CI reports coverage; no hard threshold for POC. |
| Lint / format | Spotless with `google-java-format` | One tool, runs in CI, no opinion arguments at review time. |
| Static analysis | Error Prone | Catches common Java bugs (`NullPointerException` lookups, `equals/hashCode` mismatches). Lightweight to run in CI. |
| API documentation | springdoc-openapi (`springdoc-openapi-starter-webmvc-ui`) | Auto-generates an OpenAPI 3 spec at `/v3/api-docs` and Swagger UI at `/swagger-ui.html` from controllers + DTOs. Single dependency, zero per-controller annotations required for the POC. |
| Dependency vulnerability scanning | OWASP `dependency-check` Gradle plugin | CI gate fails the build on CVSS ≥ 7.0. NVD database cached in CI; suppression file in `config/owasp-suppressions.xml`. |
| Package manager | Gradle wrapper (`./gradlew`) | Pin the build tool version in-repo so CI and local match. |
| Container | Spring Boot built-in image (`bootBuildImage`) | Layered, OCI-compliant; defers Dockerfile authoring. |
| CI | GitHub Actions | PRD-01 requirement. One workflow: build → unit tests → integration tests → upload reports. |

## Notes

- **No Azure SDKs in this milestone.** The pom/build.gradle.kts must not depend on `applicationinsights-*`, `azure-storage-blob`, `azure-messaging-servicebus`, or `azure-identity`. The Azure milestone adds them behind the existing `FileStorage` and `JobQueue` interfaces.
- **Virtual threads.** Enable `spring.threads.virtual.enabled=true` so Tomcat request handling uses virtual threads (Java 21). Async ingestion still uses a bounded `ThreadPoolTaskExecutor` so we can reason about concurrency.
- **Why JPA over plain JDBC?** Domain has clear aggregates (Mapping → MappingVersion, IngestionJob → ValidationError). JPA reduces boilerplate. We drop to JDBC only for the product bulk upsert path.
- **OpenAPI spec is the contract.** When the agent service (future milestone) needs to call this backend, generate a client from `/v3/api-docs` — do not hand-roll DTOs in two places.
- **NVD API key required for full OWASP scan.** Without `NVD_API_KEY` the dependency-check plugin uses heavily rate-limited public access. Local runs without a key are allowed (advisory); CI on the main repo must have the key configured as a GitHub Actions secret. Fork PRs run in degraded mode.
