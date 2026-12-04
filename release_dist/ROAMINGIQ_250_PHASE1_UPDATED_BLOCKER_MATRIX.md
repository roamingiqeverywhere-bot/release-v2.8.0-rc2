# RoamingIQ 2.5.0 — Architecture-Corrected Release Gate & Blocker Matrix

**Authoritative Source:** `roamingiqeverywhere-bot/aistudio-sync-2.5.0` (branch `main`)  
**Application ID:** `com.roamingiq.app.next` (`versionName = "2.5.0"`, `versionCode = 4`)  
**Audit Mode:** Strictly read-only code/binary inspection (zero application code modified; zero keys generated; zero production changes).

---

## 1. Owner-Confirmed Target Architecture

| Domain | Confirmed Architecture |
|---|---|
| **Distribution** | **Direct APK downloads only** (`app-release.apk`). No Google Play Store release currently. |
| **Authentication** | **RoamingIQ's own Create Account, Login, and Account Recovery** via FastAPI + Neon PostgreSQL. No Firebase Auth / Google Sign-In required. |
| **Backend** | Existing **Google Cloud Run** service (`roamingiq-backend`, project `gen-lang-client-0216358619`, region `asia-south1`). |
| **Database** | Existing **Neon PostgreSQL** production database. |
| **Payments** | Official **Razorpay Android Checkout (`1.6.41`) + Direct UPI** (Option A). |
| **Notifications** | **Firebase Cloud Messaging (FCM)** — required. |
| **File Storage** | **Cloudinary AND Firebase Storage** — both required with separated responsibilities; existing assets preserved. |
| **Google Maps** | **Deferred** to a future release (not a current release prerequisite; code & guard preserved). |

---

## 2. Updated Release Verdict

**`NO-GO — ARCHITECTURE CORRECTED; CODE GAPS & OWNER ACTIONS REMAIN BEFORE DIRECT APK RELEASE`**

While the P0/P1 backend financial fixes (`29/29`), full backend regression (`190/191`, `0` failed), Android Razorpay Checkout (`10/10`), and full Android unit tests (`322/322`) are verified, the read-only forensic audit identified **real unresolved code and configuration blockers** against the owner-confirmed architecture (specifically: Android Auth still forcing Firebase Auth first, Android FCM unimplemented, Backend FCM invalid-token cleanup missing, Firebase Storage unimplemented + unauthenticated write rule in `app/storage.rules`, Maps release guard blocking `assembleRelease`, and unverified previously distributed APK / existing signing key access).

---

## 3. Categorized Release Gate & Blocker Matrix

### Category A — REQUIRED FOR DIRECT APK RELEASE

