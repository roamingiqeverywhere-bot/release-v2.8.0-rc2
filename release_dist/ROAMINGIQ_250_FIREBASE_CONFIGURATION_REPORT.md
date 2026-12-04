# RoamingIQ 2.5.0 — Phase 1 Firebase Configuration Report

**Date:** 2026-11-22  
**Blocker Covered:** `BLK-04` (Firebase Android App Registration & Authentic `google-services.json`)  
**Target Android Application ID:** `com.roamingiq.app.next`  
**Target Firebase Project:** `gen-lang-client-0216358619` (Project Number: `824410808428`)  
**Named Cloud Firestore Database:** `ai-studio-android-remixroa-2ba76e78-01d8-4822-a356-c4f6b7614b40`  

---

## 1. Blocker Status Summary

| Check ID | Scope | Status | Blocks Release? |
|---|---|---|---|
| **FB-P1-01** | Firebase project identity & named Firestore database config consistency | `PASS` | No |
| **FB-P1-02** | Authenticity of `com.roamingiq.app.next` entry in `app/google-services.json` | `FAIL` | **YES** |
| **FB-P1-03** | Android SHA-1 OAuth client (`client_type: 1`) & Upload/Play App Signing fingerprints | `FAIL` | **YES** |
| **FB-P1-04** | Live Firebase Console registration verification (`firebase projects:list`) | `BLOCKED` | **YES** |
| **OVERALL (`BLK-04`)** | **Authentic Firebase Configuration for `com.roamingiq.app.next`** | **`FAIL` / `BLOCKED`** | **YES** |

---

## 2. Direct Evidence

### 2.1 Inspection of `app/google-services.json` (158 lines)
- **Project Info (`lines 2-6`):**
  - `project_id`: `gen-lang-client-0216358619`
  - `project_number`: `824410808428`
  - `storage_bucket`: `gen-lang-client-0216358619.firebasestorage.app`
- **Registered Android Client Entries Observed:**

| # | `package_name` | `mobilesdk_app_id` | Android OAuth (`client_type: 1`) | SHA-1 `certificate_hash` Entries | Assessment |
|---|---|---|---|---|---|
| 1 | `com.example.roamingiq` | `1:824410808428:android:51dff57562c78f20dcb849` | `1` | `da39a3ee5e6b4b0d3255bfef95601890afd80709` *(SHA-1 of empty string)* | Legacy dev entry |
| 2 | `com.roamingiq.app.v2` | `1:824410808428:android:e12bae3990f91c66dcb849` | `2` | `7f5339fbd9a05e82bab67603eaa6941f2d5fdae7` *(matches `upload_certificate.pem` `F7:D9...`)*<br>`d7c03bfaffc025d1ddfda6a6fa9f7d5a21ee78f7` *(matches `debug.keystore`)* | Authentic Console entry for legacy v2 package |
| 3 | **`com.roamingiq.app.next`** | **`1:824410808428:android:a1b2c3d4e5f60718dcb849`** | **`0` (MISSING)** | **NONE (`[]`)** *(only Web OAuth `client_type: 3` present)* | **`FAIL` — Synthetic placeholder `a1b2c3d4e5f60718` + missing SHA-1 OAuth clients** |
| 4 | `com.roamingiq.app.v2.ihlooy` | `1:824410808428:android:0c8880d0cb42d937dcb849` | `1` | `d7c03bfaffc025d1ddfda6a6fa9f7d5a21ee78f7` *(matches `debug.keystore`)* | Legacy remix entry |

### 2.2 Cross-Check of Android Firebase Runtime Dependencies
- `app/src/main/res/values/firebase_applet_config.xml`:
  - `firestore_database_id` = `ai-studio-android-remixroa-2ba76e78-01d8-4822-a356-c4f6b7614b40` (matches `.env.example` and `FirestoreRepository.kt:20`).
- `app/src/main/java/com/example/data/FirestoreRepository.kt`:
  - Uses `FirebaseAuth.getInstance()` (`createUserWithEmailAndPassword`, `signInWithEmailAndPassword`) and `FirebaseFirestore.getInstance(dbId)` strictly against the named database.
  - `RoamingRepository.kt:2770-2832` exchanges Firebase ID tokens with backend `POST /api/v1/auth/firebase/exchange`.
