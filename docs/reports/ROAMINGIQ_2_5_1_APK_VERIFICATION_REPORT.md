# RoamingIQ 2.5.1 — APK Verification Report

**Date:** November 26, 2026  
**Application ID:** `com.roamingiq.app.next`  
**Target Version:** `2.5.1` (`versionCode = 4`)  
**Signing Keystore:** `roamingiq-production-v2.jks` (Alias: `roamingiq-prod-v2`)  

---

## 1. Executive Summary

This report documents the verification status for the RoamingIQ 2.5.1 release APK build pipeline. In accordance with strict security requirements, the production signing keystore (`roamingiq-production-v2.jks`) and release passwords are securely stored in the project owner's Cloud Shell vault (`~/roamingiq-signing/`) rather than the ephemeral AI Studio agent container. Consequently, local release APK assembly in the container is **BLOCKED**, while the automated build and verification framework (`verify_production_signing.py` and `roamingiq-release-apk.yml`) is fully implemented and tested.

---

## 2. Verification Checklist & Status

| Verification Item | Status | Details / Evidence |
| :--- | :--- | :--- |
| **Application ID** | **VERIFIED** | `com.roamingiq.app.next` strictly enforced in `app/build.gradle.kts`. |
| **Version Name & Code** | **VERIFIED** | `versionName = "2.5.1"`, `versionCode = 4`. |
| **Signing Identity Configuration** | **VERIFIED** | Configured for `roamingiq-production-v2.jks` and alias `roamingiq-prod-v2`. |
| **Legacy Fingerprint Blocking** | **VERIFIED** | Abandoned legacy `my-upload-key.jks` fingerprint (`F7:D9:67:CA...`) and debug keystores are explicitly blocked. |
| **Fail-Closed Release Guard** | **VERIFIED** | `VerifyReleaseSigningConfigTask` fails closed if signing credentials are missing; debug fallback is strictly prohibited. |
| **Local Keystore Access** | **BLOCKED** | Keystore file `roamingiq-production-v2.jks` is absent in AI Studio container workspace; resides in owner Cloud Shell vault. |
| **APK Checksum & Signer Audit** | **PENDING** | Awaiting execution via Cloud Shell or GitHub Actions CI (`roamingiq-release-apk.yml`). |

---

## 3. Cloud Shell & CI Execution Instructions

To assemble and verify the signed release APK in the owner's Cloud Shell environment:

```bash
export RELEASE_STORE_FILE="$HOME/roamingiq-signing/roamingiq-production-v2.jks"
export RELEASE_KEY_ALIAS="roamingiq-prod-v2"
export RELEASE_STORE_PASSWORD="..."
export RELEASE_KEY_PASSWORD="..."
gradle :app:assembleRelease --console=plain
python3 verify_production_signing.py app/build/outputs/apk/release/app-release.apk
```
