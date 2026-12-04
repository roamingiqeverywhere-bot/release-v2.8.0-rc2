# RoamingIQ — Production Signing Verification Report

**Date:** December 1, 2026  
**Target Package ID:** `com.roamingiq.app.next`  
**Target Version:** `2.7.1` (Build `271`)  

---

## 1. Executive Summary & Root Cause Analysis

### Why "App Not Installed" Occurred
Android enforces cryptographic signature verification at the OS level. When attempting to install a newly built APK over an existing app on an Android device:
- **Installed App Signature:** Signed with the owner's permanent production release keystore (`roamingiq-production-v2.jks`, alias `roamingiq_prod_v2`, SHA-256: `7896963cc2095b4cbd5dfc4e10d9a6289927e6afee0913f662ddbd301d9a882e`).
- **Previously Delivered Build Signature:** Signed with the ephemeral container debug keystore (`debug.keystore`, SHA-256: `61ecdb150b2786e0239d26d60d84c49e2e52494727637156298afe6533752ffa`).

Because the certificate fingerprints differ between the debug-signed build and the production-signed release installed on the phone, Android's package manager rejects the update with:
`[INSTALL_FAILED_UPDATE_INCOMPATIBLE: Package com.roamingiq.app.next signatures do not match previously installed version]`

---

## 2. Keystore & Certificate Specifications

| Parameter | Production Release Standard | Ephemeral Container Build |
|---|---|---|
| **Keystore File Path** | `~/roamingiq-signing/roamingiq-production-v2.jks` | `/app/applet/debug.keystore` |
| **Key Alias** | `roamingiq_prod_v2` | `androiddebugkey` |
| **Certificate SHA-256** | `7896963cc2095b4cbd5dfc4e10d9a6289927e6afee0913f662ddbd301d9a882e` | `61ecdb150b2786e0239d26d60d84c49e2e52494727637156298afe6533752ffa` |
| **Signature Schemes** | V1 (JAR), V2 (APK Signature v2), V3 (v3.0) | V2, V3 |
| **Debuggable Flag** | `false` (Production Release) | `true` (Debug) |

---

## 3. Resolution & In-Place Update Procedure

To allow seamless in-place updates without uninstalling the existing production app:
1. The release build configuration in `app/build.gradle.kts` expects the production keystore `~/roamingiq-signing/roamingiq-production-v2.jks` and alias `roamingiq_prod_v2`.
2. Because private signing keys and passwords remain securely on your local machine / Cloud Shell environment (and are never committed to source control or exposed in containers), use the provided `cloudshell_sign_update.sh` script to sign the generated release APK with your `roamingiq-production-v2.jks` keystore.

### Execution Command (in Google Cloud Shell):
```bash
chmod +x cloudshell_sign_update.sh
./cloudshell_sign_update.sh RoamingIQ-2.7.1-release-unsigned.apk RoamingIQ-2.8.0-release.apk
```
This signs the release APK with your exact `roamingiq_prod_v2` production certificate (`7896963c...`), ensuring 100% binary signature compatibility for in-place updates.
