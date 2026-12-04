#!/usr/bin/env bash
# ==============================================================================
# RoamingIQ v2.7.1 (Build 271) — Secure Production Release Signer for Google Cloud Shell
# Package ID:   com.roamingiq.app.next
# Version:      2.7.1 (versionCode = 271)
# Keystore:     ~/roamingiq-signing/roamingiq-production-v2.jks
# Alias:        roamingiq_prod_v2
# Expected SHA: 7896963cc2095b4cbd5dfc4e10d9a6289927e6afee0913f662ddbd301d9a882e
# ==============================================================================
set -euo pipefail

APK_IN="${1:-RoamingIQ-2.7.1-release-unsigned.apk}"
FINAL_OUT_REL="${2:-RoamingIQ-2.8.0-release.apk}"
FINAL_OUT_LATEST="RoamingIQ-latest.apk"
KS_PATH="${RELEASE_STORE_FILE:-$HOME/roamingiq-signing/roamingiq-production-v2.jks}"
KEY_ALIAS="${RELEASE_KEY_ALIAS:-roamingiq_prod_v2}"
EXPECTED_SHA256="7896963cc2095b4cbd5dfc4e10d9a6289927e6afee0913f662ddbd301d9a882e"
EXPECTED_UNSIGNED_SHA256="144572a8338834db83ce243dcc9f406e4d811f7d94296303ddfdf6e6d2187824"
EXPECTED_PKG="com.roamingiq.app.next"
EXPECTED_VERSION_NAME="2.7.1"
EXPECTED_VERSION_CODE="271"

if [ ! -f "$APK_IN" ]; then
  echo "ERROR: Input unsigned APK '$APK_IN' not found."
  exit 1
fi

if [ ! -f "$KS_PATH" ]; then
  echo "ERROR: Production keystore not found at $KS_PATH"
  exit 1
fi

# Enforce exact unsigned APK SHA-256 checksum
echo "[0/6] Verifying input unsigned APK SHA-256 checksum..."
ACTUAL_UNSIGNED_SHA=$(sha256sum "$APK_IN" | awk '{print $1}')
if [ "$ACTUAL_UNSIGNED_SHA" != "$EXPECTED_UNSIGNED_SHA256" ]; then
  echo "ERROR: Unsigned APK SHA-256 checksum mismatch!"
  echo "  Expected: $EXPECTED_UNSIGNED_SHA256"
  echo "  Got:      $ACTUAL_UNSIGNED_SHA"
  exit 1
fi
echo "  Unsigned APK SHA-256 verified successfully: $ACTUAL_UNSIGNED_SHA"

# Locate apksigner, zipalign & aapt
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
AAPT=$(find_tool aapt || true)

if [ -z "$APKSIGNER" ] || [ -z "$ZIPALIGN" ] || [ -z "$AAPT" ]; then
  echo "Installing build tools..."
  sudo apt-get update -qq && sudo apt-get install -y -qq apksigner zipalign aapt
  APKSIGNER=$(command -v apksigner)
  ZIPALIGN=$(command -v zipalign)
  AAPT=$(command -v aapt)
fi

if [ -z "${RELEASE_STORE_PASSWORD:-}" ]; then
  read -r -s -p "Enter keystore password for $KS_PATH: " RELEASE_STORE_PASSWORD
  echo ""
fi
export RELEASE_STORE_PASSWORD
export RELEASE_KEY_PASSWORD="${RELEASE_KEY_PASSWORD:-$RELEASE_STORE_PASSWORD}"

# Initialize temporary variables for cleanup trap
TEMP_SIGNED=""
TMP_ALIGNED=""
TEMP_PUB_REL=""
TEMP_PUB_LATEST=""

cleanup() {
  rm -f "${TEMP_SIGNED:-}" "${TMP_ALIGNED:-}" "${TEMP_PUB_REL:-}" "${TEMP_PUB_LATEST:-}"
}
trap cleanup EXIT

TEMP_SIGNED=$(mktemp --suffix=.apk)
TMP_ALIGNED=$(mktemp --suffix=.aligned.tmp)

echo "[1/5] Aligning APK on 4-byte boundaries..."
"$ZIPALIGN" -f -p 4 "$APK_IN" "$TMP_ALIGNED"

echo "[2/5] Signing with $KS_PATH (alias: $KEY_ALIAS) using V1+V2+V3 schemes..."
"$APKSIGNER" sign \
  --ks "$KS_PATH" \
  --ks-key-alias "$KEY_ALIAS" \
  --ks-pass env:RELEASE_STORE_PASSWORD \
  --key-pass env:RELEASE_KEY_PASSWORD \
  --v1-signing-enabled true \
  --v2-signing-enabled true \
  --v3-signing-enabled true \
  --out "$TEMP_SIGNED" \
  "$TMP_ALIGNED"

rm -f "$TMP_ALIGNED"

