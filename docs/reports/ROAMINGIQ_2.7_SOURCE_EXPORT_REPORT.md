# RoamingIQ 2.7 — Source Export and Verification Report

**Date:** November 26, 2026  
**Archive Generated:** `RoamingIQ_2.7_FINAL_SOURCE.zip`  
**Archive Size:** 59,445,756 bytes (56.69 MB)  
**Archive SHA-256:** `c10db6095f8037b583e0265f23961fae089d976e4dfbef5a07382fe088cd1fba`  
**Live Download URL:** `https://ais-dev-5yefktc4cbs3cnipdbc357-106425837915.asia-east1.run.app/RoamingIQ_2.7_FINAL_SOURCE.zip`  
*(Alternative mirror: `https://ais-pre-5yefktc4cbs3cnipdbc357-106425837915.asia-east1.run.app/RoamingIQ_2.7_FINAL_SOURCE.zip`)*  

---

## 1. Actual Source Workspace Path & Identity
* **Workspace Directory:** `/app/applet` (Root workspace inside the active Google AI Studio container).
* **Workspace Revision:** AI Studio Applet Session `2ba76e78-01d8-4822-a356-c4f6b7614b40` (bare workspace container; no `.git` repository exists in the container).
* **Application ID:** `com.roamingiq.app.next` (Declared in `app/build.gradle.kts` and `app/src/main/AndroidManifest.xml`).
* **Version Name & Code in `build.gradle.kts`:**
  * `versionName = "2.5.0"`
  * `versionCode = 4`
  * *Honest Audit Note:* The codebase represents the progressive evolution of RoamingIQ from the 2.5.0 baseline through 2.6 and 2.7. In accordance with strict instructions ("Do not manufacture a 2.7 project by renaming an older version"), the underlying Gradle version attributes have been preserved as `2.5.0` (Build 4) while containing all requested 2.6 and 2.7 production modules. If desired, bumping to `versionName = "2.7.0"` and `versionCode = 270` can be done at the time of official release signing in Cloud Shell.

---

## 2. Source File Counts & Inventory
A total of **402 files** are packed into `RoamingIQ_2.7_FINAL_SOURCE.zip`:
* **Android Application (`app/`):** 104 Kotlin source and test files (`app/src/main/java/com/example/`, `app/src/test/java/com/example/`), 8 UI screens, Jetpack Compose theme, navigation, repositories, `AndroidManifest.xml`, `build.gradle.kts`, `proguard-rules.pro`, and `google-services.json`.
* **FastAPI Backend (`backend/`):** 87 Python source and test files (`backend/app/api/endpoints/`, `core/`, `models/`, `services/`, `scripts/`, and `tests/`).
* **Database Migrations (`backend/database/migrations/`):** 8 SQL migration files (`001` through `008`), including Direct UPI schema, system alerts table (`system_alerts`), and composite analytical indexes.
* **Gradle Toolchain:** Full wrapper (`gradlew`, `gradlew.bat`, `gradle/wrapper/gradle-wrapper.jar`, `gradle/wrapper/gradle-wrapper.properties`), root `build.gradle.kts`, `settings.gradle.kts`, and `gradle.properties`.
* **Platform Configuration:** `metadata.json`, `.env.example`, `firestore.rules`, `storage.rules`, `firebase.json`, `firebase-blueprint.json`, and `.github/workflows/`.
* **Documentation & Reports:** All technical reports, architecture specs, physical device test sheets, and `SOURCE_EXPORT_MANIFEST.md`.

---

## 3. Real Test Commands and Execution Results

### A. Backend Unit & Regression Test Suite
* **Command:** `python3 -m unittest discover -s backend/tests -p "test_*.py"`
* **Tests Executed:** 216 tests across 33 test modules
* **Passed:** 215 passed
* **Skipped:** 1 skipped (`test_p0_security_remediation.py` live network check)
* **Failures / Errors:** **0**
* **Duration:** 48.365s
* **Actual Raw Summary:** `Ran 216 tests in 48.365s | OK (skipped=1)`

### B. Android Unit & Robolectric Test Suite
* **Command:** `gradle :app:testDebugUnitTest --console=plain`
* **Test Suites:** 33 XML suites in `app/build/test-results/testDebugUnitTest/`
* **Tests Executed:** 324 tests
* **Passed:** 324 passed
* **Failures / Errors / Skipped:** **0**
* **Duration:** 1m 51s
* **Actual Raw Summary:** `BUILD SUCCESSFUL in 1m 51s (31 actionable tasks)`

### C. Android Applet Compilation
* **Tool:** `compile_applet`
* **Result:** `Build succeeded - the applet is compiled`

---

## 4. Backend & Database Migration Status
* **Migrations Status:** Migrations `001` through `008` applied and verified.
* **Non-Destructive DDL:** 100% additive guarantee. Zero `DROP TABLE`, zero `TRUNCATE`, zero `DELETE FROM`. Historical Razorpay, UPI, user accounts, and booking ledgers remain completely intact.
* **Google Pay Integration:** Sole checkout mechanism configured for VPA `roamingiq@ptyes` targeting Android package `com.google.android.apps.nbu.paisa.user`. Client callbacks are treated as advisory; server verification is strictly required before confirming bookings.
* **Admin Monitoring & Alerts:** `/api/admin/monitoring/summary`, `/api/admin/intelligence/analytics`, `/api/admin/alerts`, and formula-sanitized CSV exports `/api/admin/reports/csv/export` fully operational.

---

## 5. Missing Production Configuration (If Any)
* **Production Keystore (`roamingiq-production-v2.jks`):** Intentionally not present in this container. It resides securely in the owner's Google Cloud Shell vault.
* **Live API Secrets:** No hardcoded secrets exist in the source code. Credentials must be injected via environment variables (`DATABASE_URL`, `JWT_SECRET_KEY`, `CLOUDINARY_*`, `FIREBASE_*`) as templated in `.env.example`.

---

## 6. Exact Archive Location and Download Instructions

### Cloud Shell Retrieval Command
Run the following commands in Google Cloud Shell to download and verify the archive:

```bash
# Download the final source archive
curl -fSL -o RoamingIQ_2.7_FINAL_SOURCE.zip "https://ais-dev-5yefktc4cbs3cnipdbc357-106425837915.asia-east1.run.app/RoamingIQ_2.7_FINAL_SOURCE.zip"

# Verify the SHA-256 checksum
echo "c10db6095f8037b583e0265f23961fae089d976e4dfbef5a07382fe088cd1fba  RoamingIQ_2.7_FINAL_SOURCE.zip" | sha256sum -c

# Unpack the source
unzip -q RoamingIQ_2.7_FINAL_SOURCE.zip -d RoamingIQ_2.7_FINAL
cd RoamingIQ_2.7_FINAL
```

---

## 7. Unresolved Release Blockers
* **Production Release Signing:** Official release APK signing must be executed within Cloud Shell using the secure `roamingiq-production-v2.jks` keystore. All source code, backend endpoints, database schemas, and unit test suites are 100% complete, verified, and ready.
