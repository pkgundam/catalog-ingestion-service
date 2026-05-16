# 07 — Risks

| Risk | Impact | Likelihood | Mitigation |
|---|---|---|---|
| In-process async ingestion loses in-flight jobs on restart | Med | Med | Persist job rows with `STALE` status on startup for any `RUNNING` rows older than N minutes; surface via `POST /retry`. Swap to Service Bus in the Azure milestone — the `IngestionService` seam already exists. |
| `LocalFileStorage` won't work across multiple pods in AKS | High (post-milestone) | High | Behind a `FileStorage` interface from day 1. The Azure milestone adds `BlobFileStorage`; controllers don't change. Document the constraint in README. |
| Stdout JSON logs aren't picked up anywhere until Azure infra lands | Low | Cert | Acceptable for this milestone — logs are correct in shape, just not aggregated. App Insights Java agent attaches at runtime in AKS without code changes. |
| `MappingSpec` JSON shape will evolve as new transforms are needed | Med | High | `MappingVersion` is versioned; old versions stay queryable. New transforms are additive. Validate spec at save time to fail fast on typos. |
| Controlled failure flags (`simulate=…`) could fire in production by accident | Med | Low (POC) | Flags are read-only at the boundary; document in README as POC-only. A later production hardening task gates them behind an env var. |
| Testcontainers can be slow / flaky in CI | Med | Med | Use the singleton container pattern, reuse across tests in a JVM. Pin Postgres image tag. Cache the image in GitHub Actions. |
| Apache Commons CSV chokes on malformed UTF-8 / BOM | Low | Med | Pre-strip BOM in `CsvParser`; route parse failures into a `UNSUPPORTED_FORMAT` validation error rather than crashing the job. |
| Bulk product upsert performance on large files | Low (POC) | Low | JDBC `INSERT ... ON CONFLICT` batched at 500 rows. POC files are small; defer streaming/copy approach until volumes demand it. |
| Coupling between PRD-12 catalog schema and the eventual Backstage migration | Low | Low | Keep `CatalogEntry` record narrow; map from YAML in one place so a Backstage adapter slots in cleanly. |

## Open questions

- **Mapping `transform` naming.** Are the four v1 transforms (`parsePrice`, `lookupCategory`, `trim`, `lowercase`) the right starting set, or do we expect at least one date/timezone transform in the demo narrative? Confirm before T-009.
- **Search semantics.** PRD-01 doesn't specify whether `query` is substring, prefix, or full-text. T-010 assumes substring on `name`. Confirm before demo.
- **Retry behaviour.** Should `POST /ingestions/{id}/retry` run against the active mapping version (current plan) or against the original `mapping_version_id` the job used? Current plan trades reproducibility for fix-and-retry ergonomics. Confirm before T-013.
- **Multi-tenant.** PRD-12 catalog has `owners`, but the POC is single-tenant. Confirm we're OK ignoring tenant boundaries for now.

## Spikes needed before committing

- None for this milestone. Every chosen library and pattern is well-known and proven.

## Deferred to later milestones

- **v2 — Azure infrastructure milestone (PRD-02):**
  - `BlobFileStorage` implementation behind the `FileStorage` interface.
  - Application Insights Java agent attached in AKS deployment.
  - Service Bus–backed job queue for ingestion + publish (replace `ThreadPoolTaskExecutor`).
  - Azure Monitor Action Group → AI-SRE Ingestion API path (which lives in the **agent service**, not this backend).
- **v2 — Agent service milestone (PRD-04/05):**
  - AI-SRE Ingestion API endpoint (PRD-03) — built in the agent service, not here.
  - Writes to `incident_record` table created in T-015.
- **v3 — Frontend (PRD-07):** Next.js console. Backend exposes everything the console needs already.
- **v3 — Slack / Jira integrations (PRD-06):** Out of backend scope entirely.
- **Production hardening:**
  - AuthN/Z layer.
  - Rate limiting.
  - Move `simulate` flags behind a `POC_MODE` env var.
  - Tenant scoping.
  - Backstage / CMDB migration of service catalog.
