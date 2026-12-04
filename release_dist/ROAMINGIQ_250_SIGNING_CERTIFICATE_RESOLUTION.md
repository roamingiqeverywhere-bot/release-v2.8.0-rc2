# RoamingIQ 2.5.0 — Phase 1 Android Signing Certificate Resolution Report

**Date:** 2026-11-22  
**Blocker Covered:** `BLK-03` (Android Release Signing Keystore Missing & Two-Certificate Discrepancy)  
**Target Application ID:** `com.roamingiq.app.next`  
**Target Version:** `versionName = "2.5.0"`, `versionCode = 4`  
**Signing Identity Modified / Replaced:** **NONE** (Zero assumptions made; no fake certificates generated; no credentials exposed)

---

## 1. Blocker Status Summary

| Check ID | Scope | Status | Blocks Release? |
|---|---|---|---|
| **SIG-P1-01** | Gradle Application ID (`com.roamingiq.app.next`), `versionName` (`2.5.0`), `versionCode` (`4`) | `PASS` | No |
| **SIG-P1-02** | Play Console Upload Certificate resolution (`F7:D9:67:CA...` vs `D3:63:23:17...`) | `BLOCKED` | **YES** |
| **SIG-P1-03** | Release signing keystore & credentials availability in workspace | `BLOCKED` | **YES** |
| **SIG-P1-04** | Signed release AAB (`app-release.aab`) generation & signature verification | `BLOCKED` | **YES** |
| **OVERALL (`BLK-03`)** | **Android Signing Identity & Signed Release AAB** | **`FAIL` / `BLOCKED`** | **YES** |

---

## 2. Forensic Evidence: Two Conflicting Certificates

An exhaustive inspection of all workspace files, certificates, encrypted backups, Firebase configuration, and Gradle build scripts revealed **two distinct release signing identities** documented across different phases of the project:

### Certificate Candidate A — `F7:D9:67:CA...` (`my-upload-key.jks` / alias `roamingiq_prod`)
- **Full SHA-256 (verified via `openssl x509 -in upload_certificate.pem -noout -fingerprint -sha256`):**
  `F7:D9:67:CA:2B:1F:3B:91:FD:9F:88:96:52:C2:53:2F:45:96:4C:FC:0B:D1:99:6D:CF:D8:10:97:C3:6E:37:47`
- **Full SHA-1 (verified via `openssl x509 -in upload_certificate.pem -noout -fingerprint -sha1`):**
  `7F:53:39:FB:D9:A0:5E:82:BA:B6:76:03:EA:A6:94:1F:2D:5F:DA:E7`
- **Certificate Subject / Issuer / Validity (`upload_certificate.pem`, `1271 bytes`, `sha256sum=3488e52d84f57c1f4b3ee693e68a6a9283fab42ea0a6d7df2b20b83da5e28c3c`):**
  - `Subject / Issuer`: `C = IN, ST = Unknown, L = Unknown, O = AIStudio, OU = Dev, CN = RoamingIQ`
  - `Validity`: `Nov 3 05:40:50 2026 GMT` through `Mar 21 05:40:50 2054 GMT`
- **Artifacts in Workspace:**
  - `upload_certificate.pem` (public PEM certificate)
  - `my-upload-key.jks.enc` (`2784 bytes`, `openssl enc'd data with salted password`, AES-256-CBC PBKDF2, `sha256sum=59915a068deb66382db8aa55fa2ef51e043c5a79d4c00bfa24e7f489a60babc9`). Decryption key/passphrase is **NOT** present in the workspace or environment.
- **Historical Context:**
  - Documented in `PRODUCTION_RELEASE_STRATEGY.md` (lines 7–37), `CLOUD_INFRASTRUCTURE_ARCHITECTURE.md` (lines 95–115), and `CLOUD_PROVISIONING_RUNBOOK.md` (lines 10, 69–74) as the replacement key for legacy package **`com.roamingiq.app.v2`** (after an earlier key `7C502FB7...` was lost).
  - Its SHA-1 (`7f5339fbd9a05e82bab67603eaa6941f2d5fdae7`) is registered in `app/google-services.json:58` under **`com.roamingiq.app.v2`**, NOT under `com.roamingiq.app.next`.

### Certificate Candidate B — `D3:63:23:17...` (`roamingiq-production.jks` / alias `upload`)
- **Full SHA-256 (documented in `verify_production_signing.py:6`):**
  `D3:63:23:17:3D:21:D3:15:B5:45:E7:58:3D:56:EC:7E:57:CD:6F:B8:F9:83:0A:47:E2:82:55:82:7F:A4:CE:0D`
- **Artifacts in Workspace:**
  - **NONE.** Neither `roamingiq-production.jks` nor its public `.pem` exists anywhere in the workspace.
  - `verify_production_signing.py:6-25` explicitly targets **`com.roamingiq.app.next`**, keystore `/app/applet/roamingiq-production.jks`, alias `upload`, and states: *"Keystore 'roamingiq-production.jks' is held securely on the owner's machine."* (Note: `verify_production_signing.py:8-9` still contains stale `EXPECTED_VERSION_NAME = "1.0.1"` and `EXPECTED_VERSION_CODE = "2"`, whereas `app/build.gradle.kts:23-24` is `versionCode = 4`, `versionName = "2.5.0"`.)
  - `app/build.gradle.kts:165-191` (`signingConfigs.release`) is currently wired for `RELEASE_STORE_FILE` / `app/key.properties` / `/app/applet/roamingiq-production.jks` with default alias `upload`.

