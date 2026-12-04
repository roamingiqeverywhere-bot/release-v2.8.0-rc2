# RoamingIQ 2.5.0 — Android Release Readiness Audit

**Audit Date:** 2026-11-22  
**Target Package:** `com.roamingiq.app.next` (`versionName = "2.5.0"`, `versionCode = 4`)  
**Build System:** Gradle Kotlin DSL (`compileSdk = 36`, `targetSdk = 36`, `minSdk = 24`)

---

## 1. Executive Summary

The Android debug build compiles cleanly (`compile_applet` PASSED) and all **312/312 Android unit tests pass** (`gradle :app:testDebugUnitTest`). Application ID (`com.roamingiq.app.next`), version (`2.5.0` / code `4`), and default production backend URL (`https://roamingiq-backend-824410808428.asia-south1.run.app`) are correctly configured in Gradle and Kotlin.

**However, four concrete Android release blockers prevent shipping an AAB/APK for the coordinated LIVE Razorpay production launch today:**
1. **No Android Razorpay Checkout SDK or `/create-order` + `/verify` client wiring** (`P0` blocker for LIVE Razorpay target).
2. **Release signing keystore missing in workspace + two conflicting upload certificate fingerprints in repo artifacts** (`P0` blocker for Play Console AAB).
3. **Synthetic/placeholder `google-services.json` entry for `com.roamingiq.app.next` with zero Android SHA-1 OAuth client** (`P0` blocker for Firebase Auth / Play integrity).
4. **Empty `GOOGLE_MAPS_API_KEY` at build time unless injected via build secrets** (`P1` blocker for MapScreen).

Separately, **FCM client push notifications** are not yet wired on Android (`P2`, safe to launch in `2.5.1` while in-app notifications work via API).

---

## 2. Detailed Android Release Findings

### AND-01: Application Identity, Version & Production Backend URL
- **Status:** `PASS`
- **Evidence:**
  - `app/build.gradle.kts:20-24`: `applicationId = "com.roamingiq.app.next"`, `minSdk = 24`, `targetSdk = 36`, `versionCode = 4`, `versionName = "2.5.0"`.
  - `app/build.gradle.kts:125`: `defaultProductionBackendUrl = "https://roamingiq-backend-824410808428.asia-south1.run.app"` (matches GCP project number `824410808428` in `app/google-services.json`).
  - `app/src/main/java/com/example/data/BackendClient.kt:2715-2716`: `DEFAULT_PRODUCTION_URL = "https://roamingiq-backend-824410808428.asia-south1.run.app"` and actively rejects the legacy 11-digit typo `roamingiq-backend-82441088428.asia-south1.run.app`.
  - Note: Older docs (`docs/API_DOCUMENTATION.md:3`, `docs/ENVIRONMENT_VARIABLES.md:36`, `docs/PRODUCTION_MIGRATION_AND_DEPLOYMENT_PLAN.md:13`) still mention the stale 11-digit typo `82441088428` (P2 doc drift only; binary is unaffected).
- **Severity:** `P0`
- **Business Impact:** Ensures Android client connects to the right Cloud Run service and Play Console package identity.
- **Required Action:** Update stale docs after release; no code change needed for URL/version.
- **Blocks Release:** **NO**

### AND-02: Android Build & Unit Test Verification
- **Status:** `PASS`
- **Evidence:**
  - `compile_applet`: `Build succeeded - the applet is compiled`.
  - `gradle :app:testDebugUnitTest`: `BUILD SUCCESSFUL` — **312 / 312 passed** (`0 failed, 0 errors, 0 skipped` verified from JUnit XML reports in `app/build/test-results/testDebugUnitTest/`).
  - Retrofit-to-FastAPI compatibility check: **146 / 146 routes matched**.
- **Severity:** `P0`
- **Business Impact:** Confirms debug compilation and existing Kotlin unit tests are green.
- **Required Action:** Run `:app:bundleRelease` and `:app:assembleRelease` once signing keystore is supplied in the secure release build environment.
- **Blocks Release:** **NO** (debug build/tests passed; release signing tracked under AND-04)

