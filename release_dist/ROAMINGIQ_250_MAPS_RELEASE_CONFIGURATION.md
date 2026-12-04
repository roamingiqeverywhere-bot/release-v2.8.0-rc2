# RoamingIQ 2.5.0 — Phase 1 Google Maps Release Configuration Report

**Date:** 2026-11-22  
**Blocker Covered:** `BLK-08` (Google Maps Android API Key Release Configuration & Blank-Key Guard)  
**Target Android Application ID:** `com.roamingiq.app.next`  
**Target Build System:** Gradle 9.3.1 Kotlin DSL (`app/build.gradle.kts`, `AndroidManifest.xml`, `MapScreen.kt`)  
**API Keys Committed to Source Control:** **NONE (0)**

---

## 1. Blocker Status Summary

| Check ID | Scope | Pre-Phase-1 Status | Current Phase-1 Status | Blocks Release? |
|---|---|---|---|---|
| **MAP-P1-01** | Injection path audit (`BuildConfig` + `AndroidManifest.xml` + `MapScreen.kt`) | Audited | `PASS` | No |
| **MAP-P1-02** | Separate debug vs. release key resolution (`GOOGLE_MAPS_API_KEY_DEBUG` / `GOOGLE_MAPS_API_KEY_RELEASE` / `GOOGLE_MAPS_API_KEY`) | `FAIL` (shared single key) | `PASS` (Remediated in `app/build.gradle.kts`) | No |
| **MAP-P1-03** | Fail-fast release guard preventing blank/placeholder/malformed keys from silently shipping | `FAIL` (blank key silently shipped) | `PASS` (Remediated & Verified via `verifyReleaseMapsApiKey`) | No |
| **MAP-P1-04** | External restricted production key availability & GCP package/SHA-1 restriction verification | `BLOCKED` | `BLOCKED` (Key unavailable in container; GCP Console access unavailable) | **YES** |
| **OVERALL (`BLK-08`)** | **Google Maps Release Configuration** | **`FAIL`** | **Build Guard: `PASS` / External Key & GCP Restriction: `BLOCKED`** | **YES** (until key supplied externally) |

---

## 2. Direct Evidence

### 2.1 Where `GOOGLE_MAPS_API_KEY` Is Injected & Consumed
1. **`app/build.gradle.kts` (Updated in Phase 1):**
   - Top-level helpers `sanitizeMapsApiKey(...)` and `resolveExternalMapsKey(...)` resolve keys exclusively from external Gradle properties (`-P...`) or OS environment variables (`System.getenv(...)`), rejecting URLs, whitespace/control characters, quotes/backslashes, and placeholder tokens (`YOUR_`, `PLACEHOLDER`, `REPLACE_ME`, `CHANGEME`, `DEFAULT_VALUE`, `DUMMY`, `TODO`, `MOCK_`).
   - **Debug build (`buildTypes.debug`):** Resolves `GOOGLE_MAPS_API_KEY_DEBUG` -> fallback `GOOGLE_MAPS_API_KEY` -> `""` (empty permitted in debug/CI so `compile_applet` and `:app:testDebugUnitTest` including `EnvironmentSeparationAndPreviewParityTest:325` pass cleanly).
   - **Release build (`buildTypes.release`):** Resolves `GOOGLE_MAPS_API_KEY_RELEASE` -> fallback `GOOGLE_MAPS_API_KEY` -> `""`. Injects into BOTH `BuildConfig.GOOGLE_MAPS_API_KEY` and `manifestPlaceholders["GOOGLE_MAPS_API_KEY"]`. (`signingConfigs` and `signingConfig` assignments were left 100% untouched.)
   - **Secrets Gradle Plugin (`secrets.ignoreList`):** Lists `"GOOGLE_MAPS_API_KEY"`, `"GOOGLE_MAPS_API_KEY_DEBUG"`, and `"GOOGLE_MAPS_API_KEY_RELEASE"` so the plugin does not collide with build-type injection.
   - **`.env.example`:** Documents empty placeholders `GOOGLE_MAPS_API_KEY=` and `GOOGLE_MAPS_API_KEY_RELEASE=` with zero real secrets.
2. **`app/src/main/AndroidManifest.xml:45-47`:**
   ```xml
   <meta-data
       android:name="com.google.android.geo.API_KEY"
       android:value="${GOOGLE_MAPS_API_KEY}" />
   ```
3. **`app/src/main/java/com/example/ui/screens/MapScreen.kt:139-140,231-238,283`:**
   - Reads `BuildConfig.GOOGLE_MAPS_API_KEY` to display readiness indicator (`"Google Maps SDK Ready"` vs red `"Google Maps API Key Not Configured"`) and renders `GoogleMap(...)` using the Manifest meta-data key.
   - Also provides external Google Maps Directions fallback (`google.navigation:q=...` / browser fallback).

