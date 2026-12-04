# RoamingIQ 2.5.0 — Final Production Preflight & Release Authorization Audit

**Audit Date:** 2026-11-22  
**Audit Mode:** **STRICTLY READ-ONLY** (Zero source edits, zero deployments, zero production DB/secret/Firebase/Cloudinary/Razorpay mutations)  
**Target Release:** RoamingIQ `2.5.0` (Android `com.roamingiq.app.next`, versionCode `4` + FastAPI `2.5.0` + Neon PostgreSQL)  
**Intended Payment Configuration:** LIVE Razorpay + Direct UPI Bank Reconciliation  
**Rollout Strategy:** Coordinated All-at-Once Release  

---

## FINAL RELEASE AUTHORIZATION VERDICT

# **`C. NO-GO — PRODUCTION RELEASE MUST NOT PROCEED.`**

**Summary Justification:**
The **FastAPI backend P0 & P1 financial integrity hardening is strong and passes all workspace verification** (`190 passed, 0 failed, 0 errors, 1 skipped` backend tests including `13/13` P1 financial integrity tests; `146/146` Retrofit-to-FastAPI routes; `6/6` strictly additive migrations; `312/312` Android unit tests; clean debug build). **However, six P0 release blockers and two P1 blockers remain open or unverified**, including:
1. Unverified GitHub synchronization, exact `main` commit SHA, and CI pass on `roamingiqeverywhere-bot/aistudio-sync-2.5.0` (**BLK-01**).
2. Missing Android LIVE Razorpay Checkout SDK & `/create-order` + `/verify` client flow despite LIVE Razorpay being the stated target (**BLK-02**).
3. Missing Android release signing keystore in workspace + unresolved conflict between two upload certificate fingerprints (`F7:D9:67:CA...` vs `D3:63:23:17...`) (**BLK-03**).
4. Synthetic/placeholder `google-services.json` entry (`a1b2c3d4e5f60718dcb849`) with zero Android SHA-1 OAuth client for `com.roamingiq.app.next` (**BLK-04**).
5. Unverified live Cloud Run production secrets, flags, and Neon PostgreSQL backup/migration ledger (**BLK-05**, **BLK-06**).
6. Unverified Neon `-pooler` connection budget for `--max-instances 10` (**BLK-07**) and empty `GOOGLE_MAPS_API_KEY` in build environment (**BLK-08**).

No production deployment, migration, traffic shift, or store upload is authorized until all P0 blockers are closed with direct verification evidence.

---

## Section 1 — Source & Version Identity

*(Full details in `release_dist/ROAMINGIQ_250_SOURCE_AND_COMMIT_VERIFICATION.md`)*

| Check | Status | Severity | Evidence | Blocks Release |
|---|---|---|---|---|
| Local workspace contains P0 + P1 code (`2.5.0`, `com.roamingiq.app.next`, Migrations `001`–`006`) | `PASS` | `P0` | `app/build.gradle.kts:20-24`, `backend/app/main.py:81`, `backend/database/migrations/001..006` | NO |
| Git repository metadata & exact `main` commit SHA | `BLOCKED` | `P0` | `git rev-parse HEAD` -> `fatal: not a git repository`; no `.git` or `gh` CLI in container | **YES** |
| Workspace synchronized to `roamingiqeverywhere-bot/aistudio-sync-2.5.0` (`main`) with zero uncommitted diff | `UNVERIFIED` | `P0` | No remote Git access from container; new P1 files & reports exist locally | **YES** |
| GitHub Actions CI (`roamingiq-ci.yml`) passed on exact release commit SHA | `UNVERIFIED` | `P0` | Workflow inspected locally; remote Actions run status inaccessible | **YES** |
| Reference repo (`roamingiq-2.1`) has not replaced authoritative source | `PASS` (local) / `UNVERIFIED` (remote link) | `P1` | Local code is `2.5.0` lineage; remote AI Studio GitHub binding must be confirmed before push | **YES** |

---

