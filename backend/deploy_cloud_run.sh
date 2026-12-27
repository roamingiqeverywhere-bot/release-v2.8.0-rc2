#!/usr/bin/env bash
# Run from an authenticated checkout. Only the tracked backend on remote main ships.
set -euo pipefail
cd "$(dirname "$0")/.."
exec python3 backend/scripts/release_cloud_run.py
