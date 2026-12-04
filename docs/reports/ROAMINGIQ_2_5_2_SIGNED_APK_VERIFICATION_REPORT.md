# RoamingIQ 2.5.2 — Signed APK Verification Report

**Date:** November 26, 2026  
**Application ID:** `com.roamingiq.app.next` (`versionName = "2.5.2"`, `versionCode = 4`)  
**Signing Keystore Configuration:** `roamingiq-production-v2.jks` (Alias: `roamingiq-prod-v2`)  
**Status:** **BLOCKED** (Container Signing Credentials Absent)

---

## 1. Executive Summary

This report documents the verification status of the signed production release APK. The build configuration (`app/build.gradle.kts`), verification script (`verify_production_signing.py`), and CI workflow (`.github/workflows/roamingiq-release-apk.yml`) are fully implemented and configured to use `roamingiq-production-v2.jks` with alias `roamingiq-prod-v2`.

Because release signing keys and passwords reside securely in the project owner's Cloud Shell vault (`~/roamingiq-signing/`) rather than the ephemeral AI Studio container workspace, local assembly of the signed release APK is **BLOCKED**. No debug APK is substituted or labeled as a production release.

---

## 2. APK Verification Checklist

| Verification Check Item | Status | Evidence / Notes |
| :--- | :--- | :--- |
| **Package ID** | **PASS** | `com.roamingiq.app.next` configured in `app/build.gradle.kts`. |
| **Version Name & Code** | **PASS** | `2.5.2` (`versionCode = 4`). |
| **Keystore & Alias Resolution** | **PASS** | Configured for `roamingiq-production-v2.jks` and alias `roamingiq-prod-v2`. |
| **Fail-Closed Signing Guard** | **PASS** | `VerifyReleaseSigningConfigTask` fails closed if credentials are missing; debug fallback prohibited. |
| **Keystore File in Container** | **BLOCKED** | Absent in workspace container; located in owner Cloud Shell vault. |
| **`apksigner` Verification** | **BLOCKED** | Awaiting Cloud Shell or GitHub Actions CI execution. |

---

## 3. Owner Execution Instructions for Release APK

To assemble and verify the signed release APK in Cloud Shell or CI:
```bash
export RELEASE_STORE_FILE="$HOME/roamingiq-signing/roamingiq-production-v2.jks"
export RELEASE_KEY_ALIAS="roamingiq-prod-v2"
export RELEASE_STORE_PASSWORD="..."
export RELEASE_KEY_PASSWORD="..."
gradle :app:assembleRelease --console=plain
python3 verify_production_signing.py app/build/outputs/apk/release/app-release.apk
```