### 2.2 Verification That Blank-Key Release Builds Can No Longer Silently Ship
Registered Gradle Configuration Cache-safe task `VerifyReleaseMapsApiKeyTask` (`:app:verifyReleaseMapsApiKey`), bound via `dependsOn` to `processReleaseMainManifest`, `generateReleaseBuildConfig`, `assembleRelease`, and `bundleRelease`. Notice the task only accepts primitive `@Input` properties (`apiKeyValidFormat: Boolean`, `apiKeyLength: Int`), so the raw API key string is never serialized into Gradle's configuration cache on disk.

- **Test 1 — Blank Release Key (`gradle :app:verifyReleaseMapsApiKey --console=plain`):**
  - Observed exit code: `1` (`BUILD FAILED`)
  - Observed error message:
    `RELEASE BLOCKED: Missing or invalid Google Maps API key for release build. Blank-key release builds are not permitted. Supply an externally managed Google Maps Android API key restricted to package 'com.roamingiq.app.next' and production Upload + Play App Signing SHA-1 fingerprints via -PGOOGLE_MAPS_API_KEY_RELEASE=<key> (or GOOGLE_MAPS_API_KEY_RELEASE / GOOGLE_MAPS_API_KEY env var). Do NOT commit API keys to source control.`
  - Gradle Configuration Cache status: `Configuration cache entry stored.` (`0` warnings/problems).
- **Test 2 — Externally Supplied Valid-Format Key (`gradle :app:verifyReleaseMapsApiKey -PGOOGLE_MAPS_API_KEY_RELEASE=<synthetic_39_char_AIza_format_test> --console=plain`):**
  - Observed output: `VERIFIED: External release Google Maps API key format present (length=39).`
  - Observed status: `BUILD SUCCESSFUL in 1s`, `Configuration cache entry stored.` (`0` warnings/problems).
- **Test 3 — Debug Unit Test & Build Regression:**
  - `gradle :app:testDebugUnitTest --console=plain`: `312/312` passed (`0` failures, `0` errors), including `EnvironmentSeparationAndPreviewParityTest` line 325.

### 2.3 Availability & GCP Restriction Check
- Current container environment: `GOOGLE_MAPS_API_KEY=UNSET`, `GOOGLE_MAPS_API_KEY_RELEASE=UNSET`, `.env` not present.
- Google Cloud Console API restriction inspection (`gcloud` unavailable in container): **`BLOCKED` / `UNVERIFIED`**. Cannot verify from inside the container whether an existing GCP API key is restricted to `com.roamingiq.app.next` and the production Upload + Play App Signing SHA-1 fingerprints.

---

## 3. Exact Remaining Owner Action (Secure External Key Provisioning)

1. **Resolve Signing Identity First (`BLK-03`):** Obtain the confirmed **Upload Key SHA-1** and **Play App Signing SHA-1** for `com.roamingiq.app.next`.
2. **Create / Verify Restricted Android Maps API Key in Google Cloud Console (`gen-lang-client-0216358619`):**
   - Navigate to **APIs & Services -> Credentials -> Create Credentials -> API key** (or inspect existing Android Maps key).
   - Set **Application restrictions** -> **Android apps**:
     - Package name: `com.roamingiq.app.next` + **Play App Signing SHA-1**
     - Package name: `com.roamingiq.app.next` + **Upload Key SHA-1**
   - Set **API restrictions** -> **Restrict key** -> **`Maps SDK for Android`** ONLY (do not leave unrestricted).
   - *(Recommended)* Create a separate debug key restricted to `com.roamingiq.app.next` + Debug SHA-1 (`D7:C0:3B:FA:FF:C0:25:D1:DD:FD:A6:A6:FA:9F:7D:5A:21:EE:78:F7`) for QA builds.
3. **Supply Key Externally at Release Build Time (Never Commit to Git):**
   - In AI Studio **Secrets panel** or secure release CI/CD secrets, configure `GOOGLE_MAPS_API_KEY_RELEASE` (or pass `-PGOOGLE_MAPS_API_KEY_RELEASE=<key>` on the release build CLI):
     ```bash
     export GOOGLE_MAPS_API_KEY_RELEASE="<restricted_android_maps_key>"
     gradle :app:bundleRelease --console=plain
     ```
4. **Verify on Physical Device / Internal Test Track:**
   - Open `MapScreen` on a release build installed from Play Internal Testing and confirm `"Google Maps SDK Ready"` displays in teal and vector map tiles render cleanly with destination pins.

---

## 4. Release Gate Impact

- **Blocks Release:** **YES** (`P1` blocker `BLK-08`) until the owner supplies the externally restricted Google Maps Android API key during the release AAB build. The Gradle fail-fast guard (`verifyReleaseMapsApiKey`) now enforces this gate automatically.
