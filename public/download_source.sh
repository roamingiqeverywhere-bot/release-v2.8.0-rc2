#!/usr/bin/env bash
# ==============================================================================
# RoamingIQ 2.7 Production Source Downloader & Verification Script
# Target Host: ais-dev-5yefktc4cbs3cnipdbc357-106425837915.asia-east1.run.app
# ==============================================================================
set -euo pipefail

BASE_URL="https://ais-dev-5yefktc4cbs3cnipdbc357-106425837915.asia-east1.run.app/public"
OUTPUT_ZIP="RoamingIQ_2.7_FINAL_SOURCE.zip"

EXPECTED_ZIP_SHA256="c10db6095f8037b583e0265f23961fae089d976e4dfbef5a07382fe088cd1fba"
EXPECTED_ZIP_SIZE=59445756

EXPECTED_PART00_SHA256="64d2e79096dd30c7dea9bc8dc74da5320dd3a623a12630a09e8bf5a72551926d"
EXPECTED_PART00_SIZE=20971520

EXPECTED_PART01_SHA256="88f753af7f884e4fd5bb81b837151391126d5724a842f6ca403dfae586ac58ae"
EXPECTED_PART01_SIZE=20971520

EXPECTED_PART02_SHA256="1efdf4ace1952a6b5e6df13235f7146c4386d3d54c4201d8ff2f68937a10f3c7"
EXPECTED_PART02_SIZE=17502716

# Ensure target transfer directory exists if user is wanve_akash_63 or home exists
TARGET_DIR="${HOME}/roamingiq_2.7_transfer"
mkdir -p "${TARGET_DIR}"
cd "${TARGET_DIR}"

echo "======================================================================"
echo "  RoamingIQ 2.7 — Production Source Downloader"
echo "  Target Host: ais-dev-5yefktc4cbs3cnipdbc357-106425837915.asia-east1.run.app"
echo "  Target Path: ${TARGET_DIR}/${OUTPUT_ZIP}"
echo "  Expected Size: 59,445,756 bytes (56.69 MB)"
echo "  Expected SHA:  ${EXPECTED_ZIP_SHA256}"
echo "======================================================================"
echo ""

verify_chunk() {
    local file="$1"
    local expected_size="$2"
    local expected_sha="$3"
    
    if [ ! -f "${file}" ]; then
        echo "ERROR: File ${file} does not exist!"
        return 1
    fi
    
    local actual_size
    actual_size=$(wc -c < "${file}" | tr -d ' ')
    if [ "${actual_size}" -ne "${expected_size}" ]; then
        echo "ERROR: ${file} size mismatch (got ${actual_size}, expected ${expected_size})"
        return 1
    fi
    
    local actual_sha
    actual_sha=$(sha256sum "${file}" | awk '{print $1}')
    if [ "${actual_sha}" != "${expected_sha}" ]; then
        echo "ERROR: ${file} SHA-256 mismatch!"
        echo "  Got:      ${actual_sha}"
        echo "  Expected: ${expected_sha}"
        return 1
    fi
    
    echo "  [OK] ${file} verified (${actual_size} bytes, SHA: ${actual_sha:0:16}...)"
    return 0
}

# 1. Download part00
echo "[1/3] Downloading part00 (${EXPECTED_PART00_SIZE} bytes)..."
curl -fSL --progress-bar -o "${OUTPUT_ZIP}.part00" "${BASE_URL}/${OUTPUT_ZIP}.part00"
verify_chunk "${OUTPUT_ZIP}.part00" "${EXPECTED_PART00_SIZE}" "${EXPECTED_PART00_SHA256}"

# 2. Download part01
echo "[2/3] Downloading part01 (${EXPECTED_PART01_SIZE} bytes)..."
curl -fSL --progress-bar -o "${OUTPUT_ZIP}.part01" "${BASE_URL}/${OUTPUT_ZIP}.part01"
verify_chunk "${OUTPUT_ZIP}.part01" "${EXPECTED_PART01_SIZE}" "${EXPECTED_PART01_SHA256}"

# 3. Download part02
echo "[3/3] Downloading part02 (${EXPECTED_PART02_SIZE} bytes)..."
curl -fSL --progress-bar -o "${OUTPUT_ZIP}.part02" "${BASE_URL}/${OUTPUT_ZIP}.part02"
verify_chunk "${OUTPUT_ZIP}.part02" "${EXPECTED_PART02_SIZE}" "${EXPECTED_PART02_SHA256}"

# 4. Reconstruct archive
echo ""
echo "Reconstructing ${OUTPUT_ZIP} from verified chunks..."
cat "${OUTPUT_ZIP}.part00" "${OUTPUT_ZIP}.part01" "${OUTPUT_ZIP}.part02" > "${OUTPUT_ZIP}.tmp"

# 5. Verify reconstructed archive BEFORE removing any chunk files
echo "Verifying reconstructed archive checksum..."
ACTUAL_ZIP_SIZE=$(wc -c < "${OUTPUT_ZIP}.tmp" | tr -d ' ')
ACTUAL_ZIP_SHA256=$(sha256sum "${OUTPUT_ZIP}.tmp" | awk '{print $1}')

if [ "${ACTUAL_ZIP_SIZE}" -ne "${EXPECTED_ZIP_SIZE}" ]; then
    echo "CRITICAL FAILURE: Assembled ZIP size is ${ACTUAL_ZIP_SIZE}, expected ${EXPECTED_ZIP_SIZE}!"
    echo "Chunks have been PRESERVED for inspection."
    exit 1
fi

if [ "${ACTUAL_ZIP_SHA256}" != "${EXPECTED_ZIP_SHA256}" ]; then
    echo "CRITICAL FAILURE: Assembled ZIP SHA-256 does not match!"
    echo "  Got:      ${ACTUAL_ZIP_SHA256}"
    echo "  Expected: ${EXPECTED_ZIP_SHA256}"
    echo "Chunks have been PRESERVED for inspection."
    exit 1
fi

# 6. Test ZIP integrity with unzip
echo "Testing ZIP archive integrity with unzip -t..."
unzip -t "${OUTPUT_ZIP}.tmp" > /dev/null

mv "${OUTPUT_ZIP}.tmp" "${OUTPUT_ZIP}"

# 7. Clean up temporary chunks only after complete pass
rm -f "${OUTPUT_ZIP}.part00" "${OUTPUT_ZIP}.part01" "${OUTPUT_ZIP}.part02"

echo ""
echo "======================================================================"
echo "  SUCCESSFULLY DELIVERED TO: ${TARGET_DIR}/${OUTPUT_ZIP}"
echo "  Exact Size:   ${ACTUAL_ZIP_SIZE} bytes (56.69 MB)"
echo "  Exact SHA256: ${ACTUAL_ZIP_SHA256}"
echo "  ZIP Integrity: 100% OK (Verified by unzip -t)"
echo "======================================================================"
echo ""
