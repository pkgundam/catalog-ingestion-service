# 08 — Infrastructure

**Status:** ✅ populated
**Created:** 2026-05-18 by pk-ops-plan-infrastructure
**Application plan baseline:** `01-architecture.md` (T-001 → T-017 complete)

---

## Cloud and regions

- **Primary cloud:** Microsoft Azure
- **Primary region:** East US (`eastus`)
- **Additional regions:** none — single-region for POC demo
- **Subscription:** single subscription, all environments within it
- **Account IDs:** TBD at provisioning time (do not commit subscription IDs to source)

---

## Environments

| Env | Purpose | Isolation | Promotion | Notes |
|-----|---------|-----------|-----------|-------|
| local | Developer machine | docker-compose | n/a | No Azure resources; Postgres + pgAdmin via Compose |
| demo | Live demo + AI-SRE milestone target | Single AKS cluster, namespace `aisre-demo` | Manual (`az aks start` before session) | Always-on for ~1 week per demo run; tear down after |

**Cost posture:** Always-on for the demo week (~$80–100/week total), then `terraform destroy` or `az group delete`. No reserved capacity; pay-as-you-go throughout.

---

## Per-service compute

| Service | Primitive | Runtime / Image | Size | Min / Max replicas | Notes |
|---------|-----------|-----------------|------|--------------------|-------|
| catalog-ingestion-service | AKS Deployment | OCI image (Spring Boot buildpack, Java 21) | 1 vCPU / 2 GB request; 2 vCPU / 4 GB limit | 2 / 4 | In-process async workers (ThreadPoolTaskExecutor); stateless pods, job state in Postgres |
| agent-service | — | — | — | — | Deferred — no AKS resources provisioned this milestone; reserve cluster headroom for future pod |
| Frontend (Next.js) | — | — | — | — | Deferred |

**AKS cluster spec:**
- Kubernetes version: 1.30.x (latest stable at provision time)
- Node pool: single system+user pool, 2 nodes `Standard_D2s_v3` (2 vCPU / 8 GB each)
- Auto-scale: enabled, min 2 / max 4 nodes
- OS disk: managed premium SSD, 128 GB
- Network plugin: Azure CNI (overlay mode)

---

## Networking

### Topology

```
Internet
    │
    ▼
Application Gateway Standard_v2
    (public IP · TLS termination · path routing)
    │  private subnet: 10.0.0.0/24
    ▼
AKS cluster  (VNet: 10.0.0.0/16)
    │  node subnet: 10.0.1.0/24
    ▼
NGINX Ingress Controller (in-cluster)
    │
    ├──▶ catalog-ingestion-service pods  (namespace: aisre-demo)
    │         │
    │         ├──▶ Azure DB for PostgreSQL Flexible Server
    │         │    (VNet service endpoint from node subnet)
    │         │
    │         └──▶ Azure Blob Storage
    │              (VNet service endpoint or public + firewall)
    │
    └──▶ /actuator/**  (health probes — Application Gateway health check path)
```

### VNet layout

| Subnet | CIDR | Purpose |
|--------|------|---------|
| `snet-appgw` | 10.0.0.0/24 | Application Gateway (dedicated, required by Azure) |
| `snet-aks-nodes` | 10.0.1.0/24 | AKS node VMs |
| `snet-aks-pods` | 10.0.2.0/22 | AKS pod overlay (Azure CNI overlay) |

### Ingress

- **Edge:** Application Gateway Standard_v2 (not WAF_v2 — saves ~$30/week at POC scale; upgrade to WAF_v2 before production)
- **TLS:** self-managed cert uploaded to App Gateway, or Let's Encrypt via cert-manager in-cluster
- **DNS:** Azure-provided public IP DNS name (e.g., `aisre-demo.eastus.cloudapp.azure.com`). No custom domain for POC.
- **In-cluster routing:** NGINX Ingress Controller. Ingress rule: `/` → `catalog-ingestion-service:8080`

### Egress

- AKS nodes egress via Azure NAT Gateway (1 public IP, outbound connections to Postgres, Blob, App Insights)

### Service-to-service

- All internal: cluster DNS (`catalog-ingestion-service.aisre-demo.svc.cluster.local`)
- No service mesh for POC

---

## Async / messaging

In-process only this milestone. No Azure Service Bus provisioned.

| Mechanism | Producer | Consumer | Notes |
|-----------|----------|----------|-------|
| `ThreadPoolTaskExecutor` (in-process) | `IngestionController` | `IngestionWorker` | Job state persisted in Postgres; retry via `POST /ingestions/{id}/retry` |
| `ThreadPoolTaskExecutor` (in-process) | `CatalogPublishController` | `PublishWorker` | Same pattern |

**Deferred:** Azure Service Bus namespace + `ai-sre-events` topic for cross-service event streaming. Required by the agent-service milestone (PRD-03). The `IngestionService` interface seam exists; swapping in Service Bus is a single-class change.

---

## Storage