| Gate ID | Severity | Component | Forensic Evidence (Observed in Code/Binaries) | Status | Owner / Next Action |
|---|---|---|---|---|---|
| **DIR-01** | **P0** | **Direct FastAPI/PostgreSQL Auth on Android** *(remove forced Firebase Auth gate)* | `app/src/main/java/com/example/data/RoamingRepository.kt:2762-2863`: `loginCustomerBackend()` (`2769-2785`) and `registerCustomerBackend()` (`2820-2843`) call `FirestoreRepository.loginAndGetIdToken` / `registerAndGetIdToken` FIRST and fail closed when `isFirebaseAuthConfigured == true` (which is true on any device with `google-services.json` present for FCM/Storage!). Backend `/api/v1/auth/register`, `/login`, `/reset-password`, `/reset-password/confirm` exist (`backend/app/api/endpoints/auth.py`). | **BLOCKED (CODE GAP)** | Next implementation checkpoint: switch `loginCustomerBackend` / `registerCustomerBackend` to call FastAPI `/api/v1/auth/login` & `/register` directly; verify `SMTP_*` env vars in Cloud Run for password reset emails; add Android + backend auth E2E tests. |
| **DIR-02** | **P0** | **Direct APK Signing Key & Upgrade Compatibility** | All 8 workspace APKs (`public/apk_downloads/*`, `apk_downloads/*`, `.build-outputs/app-debug.apk`) verified via `aapt2` + `apksigner`: package `com.roamingiq.app.next`, ALL debug-signed (`CN=Android Debug`, SHA-256 `61:EC:DB:15...`). Candidate 1 (`my-upload-key.jks.enc`, SHA-256 `F7:D9:67:CA...`, valid to `2054-03-21`) is encrypted (`0` env secrets); Candidate 2 (`roamingiq-production.jks`, documented `D3:63:23:17...`) is absent. `backend/app/main.py:95-155` serves debug APK; line `254` links to missing `/apk_downloads/RoamingIQ-2.5.0.apk`. | **BLOCKED (OWNER ACTION)** | Owner must run `apksigner` + `aapt2` on the **actual APK previously sent to users** to determine upgrade compatibility, verify private-key access offline for Candidate 1 / Candidate 2 (no new key generated), confirm key choice, and supply credentials externally to build & verify `app-release.apk`. |
| **DIR-03** | **P0** | **Maps Build Guard Blocking `assembleRelease`** | `app/build.gradle.kts:408-419`: `verifyReleaseMapsApiKey` is attached via `dependsOn` to `assembleRelease` and fails (`exit 1`) unless `GOOGLE_MAPS_API_KEY_RELEASE` is provided — directly conflicting with deferring Maps key provisioning. | **BLOCKED (CODE GAP)** | Next implementation checkpoint: keep Maps code & `VerifyReleaseMapsApiKeyTask` intact, but gate enforcement behind `-PENABLE_GOOGLE_MAPS_RELEASE=true` so direct `assembleRelease` succeeds while Maps is deferred. |
| **DIR-04** | **P0** | **Authoritative GitHub Sync & Green CI** | Workspace has no `.git/` directory, no `gh` CLI, `GITHUB_TOKEN=UNSET`. `.github/workflows/roamingiq-apk-download.yml` currently builds a debug APK. | **BLOCKED (OWNER ACTION)** | Owner syncs workspace cleanly to `roamingiqeverywhere-bot/aistudio-sync-2.5.0` (`main`) without force-push, confirms exact commit SHA and green CI. |
| **DIR-05** | **P0** | **Official Razorpay Checkout + Direct UPI (Option A)** | **Code & Tests CLOSED:** `com.razorpay:checkout:1.6.41`, server-authoritative `create-order` / `verify`, ProGuard keep rules, lifecycle recovery, Direct UPI coexistence, `10/10` Robolectric tests passing, `149/149` Retrofit-to-FastAPI routes matched. **Staging/Live Config OPEN:** zero live payments made. | **CODE CLOSED — STAGING/LIVE OWNER ACTION** | Owner configures Razorpay **TEST** keys (`rzp_test_*`) on staging for physical-device E2E verification, then **LIVE** keys + webhook secret in Cloud Run Secret Manager for cutover. |
| **DIR-06** | **P0** | **Production Neon Backup/Restore, Migration Ledger, Pooling & Cloud Run Secrets** | Local validation passed: Migrations `001`–`006` additive (`001`–`005` SHA-256 unchanged), `backend/app/core/db.py:490-493` sets `pool_pre_ping=True, pool_size=5, max_overflow=10`. Production Neon & Cloud Run were NOT touched (per safety rules). | **HELD FOR OWNER PRE-CUTOVER & RELEASE WINDOW** | Owner performs Neon snapshot + restore rehearsal on staging branch, inspects production `schema_migrations` ledger, verifies Neon PgBouncer `-pooler` URL + `sslmode=require`, and audits all Cloud Run secrets (`DATABASE_URL`, `JWT_SECRET_KEY`, `ADMIN_API_KEY`, `RAZORPAY_*`, `BANK_RECONCILIATION_SECRET`, `CLOUDINARY_*`, `FIREBASE_CREDENTIALS_JSON`, `FIREBASE_STORAGE_BUCKET`, `SMTP_*`). |

---

### Category B — REQUIRED FOR FCM (FIREBASE CLOUD MESSAGING)