## Section 2 — Financial Integrity Deep Code Audit

Direct inspection of `backend/app/api/endpoints/payments.py`, `backend/app/api/endpoints/bookings.py`, `backend/app/api/endpoints/chat.py`, `backend/app/core/db.py`, and `backend/app/core/rate_limiter.py`:

| Control | Status | Severity | Code & Test Evidence | Blocks Release |
|---|---|---|---|---|
| Razorpay order creation (`POST /payments/create-order`) | `PASS` | `P0` | `payments.py:556-700`: server-side booking amount (ignores tampered client amount), persists `payment_orders`, rejects non-payable booking states (`409`). | NO |
| Payment verification & anti-replay (`POST /payments/verify`) | `PASS` | `P0` | `payments.py:704-1140`: HMAC-SHA256, order-to-booking & owner binding, cross-booking `payment_id` replay check (`payment_orders`, `bookings`, `financial_ledger`), server-side Razorpay fetch (`captured`, `amount`, `INR`), atomic `connect_write_tx()` + `FOR UPDATE`. | NO |
| Durable webhook state machine (`RECEIVED`/`PROCESSING`/`PROCESSED`/`FAILED`), retryability & crash recovery | `PASS` | `P0` | `payments.py:1163-1409`: HMAC verify -> Tx 1 durable `RECEIVED` + `PROCESSING` lease claim (recovers stale leases >= `120s`, skips active leases) -> Tx 2 atomic settlement + `PROCESSED` commit -> Tx 3 marks `FAILED` on rollback. Verified: **no webhook can be marked `PROCESSED` before settlement commits, and no failed event is silently lost** (`test_p1_1_01`..`04`). | NO |
| Atomic financial ledger writes & uniqueness constraints | `PASS` | `P0` | `_record_paid_settlement_in_tx` (`payments.py:381-478`) & Migration `006` partial unique indexes (`idx_financial_ledger_booking_credit_unique`, `idx_financial_ledger_debit_tx_unique`, `idx_direct_upi_verified_utr_unique`, `idx_refunds_active_booking_unique`). | NO |
| Booking cancellation vs. payment race protection | `PASS` | `P0` | `bookings.py:301-360` & `payments.py:997-1088` both lock `bookings` row via `connect_write_tx()` + `FOR UPDATE`; blocks `CANCELLED`/`REFUNDED`/`REFUND_PENDING`/`REJECTED` payments (`409`) and blocks direct cancellation of `PAID`/`REFUNDED` (`409`). Verified in `test_p1_2_01`..`03`. | NO |
| Refund processing & gateway confirmation | `PASS` (Backend) | `P0` | `payments.py:2552-3029`: active DB admin JWT (`require_db_user=True`), `_fetch_razorpay_refund_details` gateway confirmation, atomic `connect_write_tx()` + `FOR UPDATE` (`test_p1_4_02`). | NO |
| Direct UPI reconciliation & admin authorization | `PASS` | `P0` | `payments.py:1842-2534`: Bearer JWT + active DB admin (`users.status == 'ACTIVE'`, `role IN ('ADMIN','SUPERADMIN')`) + HMAC `X-Bank-Signature` + audit logs (`test_p1_3_01`). | NO |
| Global DB-backed chat & Gemini rate limits | `PASS` | `P0` | `rate_limiter.py:16-204`, `chat.py:85-182`: atomic `INSERT INTO request_windows ... ON CONFLICT (client_key) DO UPDATE ... RETURNING request_count` (0 runtime DDL), separate per-user/per-IP/Gemini-hourly namespaces, fail-closed `503` (0 Gemini calls) on DB outage (`test_p1_5_01`..`02`). | NO |
| Cross-instance lock-order symmetry & PG `lock_timeout` / `40P01` retry | `FAIL` | `P1` | `_settle_webhook_refund_in_tx` locks `bookings -> refunds` while `process_refund` locks `refunds -> bookings`; `db.py` sets no PG `lock_timeout` or `40P01` retry. Data remains safe via rollback + webhook retry, but concurrent admin+webhook refund can hit `500`. | NO (documented P1) |

