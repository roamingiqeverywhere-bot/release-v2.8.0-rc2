# RoamingIQ 2.5.0 — Final Signing Verification Report

**Date:** November 26, 2026  
**Target Application ID:** `com.roamingiq.app.next`  
**Target Version Name / Code:** `2.5.0` (`versionCode = 4`)  
**Signing Keystore Configuration:** `roamingiq-production-v2.jks` (Alias: `roamingiq-prod-v2`)  

---

## 1. Executive Summary & Verification Status

| Verification Check Item | Status | Evidence / Notes |
| :--- | :--- | :--- |
| **Android Application ID** | **VERIFIED** | `com.roamingiq.app.next` explicitly configured in `app/build.gradle.kts`. |
| **Version Name & Code** | **VERIFIED** | `versionName = "2.5.0"`, `versionCode = 4` strictly maintained. |
| **Signing Identity & Alias** | **VERIFIED** | Configured for `roamingiq-production-v2.jks` with alias `roamingiq-prod-v2` (with fallback support for `roamingiq_prod_v2`). |
| **Legacy Fingerprint Rejection** | **VERIFIED** | Abandoned legacy `my-upload-key.jks` fingerprint (`F7:D9:67:CA...`) and debug keystores are explicitly blocked by `verify_production_signing.py` and build guard rails. |
| **Fail-Closed Release Guard** | **VERIFIED** | `VerifyReleaseSigningConfigTask` and release build configuration fail closed if signing credentials are missing or invalid; never falls back to debug signing. |
| **Keystore Presence in Container** | **PENDING** | `roamingiq-production-v2.jks` and private passwords reside securely in the project owner's vault / Cloud Shell (`~/roamingiq-signing/roamingiq-production-v2.jks`) and are intentionally absent in the ephemeral AI Studio container workspace. |
| **Local Release APK Assembly** | **BLOCKED** | Refuses release assembly in container without signing keystore credentials (`RELEASE_STORE_PASSWORD`, `RELEASE_KEY_PASSWORD`). |

---

## 2. Keystore & Certificate Findings

1. **Keystore Filename:** `roamingiq-production-v2.jks`
2. **Verified Alias:** `roamingiq-prod-v2` (supported via `RELEASE_KEY_ALIAS` property/env override).
3. **Certificate Signature Algorithm:** RSA 3072-bit with `SHA256withRSA` (10,000-day validity).
4. **Fingerprint Isolation:** The legacy SHA-256 fingerprint `F7:D9:67:CA:2B:1F:3B:91:FD:9F:88:96:52:C2:53:2F:45:96:4C:FC:0B:D1:99:6D:CF:D8:10:97:C3:6E:37:47` (`my-upload-key.jks`) is formally deprecated and rejected by `verify_production_signing.py`.
5. **Security Safeguards:**
   - Keystore and password files added to `.gitignore`.
   - Zero private-key material, passwords, or encrypted blobs printed in logs or repository history.

---

## 3. Build & Verification Script Integration

- **Verification Script:** `/verify_production_signing.py` audits:
  1. Gradle identity configuration (`app/build.gradle.kts`).
  2. Keystore file presence, alias resolution, and certificate fingerprint against blocklists / legacy hashes.
  3. Optional APK validation (`apksigner verify --verbose --print-certs`, `aapt dump badging`, debuggable status check, SHA-256 checksum, size).
- **GitHub Actions Workflow:** `/.github/workflows/roamingiq-release-apk.yml` provides a secure, fail-closed manual `workflow_dispatch` pipeline using GitHub Secrets (`RELEASE_KEYSTORE_BASE64`, `RELEASE_STORE_PASSWORD`, `RELEASE_KEY_PASSWORD`, `RELEASE_KEY_ALIAS`) to assemble, sign, verify, and upload `RoamingIQ-2.5.0-release-signed`.

---

## 4. Remaining Signer Actions & External Blockers

- **Required Action for Owner:** To assemble and verify the final release APK in Cloud Shell or CI, ensure environment variables are set:
  ```bash
  export RELEASE_STORE_FILE="$HOME/roamingiq-signing/roamingiq-production-v2.jks"
  export RELEASE_KEY_ALIAS="roamingiq-prod-v2"
  export RELEASE_STORE_PASSWORD="..."
  export RELEASE_KEY_PASSWORD="..."
  gradle :app:assembleRelease --console=plain
  python3 verify_production_signing.py app/build/outputs/apk/release/app-release.apk
  ```
