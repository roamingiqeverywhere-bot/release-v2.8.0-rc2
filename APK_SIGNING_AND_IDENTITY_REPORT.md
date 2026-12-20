# RoamingIQ — APK Package ID and Certificate SHA-256 Report

**Date:** December 21, 2026  

---

## 1. Application Identity (`AndroidManifest.xml` & `build.gradle.kts`)

- **Android application ID (`applicationId`):** `com.roamingiq.app.next` (installed-app identity)
- **Kotlin/Android resource namespace (`namespace`):** `com.example` (matches the current source package tree; intentionally unchanged)
- **Version Name:** `2.8.2`
- **Version Code:** `274`
- **Min SDK:** `24` (Android 7.0)
- **Target / Compile SDK:** `36` (Android 16)
- **App Name (`res/values/strings.xml`):** `RoamingIQ`

---

## 2. Certificate Fingerprints & Verification

### Production Release Certificate (Authoritative)
- **Keystore:** `~/roamingiq-signing/roamingiq-production-v2.jks`
- **Alias:** `roamingiq_prod_v2`
- **SHA-256 Digest:** `7896963cc2095b4cbd5dfc4e10d9a6289927e6afee0913f662ddbd301d9a882e`
- **SHA-1 Digest:** *(Registered in Google Play Console / Firebase project)*

### Ephemeral Container Build Certificate (Development / QA)
- **Keystore:** `debug.keystore`
- **Alias:** `androiddebugkey`
- **SHA-256 Digest:** `61ecdb150b2786e0239d26d60d84c49e2e52494727637156298afe6533752ffa`
- **SHA-1 Digest:** `d7c03bfaffc025d1ddfda6a6fa9f7d5a21ee78f7`

---

## 3. Deliverable APKs in `apk_downloads/`

1. **`apk_downloads/RoamingIQ-latest.apk`** — Latest compatible release target (`com.roamingiq.app.next`, v2.8.2, code 274; rebuild pending).
2. **`apk_downloads/RoamingIQ-2.8.0-release.apk`** — Previous production deliverable (`com.roamingiq.app.next`, v2.7.1; superseded).
3. **`apk_downloads/RoamingIQ-2.7.1-release-unsigned.apk`** — Unsigned release build ready for Cloud Shell signing with `roamingiq-production-v2.jks`.
