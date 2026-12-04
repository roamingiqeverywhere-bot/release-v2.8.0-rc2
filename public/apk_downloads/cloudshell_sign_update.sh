#!/usr/bin/env bash
# ==============================================================================
# RoamingIQ v2.7.1 (Build 271) — Production Release Signer for Google Cloud Shell
# Package ID:   com.roamingiq.app.next
# Version:      2.7.1 (versionCode = 271)
# Keystore:     ~/roamingiq-signing/roamingiq-production-v2.jks
# Alias:        roamingiq_prod_v2
# Expected SHA: 7896963cc2095b4cbd5dfc4e10d9a6289927e6afee0913f662ddbd301d9a882e
# ==============================================================================
set -euo pipefail

APK_IN="${1:-RoamingIQ-2.7.1-release-unsigned.apk}"
APK_OUT="${2:-RoamingIQ-2.7.1-RELEASE-SIGNED.apk}"
KS_PATH="${RELEASE_STORE_FILE:-$HOME/roamingiq-signing/roamingiq-production-v2.jks}"
KEY_ALIAS="${RELEASE_KEY_ALIAS:-roamingiq_prod_v2}"
EXPECTED_SHA256="7896963cc2095b4cbd5dfc4e10d9a6289927e6afee0913f662ddbd301d9a882e"

if [ ! -f "$APK_IN" ]; then
  echo "ERROR: Input APK '$APK_IN' not found."
  echo "Usage: $0 [RoamingIQ-2.7.1-release-unsigned.apk] [RoamingIQ-2.7.1-RELEASE-SIGNED.apk]"
  exit 1
fi

if [ ! -f "$KS_PATH" ]; then
  echo "ERROR: Production keystore not found at $KS_PATH"
  exit 1
fi

# Locate or install apksigner & zipalign in Cloud Shell
find_tool() {
  local name="$1"
  local found
  found=$(find "${ANDROID_SDK_ROOT:-/nonexistent}" "${ANDROID_HOME:-/nonexistent}" /opt/android* /usr/local/lib/android* "$HOME/Android" -name "$name" 2>/dev/null | sort -V | tail -n 1 || true)
  if [ -n "$found" ] && [ -x "$found" ]; then
    echo "$found"
    return 0
  fi
  if command -v "$name" >/dev/null 2>&1; then
    command -v "$name"
    return 0
  fi
  return 1
}

APKSIGNER=$(find_tool apksigner || true)
ZIPALIGN=$(find_tool zipalign || true)

if [ -z "$APKSIGNER" ] || [ -z "$ZIPALIGN" ]; then
  echo "Installing apksigner and zipalign in Cloud Shell..."
  sudo apt-get update -qq && sudo apt-get install -y -qq apksigner zipalign
  APKSIGNER=$(command -v apksigner)
  ZIPALIGN=$(command -v zipalign)
fi

if [ -z "${RELEASE_STORE_PASSWORD:-}" ]; then
  read -r -s -p "Enter keystore password for $KS_PATH: " RELEASE_STORE_PASSWORD
  echo ""
fi
export RELEASE_STORE_PASSWORD
export RELEASE_KEY_PASSWORD="${RELEASE_KEY_PASSWORD:-$RELEASE_STORE_PASSWORD}"

TMP_ALIGNED="${APK_OUT}.aligned.tmp"
rm -f "$TMP_ALIGNED" "$APK_OUT"

echo "[1/3] Aligning APK on 4-byte / page boundaries..."
"$ZIPALIGN" -f -p 4 "$APK_IN" "$TMP_ALIGNED"

echo "[2/3] Signing with $KS_PATH (alias: $KEY_ALIAS) using V1+V2+V3 schemes..."
"$APKSIGNER" sign \
  --ks "$KS_PATH" \
  --ks-key-alias "$KEY_ALIAS" \
  --ks-pass env:RELEASE_STORE_PASSWORD \
  --key-pass env:RELEASE_KEY_PASSWORD \
  --v1-signing-enabled true \
  --v2-signing-enabled true \
  --v3-signing-enabled true \
  --out "$APK_OUT" \
  "$TMP_ALIGNED"

rm -f "$TMP_ALIGNED"

echo "[3/3] Verifying signature & certificate fingerprint..."
VERIFY_OUT=$("$APKSIGNER" verify --verbose --print-certs "$APK_OUT")
echo "$VERIFY_OUT"

ACTUAL_SHA256=$(echo "$VERIFY_OUT" | grep -m1 "Signer #1 certificate SHA-256 digest:" | awk -F': ' '{print tolower($2)}' | tr -d '[:space:]')
if [ "$ACTUAL_SHA256" != "$EXPECTED_SHA256" ]; then
  echo "ERROR: Signer SHA-256 mismatch!"
  echo "  Expected: $EXPECTED_SHA256"
  echo "  Got:      $ACTUAL_SHA256"
  rm -f "$APK_OUT"
  exit 1
fi

echo ""
echo "======================================================================"
echo "  VERIFIED PRODUCTION RELEASE APK READY: $APK_OUT"
echo "  Package:  com.roamingiq.app.next | Version: 2.7.1 (Build 271)"
echo "  Signer:   $ACTUAL_SHA256 (EXACT MATCH)"
echo "  Updates your existing phone app in-place with zero conflict!"
echo "======================================================================"
