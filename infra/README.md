# Infrastructure — catalog-ingestion-service

Terraform + Kubernetes manifests for the **demo** environment (Azure East US, single AKS cluster, ~$91/week while running).

Full infrastructure decisions: [docs/plan/08-infrastructure.md](../docs/plan/08-infrastructure.md)

---

## Prerequisites

- Azure CLI (`az`) authenticated: `az login`
- Terraform >= 1.7: `brew install terraform` or [tfenv](https://github.com/tfutils/tfenv)
- kubectl: `brew install kubectl`
- An Azure subscription with Owner or Contributor + User Access Administrator roles

---

## First-time setup

### 1. Register required Azure resource providers

```bash
az provider register --namespace Microsoft.ContainerService
az provider register --namespace Microsoft.Network
az provider register --namespace Microsoft.DBforPostgreSQL
az provider register --namespace Microsoft.Storage
az provider register --namespace Microsoft.ContainerRegistry
az provider register --namespace Microsoft.KeyVault
az provider register --namespace Microsoft.Insights
az provider register --namespace Microsoft.OperationalInsights
# Check status (takes 1-3 min per provider):
az provider show -n Microsoft.ContainerService --query registrationState
```

### 2. Configure Terraform variables

```bash
cd infra/terraform
cp terraform.tfvars.example terraform.tfvars
# Edit terraform.tfvars — fill in subscription_id, github_org, postgres_admin_password
```

### 3. Initialize Terraform

```bash
terraform init
```

### 4. Plan and apply

```bash
terraform plan -out=tfplan
terraform apply tfplan
```

First apply takes ~15–20 minutes (AKS cluster creation is the longest step).

---

## Deploying the application

After `terraform apply` succeeds:

```bash
# 1. Grab outputs
ACR_LOGIN_SERVER=$(terraform output -raw acr_login_server)
AKS_NAME=$(terraform output -raw aks_cluster_name)
RG=$(terraform output -raw resource_group_name)
CATALOG_WI_CLIENT_ID=$(terraform output -raw catalog_workload_identity_client_id)
KEYVAULT_NAME=$(terraform output -raw keyvault_name)
KEYVAULT_TENANT_ID=$(terraform output -raw keyvault_tenant_id)
STORAGE_ACCOUNT_NAME=$(terraform output -raw storage_account_name 2>/dev/null || echo "see main.tf local.storage_account_name")

# 2. Build and push image (CI does this automatically on main)
cd ../..
IMAGE_TAG=$(git rev-parse --short HEAD)
az acr login --name "$ACR_LOGIN_SERVER"
./gradlew bootBuildImage --imageName="$ACR_LOGIN_SERVER/catalog-ingestion-service:$IMAGE_TAG"
docker push "$ACR_LOGIN_SERVER/catalog-ingestion-service:$IMAGE_TAG"

# 3. Get AKS credentials
az aks get-credentials --resource-group "$RG" --name "$AKS_NAME" --overwrite-existing

# 4. Install Secrets Store CSI Driver (if not already installed)
helm repo add csi-secrets-store-provider-azure \
  https://azure.github.io/secrets-store-csi-driver-provider-azure/charts
helm upgrade --install csi csi-secrets-store-provider-azure/csi-secrets-store-provider-azure \
  --namespace kube-system

# 5. Apply manifests — substitute placeholders
cd infra/k8s
envsubst < serviceaccount.yaml        | kubectl apply -f -
envsubst < secret-provider-class.yaml | kubectl apply -f -
envsubst < deployment.yaml            | kubectl apply -f -
kubectl apply -f namespace.yaml
kubectl apply -f service.yaml
kubectl apply -f ingress.yaml
kubectl apply -f hpa.yaml

# 6. Verify
kubectl rollout status deployment/catalog-ingestion-service -n aisre-demo
APP_FQDN=$(terraform -chdir=terraform output -raw app_gateway_fqdn)
curl -s "http://$APP_FQDN/actuator/health" | jq .
```

---

## GitHub Actions CI/CD

After apply, set these three repository secrets/variables in GitHub:

| GitHub Secret / Variable | Value (from `terraform output`) |
|---|---|
| `AZURE_CLIENT_ID` | `github_actions_client_id` |
| `AZURE_TENANT_ID` | `github_actions_tenant_id` |
| `AZURE_SUBSCRIPTION_ID` | `github_actions_subscription_id` |
| `ACR_LOGIN_SERVER` | `acr_login_server` |
| `AKS_CLUSTER_NAME` | `aks_cluster_name` |
| `AKS_RESOURCE_GROUP` | `resource_group_name` |

The workflow uses OIDC federation — no client secret is stored.

---

## Starting / stopping the demo environment

AKS node pools can be stopped to pause costs between demos (~$0 while stopped, App Gateway continues at ~$6/day).

```bash
# Stop (before a long break)
az aks stop --resource-group "$RG" --name "$AKS_NAME"

# Start (before a demo)
az aks start --resource-group "$RG" --name "$AKS_NAME"
# Then wait for pods to be Ready:
kubectl rollout status deployment/catalog-ingestion-service -n aisre-demo
```

The App Gateway public IP and FQDN remain stable across start/stop cycles.

---

## Tear down

```bash
cd infra/terraform
terraform destroy
# Or delete the entire resource group from the portal / CLI:
az group delete --name aisre-rg-demo --yes --no-wait
```

---

## Cost summary

| Resource | ~Weekly (always-on) |
|---|---|
| AKS nodes (2x Standard_D2s_v3) | ~$32 |
| Application Gateway Standard_v2 | ~$42 |
| PostgreSQL Flexible Server B2s | ~$8 |
| Log Analytics + App Insights | ~$3 |
| NAT Gateway | ~$4 |
| ACR Basic + Blob Storage + Key Vault | ~$2 |
| **Total** | **~$91/week** |

App Gateway is the dominant cost. If budget is tight, swap to Azure Load Balancer + in-cluster NGINX to save ~$40/week.