---

## Section 3 — Migrations & Database Safety

*(Full details & step-by-step migration procedure in `release_dist/ROAMINGIQ_250_PRODUCTION_DATABASE_SAFETY.md`)*

- **Migrations `001`–`005` Checksums:** `PASS` — 100% preserved and untouched.
- **Migration `006` (`006_p1_financial_integrity.sql`):** `PASS` — 11 strictly additive non-destructive statements (`0 DROP`, `0 TRUNCATE`, `0 DELETE`), validated via `migrate.py --validate` and idempotently applied on `StrictPostgresConnection` (`test_p1_7_01`).
- **Zero Request-Time PostgreSQL DDL & No Auto-Seeding in Production:** `PASS` (`config.py:133-134`, `main.py:70-76`, `db.py:807-808`, `test_p1_7_01`).
- **Live Neon Migration Ledger, Backup & Pre-Migration Duplicate Check:** `BLOCKED` / `UNVERIFIED` (**P0 Blocker BLK-06** — must inspect `schema_migrations` and run 4 read-only duplicate checks on a Neon recovery branch before applying pending migrations).
- **`migrate.py --apply` Checksum Drift Halt:** `FAIL` (`P2`, non-blocking — warns in `--dry-run`, skips silently in `--apply`; mitigated by mandatory `--dry-run` before `--apply`).

---

## Section 4 — Production Infrastructure Configuration Matrix

> **Zero secret values inspected or printed.** Workspace `.env` presence is NOT assumed to equal live Cloud Run configuration.

