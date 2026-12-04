#!/usr/bin/env bash
# ==============================================================================
# RoamingIQ 2.7 — Direct Google Cloud Storage (GCS) Uploader
# Uploads the production archive directly from the workspace container to GCS.
# ==============================================================================
set -euo pipefail

ARCHIVE_PATH="/app/applet/RoamingIQ_2.7_FINAL_SOURCE.zip"
EXPECTED_SHA256="cc1a9c57d724606ec2176171188b463d5eab85df3044d84203d95df7b6926638"
EXPECTED_SIZE=59903517

if [ ! -f "${ARCHIVE_PATH}" ]; then
  echo "ERROR: Archive not found at ${ARCHIVE_PATH}"
  exit 1
fi

echo "Verifying local archive before upload..."
ACTUAL_SHA=$(sha256sum "${ARCHIVE_PATH}" | awk '{print $1}')
ACTUAL_SIZE=$(wc -c < "${ARCHIVE_PATH}" | tr -d ' ')

if [ "${ACTUAL_SHA}" != "${EXPECTED_SHA256}" ] || [ "${ACTUAL_SIZE}" -ne "${EXPECTED_SIZE}" ]; then
  echo "ERROR: Local archive integrity check failed!"
  echo "Expected SHA: ${EXPECTED_SHA256}, Got: ${ACTUAL_SHA}"
  echo "Expected Size: ${EXPECTED_SIZE}, Got: ${ACTUAL_SIZE}"
  exit 1
fi

echo "Archive verified (Size: ${ACTUAL_SIZE} bytes, SHA-256: ${ACTUAL_SHA})"

MODE="${1:-}"
TARGET="${2:-}"
PARAM3="${3:-}"

if [ "${MODE}" = "--signed-url" ]; then
  if [ -z "${TARGET}" ]; then
    echo "Usage: $0 --signed-url '<SIGNED_PUT_URL>'"
    exit 1
  fi
  echo "Uploading archive via Signed PUT URL..."
  curl -f -X PUT \
       -H "Content-Type: application/zip" \
       --upload-file "${ARCHIVE_PATH}" \
       --progress-bar \
       "${TARGET}"
  echo ""
  echo "Upload to GCS completed successfully via Signed URL!"

elif [ "${MODE}" = "--bucket" ]; then
  BUCKET="${TARGET}"
  TOKEN="${PARAM3}"
  if [ -z "${BUCKET}" ] || [ -z "${TOKEN}" ]; then
    echo "Usage: $0 --bucket '<BUCKET_NAME>' '<ACCESS_TOKEN>'"
    exit 1
  fi
  # Strip gs:// prefix if present
  BUCKET="${BUCKET#gs://}"
  BUCKET="${BUCKET%/}"
  echo "Uploading archive to gs://${BUCKET}/RoamingIQ_2.7_FINAL_SOURCE.zip via GCS API..."
  curl -f -X POST \
       -H "Authorization: Bearer ${TOKEN}" \
       -H "Content-Type: application/zip" \
       --data-binary "@${ARCHIVE_PATH}" \
       --progress-bar \
       "https://storage.googleapis.com/upload/storage/v1/b/${BUCKET}/o?uploadType=media&name=RoamingIQ_2.7_FINAL_SOURCE.zip"
  echo ""
  echo "Upload to gs://${BUCKET}/RoamingIQ_2.7_FINAL_SOURCE.zip completed successfully!"

else
  echo "Usage:"
  echo "  $0 --signed-url '<SIGNED_PUT_URL>'"
  echo "  $0 --bucket '<BUCKET_NAME>' '<ACCESS_TOKEN>'"
  exit 1
fi