| Gate ID | Severity | Component | Forensic Evidence (Observed in Code/Config) | Status | Owner / Next Action |
|---|---|---|---|---|---|
| **FCM-01** | **P0** | **Authentic Firebase Android App Registration (`com.roamingiq.app.next`)** | `app/google-services.json` entry for `com.roamingiq.app.next` has synthetic `mobilesdk_app_id = 1:824410808428:android:a1b2c3d4e5f60718dcb849`. Existing Firebase project `gen-lang-client-0216358619` (`824410808428`) must be preserved. | **BLOCKED (OWNER ACTION)** | Register `com.roamingiq.app.next` inside existing Firebase project `gen-lang-client-0216358619` (FCM + Storage only — no Firebase Auth needed) and replace `app/google-services.json` with the authentic download. |
| **FCM-02** | **P0** | **Android FCM SDK, Service, Token Lifecycle & Android 13+ Permission** | **MISSING IN CODE:** `gradle/libs.versions.toml` & `app/build.gradle.kts` lack `firebase-messaging`; `app/src/main/AndroidManifest.xml` lacks `POST_NOTIFICATIONS` and `<service>` for `FirebaseMessagingService`; `app/src/main/` has **0** `FirebaseMessagingService`, **0** `onNewToken` / `onMessageReceived` / `NotificationChannel`, **0** API 33+ runtime `POST_NOTIFICATIONS` permission flow, and **0** production callers to `RoamingRepository.registerFcmTokenWithBackend()` (`RoamingRepository.kt:8016`) or `unregisterFcmTokenWithBackend()` (`8034`). | **BLOCKED (CODE GAP)** | Next implementation checkpoint: add `firebase-messaging`, declare `POST_NOTIFICATIONS` + `RoamingIqFirebaseMessagingService`, add Compose API 33+ permission flow, wire token registration on login & `onNewToken` refresh and unregister on logout, plus Robolectric tests. |
| **FCM-03** | **P0** | **Backend FCM Delivery, Invalid-Token Cleanup & Multi-Device/Credentials Hardening** | `backend/requirements.txt:8` has `firebase-admin>=6.2.0`; `backend/app/api/endpoints/notifications.py` has `/register-token`, `/refresh-token`, `/unregister-token`, `/send-test`; `fcm_tokens` table exists in Migration `001:422` (1 row per `user_id` PK). **Gaps in `backend/app/services/fcm_service.py`:** (1) lines `118-120` catch `Exception` without deleting `UnregisteredError` / `SenderIdMismatchError` / `InvalidArgumentError` stale tokens; (2) no ADC fallback and misplaced `import os` at line `167`; (3) **0** unit tests for token register/refresh/unregister, mocked `messaging.send()`, or invalid-token cleanup. Verified **0** service-account credentials in Android `app/`. | **BLOCKED (CODE + SECRET GAP)** | Next implementation checkpoint: implement invalid-token cleanup on FCM errors, clean up `import os`/ADC init, optionally support per-device tokens (additive migration if multi-device needed), and add full backend FCM unit tests. Owner ensures `FIREBASE_CREDENTIALS_JSON` (or Cloud Run service account with FCM permission) is configured securely in Cloud Run Secret Manager. |

---

### Category C — REQUIRED FOR FIREBASE STORAGE & CLOUDINARY

