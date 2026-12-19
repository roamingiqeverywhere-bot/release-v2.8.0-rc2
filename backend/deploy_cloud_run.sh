#!/bin/bash
# ==============================================================================
# RoamingIQ 2.0 — Google Cloud Run Deployment Script
# Run directly from Google Cloud Shell in your web browser:
# https://shell.cloud.google.com/
# No local PC required.
# ==============================================================================
set -e

# Always build from this script's directory so --source . uses backend/Dockerfile.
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

echo "[1/4] Setting active GCP project..."
gcloud config set project "$PROJECT_ID"

echo "[2/4] Enabling required Google Cloud APIs..."
gcloud services enable run.googleapis.com cloudbuild.googleapis.com artifactregistry.googleapis.com

echo "[3/4] Deploying to Cloud Run from container source..."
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

echo "[4/4] Verifying live service health..."
SERVICE_URL=$(gcloud run services describe "$SERVICE_NAME" --region "$REGION" --format 'value(status.url)')
echo "Backend Live URL: $SERVICE_URL"

echo "Checking /health endpoint..."
curl -s "$SERVICE_URL/health" || true
echo ""
echo "=========================================================="
echo " Cloud Run deployment successful!"
echo " Note: Ensure secrets (JWT_SECRET_KEY, CLOUDINARY_URL, GEMINI_API_KEY, etc.) are configured in Cloud Run."
echo "=========================================================="
