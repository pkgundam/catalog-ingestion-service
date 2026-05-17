# Project Plan — catalog-ingestion-service

Multi-file blueprint produced by `pk-dev-plan-project` on 2026-05-16.

This directory is the single source of truth for the **Spring Boot backend milestone** of the AI-SRE / AI-SDLC POC. It implements PRD-01 (Retail Product Mapping Backend) plus the parts of PRD-00, PRD-03, and PRD-12 that the backend owns directly.

Explicitly out of scope for this milestone (deferred to later plans):
- AI-SRE / AI-SDLC agents (PRD-04, PRD-05, PRD-11)
- LangGraph / Python orchestration
- Azure OpenAI, Azure AI Search, RAG
- Slack and Jira integrations (PRD-06)
- Frontend console (PRD-07)
- Terraform / Azure infrastructure (PRD-02) — including the AI-SRE Ingestion API, Azure Service Bus queue, and Azure Monitor Action Group webhook described in PRD-03
- Application Insights SDK wiring (defer; stdout JSON logs only)

Source PRDs (read-only references): `~/Documents/codex_projects/ai-sdlc/docs/prds/`

## Reading order

1. [00 — Overview](./00-overview.md)
2. [01 — Architecture](./01-architecture.md)
3. [02 — Tech Stack](./02-tech-stack.md)
4. [03 — Repo Structure](./03-repo-structure.md)
5. [04 — Data Model](./04-data-model.md)
6. [05 — API Surface](./05-api-surface.md)
7. [06 — Tasks](./06-tasks.md)
8. [07 — Risks](./07-risks.md)
9. [08 — Infrastructure](./08-infrastructure.md) *(stub — populated by `pk-ops-plan-infrastructure` at the Azure milestone)*

## Build order

Follow [06 — Tasks](./06-tasks.md). For each task:

```text
pk-dev-refine-task <T-NNN>   # if the spec needs sharpening
pk-dev-develop-task <T-NNN>  # implements one task, one commit
pk-dev-review                # self-review before requesting humans
```

## Updating the plan

Edit these files directly. Re-running `pk-dev-plan-project` refuses if `docs/plan/` already exists — that's intentional. The plan is meant to evolve through direct edits, not regeneration.
