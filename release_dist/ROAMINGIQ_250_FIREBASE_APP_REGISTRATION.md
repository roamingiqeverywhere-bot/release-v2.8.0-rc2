# RoamingIQ 2.5.0 — Firebase Scope (FCM & Storage Only) + Cloudinary Audit

**Existing Firebase Project (RETAIN & PRESERVE):** `gen-lang-client-0216358619` (Project Number: `824410808428`)  
**Existing Named Firestore DB (PRESERVE):** `ai-studio-android-remixroa-2ba76e78-01d8-4822-a356-c4f6b7614b40`  
**Existing Firebase Storage Bucket (PRESERVE):** `gen-lang-client-0216358619.firebasestorage.app`  
**Target Android Package:** `com.roamingiq.app.next`  
**Audit Mode:** Read-only forensic code inspection (zero code or Firebase changes made in this checkpoint).

---

## 1. Corrected Firebase Scope

| Firebase Product | Status Under Owner-Confirmed Architecture |
|---|---|
| **Firebase Cloud Messaging (FCM)** | **REQUIRED** — push notification delivery, token registration/refresh/logout cleanup, Android 13+ permission handling. |
| **Firebase Storage** | **REQUIRED (alongside Cloudinary)** — existing bucket & assets preserved; strictly authorized via backend or Firebase custom auth (never assuming Firebase Auth sign-in). |
| **Firebase Authentication / Google Sign-In** | **NOT REQUIRED (REMOVED FROM RELEASE GATE)** — RoamingIQ uses its own FastAPI + PostgreSQL Create Account, Login, and Account Recovery. Existing Firebase Auth users remain untouched. |
| **Existing Firestore Database & Rules** | **PRESERVED UNTOUCHED** — no deletions or resets. |

---

## 2. Read-Only Forensic Audit — Exact Gaps Found in Current Code

### 2.1 Firebase Android App Configuration (`app/google-services.json`)
- **Finding:** `app/google-services.json` contains a **synthetic** `mobilesdk_app_id = "1:824410808428:android:a1b2c3d4e5f60718dcb849"` for `com.roamingiq.app.next`.
- **Impact:** Real FCM token generation and Firebase Storage SDK/client bindings fail against a synthetic `mobilesdk_app_id`.
- **Owner Action:** Register `com.roamingiq.app.next` inside existing project `gen-lang-client-0216358619` (Firebase Console -> Project Settings -> Add Android app — **no Play App Signing or Google Sign-In SHA-1 OAuth setup required for Auth**, only package registration for authentic `mobilesdk_app_id` & `google-services.json`), download `google-services.json`, and replace `app/google-services.json` while preserving all existing users, Firestore DB, Storage objects, and rules.

### 2.2 CRITICAL Auth Conflict (`app/src/main/java/com/example/data/RoamingRepository.kt:2762-2863`)
- **Finding:** Even though RoamingIQ uses FastAPI + PostgreSQL authentication, `loginCustomerBackend()` (lines `2769–2785`) and `registerCustomerBackend()` (lines `2820–2843`) currently invoke `FirestoreRepository.loginAndGetIdToken()` / `registerAndGetIdToken()` FIRST and **fail closed** whenever `FirestoreRepository.isFirebaseAuthConfigured == true` (which is true on real devices whenever `google-services.json` initializes Firebase for FCM/Storage!).
- **Account Recovery:** `ForgotPasswordScreen.kt` -> `RoamingRepository.kt:5087` -> `POST /api/v1/auth/reset-password` and `POST /api/v1/auth/reset-password/confirm` (`backend/app/api/endpoints/auth.py:511,566`) already target FastAPI/PostgreSQL directly (requires `SMTP_*` env vars in Cloud Run for production email delivery).
- **Required Code Fix (Next Checkpoint):** Route `loginCustomerBackend` and `registerCustomerBackend` directly to `/api/v1/auth/login` and `/api/v1/auth/register` so Android authentication never depends on Firebase Auth.