| Configuration Domain | Variable(s) / Target | Workspace Local `.env` | Live Cloud Run Production | Matches App Requirements? | Status | Severity | Blocks Release |
|---|---|---|---|---|---|---|---|
| **Cloud Run Service & Region** | Project `gen-lang-client-0216358619`, service `roamingiq-backend`, region `asia-south1`, URL `https://roamingiq-backend-824410808428.asia-south1.run.app` | Documented in `deploy_cloud_run.sh:10-12` & `app/build.gradle.kts:125` | `UNVERIFIED` (no `gcloud` in container) | Code matches 12-digit URL; older docs have 11-digit typo `82441088428` | `UNVERIFIED` | `P0` | **YES** |
| **Neon PostgreSQL Connection** | `DATABASE_URL` | `PRESENT` | `UNVERIFIED` | Must be PostgreSQL TLS URL; `-pooler` required for multi-instance scaling (`DB-05`) | `UNVERIFIED` | `P0` | **YES** |
| **JWT & Admin Auth** | `JWT_SECRET_KEY`, `APP_API_KEY`, `ADMIN_API_KEY` | `MISSING` | `UNVERIFIED` | `JWT_SECRET_KEY` strictly required in production (`auth.py`) | `UNVERIFIED` | `P0` | **YES** |
| **Razorpay LIVE Credentials & Webhook** | `RAZORPAY_KEY_ID` (`rzp_live_*`), `RAZORPAY_KEY_SECRET`, `RAZORPAY_WEBHOOK_SECRET` | `KEY_ID`/`SECRET` `PRESENT`; `WEBHOOK_SECRET` `MISSING` | `UNVERIFIED` | All 3 strictly required for LIVE Razorpay (fail-closed `503` if missing) | `UNVERIFIED` | `P0` | **YES** |
| **Direct UPI Reconciliation** | `BANK_RECONCILIATION_SECRET`, `DIRECT_UPI_VPA`, `DIRECT_UPI_PAYEE_NAME` | `SECRET` `MISSING`; `VPA`/`PAYEE` `PRESENT` | `UNVERIFIED` | `BANK_RECONCILIATION_SECRET` required for `/direct-upi/reconcile` (`503` if absent) | `UNVERIFIED` | `P0` | **YES** |
| **Cloudinary Media** | `CLOUDINARY_URL` / `CLOUDINARY_CLOUD_NAME`, `API_KEY`, `API_SECRET` | `PRESENT` | `UNVERIFIED` | Required for production image uploads (`storage_service.py`) | `UNVERIFIED` | `P1` | **YES** (for CMS/media uploads) |
| **Firebase Service Account & Project** | `FIREBASE_PROJECT_ID` (`gen-lang-client-0216358619`), `FIREBASE_CREDENTIALS_JSON` | `PRESENT` | `UNVERIFIED` | Required for Firebase Auth ID token verification / FCM backend | `UNVERIFIED` | `P0` | **YES** |
| **Gemini API** | `GEMINI_API_KEY`, `GEMINI_MODEL` | `API_KEY` `PRESENT`; `MODEL` default `gemini-1.5-flash` | `UNVERIFIED` | Required for live AI chat; falls back safely without key | `UNVERIFIED` | `P1` | NO (graceful fallback) |
| **Maps Configuration** | `GOOGLE_MAPS_API_KEY` (Android build + optional backend) | `MISSING` | `UNVERIFIED` | Required at Android AAB build time for `MapScreen.kt` | `FAIL` / `UNVERIFIED` | `P1` | **YES** (for Maps) |
| **External Inventory Integration** | `ROAMINGIQ_INVENTORY_API_URL`, `ROAMINGIQ_INVENTORY_API_KEY` | `MISSING` | `UNVERIFIED` | Optional (`internal_catalog_enabled: True` in `main.py:328`) | `PASS` (Optional) | `P2` | NO |
| **CORS & Allowed Origins** | `ALLOWED_ORIGINS` | `MISSING` (code default: `http://localhost:3000,http://127.0.0.1:3000`) | `UNVERIFIED` | Acceptable for native Android app; must explicitly list web origins if any web portal calls API | `UNVERIFIED` | `P1` | NO (for native Android) |
| **Rate-Limit & Webhook Config** | `CHAT_RATE_LIMIT_PER_MINUTE` (`20`), `GEMINI_USER_HOURLY_LIMIT` (`60`), `WEBHOOK_PROCESSING_TIMEOUT_SECONDS` (`120`), `RATE_LIMIT_CLEANUP_INTERVAL_SECONDS` (`300`) | Code defaults active | `UNVERIFIED` | Safe production defaults built into `config.py:59-62` | `PASS` (Defaults) | `P1` | NO |
| **Production Safety Flags** | `AUTO_MIGRATE_ON_STARTUP=false`, `SEED_ON_STARTUP=false`, `FIRESTORE_MIRROR_ENABLED=false` | `AUTO_MIGRATE`/`SEED` default `false` in prod; `FIRESTORE_MIRROR_ENABLED` `PRESENT` in `.env` | `UNVERIFIED` | `config.py:117,133-134` defaults all 3 to `false` in production; `deploy_cloud_run.sh:33` sets `FIRESTORE_MIRROR_ENABLED=false` but should also explicitly pin `AUTO_MIGRATE_ON_STARTUP=false,SEED_ON_STARTUP=false` | `UNVERIFIED` (Live Cloud Run) | `P0` | **YES** (verify live flags before deploy) |

---

## Section 5 — Cloud Run Scaling & Concurrency Assessment

- **Is `max-instances=1` still required for financial correctness?** **NO.** Process-local locks (`_PAYMENT_VERIFY_LOCK`, `_REFUND_PROCESS_LOCK`) and in-memory rate limiters have been completely eliminated from `payments.py` and `rate_limiter.py`. Cross-instance safety is enforced via PostgreSQL `SELECT ... FOR UPDATE`, atomic `request_windows` upserts, durable webhook `PROCESSING` lease recovery, and partial unique database indexes (`005` & `006`).
- **Temporary Scaling Restriction Recommended:** **YES — Cap initial launch at `--max-instances=2` (or verify Neon `-pooler` first)** because `db.py:492-493` allows up to 15 connections/instance (`pool_size=5, max_overflow=10`), meaning `--max-instances 10` (`deploy_cloud_run.sh:37`) could request up to 150 connections. Also address `DB-04` (align `bookings` -> `refunds` lock order + add PostgreSQL `lock_timeout` and `40P01` retry) before high-concurrency scaling.