### AND-03: Android LIVE Razorpay Checkout Client Missing
- **Status:** `FAIL`
- **Evidence:**
  - `app/build.gradle.kts:86`: `buildConfigField("String", "RAZORPAY_KEY_ID", "\"\"")`.
  - `app/build.gradle.kts:298-356`: No `com.razorpay:checkout` dependency declared.
  - `app/src/main/java/com/example/data/BackendClient.kt`: Contains zero Retrofit declarations for `POST api/v1/payments/create-order` or `POST api/v1/payments/verify`.
  - `app/src/main/java/com/example/data/RoamingRepository.kt:1633,1637-1652`: `const val RAZORPAY_KEY_ID = ""` and `verifyPaymentGateway()` explicitly returns `isVerified = false` with message `"Client-side instant confirmation is disabled ($mode). Use Direct UPI (wanve.akash.63-2@okhdfcbank) + Admin/server verification."`
  - Android payment UI (`DirectUpiPaymentDialog.kt`, `MembershipPlansScreen.kt`, `BookingsScreen.kt`) invokes Direct UPI endpoints only.
- **Severity:** `P0`
- **Business Impact:** Although the FastAPI backend is hardened for LIVE Razorpay, mobile users on Android 2.5.0 **cannot initiate or complete a Razorpay payment** — only Direct UPI checkout is available in the app.
- **Required Action:** Either (A) implement Razorpay Checkout SDK integration + `create-order` / `verify` Retrofit flow on Android before coordinated release, OR (B) explicitly approve launching Android 2.5.0 with Direct UPI as the sole in-app checkout while keeping backend Razorpay endpoints ready for web/future Android `2.5.1`.
- **Blocks Release:** **YES** (for stated "LIVE Razorpay" coordinated release objective)

### AND-04: Release Signing Keystore Unavailable & Upload Certificate Conflict
- **Status:** `FAIL` / `BLOCKED`
- **Evidence:**
  - `app/build.gradle.kts:156-191`: Release signing expects `app/key.properties` or `RELEASE_STORE_FILE` (`/app/applet/roamingiq-production.jks`) with alias `upload` and `RELEASE_STORE_PASSWORD` / `RELEASE_KEY_PASSWORD`.
  - Workspace inspection: `app/key.properties` does not exist (`DEBUG: key.properties not found`), `roamingiq-production.jks` does not exist, and `RELEASE_STORE_PASSWORD` is `MISSING` in OS env and `.env`. Release AAB/APK generation cannot be signed in this workspace.
  - **Two conflicting signing certificates exist in repo artifacts:**
    1. `upload_certificate.pem` (matches `PRODUCTION_RELEASE_STRATEGY.md` & `my-upload-key.jks.enc`, alias `roamingiq_prod`, originally documented for `com.roamingiq.app.v2`):
       - SHA-256: `F7:D9:67:CA:2B:1F:3B:91:FD:9F:88:96:52:C2:53:2F:45:96:4C:FC:0B:D1:99:6D:CF:D8:10:97:C3:6E:37:47`
       - SHA-1: `7F:53:39:FB:D9:A0:5E:82:BA:B6:76:03:EA:A6:94:1F:2D:5F:DA:E7`
    2. `verify_production_signing.py:6-11` (configured for `com.roamingiq.app.next`, `roamingiq-production.jks`, alias `upload`):
       - Expected SHA-256: `D3:63:23:17:3D:21:D3:15:B5:45:E7:58:3D:56:EC:7E:57:CD:6F:B8:F9:83:0A:47:E2:82:55:82:7F:A4:CE:0D`
  - Actual Google Play Console registered upload key fingerprint for `com.roamingiq.app.next` is **UNVERIFIED**.
- **Severity:** `P0`
- **Business Impact:** Uploading an AAB signed with the wrong keystore will be rejected by Google Play Console (or lock the app into an incompatible signing lineage if unpublished).
- **Required Action:** Verify the exact upload key SHA-256 registered in Google Play Console for `com.roamingiq.app.next`, supply the matching keystore + credentials securely in the CI/local release environment, build `:app:bundleRelease`, and verify the signed AAB via `jarsigner -verify` / `apksigner verify --print-certs`.
- **Blocks Release:** **YES**

### AND-05: Firebase `google-services.json` Configuration for `com.roamingiq.app.next`
- **Status:** `FAIL`
- **Evidence:**
  - Inspected `app/google-services.json` (project `gen-lang-client-0216358619`, project number `824410808428`):
    - Entry for `com.roamingiq.app.next` contains `mobilesdk_app_id = "1:824410808428:android:a1b2c3d4e5f60718dcb849"` — the hex segment `a1b2c3d4e5f60718` is a sequential placeholder pattern rather than a Firebase Console-issued app ID.
    - `oauth_client` for `com.roamingiq.app.next` contains only `client_type: 3` (Web client) and **zero** `client_type: 1` (Android SHA-1 OAuth client).
  - `app/src/main/java/com/example/data/FirestoreRepository.kt:28-36` initializes `FirebaseAuth.getInstance()`, and `RoamingRepository.kt:2779,2831` checks `FirestoreRepository.isFirebaseAuthConfigured`.
