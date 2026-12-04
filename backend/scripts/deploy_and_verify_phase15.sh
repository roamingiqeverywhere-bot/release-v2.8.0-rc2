#!/usr/bin/env bash
# ==============================================================================
# RoamingIQ 2.1 — Phase 23 Conditional Production Deployment & Live Verification
# Target VM: roamingiq-backend (gen-lang-client-0216358619, us-central1-a, e2-micro, 1 GB RAM)
# Databases: Neon PostgreSQL (wild-moon-77355709 / neondb) + Named Firestore
#            (ai-studio-android-remixroa-2ba76e78-01d8-4822-a356-c4f6b7614b40)
# Strict ₹0/month out-of-pocket budget | Zero secret exposure | Non-destructive
# ==============================================================================
set -euo pipefail

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
BACKEND_DIR="$(cd "${SCRIPT_DIR}/.." && pwd)"
REPO_ROOT="$(cd "${BACKEND_DIR}/.." && pwd)"

echo "=================================================================="
echo " RoamingIQ 2.1 — Phase 23 Conditional Deployment & Verification"
echo "=================================================================="

# ------------------------------------------------------------------------------
# STEP A: Billing & Promotional Credit Preflight Gate
# ------------------------------------------------------------------------------
echo "[Step A] Checking GCP Promotional Credit & ₹0 Out-of-Pocket Preflight..."
echo "  [BILLING CHECKLIST] An environment variable (e.g. GCP_CREDITS_VERIFIED) is NOT proof of credit coverage."
echo "  Why: Existing 10 GB pd-balanced disk (\$1.00/mo), snapshots (\$0.05/GB-mo),"
echo "       and running ephemeral external IPv4 (\$3.595/mo for 719 billable hours)"
echo "       are NOT GCP Always Free and MUST be verified directly in Google Cloud Billing Console."
echo "  Remaining in READ-ONLY / VALIDATION-ONLY mode; VM and billable resources will not be started."

# ------------------------------------------------------------------------------
# STEP B & C: VM Memory / Swap & Docker Compose 1 GB RAM Configuration Check
# ------------------------------------------------------------------------------
echo "[Step B/C] Verifying 1 GB RAM container limits & host memory..."
if [[ -f /proc/meminfo ]]; then
  MEM_TOTAL_KB=$(awk '/MemTotal/ {print $2}' /proc/meminfo || echo "0")
  SWAP_TOTAL_KB=$(awk '/SwapTotal/ {print $2}' /proc/meminfo || echo "0")
  echo "  Host MemTotal: $((MEM_TOTAL_KB / 1024)) MB | SwapTotal: $((SWAP_TOTAL_KB / 1024)) MB"
fi

# ------------------------------------------------------------------------------
# STEP D & F: Non-Destructive SQL Validation (70 statements) & Database Backup
# ------------------------------------------------------------------------------
echo "[Step F.1] Validating 001_roamingiq_production_schema.sql (70 additive DDL statements)..."
python3 "${BACKEND_DIR}/database/migrations/migrate.py" --validate

if [[ -n "${DATABASE_URL:-}" ]]; then
  echo "[Step F.2] Running pre-migration logical backup (credentials masked)..."
  python3 "${BACKEND_DIR}/scripts/backup_db.py"
  echo "[Step F.3] Running idempotent migration dry-run against configured DATABASE_URL..."
  python3 "${BACKEND_DIR}/database/migrations/migrate.py" --dry-run
  echo "  Skipping --apply automatically; verify Cloud Billing credits in GCP Console before running --apply manually."
else
  echo "  [CONDITIONAL STOP - STEP D/F] DATABASE_URL is not set in environment."
  echo "  Skipping live remote Neon backup and migration execution."
fi

# ------------------------------------------------------------------------------
# STEP E & G: Docker Compose Build & Cloudflare Tunnel Launch (Loopback 127.0.0.1:8080)
# ------------------------------------------------------------------------------
if command -v docker >/dev/null 2>&1; then
  echo "[Step E/G] Validating backend/docker-compose.yml syntax..."
  docker compose -f "${BACKEND_DIR}/docker-compose.yml" config -q
  echo "  docker-compose.yml verified. Automatic container start is disabled until Cloud Billing credit coverage is confirmed directly in GCP Console."
else
  echo "  [CONDITIONAL STOP - STEP G] Docker CLI is not installed in this environment; skipping container launch."
fi

# ------------------------------------------------------------------------------
# STEP H: Live 10-Point E2E Production Verification
# ------------------------------------------------------------------------------
TARGET_URL="${TARGET_API_URL:-${PUBLIC_GATEWAY_URL:-}}"
if [[ -n "${TARGET_URL}" ]]; then
  echo "[Step H] Running 10-point live production verification against ${TARGET_URL}..."
  python3 "${BACKEND_DIR}/verify_cloud_services.py" "${TARGET_URL}"
else
  echo "  [CONDITIONAL STOP - STEP H] TARGET_API_URL / PUBLIC_GATEWAY_URL not set; skipping live HTTP probes."
fi

echo "=================================================================="
echo " Phase 23 workflow execution finished."
echo "=================================================================="