### Workspace Keystore & Credential Availability Check (No Values Printed)
- `app/key.properties`: **NOT FOUND**
- `roamingiq-production.jks`: **NOT FOUND**
- `my-upload-key.jks` (decrypted): **NOT FOUND**
- `RELEASE_STORE_FILE`: `UNSET`
- `RELEASE_STORE_PASSWORD`: `UNSET`
- `RELEASE_KEY_PASSWORD`: `UNSET`
- `RELEASE_KEY_ALIAS`: `UNSET`
- `KEYSTORE_ENCRYPTION_KEY`: `UNSET`
- Only `debug.keystore` (`2650 bytes`, `CN=Android Debug`, SHA-1 `D7:C0:3B:FA:FF:C0:25:D1:DD:FD:A6:A6:FA:9F:7D:5A:21:EE:78:F7`, SHA-256 `61:EC:DB:15:0B:27:86:E0:23:9D:26:D6:0D:84:C4:9E:2E:52:49:47:27:63:71:56:29:8A:FE:65:33:75:2F:FA`) exists in the workspace for debug builds only.

### Why Neither Certificate Was Selected Automatically
- Google Play Console is the **sole authoritative source of truth** for which upload certificate is registered for `com.roamingiq.app.next`.
- Although Candidate B (`D3:63...`) is documented against `com.roamingiq.app.next` and Candidate A (`F7:D9...`) was originally documented against `com.roamingiq.app.v2`, **no Google Play Console API access, Play Console export, or keystore credentials exist in this container**.
- Selecting either key by assumption violates release safety: uploading an AAB signed with the wrong key will be rejected by Google Play Console (`UPLOAD_KEY_MISMATCH`), or if `com.roamingiq.app.next` has not yet been published, choosing the wrong key permanently locks the upload identity.

---

## 3. Exact Remaining Owner Action (Signing Resolution & Signed AAB Build)

1. **Check Google Play Console Authoritative State (Read-Only):**
   - Open Google Play Console -> select app **`com.roamingiq.app.next`** -> **Setup -> App signing**.
   - Record BOTH:
     - **Upload key certificate** SHA-1 and SHA-256
     - **App signing key certificate** SHA-1 and SHA-256
   - Determine which case applies:
     - **Case 1:** Play Console Upload Key SHA-256 == `D3:63:23:17...` -> Authoritative keystore is `roamingiq-production.jks` (alias `upload`, held on owner's secure machine).
     - **Case 2:** Play Console Upload Key SHA-256 == `F7:D9:67:CA...` -> Authoritative keystore is `my-upload-key.jks` (alias `roamingiq_prod`, recoverable offline from `my-upload-key.jks.enc` using the owner's decryption passphrase via `openssl enc -d -aes-256-cbc -pbkdf2 -in my-upload-key.jks.enc -out my-upload-key.jks`).
     - **Case 3:** `com.roamingiq.app.next` has **never** been uploaded to Play Console yet -> Owner must explicitly designate ONE keystore as permanent upload key and retire/archive documentation for the unused candidate.
2. **Verify Keystore Locally Before Building (Never Commit Keystore or Passwords):**
   ```bash
   keytool -list -v -keystore <AUTHORITATIVE_KEYSTORE_PATH> -alias <AUTHORITATIVE_ALIAS>
   ```
   Confirm the printed `SHA256` matches Google Play Console **byte-for-byte**.
3. **Update `verify_production_signing.py` (Only After Owner Confirms Authoritative Fingerprint):**
   - Update `EXPECTED_VERSION_NAME = "2.5.0"`, `EXPECTED_VERSION_CODE = "4"`, and `EXPECTED_SHA256` / `KEY_ALIAS` to match the Play Console-confirmed certificate.
4. **Build Signed Release AAB on Secure Owner Machine / CI Runner (With Restricted Maps Key):**
   ```bash
   export RELEASE_STORE_FILE="/secure/path/to/<keystore>.jks"
   export RELEASE_KEY_ALIAS="<confirmed_alias>"
   export RELEASE_STORE_PASSWORD="<store_password>"
   export RELEASE_KEY_PASSWORD="<key_password>"
   export GOOGLE_MAPS_API_KEY_RELEASE="<restricted_release_maps_key>"

   gradle :app:bundleRelease --console=plain
   ```
5. **Verify Signed AAB Signature, Package & Version:**
   ```bash
   jarsigner -verify -verbose -certs app/build/outputs/bundle/release/app-release.aab
   keytool -printcert -jarfile app/build/outputs/bundle/release/app-release.aab
   ```
   Confirm:
   - Signed certificate SHA-256 == Play Console Upload Certificate SHA-256
   - `applicationId == com.roamingiq.app.next`
   - `versionName == 2.5.0`, `versionCode == 4`

---

## 4. Release Gate Impact

- **Blocks Release:** **YES** (`P0` blocker `BLK-03`). A Google Play release cannot proceed until the exact Play Console upload certificate is confirmed and a verified signed `app-release.aab` is built.