### 2.3 Firebase Cloud Messaging (FCM) — Android & Backend Audit
- **Android (`NOT IMPLEMENTED`):**
  - `gradle/libs.versions.toml` & `app/build.gradle.kts`: **`firebase-messaging` dependency is missing.**
  - `app/src/main/AndroidManifest.xml`: **`android.permission.POST_NOTIFICATIONS` is missing**, and **no `FirebaseMessagingService` `<service>`** with `com.google.firebase.MESSAGING_EVENT` is declared.
  - `app/src/main/java/com/example/...`: **Zero** `FirebaseMessagingService` (`onNewToken`, `onMessageReceived`, `NotificationChannel`), **zero** Android 13+ (API 33+) runtime `POST_NOTIFICATIONS` permission launcher, and **zero** production callers of `RoamingRepository.registerFcmTokenWithBackend()` (`RoamingRepository.kt:8016`) or `unregisterFcmTokenWithBackend()` (`8034`).
  - **Credential Safety Verified:** **Zero** Firebase service-account JSON/keys exist anywhere in `app/`.
- **Backend (`PARTIALLY IMPLEMENTED`):**
  - `backend/requirements.txt:8`: `firebase-admin>=6.2.0` is present.
  - `backend/database/migrations/001_roamingiq_production_schema.sql:422`: `fcm_tokens` table exists (`user_id VARCHAR(64) PRIMARY KEY, fcm_token TEXT NOT NULL, device_type VARCHAR(32), updated_at DOUBLE PRECISION`).
  - `backend/app/api/endpoints/notifications.py`: `/register-token`, `/refresh-token`, `/unregister-token`, `/me`, `/send-test` exist with auth/ownership checks.
  - **Unresolved Gaps in `backend/app/services/fcm_service.py`:**
    1. **Invalid-Token Cleanup Missing (lines `118–120`):** Exceptions from `messaging.send(message)` are only logged; `messaging.UnregisteredError`, `SenderIdMismatchError`, and invalid-token `InvalidArgumentError` do **not** delete stale tokens from `fcm_tokens`.
    2. **Credential Initialization (lines `39–49`, `167`):** `import os` is placed at line `167` (bottom of file); `_init_firebase_admin()` reads `FIREBASE_CREDENTIALS_JSON` / `FIREBASE_CREDENTIALS_PATH` only without falling back to Cloud Run ADC (`GOOGLE_APPLICATION_CREDENTIALS` / attached service account).
    3. **Single-Device Limit:** `fcm_tokens` primary key is `user_id` only (a second device overwrites the first).
    4. **Test Coverage Gap:** `backend/tests/test_messaging_and_support_repair.py` tests in-app DB notifications only — **0** tests for `/register-token`, `/refresh-token`, `/unregister-token`, mocked `messaging.send()`, or invalid-token cleanup. Android has only 2 lines in `AuditRemediation250Test.kt:145-146` testing the repository HTTP wrapper.

### 2.4 Cloudinary vs. Firebase Storage — Forensic Audit & Security Finding
- **Cloudinary (Implemented; Needs Clean Responsibility Alignment):**
  - **Backend (`backend/app/services/storage_service.py`, `backend/app/api/endpoints/media.py`):** Signed server-side upload (`POST /api/v1/media/upload`), signed client params (`POST /api/v1/media/signature`), asset metadata recording (`POST /api/v1/media/record`), signed destroy (`DELETE /api/v1/media/{id}`), persisted in `media_assets` (`storage_provider = 'CLOUDINARY'`). Tested in `backend/tests/test_media.py`.
  - **Android (`app/src/main/java/com/example/data/media/CloudinaryMediaService.kt`, `CloudinaryConfig.kt`):** Uses unsigned upload presets (`roamingiq_avatars`, `roamingiq_cms`, `roamingiq_properties`, `roamingiq_destinations`, `roamingiq_community`, `roamingiq_support`) with fallback cloud name `"faiap5dl"`. Tested in `CloudinaryMediaServiceTest.kt`.
