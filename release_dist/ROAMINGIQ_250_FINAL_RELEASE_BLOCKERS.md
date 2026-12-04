# RoamingIQ 2.5.0 — Final Release Blockers & Closure Evidence Matrix

**Audit Date:** 2026-11-22  
**Verdict:** **`C. NO-GO — PRODUCTION RELEASE MUST NOT PROCEED.`**

---

## 1. Hard Release Blockers (Must Close Before GO)

Every item below MUST be resolved and verified with objective evidence before authorizing the coordinated production rollout.

| Blocker ID | Severity | Status | Summary | Business Impact | Precise Evidence Required to Close |
|---|---|---|---|---|---|
| **BLK-01** | `P0` | `BLOCKED` / `UNVERIFIED` | **GitHub Sync, Exact `main` Commit SHA & CI Run Unverified** (`SRC-01`, `SRC-02`, `SRC-03`, `SRC-05`) | Deploying from GitHub without pushing workspace P1 fixes would omit webhook durability, Migration `006`, row locking, and global rate limits. | 1) Push workspace to `roamingiqeverywhere-bot/aistudio-sync-2.5.0` branch `main` (confirming `roamingiq-2.1` is untouched). 2) Record exact 40-char commit SHA. 3) Verify `git status --porcelain` is clean and `006_p1_financial_integrity.sql` (`sha256=e0503fa2c01c...`) is in that commit. 4) Capture green GitHub Actions CI run (`roamingiq-ci.yml`) on that exact commit SHA. |
| **BLK-02** | `P0` | `FAIL` | **Android 2.5.0 Has No LIVE Razorpay Checkout Client** (`AND-03`, `U-07`) | Stated target is **LIVE Razorpay**, yet Android `com.roamingiq.app.next` has `RAZORPAY_KEY_ID = ""`, no `com.razorpay:checkout` SDK, and zero Retrofit calls to `/payments/create-order` or `/payments/verify`. Users can only pay via Direct UPI. | **Either:** (A) Implement Razorpay Checkout SDK + `/create-order` + `/verify` in Android, pass unit + sandbox tests, and rebuild; **OR** (B) Written product sign-off narrowing Android `2.5.0` checkout exclusively to Direct UPI while backend Razorpay stays standby. |
| **BLK-03** | `P0` | `FAIL` / `BLOCKED` | **Android Release Signing Keystore Missing & Two-Certificate Discrepancy** (`AND-04`) | Cannot generate a signed release AAB in workspace; repo has conflicting fingerprints (`F7:D9:67:CA...` in `upload_certificate.pem` vs `D3:63:23:17...` in `verify_production_signing.py`). Wrong key fails Google Play upload. | 1) Confirm exact upload certificate SHA-256 registered in Play Console for `com.roamingiq.app.next`. 2) Supply matching keystore + credentials securely to release build runner. 3) Produce signed `app-release.aab` and verify via `apksigner` / `jarsigner` that signing SHA-256 matches Play Console. |
| **BLK-04** | `P0` | `FAIL` | **Synthetic `google-services.json` Entry for `com.roamingiq.app.next`** (`AND-05`) | `app/google-services.json` has sequential placeholder `mobilesdk_app_id` (`1:824410808428:android:a1b2c3d4e5f60718dcb849`) and zero Android SHA-1 OAuth clients (`client_type: 1`). Firebase Auth & Play Integrity can fail on production devices. | Register `com.roamingiq.app.next` with production Upload + Play App Signing SHA-1/SHA-256 in Firebase Console (`gen-lang-client-0216358619`), replace `app/google-services.json` with the authentic Console download, and verify `mobilesdk_app_id` + `client_type: 1` OAuth client. |
| **BLK-05** | `P0` | `BLOCKED` / `UNVERIFIED` | **Live Cloud Run Production Environment & Secrets Unverified** (Section 4) | Cannot verify LIVE Razorpay keys (`rzp_live_*`, `RAZORPAY_WEBHOOK_SECRET`), `JWT_SECRET_KEY`, `BANK_RECONCILIATION_SECRET`, Neon `DATABASE_URL`, Cloudinary, Firebase service account, Gemini key, CORS `ALLOWED_ORIGINS`, or `AUTO_MIGRATE_ON_STARTUP=false` / `SEED_ON_STARTUP=false` / `FIRESTORE_MIRROR_ENABLED=false` on live Cloud Run. | Run `gcloud run services describe roamingiq-backend --region asia-south1 --project gen-lang-client-0216358619` (env/secret names & non-secret flags only; never print secret values) and confirm every required secret/flag is configured and LIVE Razorpay webhook URL points to `https://roamingiq-backend-824410808428.asia-south1.run.app/api/v1/payments/webhook/razorpay`. |
| **BLK-06** | `P0` | `BLOCKED` / `UNVERIFIED` | **Live Production Neon Backup, Restore Test, Migration Ledger & Duplicate Pre-Check Unverified** (`DB-01`, `DB-07`) | Applying migrations without a verified backup, restore test, and duplicate pre-check risks rollout failure or unrecoverable state if pre-existing duplicates exist. | 1) Create Neon recovery branch + `pg_dump` custom archive + verified isolated restore test. 2) Query `schema_migrations` on Neon. 3) Run the 4 read-only duplicate-detection queries (`ROAMINGIQ_250_PRODUCTION_DATABASE_SAFETY.md` Section 3) returning `0` rows. 4) Rehearse `migrate.py --dry-run` and `--apply` on the Neon recovery branch with unchanged row counts. |
| **BLK-07** | `P1` | `UNVERIFIED` | **Cloud Run Connection Pool vs. Neon Limits** (`DB-05`) | `db.py` allows up to 15 connections/instance × `--max-instances 10` = 150 connections; without Neon `-pooler`, traffic bursts can exhaust PostgreSQL `max_connections`. | Confirm Cloud Run `DATABASE_URL` uses Neon's `-pooler` endpoint, **OR** launch initially with `--max-instances=2` (max 30 connections) until Neon pooler capacity is confirmed. |
| **BLK-08** | `P1` | `FAIL` | **`GOOGLE_MAPS_API_KEY` Empty in Build Environment** (`AND-06`) | Release APK/AAB built without `-PGOOGLE_MAPS_API_KEY=...` renders blank Google Maps tiles on `MapScreen.kt`. | Inject a package-and-SHA1-restricted `GOOGLE_MAPS_API_KEY` during release AAB build and verify live map rendering on a physical test device. |