| Workload | Type | Azure Service | SKU / Config | Notes |
|----------|------|---------------|--------------|-------|
| All application data | Relational | Azure Database for PostgreSQL Flexible Server | Burstable B2s (2 vCPU / 4 GB), 32 GB storage, single AZ | Matches the Testcontainers Postgres 16 used in CI. No HA for POC. |
| Uploaded CSV files | Object | Azure Blob Storage | Standard LRS, container: `uploads` | Replaces `LocalFileStorage`; app talks to it via `BlobFileStorage` implementing the existing `FileStorage` interface |
| Build artifacts | Container registry | Azure Container Registry | Basic tier | Images tagged by git SHA; pushed by GitHub Actions |

**Postgres connection:** via VNet service endpoint from `snet-aks-nodes`. Connection string injected from Key Vault at pod startup via CSI Secret Store driver.

**Blob connection:** Managed Identity → Storage Blob Data Contributor role. No storage account key stored anywhere.

---

## Secrets management

- **Provider:** Azure Key Vault (`aisre-demo-kv`)
- **Workload identity:** AKS Workload Identity → User-Assigned Managed Identity → Key Vault `get`/`list` permissions
- **Pod access:** Secrets Store CSI Driver mounts Key Vault secrets as files / env vars at pod startup
- **Rotation:** manual for POC (rotate before each new demo run if needed)
- **No long-lived keys in GitHub Actions:** OIDC federation between GitHub Actions and Azure AD (see CI/CD)

**Secret inventory:**

| Secret name | Description |
|-------------|-------------|
| `spring-datasource-url` | Postgres JDBC URL (`jdbc:postgresql://…/catalog`) |
| `spring-datasource-username` | Postgres user |
| `spring-datasource-password` | Postgres password |
| `azure-storage-connection-string` | Blob Storage connection string (or use Managed Identity — preferred) |
| `applicationinsights-connection-string` | App Insights connection string (injected as `APPLICATIONINSIGHTS_CONNECTION_STRING` env var) |

---

## Observability

| Pillar | Stack | Detail |
|--------|-------|--------|
| Logs | App Insights + Log Analytics Workspace | App Insights Java agent attached at pod startup via `JAVA_TOOL_OPTIONS`. Ingests the structured JSON logs (Logback + logstash-logback-encoder) already emitted. Zero code changes to the service. |
| Metrics | Azure Monitor + App Insights | JVM metrics, HTTP request duration, thread pool queue depth — auto-collected by agent |
| Traces | App Insights (distributed tracing) | Auto-instrumented for Spring MVC + JDBC; `correlationId` from MDC propagates as custom dimension |
| Exceptions | App Insights exceptions blade | All `log.error(...)` calls surfaced automatically; `errorCode` field visible as custom property |
| Dashboards | Azure Monitor workbooks | Template workbook: requests/min, error rate by `errorCode`, ingestion job success/failure |
| Alerts | Azure Monitor → email / Slack webhook | Alert rules: error rate > 5%, any `errorCode=PUBLISH_TIMEOUT`, ingestion job `FAILED` count > 0 |

**Agent attachment (no code change):**
```yaml
# AKS Deployment env section
env:
  - name: JAVA_TOOL_OPTIONS
    value: "-javaagent:/app/applicationinsights-agent.jar"
  - name: APPLICATIONINSIGHTS_CONNECTION_STRING
    valueFrom:
      secretKeyRef:
        name: aisre-secrets
        key: applicationinsights-connection-string
```

The agent JAR is bundled into the container image at build time (downloaded in Dockerfile / buildpack layer).

**Log retention:** 30 days (Log Analytics default). Metrics: 90 days.

---

## CDN / static assets

None — this milestone is backend-only. Swagger UI is served directly by the Spring Boot pod at `/swagger-ui.html`.

---

## CI/CD

- **Platform:** GitHub Actions (existing workflow at `.github/workflows/ci.yml`)
- **Build artifact:** OCI image built via `./gradlew bootBuildImage`, pushed to ACR (`aisredemoacr.azurecr.io`)
- **Image tag:** git SHA (`${{ github.sha }}`)
- **Deploy step:** `kubectl set image deployment/catalog-ingestion-service app=aisredemoacr.azurecr.io/catalog-ingestion-service:$SHA` (or Helm upgrade)
- **Auth:** OIDC federation — GitHub Actions → Azure AD federated credential → Service Principal with `AcrPush` + `AKS Cluster User` roles. No long-lived client secrets stored in GitHub.

**Extended CI workflow additions needed (beyond the existing `check` gate):**
1. Build and push image to ACR (only on `main` branch merge)
2. `kubectl rollout` to AKS demo namespace
3. Smoke test: `curl https://<app-gateway-dns>/actuator/health` → 200

---

## ADRs

### IAD-001: AKS over Azure Container Apps for compute
**Context:** Both can run the Spring Boot container. Agent service (future) will also need compute.
**Options:**
- Azure Container Apps — less operational overhead, scale-to-zero, Dapr built-in.
- AKS — full Kubernetes, higher overhead, but same cluster can host agent-service and future services.
**Decision:** AKS.
**Why:** The agent-service milestone will land on the same cluster. AKS gives a single ingress, shared observability, and a portable mental model. Container Apps would force a second environment type when the agent arrives.
**Trade-off:** AKS adds node management overhead and an NGINX ingress controller. Acceptable for a team with K8s familiarity.