| Gate ID | Severity | Component | Forensic Evidence (Observed in Code/Config) | Status | Owner / Next Action |
|---|---|---|---|---|---|
| **STR-01** | **P0** | **Cloudinary vs. Firebase Storage Responsibility Split & Existing Asset Preservation** | **Cloudinary** is implemented on Backend (`backend/app/services/storage_service.py`, `backend/app/api/endpoints/media.py`, signed uploads/deletes, tested in `test_media.py`) and Android (`CloudinaryMediaService.kt` / `CloudinaryConfig.kt`, currently using unsigned presets with fallback cloud name `"faiap5dl"`). **Firebase Storage** (`gen-lang-client-0216358619.firebasestorage.app`) is **NOT IMPLEMENTED** on either Android (`app/build.gradle.kts:352` commented out; 0 Kotlin calls) or Backend (0 `firebase_admin.storage` code, no `FIREBASE_STORAGE_BUCKET` setting in `config.py`). | **BLOCKED (CODE GAP + OWNER CONFIG)** | Define and implement clean split preserving all existing assets: **Cloudinary** for public/CDN-transformed images & videos (avatars, destination galleries, property photos, community media, public branding); **Firebase Storage** for private/operational files (invoices, operator KYC docs, support attachments, knowledge-base/Excel/PDF uploads). Verify Cloud Run `CLOUDINARY_*` and `FIREBASE_STORAGE_BUCKET` secrets. |
| **STR-02** | **P0** | **Authorized Firebase Storage Access Without Firebase Auth + `storage.rules` Security Fix** | **CRITICAL SECURITY & AUTH GAP in `app/storage.rules`:** (1) Lines `19-27` (`/branding_assets/**` and `/cms/branding/**`) allow unauthenticated writes (`allow write: if isAdmin() \|\| request.resource.size < 10 * 1024 * 1024;`) — public overwrite vulnerability! (2) Lines `14-17` & `29-31` check `request.auth != null` (Firebase Auth), which **fails for RoamingIQ's FastAPI/PostgreSQL JWT users**. `firebase.json` does not even declare `storage.rules`. | **BLOCKED (CODE + RULES GAP)** | Next implementation checkpoint (recommended architecture): implement **backend-authorized Firebase Storage upload/download (or short-lived V4 signed URLs)** in FastAPI (`firebase_admin.storage.bucket()`) authenticated by RoamingIQ JWT + RBAC (no Firebase Auth needed on Android!), OR backend-minted Firebase custom tokens (`create_custom_token`). Owner reviews & deploys locked-down `storage.rules` (denying unauthenticated writes while preserving all existing Storage objects). |

---

### Category D — DEFERRED UNTIL MAPS IMPLEMENTATION

| Gate ID | Status | Scope & Disposition |
|---|---|---|
| **MAP-01** | **DEFERRED (NOT A CURRENT RELEASE GATE)** | Google Maps API key provisioning (`GOOGLE_MAPS_API_KEY_RELEASE`), GCP Android package+SHA-1 key restriction, and physical-device Maps tile QA are **removed from the current release gate**. All existing Maps Compose UI, Play Services Maps dependencies (`19.0.0` / `6.2.1`), and `VerifyReleaseMapsApiKeyTask` are preserved in the codebase (guard to be made opt-in via `-PENABLE_GOOGLE_MAPS_RELEASE=true` under `DIR-03` until Maps is scheduled). |

---

### Category E — NOT REQUIRED (REMOVED FROM SCOPE)

| Item | Disposition | Rationale |
|---|---|---|
| **Google Play Console App Creation & Track Upload** | **NOT REQUIRED** | Direct APK distribution only; no Google Play Store release currently. |
| **Google Play App Signing Enrollment & `.aab` Bundle** | **NOT REQUIRED** | Direct APK distribution uses release-signed `app-release.apk` (`assembleRelease`), not Play-re-signed `.aab`. |
| **Firebase Authentication & Google Sign-In (`CredentialManager` / OAuth `client_type: 1`)** | **NOT REQUIRED** | Authentication uses RoamingIQ's own FastAPI + PostgreSQL Create Account, Login, and Account Recovery (`DIR-01`). Existing Firebase users remain untouched/preserved. |

---

## 4. Precise Ordered Owner-Action Checklist

Execute in strict order (no production changes until Steps 1–6 pass):

1. **Inspect Previously Distributed User APK (`DIR-02`):**
   - On your machine, run `apksigner verify --print-certs <ACTUAL_USER_APK>` and `aapt2 dump badging <ACTUAL_USER_APK>` on the exact APK previously shared with users. Confirm package name (`com.roamingiq.app.next` vs `com.roamingiq.app.v2`), `versionCode`, and SHA-256 fingerprint to establish whether 2.5.0 must perform an in-place upgrade or a clean install.
2. **Verify Existing Signing Key Access Offline (`DIR-02` — Do Not Generate a New Key):**
   - Decrypt/inspect Candidate 1 (`my-upload-key.jks.enc` / `roamingiq_prod` / `F7:D9:67:CA...`) and/or inspect Candidate 2 (`roamingiq-production.jks` / `upload` / `D3:63:23:17...`) offline via `keytool -list -v`. Confirm `Entry type: PrivateKeyEntry` and select the exact existing release signing key for direct APK distribution.
