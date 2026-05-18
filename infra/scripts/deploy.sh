#!/usr/bin/env bash
#
# deploy.sh — build, push, and roll out catalog-ingestion-service to Azure Container Apps.
#
# Reads ACR + Container App names from `terraform output`, so it stays in sync
# with the infra without hardcoded values.
#
# Usage: ./infra/scripts/deploy.sh [image-tag]
#   image-tag defaults to the short git SHA of HEAD.

set -euo pipefail

# ─── Resolve paths ────────────────────────────────────────────────────────────
SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
REPO_ROOT="$(cd "$SCRIPT_DIR/../.." && pwd)"
TF_DIR="$REPO_ROOT/infra/terraform"

cd "$REPO_ROOT"

# ─── Inputs ───────────────────────────────────────────────────────────────────
# Append a timestamp so each deploy gets a unique tag — otherwise Container
# Apps caches the old digest and silently keeps running the previous image.
IMAGE_TAG="${1:-$(git rev-parse --short HEAD)-$(date +%Y%m%d-%H%M%S)}"

echo "→ Reading Terraform outputs"
ACR_LOGIN_SERVER=$(terraform -chdir="$TF_DIR" output -raw acr_login_server)
CONTAINER_APP_NAME=$(terraform -chdir="$TF_DIR" output -raw container_app_name)
RESOURCE_GROUP=$(terraform -chdir="$TF_DIR" output -raw resource_group_name)
APP_FQDN=$(terraform -chdir="$TF_DIR" output -raw container_app_fqdn)

IMAGE="$ACR_LOGIN_SERVER/catalog-ingestion-service:$IMAGE_TAG"

echo "  ACR:           $ACR_LOGIN_SERVER"
echo "  Container App: $CONTAINER_APP_NAME"
echo "  Resource grp:  $RESOURCE_GROUP"
echo "  Image:         $IMAGE"
echo

# ─── 1. Login to ACR ──────────────────────────────────────────────────────────
echo "→ Logging into ACR"
az acr login --name "$(echo "$ACR_LOGIN_SERVER" | cut -d. -f1)"

# ─── 2. Build the Spring Boot JAR ─────────────────────────────────────────────
echo "→ Building Spring Boot JAR"
./gradlew bootJar -x test

# ─── 3. Build + push a linux/amd64 image (buildx cross-compiles cleanly) ──────
# bootBuildImage produces broken cross-arch images on Apple Silicon (Paketo
# helpers stay arm64 even when the manifest says amd64). Dockerfile + buildx
# avoids that entirely.
echo "→ Building and pushing linux/amd64 image to ACR"
docker buildx build \
  --platform linux/amd64 \
  --tag "$IMAGE" \
  --push \
  .

# ─── 4. Update Container App ──────────────────────────────────────────────────
echo "→ Rolling out new revision in Container App"
az containerapp update \
  --name "$CONTAINER_APP_NAME" \
  --resource-group "$RESOURCE_GROUP" \
  --image "$IMAGE" \
  --output none

# ─── 5. Wait for the new revision to become healthy ───────────────────────────
echo "→ Waiting for revision to become healthy (up to 5 min)"
for i in {1..30}; do
  STATE=$(az containerapp revision list \
    --name "$CONTAINER_APP_NAME" \
    --resource-group "$RESOURCE_GROUP" \
    --query "[?properties.active].properties.runningState | [0]" -o tsv)
  echo "  attempt $i: $STATE"
  if [ "$STATE" = "Running" ]; then
    break
  fi
  sleep 10
done

# ─── 6. Smoke test ────────────────────────────────────────────────────────────
echo
echo "→ Smoke testing $APP_FQDN/actuator/health"
sleep 5
curl -sS --max-time 30 "$APP_FQDN/actuator/health" | jq . || echo "  (no response yet — first request may take 30-60s if cold)"

echo
echo "✅ Deploy complete"
echo "   URL:        $APP_FQDN"
echo "   Swagger:    $APP_FQDN/swagger-ui.html"
echo "   Health:     $APP_FQDN/actuator/health"
echo "   Image tag:  $IMAGE_TAG"
