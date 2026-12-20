# RoamingIQ 2.0 — Production Release & Signing Strategy

> **Historical note (superseded):** This document describes the retired `com.roamingiq.app.v2` package and its earlier signing transition. The current production Android application ID is `com.roamingiq.app.next`. Do not use this historical document to configure or publish a current APK.

## 1. Executive Summary & Current Facts

| Parameter | Value |
|---|---|
| **Package Name** | `com.roamingiq.app.v2` |
| **Installed Beta Certificate (SHA-256)** | `7C502FB77196313A061041F3962C7953C6EDB9DFBEE06F520FEEEC8C9E296E4C` |
| **Candidate Permanent Certificate (SHA-256)** | `F7D967CA2B1F3B91FD9F889652C2532F45964CFC0BD1996DCFD81097C36E3747` |
| **Candidate Certificate SHA-1** | `7F:53:39:FB:D9:A0:5E:82:BA:B6:76:03:EA:A6:94:1F:2D:5F:DA:E7` |
| **Candidate Certificate Validity** | Until **March 21, 2054** (28 Years) |
| **Google Play Status** | App is in active pre-release development; **not yet published on Google Play**. |
| **Google Play App Signing** | Not yet active (will become active upon first Google Play track deployment). |
| **Original 7C502FB7 Private Key Status** | **Permanently Unrecoverable** from AI Studio environment. Excluded by `.gitignore` prior to container reset. |

---

## 2. Permanent Signing Strategy

To ensure RoamingIQ never suffers from signing key loss or signature divergence again:

1. **Candidate Key Established as Permanent Identity**:
   - Keystore: `my-upload-key.jks`
   - Alias: `roamingiq_prod`
   - Algorithm: 2048-bit RSA, SHA384withRSA
   - Certificate SHA-256: `F7D967CA2B1F3B91FD9F889652C2532F45964CFC0BD1996DCFD81097C36E3747`
   - Public PEM: `upload_certificate.pem`
2. **Persistent Base64 Backup in Project Root**:
   - `my-upload-key.jks.base64` is tracked in the repository and whitelisted in `.gitignore`.
   - Even when ephemeral build containers refresh, this file persists.
3. **Fail-Safe Gradle Configuration**:
   - `app/build.gradle.kts` automatically decodes `my-upload-key.jks.base64` if `my-upload-key.jks` is missing on disk.
   - If neither is found, Gradle **fails the build with a fatal exception**.
   - Automatic generation of random replacement keys is **strictly forbidden**.
4. **Google Play Future Alignment**:
   - When ready for Play Store launch, register `upload_certificate.pem` as the **Upload Key** in Google Play Console.
   - Google Play will then manage the production distribution key in Cloud HSM, decoupling user updates from local build environment changes.

---

## 3. Storage Category Audit: What Survives Reinstall vs. What Requires Migration

Before asking any beta user to migrate from the old build (`7C50...`) to the new build (`F7D9...`), we audited every data category:

| Data Category | Storage Engine | Cloud Synchronized? | Survives App Reinstall? | Action Required Before Beta Migration |
|---|---|---|---|---|
| **User Identity & Auth** | Firebase Authentication (Google Sign-In) | **YES** | **YES** | User simply signs in with the same Google account. |
| **Customer Profiles** | Cloud Firestore (`users/{userId}`) | **YES** | **YES** | Profile data (name, email, phone, bio, avatar) reloads upon login. |
| **Bus & Stay Bookings** | Cloud Firestore (`bookings/{bookingId}`) | **YES** | **YES** | `fetchBookingsFromFirestore` restores all confirmed bookings. |
| **Custom Trip Requests** | Cloud Firestore (`custom_requests/{id}`) & Backend SQLite | **YES** | **YES** | Synced to both Firestore and FastAPI research database. |
| **CMS Branding & Themes** | Cloud Firestore (`settings/branding`) & SharedPreferences | **YES** | **YES** | Published logos, colors, taglines sync down from Firestore on startup. |
| **Operator Profiles & Stays** | Cloud Firestore (`operators/{operatorId}`) | **YES** | **YES** | Operator listings, approvals, and payout records persist in cloud. |
| **Saved / Bookmarked Places** | In-Memory / Local Repository (`savedDestinationIds`) | **NO** | ⚠️ **LOST ON UNINSTALL** | Push bookmarks to Firestore `users/{userId}/bookmarks` before user uninstall. |
| **Direct UPI & UTR Records** | In-Memory `directUpiTransactions` | **PARTIAL** | ⚠️ **LOCAL LIST RESET** | Bookings marked `CONFIRMED` persist in Firestore, but raw unverified local UTR draft entries must be reconciled with admin prior to uninstall. |
| **Customer Support Chats** | In-Memory `supportConversations` | **NO** | ⚠️ **LOST ON UNINSTALL** | Critical support tickets must be noted or resolved before migration. |
| **Active Seat Holds** | In-Memory `seatHolds` (10-min TTL) | **NO** | ⚠️ **EXPIRES ANYWAY** | Inform users not to migrate during an active booking session. |