---

## Section 6 — Android Release Readiness Summary

*(Full details in `release_dist/ROAMINGIQ_250_ANDROID_RELEASE_READINESS.md`)*

- **PASS:** `applicationId = "com.roamingiq.app.next"`, `versionName = "2.5.0"`, `versionCode = 4`, correct 12-digit backend URL `https://roamingiq-backend-824410808428.asia-south1.run.app`, debug build PASSED (`compile_applet`), `312/312` Android unit tests PASSED, `146/146` Retrofit-to-FastAPI routes matched.
- **BLOCKERS:** Missing Android Razorpay Checkout SDK/client (`BLK-02`), missing release keystore + conflicting certificate SHA-256 (`F7:D9...` vs `D3:63...`, `BLK-03`), synthetic `google-services.json` app ID with zero Android SHA-1 OAuth client (`BLK-04`), empty `GOOGLE_MAPS_API_KEY` (`BLK-08`).
- **SAFE POST-LAUNCH (`2.5.1`):** FCM push notifications (`firebase-messaging` + `POST_NOTIFICATIONS` + `FirebaseMessagingService`), R8 minification (`isMinifyEnabled = true`).

---

## Section 7 — End-to-End Business Workflows Summary

*(Full matrix in `release_dist/ROAMINGIQ_250_END_TO_END_WORKFLOW_AUDIT.md`)*

- **Working End-to-End:** User registration/login, profile, destinations, packages, itineraries, custom trip requests, booking creation, Direct UPI checkout + polling, unpaid cancellation, trip expenses, direct/group chat, support tickets, authenticated AI planner; Admin login/role validation, dashboard, packages/activities CMS, Direct UPI verification, financial ledger, community moderation, support replies, CSV exports; Operator login, inventory/bookings/actions, strict financial isolation (`403` on platform ledger/Direct UPI/refunds).
- **Workflow Gaps Found:**
  - `P0`: User Razorpay checkout missing in Android client (`U-07`).
  - `P1`: User refund request UI (`U-09`) and Admin refund approval UI (`A-08`) not wired to `RoamingRepository.requestRefundWithBackend` / `processRefundWithBackend`.
  - `P1`: 16 Retrofit methods in `BackendClient.kt` have 0 UI callers (notably `updateAdminUserStatus`, `reviewOperatorStayApproval`, `reviewOperatorBusApproval`, `updateOperatorStayAvailability`, `updateOperatorBusAvailability`).
  - `P2` (Intentional Stage-1 Gates): `BusSearchScreen`, `StaySearchScreen`, and `SocialCommunityScreen` render `ComingSoonModuleScreen`; Excel `.xlsx` import/export is backend-API only.

---

## Section 8 — Production Backup, Canary Rollout & Rollback Plan

> **AUTHORIZATION NOTICE:** No backup, migration, deployment, traffic shift, or restore is executed during this audit. Execute ONLY after all P0 blockers (`BLK-01`..`BLK-06`) are closed.

### Phase A — Pre-Release Backup & Isolated Restore Verification (Zero Production Risk)
1. **Neon Point-in-Time Recovery Branch:** Create branch `backup-pre-250-<YYYYMMDD-HHMM>` from Neon `main` branch.
2. **Logical Dump (`pg_dump`):**
   ```bash
   pg_dump "$NEON_DIRECT_URL" --format=custom --no-owner --no-acl \
     --file="roamingiq_pre_250_$(date -u +%Y%m%dT%H%M%SZ).dump"
   sha256sum roamingiq_pre_250_*.dump > roamingiq_pre_250.sha256
   ```
