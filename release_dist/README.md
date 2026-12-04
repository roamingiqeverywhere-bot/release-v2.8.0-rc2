# RoamingIQ 2.5.0 Release Deliverables

All 5 verified deliverables are stored in `release_dist/`:

1. `RoamingIQ-2.5.0-DEBUG.apk` (`36,260,613` bytes) — SHA-256: `cc410a2e6c4d9b28ee7be39b7aceea7556dc9bcfc7b05f7d063fdff6c6a71cfd`
2. `RoamingIQ-2.5.0-SOURCE.zip` (`5,792,247` bytes, 298 files, zero secrets/keystores/caches/APKs) — SHA-256: `8496e602bb60a2df240d8c9f37344a0d22779ff25fbbc0244535f497d63f4f70`
3. `RoamingIQ-2.5.0-ACCEPTANCE-REPORT.md`
4. `RoamingIQ-2.5.0-SHA256SUMS.txt`
5. `RoamingIQ-2.5.0-ANDROID-TEST-CHECKLIST.md`

- **Package ID (`applicationId`)**: `com.roamingiq.app.next` (installs separately alongside `com.roamingiq.app.v3`)
- **Version**: `2.5.0` (`versionCode = 4`)
- **SDK**: `minSdkVersion = 24`, `targetSdkVersion = 36`, `compileSdkVersion = 36`
- **Signature**: Verified APK Signature Scheme v2 (`CN=Android Debug, O=Android, C=US`, SHA-256 `61ecdb150b2786e0239d26d60d84c49e2e52494727637156298afe6533752ffa`)
- **Verified Production Backend URL**: `https://roamingiq-backend-824410808428.asia-south1.run.app`
- **Automated Android Tests**: 297 tests across 28 suites (`297` passed, `0` failed, `0` errors, `0` skipped), including `6/6` in `MessagingAndSupportRepairTest` and `24/24` in `RoamingIQ250FrontendAcceptanceTest`.
- **Automated Backend Tests (Isolated Local SQLite)**: 140 tests (`139` passed, `1` skipped, `0` failed, `0` errors), including `6/6` in `test_messaging_and_support_repair.py`. Backend source fixes are staged locally and NOT deployed to production Cloud Run.