---

## 4. Migration Risks & Technical Constraints

1. **Android OS Signature Verification Enforcement (`INSTALL_FAILED_UPDATE_INCOMPATIBLE`)**:
   - Because Android enforces signature matching at the OS level:
     ```
     adb install -r RoamingIQ-F7D967CA.apk
     -> Failure [INSTALL_FAILED_UPDATE_INCOMPATIBLE: Package com.roamingiq.app.v2 signatures do not match previously installed version]
     ```
   - An in-place update without uninstall is **cryptographically impossible** on Android unless the original private key (`7C50...`) is provided or signed with an APK Signature Scheme v3 lineage.
2. **Data Loss Risk for Local-Only Features**:
   - Claiming that "reinstalling preserves all data" is false without qualification.
   - Users who authored local bookmarks or had pending, unverified UPI UTR drafts would lose those local pointers if not synced.
3. **Firebase Auth Token Invalidation**:
   - Uninstalling clears the app's internal sandbox `/data/data/com.roamingiq.app.v2/shared_prefs/`, removing cached OAuth tokens.
   - Users will be prompted to re-authenticate on their first launch of the new build.

---

## 5. Beta User Migration Plan

### Step 1: Pre-Migration Data Verification
1. Verify that all beta user bookings in the active beta have reached `CONFIRMED` status in Cloud Firestore (`bookings` collection).
2. For any user with a pending Direct UPI payment, reconcile the UTR in Admin Central CMS to ensure the booking record is committed to Firestore.
3. Verify that the user's Google Sign-In profile exists in Firestore collection `users`.

### Step 2: User Communication & In-App Notice
1. Send an announcement via the Community / Broadcast channel:
   > *"RoamingIQ is upgrading to the official Production Release Candidate (Build 33+). To transition to the permanent release track, please verify your current bookings under 'My Trips'. All confirmed bookings and profile data are securely synced to the cloud. You will need to perform a one-time clean install: uninstall the beta build, then install the new production APK."*

### Step 3: Migration Execution Sequence
1. User opens current beta app $\to$ Navigates to **My Trips** $\to$ Confirms all bookings display a reference number and "CONFIRMED" badge.
2. User uninstalls the old build (`com.roamingiq.app.v2`).
3. User installs the new production APK signed with permanent key `F7D967CA...`.
4. User logs in with the exact same Google account.
5. App fetches Firestore records: profile, bookings, and custom trip requests are instantly restored.

---

## 6. Pre-Release Verification Checklist

- [x] **Candidate Keystore Verified**: `F7D967CA2B1F3B91FD9F889652C2532F45964CFC0BD1996DCFD81097C36E3747` valid until 2054.
- [x] **Keystore Backup Created**: `my-upload-key.jks.base64` saved in project root and whitelisted in `.gitignore`.
- [x] **Public PEM Certificate Exported**: `upload_certificate.pem` created in project root for Play Console.
- [x] **Gradle Build Fail-Safe Tested**: `app/build.gradle.kts` automatically restores from base64 and throws a fatal error if the key is missing. Automatic generation disabled.
- [x] **Release Build Verified**: `gradle :app:assembleRelease` passed in 3m 18s with `apksigner` confirming 100% signature compliance.
- [x] **Storage Categories Audited**: Documented which categories sync to Firestore and which require pre-migration reconciliation.
- [x] **Working Production Beta Untouched**: No destructive commands or uninstalls performed on existing installations.