3. **Backup Integrity Verification:** Run `pg_restore --list roamingiq_pre_250_*.dump` and confirm all core tables (`users`, `bookings`, `financial_ledger`, `direct_upi_transactions`, `refunds`, `operators`, `packages`, `destinations`, `idempotency_log`) are present.
4. **Isolated Restore Test:** Create a throwaway Neon branch `restore-test-250`, run `pg_restore --dbname="$NEON_RESTORE_TEST_URL" --no-owner --no-acl roamingiq_pre_250_*.dump`, and compare row counts against production `main` (must match 100%). Drop throwaway branch after verification.
5. **Migration Dry-Run & Rehearsal on Recovery Branch:** Inspect `schema_migrations`, run the 4 duplicate-detection queries (`ROAMINGIQ_250_PRODUCTION_DATABASE_SAFETY.md` Section 3), run `migrate.py --dry-run` (verify 0 checksum drift), and rehearse `migrate.py --apply` twice on `backup-pre-250-*` confirming idempotency and 100% row preservation.

### Phase B — Capture Baseline Cloud Run Revision & Apply Pending Migrations
6. **Capture Current Live Revision (Rollback Target):**
   ```bash
   PREV_REV=$(gcloud run services describe roamingiq-backend \
     --region asia-south1 --project gen-lang-client-0216358619 \
     --format='value(status.latestReadyRevisionName)')
   echo "ROLLBACK_REVISION=$PREV_REV"
   ```
7. **Apply Pending Production Migrations (Additive Only):**
   - Run `migrate.py --dry-run` against production Neon -> verify only expected pending migrations (`004`/`005`/`006`) -> run `migrate.py --apply` -> verify row counts & `schema_migrations`.
   - Because Migrations `001`–`006` are 100% additive (new columns with backward-compatible defaults + new indexes), the existing Cloud Run revision `$PREV_REV` remains forward-compatible during deployment.

### Phase C — Zero-Traffic Canary Deployment & Controlled Traffic Shift
8. **Deploy Canary Revision Without Traffic (`--no-traffic`):**
   ```bash
   gcloud run deploy roamingiq-backend \
     --source backend \
     --region asia-south1 \
     --project gen-lang-client-0216358619 \
     --platform managed \
     --no-traffic \
     --tag canary-250 \
     --port 8080 \
     --memory 512Mi --cpu 1 \
     --min-instances 0 --max-instances 2 \
     --update-env-vars "ENVIRONMENT=production,AUTO_MIGRATE_ON_STARTUP=false,SEED_ON_STARTUP=false,FIRESTORE_MIRROR_ENABLED=false"
   ```
9. **Canary Health & Smoke Checks (via `https://canary-250---roamingiq-backend-...run.app`):**
   - `GET /health`: verify `version == "2.5.0"`, `environment == "production"`, `database.active_engine == "postgresql"`, `ready == true`, `firestore_mirror.enabled == false`.
   - `GET /ready`: verify HTTP `200`.
   - Verify unauthenticated `POST /api/v1/chat` -> `401`, unauthenticated `GET /api/v1/payments/financial-ledger` -> `401`, invalid webhook signature `POST /api/v1/payments/webhook/razorpay` -> `400`.
10. **Controlled Traffic Shift:**
    - Shift `10%` traffic to `canary-250` for 15 minutes -> monitor Cloud Run logs, 5xx rate, p95 latency, DB connections, and `security_audit_logs`.
    - Shift `50%` traffic for 15 minutes -> shift `100%` traffic to new revision.
    - Publish signed Android `2.5.0` (`versionCode 4`) AAB to Google Play (coordinated release).

### Phase D — Immediate Rollback & Database Recovery Boundaries
11. **Application Rollback (< 30 seconds, zero data loss):**
    ```bash
    gcloud run services update-traffic roamingiq-backend \
      --region asia-south1 --project gen-lang-client-0216358619 \
      --to-revisions="$PREV_REV=100"
    ```
