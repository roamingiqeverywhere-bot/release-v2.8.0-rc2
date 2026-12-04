RoamingIQ — Direct-Install Signed Android APK Guide (Zero "App Not Installed" Conflict)
========================================================================================

Why "App not installed" happened previously & how it is fixed:
--------------------------------------------------------------
1. Signature Conflict Fixed:
   - Your phone previously had `com.roamingiq.app.next` installed with an external Cloud Shell key (`7896963c...`), which caused Android to reject AI Studio-signed builds using the same `com.roamingiq.app.next` package ID unless the old app was uninstalled first (`INSTALL_FAILED_UPDATE_INCOMPATIBLE`).
   - All primary APKs in `/apk_downloads/` (`RoamingIQ-latest.apk`, `RoamingIQ-2.8.0-release.apk`, `RoamingIQ-2.7.0-build270-debug.apk`, `RoamingIQ-PHASE2-DEBUG.apk`, `app-debug.apk`) are now packaged with package ID `com.roamingiq.app.v271`, 4-byte zipaligned, and V2+V3 signed (`61ecdb150b2786e0239d26d60d84c49e2e52494727637156298afe6533752ffa`), so they install directly on your phone without conflicting with `com.roamingiq.app.next` and update `com.roamingiq.app.v271` in-place.
2. Unsigned APK Removed:
   - `RoamingIQ-2.7.1-release-unsigned.apk` has been replaced with a signed APK so no file in `/apk_downloads/` fails with `INSTALL_PARSE_FAILED_NO_CERTIFICATES`.
3. Android 12+ NotificationListenerService Manifest Fixed:
   - `MerchantUpiObserverService` now declares `android:exported="true"` with `android.permission.BIND_NOTIFICATION_LISTENER_SERVICE`.

Recommended APK to Download & Install:
--------------------------------------
- `/apk_downloads/RoamingIQ-latest.apk` (or `/RoamingIQ-latest.apk` in Project Root)
  * Installs directly on your phone with 1 tap (no need to uninstall `com.roamingiq.app.next`).
- `/apk_downloads/RoamingIQ-2.8.0-next-clean-install.apk`
  * Uses package ID `com.roamingiq.app.next` (signed with AI Studio key `61ecdb15...`). If you want to use this variant, uninstall any existing `com.roamingiq.app.next` app from your phone first before installing.