- **Severity:** `P0`
- **Business Impact:** Firebase Authentication (including Google Sign-In / App Verification / Play Integrity) and future FCM registration can fail on production devices for `com.roamingiq.app.next` if the app ID and SHA-1/SHA-256 certificates are not genuinely registered in Firebase Console.
- **Required Action:** Register `com.roamingiq.app.next` in Firebase Console (`gen-lang-client-0216358619`) with the authoritative Play App Signing + Upload SHA-1 and SHA-256 fingerprints, download the official `google-services.json`, and verify `mobilesdk_app_id` and `oauth_client` (`client_type: 1`).
- **Blocks Release:** **YES**

### AND-06: Google Maps API Key Availability & Restrictions
- **Status:** `UNVERIFIED` / `FAIL` (Empty in Workspace Build)
- **Evidence:**
  - `app/build.gradle.kts:87-100`: Reads `GOOGLE_MAPS_API_KEY` from Gradle project property or `System.getenv("GOOGLE_MAPS_API_KEY")` and injects it into `BuildConfig.GOOGLE_MAPS_API_KEY` and `AndroidManifest.xml` (`com.google.android.geo.API_KEY`).
  - `app/build.gradle.kts:257`: `GOOGLE_MAPS_API_KEY` is listed in `secrets.ignoreList` (so it is NOT loaded from `.env`).
  - Both OS environment and workspace `.env` report `GOOGLE_MAPS_API_KEY = MISSING`.
  - GCP API key restrictions (Android app package `com.roamingiq.app.next` + release SHA-1 restriction) are `UNVERIFIED`.
- **Severity:** `P1`
- **Business Impact:** `MapScreen.kt` renders blank/grey Google Maps tiles in release builds if `GOOGLE_MAPS_API_KEY` is empty at compile time, or risks key abuse if unrestricted in GCP.
- **Required Action:** Inject a package+SHA-1 restricted `GOOGLE_MAPS_API_KEY` via CI/release Gradle property (`-PGOOGLE_MAPS_API_KEY=...`) when building the release AAB and verify map tile rendering on a physical device.
- **Blocks Release:** **YES** (for full Map feature; **NO** only if MapScreen is explicitly deferred)

### AND-07: FCM Push Notifications & Android 13+ `POST_NOTIFICATIONS` Permission Flow
- **Status:** `FAIL` (Not Implemented on Android Client — Safe to Launch Later)
- **Evidence:**
  - `app/build.gradle.kts:298-356`: No `firebase-messaging` dependency present.
  - `app/src/main/AndroidManifest.xml:1-84`: No `<uses-permission android:name="android.permission.POST_NOTIFICATIONS" />` and no `<service>` extending `FirebaseMessagingService`.
  - `app/src/main/java/com/example/data/RoamingRepository.kt:7795`: `registerFcmTokenWithBackend()` exists, but grep across `app/src/main/java/` confirms **0 callers** anywhere in `MainActivity.kt` or UI screens.
  - Note: In-app notifications (`NotificationsScreen.kt` -> `GET /api/v1/notifications/me`, mark-read, clear) ARE implemented and wired to backend.
- **Severity:** `P2`
- **Business Impact:** Users will see notifications inside `NotificationsScreen` when opening the app, but will not receive background OS push notifications until FCM is wired client-side.
- **Required Action:** Safe to defer to `2.5.1`; add `firebase-messaging`, `FirebaseMessagingService`, Android 13+ `POST_NOTIFICATIONS` runtime launcher, and call `registerFcmTokenWithBackend()` on login.
- **Blocks Release:** **NO** (safe post-launch feature)

### AND-08: Release Build Minification & Resource Shrinking Disabled
- **Status:** `FAIL` (Non-Blocking Hardening Gap)
- **Evidence:** `app/build.gradle.kts:204-205`: `isMinifyEnabled = false`, `isShrinkResources = false` in `buildTypes.release`.
- **Severity:** `P2`
- **Business Impact:** Larger AAB download size and unobfuscated bytecode in release build.
- **Required Action:** Enable R8 minification with Moshi/Retrofit/Compose ProGuard keep rules tested in a follow-up release (`2.5.1`).
- **Blocks Release:** **NO**