### IAD-002: Application Gateway Standard_v2 (not WAF_v2)
**Context:** WAF_v2 costs ~$0.44/hr vs Standard_v2 at ~$0.25/hr. For a one-week POC demo with no public traffic risk, WAF is hard to justify.
**Decision:** Standard_v2 for this milestone.
**Why:** Saves ~$30/week. WAF_v2 should be enabled before any production or customer-facing deployment.
**Revisit:** Upgrade to WAF_v2 when the demo becomes externally shared beyond the team.

### IAD-003: In-process async (defer Service Bus)
**Context:** The application uses `ThreadPoolTaskExecutor` for ingestion and publish workers. PRD-02 eventually requires Service Bus for cross-service messaging.
**Decision:** Keep in-process for this milestone.
**Why:** Service Bus adds a broker dependency with no current consumer (agent-service isn't deployed yet). The `IngestionService` / `PublishWorker` seam already exists; swapping in Service Bus is a single-class change.
**Risk:** In-flight jobs are lost on pod restart. Mitigated by `STALE`-detection and the retry endpoint.

### IAD-004: App Insights Java agent (no SDK in source)
**Context:** ADR-003 in `01-architecture.md` deferred App Insights SDK intentionally. The Java agent attaches at runtime without requiring `applicationinsights-*` dependencies in `build.gradle.kts`.
**Decision:** Attach agent via `JAVA_TOOL_OPTIONS` in AKS Deployment spec; bundle agent JAR in the container image.
**Why:** Keeps the no-Azure-SDK constraint from the application milestone intact. Zero code changes to the service. Full telemetry (logs, metrics, traces, exceptions) collected automatically.

### IAD-005: Azure-provided DNS for POC (no custom domain)
**Context:** A custom domain requires DNS registrar access and cert management.
**Decision:** Use the Application Gateway public IP's Azure-provided DNS name.
**Why:** Eliminates external dependencies for a POC. The URL is long but stable for the demo week. Custom domain can be wired in when the demo goes broader.

### IAD-006: Single AZ Postgres (no HA) for POC
**Context:** Flexible Server HA doubles the Postgres cost.
**Decision:** Single AZ, no standby replica.
**Why:** POC tolerance for downtime during the one-week demo window is high. Enable HA before any customer-facing or AI-SRE production milestone.

---

## Open questions

- **AKS node SKU:** `Standard_D2s_v3` (2 vCPU / 8 GB) is the initial guess. Revisit after first load test — ingestion workers are CPU-light but thread-heavy; virtual threads (Java 21) should handle concurrent requests well on this SKU.
- **Blob access pattern:** Prefer Managed Identity (no connection string in Key Vault) over connection string. Confirm whether `BlobFileStorage` implementation will use `DefaultAzureCredential` or an explicit connection string.
- **cert-manager vs App Gateway managed cert:** For TLS, either configure a self-signed cert on App Gateway (simplest) or deploy cert-manager in-cluster with Let's Encrypt. Decide before IaC is written.
- **`simulate` flags in AKS:** Currently any caller can trigger controlled failures. Gate behind `POC_MODE=true` env var before broadening demo audience.
- **ACR name:** Must be globally unique. Suggest `aisredemoacr` — verify availability at provision time.

---

## Estimated weekly cost (demo environment)

| Resource | SKU | ~Weekly |
|----------|-----|---------|
| AKS nodes (2x Standard_D2s_v3) | Pay-as-you-go | ~$32 |
| Azure DB for PostgreSQL (B2s) | Burstable, single AZ | ~$8 |
| Application Gateway Standard_v2 | Fixed + capacity units | ~$42 |
| Azure Container Registry (Basic) | Per-image | ~$1 |
| Blob Storage (Standard LRS) | < 1 GB | ~$0.50 |
| Key Vault | Standard, low ops | ~$0.50 |
| Log Analytics + App Insights | < 1 GB/day ingestion | ~$3 |
| NAT Gateway | 1 IP + data | ~$4 |
| **Total** | | **~$91/week** |

> Note: App Gateway is the dominant cost driver. If budget is tight, swap to an Azure Load Balancer (L4) + NGINX self-managed TLS to save ~$40/week.

---

## What this enables downstream

- **IaC generation** — Write Terraform (or Bicep) under `infra/` from the decisions above. One `terraform apply` provisions the full demo environment.
- **`pk-ops-iac-apply`** — applies the IaC against the Azure subscription
- **`pk-ops-plan-deploy`** — generates `.pk-deploy.yaml` from this plan + the service's build mechanics
- **`pk-ops-deploy`** — ships application image updates to the running AKS deployment
- **`pk-ops-rollback`** — uses deploy history + this plan to roll back to a previous image tag
