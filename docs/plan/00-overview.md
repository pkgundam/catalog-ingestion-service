# 00 — Overview

## What this project is

A Spring Boot 3 / Java 21 backend that models a realistic merchandising service: it ingests supplier product files (CSV), applies versioned field mappings to convert vendor-specific fields into a canonical product schema, validates the result, persists products, and simulates a catalog publish. It is the **target system** that later AI-SRE and AI-SDLC milestones will diagnose and modify.

This milestone delivers only the backend. The agent layer, Azure infrastructure, frontend, and external integrations are deferred to subsequent plans.

## Primary user journey

A developer (or, in later milestones, an AI-SRE agent) hits the backend with a supplier CSV, watches the ingestion job process it (success or controlled failure), inspects validation errors and products via REST, then triggers a simulated catalog publish — with structured JSON logs and correlation IDs emitted throughout so that future AI-SRE flows can diagnose the failures end-to-end.

## Goals

- Implement every endpoint in PRD-01's API surface against PostgreSQL.
- Emit structured JSON logs that satisfy the PRD-03 AI-SRE logging contract on every request, ingestion job, publish job, and controlled failure.
- Make all controlled failure scenarios from PRD-01 reproducible from a seed CSV or request flag, with the right `exceptionType` / `errorCode` fields in logs.
- Ship a checked-in `config/service-catalog.yaml` matching PRD-12 so later AI-SRE work has a real source of truth.
- Run unit + integration tests against real Postgres via Testcontainers in GitHub Actions CI.
- Keep the codebase Azure-free: no Application Insights SDK, no Service Bus client, no Azure Storage client. Logs go to stdout, files to local disk — both abstractions are behind interfaces so the Azure milestone swaps implementations rather than rewriting.

## Non-goals

- AI-SRE Ingestion API endpoint (PRD-03) — that endpoint belongs to the agent service, not this backend.
- Azure Monitor Action Group webhook handler — deferred with the agent service.
- Authentication / authorization — open endpoints; rely on network boundaries.
- Real catalog publish to an external system — publish is simulated (status transitions + log events + occasional injected timeout).
- File storage in Azure Blob — local filesystem for this milestone, behind a `FileStorage` interface.
- Multi-tenant separation; demo runs single-tenant.
- Production-grade rate limiting, secret management, or RBAC.

## Success criteria

- 3 months (POC demo readiness):
  - All PRD-01 endpoints return correctly for the happy path.
  - At least five of the eight controlled failure scenarios are reproducible from seed files and emit AI-SRE-contract logs.
  - CI runs unit + integration tests on every PR, green on `main`.
  - `service-catalog.yaml` resolves `catalog-ingestion-service` to repo/owner/team metadata at startup.
- 1 year (post-AI-SRE integration):
  - Backend is the live target the AI-SRE agent diagnoses against in AKS.
  - File storage and async job execution have been swapped to Azure Blob / Service Bus via the existing interfaces with no controller changes.

## Maturity level

**POC.** Code quality should be production-shaped (testable, layered, observable) but feature completeness is bounded by what the demo narrative needs.