3. **Register `com.roamingiq.app.next` in Existing Firebase Project (`FCM-01`):**
   - Inside existing Firebase project `gen-lang-client-0216358619` (preserving all existing users, Firestore DB `ai-studio-android-remixroa-2ba76e78-01d8-4822-a356-c4f6b7614b40`, Storage bucket `gen-lang-client-0216358619.firebasestorage.app`, and rules), register Android package `com.roamingiq.app.next` for **FCM & Storage** (no Firebase Auth / Google Sign-In setup needed), download authentic `google-services.json`, and provide/commit it to replace the synthetic `a1b2c3d4e5f60718dcb849` entry.
4. **Authorize Next Code-Implementation Checkpoint (`DIR-01`, `DIR-03`, `FCM-02`, `FCM-03`, `STR-01`, `STR-02`):**
   - Authorize implementing the 5 verified code remediations uncovered by this audit:
     1. Switch Android login/register directly to FastAPI/PostgreSQL (`/api/v1/auth/login`, `/register`) without forcing Firebase Auth (`DIR-01`).
     2. Gate `VerifyReleaseMapsApiKeyTask` behind `-PENABLE_GOOGLE_MAPS_RELEASE=true` so direct release APK builds succeed while Maps is deferred (`DIR-03`).
     3. Implement Android FCM (`firebase-messaging`, `POST_NOTIFICATIONS` + API 33+ runtime prompt, `FirebaseMessagingService`, login/refresh/logout token sync) + Backend FCM invalid-token cleanup + full FCM tests (`FCM-02`, `FCM-03`).
     4. Implement backend-authorized Firebase Storage upload/download (or V4 signed URLs) alongside Cloudinary with clear responsibility separation, tighten `app/storage.rules` (removing the unauthenticated `<10MB` branding write hole), and add storage tests (`STR-01`, `STR-02`).
     5. Update APK download serving routes (`backend/app/main.py`) & CI workflow to distribute the verified release-signed `RoamingIQ-2.5.0.apk` rather than debug APKs.
5. **Sync Authoritative GitHub Repository & Verify CI (`DIR-04`):**
   - Sync verified code cleanly to `roamingiqeverywhere-bot/aistudio-sync-2.5.0` (`main`) without force-pushing, record exact commit SHA, and confirm green GitHub Actions CI.
6. **Build & Verify Signed Direct Release APK + Staging Physical-Device QA (`DIR-02`, `DIR-05`, `FCM`, `STR`):**
   - Supply confirmed existing signing credentials externally (`RELEASE_STORE_FILE`, `RELEASE_KEY_ALIAS`, `RELEASE_STORE_PASSWORD`, `RELEASE_KEY_PASSWORD`), run `gradle :app:assembleRelease`, and verify with `apksigner verify --verbose --print-certs`.
   - Test on a physical Android 13+ device against staging (`rzp_test_*`): Create Account / Login / Password Reset (FastAPI+PostgreSQL), Razorpay TEST Checkout + Direct UPI, Android 13+ notification permission + live FCM delivery + token refresh + logout unregister, Cloudinary image upload, and Firebase Storage authorized document upload/download.
7. **Pre-Cutover Production Infrastructure Checks (`DIR-06`):**
   - Take Neon production backup + run restore rehearsal on a staging branch.
   - Inspect production `schema_migrations` ledger against additive Migrations `001`–`006`.
   - Verify Neon PgBouncer `-pooler` connection string + `sslmode=require` compatibility with `pool_size=5, max_overflow=10`.
   - Verify all Cloud Run secrets (`DATABASE_URL`, `JWT_SECRET_KEY`, `ADMIN_API_KEY`, `RAZORPAY_*` live keys + webhook secret, `BANK_RECONCILIATION_SECRET`, `CLOUDINARY_*`, `FIREBASE_CREDENTIALS_JSON`, `FIREBASE_STORAGE_BUCKET`, `SMTP_*`).
8. **Coordinated Production Release Execution (Only After Explicit Owner GO):**
   - Apply additive Migrations `001`–`006`, deploy Cloud Run `2.5.0`, deploy tightened Firebase Storage rules (preserving all existing objects), publish verified release-signed `RoamingIQ-2.5.0.apk` for direct download, and run post-deploy smoke checks.
