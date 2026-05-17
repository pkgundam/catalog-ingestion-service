# 08 — Infrastructure

**Status:** 📋 stub — not yet populated

Infrastructure planning (cloud provider, compute primitives, networking, async, storage, secrets, observability, environments, CI/CD platform) is handled by `pk-ops-plan-infrastructure` as a separate concern from application planning.

For this milestone, infrastructure is **explicitly deferred** — see the "out of scope" list in [README.md](./README.md). The backend runs locally via `docker-compose` plus the GitHub Actions CI runner; no cloud resources are provisioned by this milestone.

## When to fill this in

Run `pk-ops-plan-infrastructure` when starting the Azure infrastructure milestone (PRD-02). That skill will read this project's application plan (`01-architecture.md`, `02-tech-stack.md`, `03-repo-structure.md`) and walk an interactive Q&A to produce a real `08-infrastructure.md` covering:

- Azure region(s)
- Per-service compute primitive (AKS deployments / Azure Container Apps / Functions)
- Networking topology (VNet, AKS ingress, Front Door, custom domain, TLS, WAF)
- Async / messaging (Service Bus queue per PRD-03, topics for incident events)
- Storage (Azure Database for PostgreSQL Flexible Server, Azure Blob for uploads, Azure AI Search for RAG memory)
- Secrets management (Azure Key Vault + AKS workload identity)
- Observability stack (Application Insights + Log Analytics — this is when the SDK gets wired in)
- Environments (`local` and `demo` per PRD-02)
- CI/CD platform decisions (GitHub Actions → ACR via OIDC)
- Cost / scaling posture for the POC

## Downstream skills that depend on this

Once populated, the following `pk-ops-*` skills consume it:

- `pk-ops-iac-apply` — reads this plan, generates / updates Terraform under `infra/`, applies
- `pk-ops-plan-deploy` — generates `.pk-deploy.yaml` mapping each service to build/push/update mechanics
- `pk-ops-deploy` — uses `.pk-deploy.yaml` to ship application updates
- `pk-ops-rollback` — uses deploy history + this file to know how to roll back per primitive

Until this is filled in, those skills will refuse to run and point here.

## References (for when the time comes)

- [PRD-02 — Azure Infrastructure And Deployment](~/Documents/codex_projects/ai-sdlc/docs/prds/PRD-02-azure-infrastructure-deployment.md)
- [PRD-03 — Observability, Logging, And Incident Triggers](~/Documents/codex_projects/ai-sdlc/docs/prds/PRD-03-observability-logging-incident-triggers.md)
