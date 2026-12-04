# RoamingIQ 2.5.0 — Architecture-Corrected Audit & Regression Results

**Project:** RoamingIQ 2.5.0 (`com.roamingiq.app.next`, `versionName = "2.5.0"`, `versionCode = 4`)  
**Distribution:** Direct APK downloads only (No Google Play Store release)  
**Auth:** RoamingIQ FastAPI + Neon PostgreSQL (No Firebase Auth / Google Sign-In)  
**Payments:** Official Razorpay Android Checkout (`1.6.41`) + Direct UPI  
**Notifications & Storage:** FCM + Cloudinary + Firebase Storage (existing project `gen-lang-client-0216358619` preserved)  
**Google Maps:** Deferred to a future release  
**Audit Verdict:** **`NO-GO — ARCHITECTURE REVISED; UNRESOLVED CODE GAPS & OWNER ACTIONS REMAIN`**

---

## 1. Existing Automated Verification Baseline (Unchanged Since Last Build Checkpoint)

*(No application code was modified in this read-only architecture audit checkpoint.)*

| Check | Last Verified Observed Result | Status |
|---|---|---|
| **Android Debug Build** (`compile_applet`) | Compiled cleanly with `com.razorpay:checkout:1.6.41` | **PASS** |
| **Android Unit & Robolectric Suite** (`gradle :app:testDebugUnitTest`) | **`322/322` passed**, `0` failed, `0` errors, `0` skipped (incl. `10/10` Razorpay tests) | **PASS** |
| **Backend P0 Security & P1 Financial Suites** | **`29/29` passed** (`16/16` P0 + `13/13` P1) | **PASS** |
| **Full Backend Regression Suite** | **`190 passed, 0 failed, 0 errors, 1 skipped`** | **PASS** |
| **Migrations `001`–`006` Additive Safety** | **`6/6` validated** (`001`–`005` SHA-256 unchanged) | **PASS** |
| **Retrofit-to-FastAPI Route Compatibility** | **`149/149` matched, `0` missing** | **PASS** |
| **Workspace Secret Scan** | **`0` findings** (0 service-account keys in `app/`, 0 live payment/Maps keys) | **PASS** |

---

## 2. New Read-Only Forensic Audit Findings (Architecture & Feature Reality Check)

| Area | Audited Files / Artifacts | Observed Forensic Reality | Test Coverage | Gate Status |
|---|---|---|---|---|
| **Distributed APKs & Signing** | 8 workspace `.apk` files (`public/apk_downloads/*`, `apk_downloads/*`, `.build-outputs/app-debug.apk`), `backend/app/main.py:95-155,254`, `my-upload-key.jks.enc`, `upload_certificate.pem`, `verify_production_signing.py` | All 8 workspace APKs are **debug-signed** (`CN=Android Debug`, SHA-256 `61:EC:DB:15...`, `com.roamingiq.app.next`). Zero release-signed APKs in workspace. Candidate 1 (`F7:D9:67:CA...`, valid to `2054`) is encrypted; Candidate 2 (`D3:63:23:17...`) is absent. `main.py:254` links to nonexistent `/apk_downloads/RoamingIQ-2.5.0.apk`. | N/A (manual `apksigner` / `aapt2` verified) | **BLOCKED (`DIR-02`)** |
| **FastAPI / PostgreSQL Auth** | `app/src/main/java/com/example/data/RoamingRepository.kt:2762-2863`, `ForgotPasswordScreen.kt`, `backend/app/api/endpoints/auth.py:511,566` | **CODE GAP:** `loginCustomerBackend` & `registerCustomerBackend` still force Firebase Auth first and fail closed when `isFirebaseAuthConfigured == true` on real devices. Password reset already hits FastAPI (`/api/v1/auth/reset-password`). | Backend auth tested; Android tests bypass Firebase via JVM fallback | **BLOCKED (`DIR-01`)** |
| **FCM (Android + Backend)** | `app/build.gradle.kts`, `gradle/libs.versions.toml`, `app/src/main/AndroidManifest.xml`, `RoamingRepository.kt:8016-8045`, `backend/app/services/fcm_service.py`, `backend/app/api/endpoints/notifications.py`, `Migration 001:422` | **CODE + CONFIG GAP:** Android lacks `firebase-messaging`, `POST_NOTIFICATIONS`, API 33+ runtime prompt, `FirebaseMessagingService`, and login/refresh/logout callers. Backend `fcm_service.py:118-120` lacks invalid-token cleanup (`UnregisteredError`), lacks ADC fallback, has misplaced `import os` at line `167`, and `fcm_tokens` is 1-device-per-user. `google-services.json` still synthetic (`a1b2c3d4e5f60718dcb849`). Zero service-account keys in `app/`. | **0** backend FCM push/cleanup tests; **0** Android FCM service/permission tests (only 2-line repo HTTP test) | **BLOCKED (`FCM-01..03`)** |
| **Cloudinary + Firebase Storage** | `CloudinaryMediaService.kt`, `CloudinaryConfig.kt`, `backend/app/services/storage_service.py`, `backend/app/api/endpoints/media.py`, `app/build.gradle.kts:352`, `app/storage.rules`, `firebase.json` | **CODE + SECURITY GAP:** Cloudinary is implemented & tested (`test_media.py`, `CloudinaryMediaServiceTest.kt`). Firebase Storage is **unimplemented** on both Android (`firebase-storage` commented out) and Backend (0 `firebase_admin.storage` code, no `FIREBASE_STORAGE_BUCKET`). `app/storage.rules:19-27` allows **unauthenticated writes `<10MB`** to branding paths, while lines `14-17,29-31` require Firebase Auth (`request.auth != null`) incompatible with RoamingIQ JWT users. | Cloudinary tested; **0** Firebase Storage tests | **BLOCKED (`STR-01..02`)** |
| **Google Maps (Deferred)** | `app/build.gradle.kts:408-419` | **BUILD CONFLICT:** `verifyReleaseMapsApiKey` is currently wired to `assembleRelease` and blocks direct release APK builds without a Maps key despite Maps being deferred. | Guard negative/positive tests passed earlier | **BLOCKED (`DIR-03`) / FEATURE DEFERRED (`MAP-01`)** |
| **Neon Pooling & Cloud Run** | `backend/app/core/db.py:490-493`, `backend/app/core/config.py` | Code configures `pool_pre_ping=True, pool_size=5, max_overflow=10` and fails closed on missing `DATABASE_URL` in production. Live Neon backup/restore rehearsal, `schema_migrations` ledger check, PgBouncer `-pooler` check, and Cloud Run secret audit require owner access. | Local PostgreSQL parity & migration tests pass | **HELD FOR OWNER PRE-CUTOVER (`DIR-06`)** |

---

## 3. Production Preservation Verification

Confirmed untouched during this checkpoint:
- Zero application code files modified.
- Zero signing keys generated or modified (`my-upload-key.jks.enc`, `upload_certificate.pem`, `debug.keystore` unchanged).
- Zero production Neon, Cloud Run, Firebase, Cloudinary, or live Razorpay mutations.
