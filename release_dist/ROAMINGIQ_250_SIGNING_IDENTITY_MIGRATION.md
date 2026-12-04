# RoamingIQ 2.5.0 — Permanent Production Signing Identity Migration

**Document Date:** 2026-11-24  
**Application ID:** `com.roamingiq.app.next`  
**Target Version:** `versionName = "2.5.0"`, `versionCode = 4`  
**Authorization:** Explicitly authorized by the project owner to abandon the unrecoverable legacy signing identity and migrate permanently to `roamingiq-production-v2.jks` (`roamingiq_prod_v2`).  
**Release Status:** **CONFIGURATION & GATES MIGRATED — RELEASE APK BUILD PENDING SECURE KEYSTORE PROVISIONING IN BUILD RUNNER**

---

## 1. Why the Old Signing Identity Was Abandoned

An exhaustive read-only forensic investigation was performed across the workspace, bundled source archives, local backups, GitHub access boundaries, Google Cloud boundaries, and AI Studio Secrets configuration:

1. **Legacy Beta Key (`7C:50:2F:B7...`):** Permanently unrecoverable prior to the workspace reset (`PRODUCTION_RELEASE_STRATEGY.md`).
2. **Legacy Encrypted Keystore (`my-upload-key.jks.enc`, alias `roamingiq_prod`, SHA-256 `F7:D9:67:CA...`):**
   - Encrypted with OpenSSL `aes-256-cbc -pbkdf2` (`2,784` bytes, SHA-256 `59915a068deb66382db8aa55fa2ef51e043c5a79d4c00bfa24e7f489a60babc9`).
   - The original decryption passphrase was not found in phone storage, Google Drive, project scripts, `.env.example`, or container environment variables.
   - No `my-upload-key.jks.base64` or decrypted `.jks` exists in the workspace or source archives.
3. **Alternate Documented Key (`roamingiq-production.jks`, alias `upload`, `D3:63:23:17...`):** Absent from the workspace and owner backups.
4. **Owner Decision:** Rather than risking indefinite release blockage or compromising cryptographic hygiene, the owner explicitly authorized migrating permanently to a new production signing keystore (`roamingiq-production-v2.jks`) created in an isolated secure environment, while preserving all legacy encrypted/public artifacts untouched for audit continuity.

---

## 2. Cryptographic Identity Transition

### Abandoned Previous Identity (Preserved Unchanged — Do Not Delete)
- **Encrypted Backup (preserved):** `my-upload-key.jks.enc` (`2,784` bytes, SHA-256 `59915a068deb66382db8aa55fa2ef51e043c5a79d4c00bfa24e7f489a60babc9`)
- **Public Certificate (preserved):** `upload_certificate.pem` (`1,271` bytes)
- **Old Alias:** `roamingiq_prod`
- **Old Certificate SHA-256 Fingerprint:**
  `F7:D9:67:CA:2B:1F:3B:91:FD:9F:88:96:52:C2:53:2F:45:96:4C:FC:0B:D1:99:6D:CF:D8:10:97:C3:6E:37:47`
- **Status:** **ABANDONED (UNRECOVERABLE PASSPHRASE) — ARCHIVED READ-ONLY**

### New Permanent Production Identity (`v2`)
- **Keystore File:** `roamingiq-production-v2.jks` *(excluded from Git via `.gitignore` and `app/.gitignore`)*
- **Keystore Format:** `JKS`
- **Key Alias:** `roamingiq_prod_v2`
- **Key Algorithm:** `RSA 3072-bit`
- **Certificate Signature Algorithm:** `SHA256withRSA`
- **Validity:** `10,000 days`
- **Encrypted Backup Artifact:** `roamingiq-production-v2.jks.enc` *(downloaded and stored outside Cloud Shell by the owner; excluded from Git)*
- **New Certificate SHA-256 Fingerprint (must be read directly from the actual keystore):**
  **`PENDING — NOT YET READ IN THIS CONTAINER`**  
  *(Because `roamingiq-production-v2.jks` is stored securely outside this AI Studio container, this document intentionally does not invent or assume a fingerprint. Run the verification command in Section 4 on the secure build host holding `roamingiq-production-v2.jks` and record the exact `keytool` SHA-256 output here before publishing the APK.)*

---

## 3. Backup Location Strategy & Secret Hygiene

