# RoamingIQ 2.5.0 — Google Maps Release Status (DEFERRED)

**Owner-Confirmed Architecture Decision:** **Google Maps is planned for a future release and is REMOVED from the current direct APK release gate.**  
**Code & Guard Preservation:** All existing Google Maps Compose UI, SDK dependencies (`play-services-maps:19.0.0`, `maps-compose:6.2.1`), and `VerifyReleaseMapsApiKeyTask` remain preserved intact in the workspace.

---

## 1. Current Gate Classification

- **Release Gate Status:** **DEFERRED UNTIL MAPS IMPLEMENTATION** (no GCP Maps API key provisioning, no Play App Signing SHA-1 restriction, and no Maps tile verification required for the current direct APK release).

---

## 2. Unresolved Build-Gate Conflict Found During Read-Only Audit (`DIR-03`)

Inspection of `app/build.gradle.kts:408-419` confirms:

```kotlin
val verifyReleaseMapsApiKey by tasks.registering(VerifyReleaseMapsApiKeyTask::class) { ... }

tasks.matching {
  it.name in setOf("processReleaseMainManifest", "generateReleaseBuildConfig", "assembleRelease", "bundleRelease")
}.configureEach {
  dependsOn(verifyReleaseMapsApiKey)
}
```

- **Observed Impact:** Running `gradle :app:assembleRelease` without `-PGOOGLE_MAPS_API_KEY_RELEASE=AIza...` currently **fails closed (`exit 1`)** even though Google Maps API key provisioning is now deferred!
- **Required Non-Destructive Adjustment (Next Code Checkpoint — NOT modified in this read-only checkpoint):**
  - Preserve `VerifyReleaseMapsApiKeyTask` and all Maps code intact.
  - Gate its fail-fast enforcement behind an explicit flag (e.g., `-PENABLE_GOOGLE_MAPS_RELEASE=true` / `ENABLE_GOOGLE_MAPS_RELEASE=true`) so:
    1. Direct APK release builds (`gradle :app:assembleRelease`) succeed cleanly today without provisioning a Maps key.
    2. When the Maps feature is scheduled in a future release, enabling `ENABLE_GOOGLE_MAPS_RELEASE=true` immediately re-activates fail-fast blank-key protection with zero rewrite.

---

## 3. Future Activation Checklist (When Maps Is Scheduled)

When Google Maps is scheduled for a future direct-APK release:
1. Enable **Maps SDK for Android** in Google Cloud Console with billing active.
2. Create an Android-restricted API key bound to package **`com.roamingiq.app.next`** and the **SHA-1 fingerprint of your direct-APK release signing certificate** (`F7:D9:67:CA...` SHA-1 `7F:53:39:FB...` OR confirmed existing release key SHA-1).
3. Restrict the key to **Maps SDK for Android** only; never commit the key to Git.
4. Build with `-PENABLE_GOOGLE_MAPS_RELEASE=true -PGOOGLE_MAPS_API_KEY_RELEASE="$GOOGLE_MAPS_API_KEY_RELEASE"` and verify live vector tiles on a signed physical device.
