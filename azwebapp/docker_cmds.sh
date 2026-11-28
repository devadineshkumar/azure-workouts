#!/usr/bin/env bash
set -euo pipefail

usage() {
  cat <<'EOF'
Usage:
  ./docker_cmds.sh <subscription_id> <acr_name> [image_name] [tag]

Arguments:
  subscription_id   Azure subscription id (required)
  acr_name          Azure Container Registry name, e.g. myacr123 (required)
  image_name        Image repo name inside ACR (default: azwebapp)
  tag               Image tag (default: v1)

Examples:
  ./docker_cmds.sh 00000000-0000-0000-0000-000000000000 myacr123
  ./docker_cmds.sh 00000000-0000-0000-0000-000000000000 myacr123 azwebapp java21
EOF
}

if [[ "${1:-}" == "-h" || "${1:-}" == "--help" ]]; then
  usage
  exit 0
fi

if [[ $# -lt 2 ]]; then
  echo "Error: subscription_id and acr_name are required."
  echo
  usage
  exit 1
fi

SUBSCRIPTION_ID="$1"
ACR_NAME="$2"
IMAGE_NAME="${3:-azwebapp}"
TAG="${4:-v1}"

for cmd in az docker; do
  if ! command -v "$cmd" >/dev/null 2>&1; then
    echo "Error: '$cmd' command not found. Install it in WSL and retry."
    exit 1
  fi
done

echo "==> Ensuring Azure CLI login"
if ! az account show >/dev/null 2>&1; then
  az login >/dev/null
fi

echo "==> Setting Azure subscription: $SUBSCRIPTION_ID"
az account set --subscription "$SUBSCRIPTION_ID"

echo "==> Logging into ACR: $ACR_NAME"
az acr login --name "$ACR_NAME" >/dev/null

LOGIN_SERVER="$(az acr show --name "$ACR_NAME" --query loginServer -o tsv)"
FULL_IMAGE="$LOGIN_SERVER/$IMAGE_NAME:$TAG"
LATEST_IMAGE="$LOGIN_SERVER/$IMAGE_NAME:latest"

echo "==> Building Docker image"
docker build -t "$FULL_IMAGE" -t "$LATEST_IMAGE" .

echo "==> Pushing Docker image tags"
docker push "$FULL_IMAGE"
docker push "$LATEST_IMAGE"

echo
echo "Done. Pushed:"
echo "  $FULL_IMAGE"
echo "  $LATEST_IMAGE"

