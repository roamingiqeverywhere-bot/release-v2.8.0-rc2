# RoamingIQ 2.5.0 — Physical Android Device Test Checklist

> **Pre-Installation Note (Package Identity)**
> - This testing APK uses `applicationId = com.roamingiq.app.next` (`versionName = 2.5.0`, `versionCode = 4`).
> - It installs as a **separate application** alongside any previously installed `com.roamingiq.app.v3` build.
> - **Do not** uninstall, overwrite, or modify `com.roamingiq.app.v3`.
> - All cloud customer accounts, bookings, and sessions restore automatically from Firebase Auth (`gen-lang-client-0216358619`) and Neon PostgreSQL upon login.

---

## 1. Installation & Integrity Verification
- [ ] Verify APK SHA-256 against `release_dist/RoamingIQ-2.5.0-SHA256SUMS.txt` before installing.
- [ ] Install `RoamingIQ-2.5.0-DEBUG.apk` on a physical Android device (Android 7.0 / API 24 or newer).
- [ ] Confirm both `RoamingIQ` (`com.roamingiq.app.next`) and any existing `com.roamingiq.app.v3` install coexist without signature conflict.
- [ ] Launch app and confirm it connects to the verified production backend (`https://roamingiq-backend-824410808428.asia-south1.run.app`).

---

## 2. Production Mode & Auth Hygiene
- [ ] On the Customer Login screen, confirm **zero** Preview/Sandbox switcher chips appear.
- [ ] Confirm **zero** `"Explore Demo App"` button or demo account presets appear.
- [ ] On Admin Login and Operator Login screens, confirm neutral email placeholders (no hardcoded demo emails or passwords).

---

## 3. Customer Application End-to-End Flow
- [ ] **Registration**: Open Create Account and verify full sign-up fields render cleanly.
- [ ] **Login**: Sign in with an existing production customer account (Firebase Email/Password → `/api/v1/auth/firebase/exchange`) and verify session persists across app restart.
- [ ] **Home & Explore**: Confirm Home shows `"Destinations • Itineraries • Packages"` and the `"Launching Soon on RoamingIQ"` card; navigate smoothly between Home and Explore.
- [ ] **Destinations & Details**: Browse destination listings and open a Destination Detail screen (guide tabs, highlights).
- [ ] **Itineraries, Packages & Activities**: Browse curated itineraries, packages, and activities loaded from production APIs.
- [ ] **Custom Trip Planning & My Trips**: Open Customize My Trip, verify form flow, and open My Trips.
- [ ] **Profile**: Verify footer displays `RoamingIQ v2.5.0 (Build 4)` and avatar is **display-only** (tapping does **not** open a photo picker or upload dialog).
- [ ] **Membership & Subscriptions**: Open Membership Plans screen and verify plans load from `/api/v1/payments/memberships/plans`.
- [ ] **Direct Support Chat**: Open Direct Support Chat and verify it is **text-only** (no photo picker, attachment icon, or media upload controls).
- [ ] **Payments Guard**: Verify no simulated/instant payment confirmation button is presented as a real payment in Production mode.

---

## 4. Coming Soon Modules (Zero UGC Uploads)
- [ ] **Community**: Open Community tab/screen → verify explicit `COMING SOON` badge and zero post/photo upload controls.
- [ ] **Bus Bookings**: Open Buses → verify explicit `COMING SOON` badge and zero booking bypasses.
- [ ] **Stays & Hotels**: Open Stays → verify explicit `COMING SOON` badge and zero stay detail bypasses.

---

## 5. Admin & Operator Interfaces (Documented Backend Limitations)
- [ ] **Admin Login**: Open Admin Login screen and verify form renders cleanly. *(Note: Live production Neon `users` table currently has `0` provisioned `ADMIN` rows, so live sign-in will return `HTTP 401 Invalid credentials` without crashing until an active `ADMIN` account is provisioned in Neon.)*
- [ ] **Operator Registration & Login**: Open Operator Login / Registration screen and verify clean role flow. *(Note: Live production Neon `operators` table currently has `0` rows; unapproved/unprovisioned accounts will return `HTTP 401` cleanly.)*
- [ ] **Graceful 404 Handling**: Confirm screens touching currently unavailable backend endpoints (`/api/v1/packages/favorites`, `/api/v1/chat/direct/conversations`, `/api/v1/admin/platform-settings`, `/api/v1/admin/ai-governance`, `/api/v1/admin/monetization/summary`, branding routes) degrade gracefully without crashing.