1. **Zero Secrets in Source Control:**
   - `.gitignore` and `app/.gitignore` explicitly block `roamingiq-production-v2.jks`, `roamingiq-production-v2.jks.enc`, `roamingiq-production-v2.jks.base64`, `*.jks`, `*.keystore`, `*.p12`, `*.pfx`, `*.pass`, `*.password`, `*.secret`, `*passphrase*`, `key.properties`, and `signing.properties`.
   - `app/build.gradle.kts` (`secrets.ignoreList`) explicitly excludes `RELEASE_STORE_FILE`, `RELEASE_STORE_PASSWORD`, `RELEASE_KEY_PASSWORD`, `RELEASE_KEY_ALIAS`, `KEYSTORE_ENCRYPTION_KEY`, and `KEY_BACKUP_PASSPHRASE` so the Secrets Gradle Plugin can never embed signing secrets into `BuildConfig`.
   - Legacy artifacts `my-upload-key.jks.enc` and `upload_certificate.pem` remain preserved unchanged.
2. **Separation of Encrypted Backup & Passphrase (3-2-1 Rule):**
   - Store the encrypted backup (`roamingiq-production-v2.jks.enc`) in at least two independent durable vaults outside Cloud Shell (e.g., encrypted cloud storage + offline device/USB vault).
   - Store the decryption passphrase, `RELEASE_STORE_PASSWORD`, and `RELEASE_KEY_PASSWORD` in a **separate** password manager / Google Cloud Secret Manager vault—never in the same folder as `roamingiq-production-v2.jks.enc` and never in chat logs or source files.
   - Export and retain the public certificate (`roamingiq-production-v2-cert.pem`) alongside release records for future fingerprint verification and Firebase Console SHA-1/SHA-256 registration.
3. **Fail-Closed Build & Download Enforcement:**
   - `app/build.gradle.kts` enforces `VerifyReleaseSigningConfigTask` (`verifyReleaseSigningConfig`) before `validateSigningRelease`, `packageRelease`, `assembleRelease`, and `bundleRelease`. If any required signing env var or keystore file is missing, empty, or points to `debug.keystore` / `androiddebugkey`, the build **fails closed** and never falls back to debug signing.
   - `backend/app/main.py` (`_resolve_verified_release_apk()`) strictly gates `/download-release-apk`, `/download-apk`, `/apk_downloads/RoamingIQ-2.5.0-release.apk`, and `/apk_downloads/RoamingIQ-2.5.0.apk`: it requires a manifest-verified release APK whose SHA-256 matches the binary on disk, rejects debug signing certificates (including the workspace `61:EC:DB:15:0B:27...` debug certificate), and rejects any artifact marked `debuggable: true`.

---

## 4. Secure Recovery, Build & Verification Procedure

Run these commands only inside a secure private build environment where `roamingiq-production-v2.jks` (or `roamingiq-production-v2.jks.enc` + passphrase) is legitimately available—**never paste passwords into chat or logs**:

### A. Decrypt Encrypted Backup (If Restoring From `roamingiq-production-v2.jks.enc`)
```bash
openssl enc -d -aes-256-cbc -pbkdf2 \
  -in /secure/path/to/roamingiq-production-v2.jks.enc \
  -out /tmp/roamingiq-production-v2.jks
chmod 600 /tmp/roamingiq-production-v2.jks
```

### B. Read & Record the Actual Certificate Fingerprint (Without Printing Passwords)
```bash
# Prompts interactively for store password (not recorded in shell history)
keytool -list -v \
  -keystore /tmp/roamingiq-production-v2.jks \
  -alias roamingiq_prod_v2
```
Confirm:
- `Entry type: PrivateKeyEntry`
- `Signature algorithm name: SHA256withRSA`
- Key size: `3072-bit RSA`
- Record the exact `SHA256:` and `SHA1:` lines into Section 2 of this document and register the new SHA-1 / SHA-256 in Firebase Console (`gen-lang-client-0216358619`) for package `com.roamingiq.app.next`.

