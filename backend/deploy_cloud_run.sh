#!/bin/bash
# ==============================================================================
# RoamingIQ — Google Cloud Run deployment
#
# Run from Google Cloud Shell:
# https://shell.cloud.google.com/
#
# This deploys the existing backend source. It does not create, print, or
# replace application secrets. Verify required Secret Manager bindings on the
# Cloud Run service before relying on production features.
# ==============================================================================
set -Eeuo pipefail

SCRIPT_DIR="$(cd -- "$(dirname -- "${BASH_SOURCE[0]}")" && pwd)"
cd "$SCRIPT_DIR"

PROJECT_ID="gen-lang-client-0216358619"
REGION="asia-south1"
SERVICE_NAME="roamingiq-backend"
FIRESTORE_DATABASE_ID="ai-studio-android-remixroa-2ba76e78-01d8-4822-a356-c4f6b7614b40"

echo "=========================================================="
echo " Deploying RoamingIQ Backend to Google Cloud Run"
echo " Project: $PROJECT_ID | Region: $REGION"
echo "=========================================================="

echo "[1/5] Checking Google Cloud authentication..."
gcloud auth list --filter=status:ACTIVE --format='value(account)' | grep -q . || {
  echo "ERROR: No active gcloud account. Run 'gcloud auth login' first."
  exit 1
}

echo "[2/5] Setting active GCP project..."
gcloud config set project "$PROJECT_ID"

echo "[3/5] Enabling required Google Cloud APIs..."
gcloud services enable run.googleapis.com cloudbuild.googleapis.com artifactregistry.googleapis.com

echo "[4/5] Deploying backend source to Cloud Run..."
gcloud run deploy "$SERVICE_NAME" \
  --source . \
  --region "$REGION" \
  --platform managed \
  --allow-unauthenticated \
  --port 8080 \
  --update-env-vars "ENVIRONMENT=production,FIRESTORE_MIRROR_ENABLED=false,FIRESTORE_DATABASE_ID=$FIRESTORE_DATABASE_ID" \
  --memory 512Mi \
  --cpu 1 \
  --min-instances 0 \
  --max-instances 10

SERVICE_URL="$(gcloud run services describe "$SERVICE_NAME" --region "$REGION" --format='value(status.url)')"
if [[ -z "$SERVICE_URL" ]]; then
  echo "ERROR: Cloud Run did not return a service URL."
  exit 1
fi

echo "[5/5] Running live API smoke tests against $SERVICE_URL ..."
# The smoke test checks /api/v1/health, the public catalogue, the website's
# curated place-search route, and the public guide route, plus other read-only
# API and authorization checks. It exits non-zero on any failed check.
python3 scripts/smoke_test.py --base-url "$SERVICE_URL"

echo "=========================================================="
echo " Cloud Run deployment and live API smoke tests passed."
echo " Service URL: $SERVICE_URL"
echo "=========================================================="