---

## 2. Non-Blocking P1 Operational Gaps (Strongly Recommended Before Launch or Documented Workaround)

| Item ID | Severity | Status | Summary | Business Impact | Mitigation / Action |
|---|---|---|---|---|---|
| **GAP-01** | `P1` | `FAIL` | **Android Refund Request & Admin Refund Approval UI Missing** (`U-09`, `A-08`) | `RoamingRepository` has `requestRefundWithBackend` & `processRefundWithBackend`, but zero Android screens call them. Paid customers cannot self-submit refunds in-app; admins must process refunds via API/Swagger. | Wire "Request Refund" in `BookingDetailsScreen.kt` and "Refund Queue" in `AdminPortalScreen.kt` (or accept Support + Admin API workflow temporarily). |
| **GAP-02** | `P1` | `FAIL` | **PostgreSQL Lock-Order Asymmetry (`bookings` vs `refunds` / `direct_upi_transactions`) & Missing `lock_timeout` / `40P01` Retry** (`DB-04`) | Concurrent webhook refund + admin `process_refund` on the same booking can raise a PostgreSQL deadlock (`500`), though data stays intact and webhook retries cleanly. | Standardize lock order (`bookings` always first), set `lock_timeout=10000` / `statement_timeout=30000`, and add bounded `40P01` retry in `connect_write_tx()`. |
| **GAP-03** | `P1` | `FAIL` | **Admin User Suspension (`updateAdminUserStatus`), Operator Stay/Bus Approval & Availability Toggle Endpoints Unwired in Android UI** (`A-03`, `A-06`, `O-02`) | Endpoints exist and are secured on backend, but 16 Retrofit methods in `BackendClient.kt` have 0 UI callers. | Wire into `AdminPortalScreen.kt` & `OperatorPortalScreen.kt` in pre-launch polish or `2.5.1` (use backend API directly if needed meanwhile). |

---

## 3. Deferred / Safe Post-Launch Items (`P2` — Do NOT Block Release)

| Item ID | Severity | Summary | Safe Launch Plan |
|---|---|---|---|
| **DEF-01** | `P2` | **Android FCM Push Notifications** (`AND-07`: no `firebase-messaging` SDK, `POST_NOTIFICATIONS` permission, or `FirebaseMessagingService`) | In-app `NotificationsScreen` works via API polling; ship OS push notifications in `2.5.1`. |
| **DEF-02** | `P2` | **Stage-1 Coming Soon Modules** (`U-05`, `U-11`: `BusSearchScreen`, `StaySearchScreen`, `SocialCommunityScreen`) | Intentionally gated in UI with clean fallback navigation; unlock in Stage 2. |
| **DEF-03** | `P2` | **Admin Excel Import/Export UI & Direct Media Asset Delete UI** (`A-10`, `A-12`) | CSV exports work in Android Admin Portal; Excel CMS endpoints remain available via backend API/web console. |
| **DEF-04** | `P2` | **Migration Runner `--apply` Checksum Drift Abort** (`DB-06`) | Mitigated by mandatory `migrate.py --dry-run` inspection before `--apply`; harden in `2.5.1`. |
| **DEF-05** | `P2` | **Release R8 Minification (`isMinifyEnabled = false`)** (`AND-08`), **Stale 11-digit URL Typo in Older Docs** (`82441088428` vs real `824410808428`), **Operator Settlement Label** (`operators.py:323`) | Clean up in `2.5.1` (runtime code already uses correct 12-digit URL). |