### C. Build & Verify the Production Release APK
```bash
export RELEASE_STORE_FILE="/tmp/roamingiq-production-v2.jks"
export RELEASE_KEY_ALIAS="roamingiq_prod_v2"
read -s -p "RELEASE_STORE_PASSWORD: " RELEASE_STORE_PASSWORD; echo
export RELEASE_STORE_PASSWORD
read -s -p "RELEASE_KEY_PASSWORD: " RELEASE_KEY_PASSWORD; echo
export RELEASE_KEY_PASSWORD

# Build release APK (fail-closed signing guard runs automatically)
./gradlew :app:assembleRelease --console=plain

# 1. Verify APK signature & exact certificate fingerprint
apksigner verify --verbose --print-certs app/build/outputs/apk/release/app-release.apk

# 2. Verify package ID, version, and that application-debuggable is ABSENT
aapt dump badging app/build/outputs/apk/release/app-release.apk | grep -E "^package:|application-debuggable"

# 3. Verify SHA-256 checksum & file size
sha256sum app/build/outputs/apk/release/app-release.apk
stat -c "%s bytes" app/build/outputs/apk/release/app-release.apk

# 4. Run end-to-end signing & manifest check helper
python3 verify_production_signing.py app/build/outputs/apk/release/app-release.apk
```

### D. Stage Verified Release Binary for the Backend Download Endpoint (Only After Owner Approval)
1. Copy the verified `app-release.apk` to `release_dist/verified_apk/RoamingIQ-2.5.0-release.apk` (or the configured `VERIFIED_RELEASE_APK_PATH`).
2. Save the verified JSON manifest output from `verify_production_signing.py` to `VERIFIED_RELEASE_APK_MANIFEST` (`release_dist/verified_apk/release_apk_manifest.json`).
3. Verify `GET /download-release-apk` and `GET /api/v1/app/apk-metadata` return HTTP 200 with `signing_status: "RELEASE_SIGNED_VERIFIED"` and matching `X-RoamingIQ-SHA256`.
4. Securely shred any temporary decrypted keystore copy (`shred -u /tmp/roamingiq-production-v2.jks`) after the build completes.

---

## 5. Android Update Incompatibility & Clean-Install Implications

Android enforces cryptographic signature continuity per `applicationId` (`com.roamingiq.app.next`) at the operating system level:

- **Existing testers/users who installed a debug-signed APK (`61:EC:DB:15...`) or any prior-key APK of `com.roamingiq.app.next`:**
  - Attempting an in-place update (`adb install -r` or tapping the new APK over the old install) **will fail** with `INSTALL_FAILED_UPDATE_INCOMPATIBLE`.
  - A **one-time clean install** (uninstall previous test/old APK → install new `v2`-signed `RoamingIQ-2.5.0-release.apk`) is cryptographically mandatory.
- **All future updates after `v2` (`2.5.1+`, `versionCode >= 5`):**
  - Because `roamingiq-production-v2.jks` (`roamingiq_prod_v2`) is permanently retained and backed up, every subsequent direct APK release will update smoothly in-place without uninstalling.
- **Users installing fresh (or migrating from legacy package `com.roamingiq.app.v2`):**
  - Installs cleanly with zero signature conflict.

---

## 6. User Data Preservation & Migration Precautions

1. **Server-Authoritative Production Data (100% Preserved):**
   - Because RoamingIQ 2.5.0 uses FastAPI + Neon PostgreSQL as the sole account and transaction authority, all **user accounts, credentials, bookings, payment records, refunds, memberships, operator inventories, and admin audit logs** reside on the server and remain completely intact across an app uninstall/reinstall.
   - **No destructive database migration or reset is required or permitted** for this signing key migration.
2. **Client-Side State Reset on Clean Install:**
   - Uninstalling the previous APK clears the Android sandbox (`SharedPreferences`, cached JWT access token, and local FCM token cache).
   - After installing the `v2`-signed APK, users simply sign back in with their existing RoamingIQ email/password; their bookings, payments, memberships, and profile restore automatically from FastAPI/PostgreSQL, and a fresh FCM token registers automatically.
3. **Pre-Migration User Notice Precautions:**
   - Do **not** force-uninstall existing user installations automatically.
   - Advise existing testers to avoid uninstalling while mid-checkout or with an unsubmitted Direct UPI UTR screenshot; once any pending booking is submitted/confirmed, they can safely uninstall the old test build and install `RoamingIQ-2.5.0-release.apk`.
   - Do **not** publish the new APK publicly until the owner has reviewed this migration warning, recorded the verified `v2` certificate SHA-256 fingerprint, and confirmed the signed APK passes `apksigner` and installation verification.