- **Firebase Storage (`NOT IMPLEMENTED` + CRITICAL `storage.rules` VULNERABILITY):**
  - **Android:** `app/build.gradle.kts:352` has `// implementation(libs.firebase.storage)` commented out; **0** Kotlin code calls `FirebaseStorage`.
  - **Backend:** `backend/app/services/storage_service.py` and `backend/app/core/config.py` have **0** `firebase_admin.storage` integration, **0** `FIREBASE_STORAGE_BUCKET` config variable, **0** signed-URL or backend-proxied Storage endpoints, and **0** `firebase_admin.auth.create_custom_token` endpoint.
  - **`app/storage.rules` Security & Auth Defects:**
    1. **Unauthenticated Write Hole (`app/storage.rules:19-27`):** `/branding_assets/{allPaths=**}` and `/cms/branding/{category}/{allPaths=**}` specify `allow write: if isAdmin() || request.resource.size < 10 * 1024 * 1024;` — **allowing any unauthenticated internet client to overwrite branding files under 10 MB!**
    2. **Broken Auth Assumption (`app/storage.rules:14-17, 29-31`):** `/properties/**` and `/operators/{operatorId}/**` require `request.auth != null` (Firebase Auth), which will **always fail** for RoamingIQ users logged in via FastAPI/PostgreSQL JWT!
    3. **`firebase.json` Omission:** `firebase.json` does not currently configure `"storage": { "rules": "app/storage.rules" }`.

---

## 3. Recommended Responsibility Split & Authorized Access Architecture

### 3.1 Separate Storage Responsibilities (Preserve All Existing Assets)
- **Cloudinary (`storage_provider = 'CLOUDINARY'`):** Public and transformation-heavy visual media — user avatars, destination galleries, operator stay/property photos, community posts/videos, public CMS branding banners (leveraging Cloudinary CDN, `f_auto`, `q_auto`, thumbnails).
- **Firebase Storage (`gen-lang-client-0216358619.firebasestorage.app`, `storage_provider = 'FIREBASE_STORAGE'`):** Private, operational, and archival documents/assets — booking invoices/receipts, operator KYC/verification documents, private support ticket attachments, knowledge-base PDF/DOCX/Excel uploads, and archived CMS assets.

### 3.2 Secure Firebase Storage Access Without Firebase Authentication (Requirement 10)
Because RoamingIQ authenticates users with FastAPI/PostgreSQL JWTs (NOT Firebase Auth):
- **Primary Recommended Pattern — Backend-Authorized Firebase Storage Proxy / V4 Signed URLs:**
  1. Android sends authenticated requests with RoamingIQ `Authorization: Bearer <jwt>` to FastAPI (`/api/v1/storage/upload`, `/api/v1/storage/signed-url/{asset_id}`, `/api/v1/storage/{asset_id}`).
  2. FastAPI enforces RoamingIQ RBAC/ownership (Customer / Operator / Admin) against Neon PostgreSQL, uploads/reads/deletes objects via `firebase_admin.storage.bucket(settings.FIREBASE_STORAGE_BUCKET)`, or returns short-lived V4 signed URLs (e.g., 5–15 min TTL).
  3. `app/storage.rules` is locked down to deny direct unauthenticated client writes (`allow write: if false;` for backend-managed prefixes, preserving read access only where intentionally public) — eliminating the `app/storage.rules:19-27` vulnerability with **zero** Firebase Auth dependency on Android!
- **Alternative Pattern (only if direct Android SDK upload is explicitly desired later):** FastAPI mints short-lived Firebase Custom Tokens (`firebase_admin.auth.create_custom_token(uid, {"role": role, "operatorId": operator_id})`) after validating the RoamingIQ JWT, and Android calls `signInWithCustomToken()` with strictly scoped `storage.rules` (still removing the unauthenticated `<10MB` write hole).