echo "[3/5] Performing exhaustive post-signing verification on temporary artifact..."
verify_apk() {
  local target_apk="$1"
  local v_out
  v_out=$("$APKSIGNER" verify --verbose --print-certs "$target_apk")

  echo "$v_out" | grep -q "Verified using v1 scheme (JAR signing): true" || {
    echo "ERROR: V1 signature verification failed for $target_apk"
    return 1
  }
  echo "$v_out" | grep -q "Verified using v2 scheme (APK Signature Scheme v2): true" || {
    echo "ERROR: V2 signature verification failed for $target_apk"
    return 1
  }
  echo "$v_out" | grep -q "Verified using v3 scheme (APK Signature Scheme v3): true" || {
    echo "ERROR: V3 signature verification failed for $target_apk"
    return 1
  }

  local sha
  sha=$(echo "$v_out" | grep -m1 "Signer #1 certificate SHA-256 digest:" | awk -F': ' '{print tolower($2)}' | tr -d '[:space:]')
  if [ "$sha" != "$EXPECTED_SHA256" ]; then
    echo "ERROR: Signer SHA-256 mismatch for $target_apk (Expected: $EXPECTED_SHA256, Got: $sha)"
    return 1
  }

  local badging
  badging=$("$AAPT" dump badging "$target_apk")
  echo "$badging" | grep -q "package: name='$EXPECTED_PKG' versionCode='$EXPECTED_VERSION_CODE' versionName='$EXPECTED_VERSION_NAME'" || {
    echo "ERROR: Package identity / version mismatch inside $target_apk"
    return 1
  }

  "$ZIPALIGN" -c -v 4 "$target_apk" >/dev/null || {
    echo "ERROR: ZIP alignment verification failed for $target_apk"
    return 1
  }
  return 0
}

verify_apk "$TEMP_SIGNED"

echo "[4/5] Ensuring output directories exist and backing up existing deliverables..."
mkdir -p "$(dirname "$FINAL_OUT_REL")"
mkdir -p "$(dirname "$FINAL_OUT_LATEST")"

TIMESTAMP=$(date +%Y%m%d%H%M%S)
for target in "$FINAL_OUT_REL" "$FINAL_OUT_LATEST"; do
  if [ -f "$target" ]; then
    bak="${target}.bak.$TIMESTAMP"
    echo "Backing up existing $target to $bak"
    cp -f "$target" "$bak"
  fi
done

echo "[5/5] Staging, setting readable distribution permissions (0644), atomically publishing, and re-verifying BOTH deliverables..."
TEMP_PUB_REL=$(mktemp --tmpdir="$(dirname "$FINAL_OUT_REL")" --suffix=.apk)
TEMP_PUB_LATEST=$(mktemp --tmpdir="$(dirname "$FINAL_OUT_LATEST")" --suffix=.apk)

cp -f "$TEMP_SIGNED" "$TEMP_PUB_REL"
cp -f "$TEMP_SIGNED" "$TEMP_PUB_LATEST"

# Set both staging APK files to readable distribution permissions (0644)
chmod 644 "$TEMP_PUB_REL" "$TEMP_PUB_LATEST"

mv -f "$TEMP_PUB_REL" "$FINAL_OUT_REL"
mv -f "$TEMP_PUB_LATEST" "$FINAL_OUT_LATEST"

# Verify both APK files are readable by the intended download service
if [ ! -r "$FINAL_OUT_REL" ] || [ ! -r "$FINAL_OUT_LATEST" ]; then
  echo "ERROR: Published APK files are not readable by download service!"
  exit 1
fi

# Independently verify BOTH final published APKs
echo "Independently verifying final published release APK ($FINAL_OUT_REL)..."
verify_apk "$FINAL_OUT_REL"

echo "Independently verifying final published latest APK ($FINAL_OUT_LATEST)..."
verify_apk "$FINAL_OUT_LATEST"

# Verify both APK SHA-256 checksums are identical
SHA_REL=$(sha256sum "$FINAL_OUT_REL" | awk '{print $1}')
SHA_LATEST=$(sha256sum "$FINAL_OUT_LATEST" | awk '{print $1}')

if [ "$SHA_REL" != "$SHA_LATEST" ]; then
  echo "ERROR: Published files checksum mismatch ($SHA_REL vs $SHA_LATEST)!"
  exit 1
fi

# Check permissions and checksums for final confirmation report
PERM_REL=$(ls -l "$FINAL_OUT_REL" | awk '{print $1, $3, $4}')
PERM_LATEST=$(ls -l "$FINAL_OUT_LATEST" | awk '{print $1, $3, $4}')

echo ""
echo "======================================================================"
echo "  SUCCESS: SECURE PRODUCTION RELEASE APK PUBLISHED & FULLY RE-VERIFIED"
echo "  Release Path:  $FINAL_OUT_REL ($PERM_REL)"
echo "  Latest Path:   $FINAL_OUT_LATEST ($PERM_LATEST)"
echo "  Package:       $EXPECTED_PKG | Version: $EXPECTED_VERSION_NAME (Build $EXPECTED_VERSION_CODE)"
echo "  Signer SHA256: $EXPECTED_SHA256 (EXACT MATCH)"
echo "  Signatures:    V1 (True), V2 (True), V3 (True)"
echo "  Checksum:      $SHA_REL"
echo "======================================================================"