12. **Database Recovery Boundaries:**
    - **Additive schema changes (`004`–`006`) do NOT require rolling back the database** when reverting Cloud Run to `$PREV_REV` — keeping additive columns/indexes preserves all newly created live user bookings/payments!
    - **Point-in-time branch restore (`backup-pre-250-*`) is ONLY for catastrophic corruption** and incurs an RPO window (any transactions committed after the snapshot timestamp would need replay from Razorpay webhook logs / `pg_dump` delta).
13. **Post-Release Monitoring (First 24–72 Hours):**
    - Alert on HTTP `5xx` > 1%, `GET /ready` != `200`, PostgreSQL connection count > 70% of Neon limit, `idempotency_log` rows stuck in `FAILED` or `PROCESSING`, `RAZORPAY_WEBHOOK_FAILED` / `GEMINI_QUOTA_STORE_UNAVAILABLE` audit events, and Razorpay Dashboard webhook delivery success rate.

---

## Section 9 — Required Audit Deliverables Index

All six required reports have been generated in `release_dist/`:
1. `release_dist/ROAMINGIQ_250_FINAL_PRODUCTION_PREFLIGHT.md` *(this report)*
2. `release_dist/ROAMINGIQ_250_SOURCE_AND_COMMIT_VERIFICATION.md`
3. `release_dist/ROAMINGIQ_250_PRODUCTION_DATABASE_SAFETY.md`
4. `release_dist/ROAMINGIQ_250_ANDROID_RELEASE_READINESS.md`
5. `release_dist/ROAMINGIQ_250_END_TO_END_WORKFLOW_AUDIT.md`
6. `release_dist/ROAMINGIQ_250_FINAL_RELEASE_BLOCKERS.md`

---

## Section 10 — Final Decision & Blocker Closure Summary

**FINAL VERDICT: `C. NO-GO — PRODUCTION RELEASE MUST NOT PROCEED.`**

**Release Blockers to Close (8 Total: 6 P0 + 2 P1):**
- **BLK-01 (P0):** Sync workspace to `roamingiqeverywhere-bot/aistudio-sync-2.5.0` (`main`), record exact commit SHA, and verify green GitHub Actions CI on that SHA.
- **BLK-02 (P0):** Implement Android LIVE Razorpay Checkout SDK + `/create-order` + `/verify` wiring (OR obtain explicit product sign-off scoping Android `2.5.0` to Direct UPI only).
- **BLK-03 (P0):** Reconcile the upload certificate mismatch (`F7:D9:67:CA...` vs `D3:63:23:17...`) against Google Play Console, supply matching keystore securely, and produce a verified signed `app-release.aab`.
- **BLK-04 (P0):** Replace the synthetic `com.roamingiq.app.next` entry in `app/google-services.json` with an official Firebase Console download containing production Upload + Play App Signing SHA-1/SHA-256 OAuth entries.
- **BLK-05 (P0):** Verify all required live Cloud Run environment secrets and flags (`ENVIRONMENT=production`, `DATABASE_URL`, `JWT_SECRET_KEY`, `RAZORPAY_KEY_ID` `rzp_live_*`, `RAZORPAY_KEY_SECRET`, `RAZORPAY_WEBHOOK_SECRET`, `BANK_RECONCILIATION_SECRET`, `CLOUDINARY_*`, `FIREBASE_CREDENTIALS_JSON`, `AUTO_MIGRATE_ON_STARTUP=false`, `SEED_ON_STARTUP=false`, `FIRESTORE_MIRROR_ENABLED=false`).
- **BLK-06 (P0):** Create verified Neon backup branch + `pg_dump` + isolated restore test, inspect live `schema_migrations`, pass all 4 pre-migration duplicate checks with `0` rows, and rehearse `migrate.py --dry-run` / `--apply` on the recovery branch.
- **BLK-07 (P1):** Verify Neon `-pooler` connection URL for Cloud Run or cap initial rollout at `--max-instances=2`.
- **BLK-08 (P1):** Inject restricted `GOOGLE_MAPS_API_KEY` during release AAB compilation and verify `MapScreen` on device.