- **Why this blocks release:** A synthetic `mobilesdk_app_id` (`a1b2c3d4e5f60718dcb849`) not registered in Firebase Console and missing SHA-1/SHA-256 fingerprints breaks Android app-identity verification (Play Integrity, reCAPTCHA/SafetyNet phone/auth attestation, OAuth client binding, and Firebase Analytics/Crashlytics/FCM attribution) for `com.roamingiq.app.next` on production devices.

### 2.3 Live Firebase Console Access Check
- Command executed: `firebase projects:list` (read-only)
- Observed output:
  - `No OAuth tokens found`
  - `HTTP Error: 403, Firebase Management API has not been used in project 106425837915 before or it is disabled.`
- **Conclusion:** This container cannot authenticate to Firebase Console for project `gen-lang-client-0216358619`. Per Strict Safety Rule #5, **no synthetic or hand-edited replacement `app/google-services.json` was generated**, and no existing Firebase users, Firestore records, Storage buckets, rules, or project settings were touched.

---

## 3. Exact Remaining Owner Action (Firebase Console Runbook)

> **Data Preservation Guarantee:** Registering an Android app and adding SHA fingerprints in Firebase Project Settings is strictly additive. It does **NOT** alter or delete existing Firebase Authentication users, Cloud Firestore documents (`ai-studio-android-remixroa-2ba76e78-01d8-4822-a356-c4f6b7614b40`), Cloud Storage data, or `firestore.rules`.

1. **Resolve Signing Identity First (`BLK-03`):**
   - Complete the Play Console upload certificate check (`ROAMINGIQ_250_SIGNING_CERTIFICATE_RESOLUTION.md`) so you have BOTH:
     - **Upload Key Certificate** SHA-1 and SHA-256
     - **Play App Signing Key Certificate** SHA-1 and SHA-256 (from Google Play Console -> *Setup -> App signing*)
2. **Verify or Register `com.roamingiq.app.next` in Firebase Console:**
   - Open Firebase Console -> Project **`gen-lang-client-0216358619`** -> **Project Settings -> Your apps**.
   - Check whether an Android app with package name **`com.roamingiq.app.next`** already exists.
     - If it does **not** exist, click **Add app -> Android**, enter package name `com.roamingiq.app.next` (and app nickname `RoamingIQ Production`), and register it.
     - Do **not** delete existing apps (`com.roamingiq.app.v2`, etc.) if any legacy users still connect.
3. **Register Production & Debug Fingerprints on `com.roamingiq.app.next`:**
   - Under `com.roamingiq.app.next` -> **SHA certificate fingerprints**, add:
     1. Production **Play App Signing** SHA-1 and SHA-256
     2. Production **Upload Key** SHA-1 and SHA-256
     3. *(Optional for QA debug builds)* Workspace debug SHA-1 `D7:C0:3B:FA:FF:C0:25:D1:DD:FD:A6:A6:FA:9F:7D:5A:21:EE:78:F7` and SHA-256 `61:EC:DB:15:0B:27:86:E0:23:9D:26:D6:0D:84:C4:9E:2E:52:49:47:27:63:71:56:29:8A:FE:65:33:75:2F:FA`
4. **Download Authentic `google-services.json`:**
   - Download `google-services.json` directly from Firebase Console and replace `app/google-services.json`.
   - Do **not** edit `app/src/main/res/values/firebase_applet_config.xml` (preserve `firestore_database_id`).
5. **Verify the Downloaded File Before Commit:**
   - Confirm `project_info.project_id == "gen-lang-client-0216358619"`.
   - Confirm `com.roamingiq.app.next` has a Console-issued non-sequential `mobilesdk_app_id` (NOT `a1b2c3d4e5f60718dcb849`).
   - Confirm `com.roamingiq.app.next` contains `oauth_client` entries with `client_type: 1` matching the registered Upload and Play App Signing SHA-1 hashes.
   - Re-run `:app:testDebugUnitTest` and verify Firebase Authentication email/password sign-in + token exchange (`POST /api/v1/auth/firebase/exchange`) on a real build.

---

## 4. Release Gate Impact

- **Blocks Release:** **YES** (`P0` blocker `BLK-04`). Shipping a Play Store AAB with a synthetic `mobilesdk_app_id` and missing Android OAuth fingerprints risks production Firebase Auth and Play Integrity failures.
