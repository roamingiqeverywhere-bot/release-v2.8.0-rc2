# RoamingIQ 2.5.0 — Production Database, Migration & Concurrency Safety Audit

**Audit Date:** 2026-11-22  
**Audit Scope:** Migrations `001`–`006`, `migrate.py`, `postgres_schema.sql`, `backend/app/core/db.py`, `backend/app/api/endpoints/payments.py`, `backend/app/api/endpoints/bookings.py`, `backend/app/core/rate_limiter.py`, Cloud Run multi-instance concurrency, and Neon PostgreSQL production safety.  
**Production Database Contacted:** **NONE** (strict read-only workspace audit).

---

## 1. Migration Inventory & Checksum Verification (`001`–`006`)

Verified via `PYTHONPATH=.:backend python3 backend/database/migrations/migrate.py --validate` and SHA-256 computation:

| Version | File | Statements | SHA-256 Checksum | Additive / Non-Destructive | Status |
|---|---|---:|---|---|---|
| `001` | `001_roamingiq_production_schema.sql` | 77 | `a90446a2e38b7167d545192319e6f49e7dd27316227cdd56c14a3eb813f0dc19` | YES (0 destructive SQL) | `PASS` (Preserved) |
| `002` | `002_fresh_start_blueprint_schema.sql` | 21 | `266d45900396f225c26251b1affea48d0da626cb88cd2f589fd0c4fdd5ac8e2d` | YES (0 destructive SQL) | `PASS` (Preserved) |
| `003` | `003_complete_db_integration_schema.sql` | 32 | `e2a95f82ee5ee0c0896a47acfc64a224e4965d7f8d3841a9bb36693d51a52392` | YES (0 destructive SQL) | `PASS` (Preserved) |
| `004` | `004_refunds_and_integrity.sql` | 10 | `ba985cb212058e52334981ef15457d6f61dc9e9b95b0dfb24158d2e1ec3bc6e7` | YES (0 destructive SQL) | `PASS` (Preserved) |
| `005` | `005_p0_security_hardening.sql` | 6 | `3d35f9bacaf8d09cf4e6f014aee0c8fcbf9de1051fc0e2dffbd7e5239a2b07a3` | YES (0 destructive SQL) | `PASS` (Preserved) |
| `006` | `006_p1_financial_integrity.sql` | 11 | `e0503fa2c01cc33afecf9775c6d52d2748e910c68a94f80823436ca8baee9d51` | YES (0 destructive SQL) | `PASS` (New Additive) |

---

## 2. Detailed Database & Concurrency Findings

### DB-01: Migration 006 Additive Safety & Unique Index Pre-Condition Check
- **Status:** `PASS` (SQL Safety) / `UNVERIFIED` (Live Production Duplicate Pre-Check)
- **Evidence:**
  - `backend/database/migrations/006_p1_financial_integrity.sql` adds 5 `ALTER TABLE ... ADD COLUMN IF NOT EXISTS` columns on `idempotency_log` (`status` defaults to `'PROCESSED'` so existing rows stay protected), 2 non-unique indexes, and 4 **partial unique indexes**:
    1. `idx_financial_ledger_booking_credit_unique` on `financial_ledger(booking_id, transaction_type) WHERE transaction_type = 'CREDIT'`
    2. `idx_financial_ledger_debit_tx_unique` on `financial_ledger(booking_id, transaction_id, transaction_type) WHERE transaction_type = 'DEBIT'`
    3. `idx_direct_upi_verified_utr_unique` on `direct_upi_transactions(utr_number) WHERE status = 'VERIFIED' AND utr_number IS NOT NULL AND utr_number != ''`
    4. `idx_refunds_active_booking_unique` on `refunds(booking_id) WHERE status IN ('REQUESTED','APPROVED','SUBMITTED_TO_GATEWAY','PROCESSING','GATEWAY_CONFIRMED','REFUNDED')`
  - Validated with `migrate.py --validate` (0 `DROP TABLE`, 0 `TRUNCATE`, 0 `DELETE FROM`) and applied + idempotently re-applied on `StrictPostgresConnection` (`test_p1_7_01`, `test_complete_db_integration`).
  - **Production caveat:** If pre-existing production Neon data already contains duplicate `CREDIT` rows for the same `booking_id`, duplicate `VERIFIED` UTRs, or multiple active refunds for the same `booking_id`, PostgreSQL `CREATE UNIQUE INDEX` in Migration `006` will fail and cleanly roll back Migration `006` without mutating data.
- **Severity:** `P0` (Pre-migration data check required)
- **Business Impact:** Prevents accidental migration failure during the rollout window and guarantees zero silent data deletion.
- **Required Action:** Run read-only duplicate-detection `SELECT ... GROUP BY ... HAVING COUNT(*) > 1` queries against the Neon recovery branch/snapshot BEFORE applying Migration `006`.
- **Blocks Release:** **YES** (until pre-check passes on Neon snapshot)

### DB-02: Zero Request-Time PostgreSQL DDL & Startup Seeding Protection
- **Status:** `PASS`
- **Evidence:**
  - `backend/app/core/config.py:133-134,149-163`: `AUTO_MIGRATE_ON_STARTUP` and `SEED_ON_STARTUP` both default to `false` when `ENVIRONMENT=production`.
  - `backend/app/main.py:70-76`: Skips `init_db()` and `bus_route_service.ensure_tables()` in production unless `AUTO_MIGRATE_ON_STARTUP=true`.
  - `backend/app/core/db.py:807-808`: `init_db()` immediately returns in production unless explicitly forced.
  - `backend/tests/test_p1_financial_integrity.py::test_p1_7_01`: Verified `0` `CREATE TABLE` / `ALTER TABLE` / `CREATE INDEX` / `DROP TABLE` statements executed during runtime webhook settlement and global rate limiting on `StrictPostgresConnection`.
- **Severity:** `P0`
- **Business Impact:** Prevents production latency spikes, DDL lock contention, and unintended test/demo data seeding.
- **Required Action:** Explicitly verify `AUTO_MIGRATE_ON_STARTUP=false` and `SEED_ON_STARTUP=false` on the live Cloud Run service (tracked under Infrastructure audit).
- **Blocks Release:** **NO** (code check passed)

### DB-03: Webhook State Machine Transaction Boundaries & Atomicity
- **Status:** `PASS`
- **Evidence:**
  - Inspected `backend/app/api/endpoints/payments.py:1163-1409` (`razorpay_webhook`).
  - HMAC-SHA256 verification runs fail-closed before any DB write (`1184-1200`).
  - **Tx 1 (`1220-1270`):** `INSERT OR IGNORE` `RECEIVED`, locks `idempotency_log` `FOR UPDATE`, returns `duplicate_skipped` if `PROCESSED` or active `PROCESSING` (`now - locked_at < timeout`), else claims `PROCESSING` (`attempt_count + 1`, `locked_at = now`).
  - **Tx 2 (`1293-1348`):** Re-locks `idempotency_log` `FOR UPDATE`, executes `_settle_webhook_payment_in_tx` / `_fail_webhook_payment_in_tx` / `_settle_webhook_refund_in_tx`, and updates `idempotency_log` to `PROCESSED` in the **same atomic transaction**.
  - **Tx 3 (`1349-1388`):** On any exception or HTTP conflict in Tx 2, Tx 2 rolls back ALL financial writes and Tx 3 sets `status = 'FAILED'`, `locked_at = NULL`, `last_error = ...`, preserving retryability.
  - Verified by `test_p1_1_01` through `test_p1_1_04` (4/4 PASSED).
- **Severity:** `P0`
- **Business Impact:** Guarantees no webhook is permanently acknowledged before settlement succeeds and no failed event is silently lost.
- **Required Action:** None.
- **Blocks Release:** **NO**

### DB-04: PostgreSQL Lock-Ordering Asymmetry & Missing `lock_timeout` / Deadlock Retry
- **Status:** `FAIL` (Sub-optimal Multi-Instance Edge Case)
- **Evidence:**
  - Inspected exact `SELECT ... {row_lock}` order in `backend/app/api/endpoints/payments.py`:
    - `_settle_webhook_refund_in_tx` (`1554, 1561`): locks **`bookings` -> `refunds`**.
    - `process_refund` (`2826, 2830`): locks **`refunds` -> `bookings`** (reverse order!).
    - `initiate_direct_upi_payment` (`1690`): locks **`bookings`** first; `reconcile_direct_upi_payment` (`2150, 2200`) and `admin_verify_direct_upi_payment` (`2372, 2417`): lock **`direct_upi_transactions` -> `bookings`**.
  - Inspected `backend/app/core/db.py:488-495, 734-748`:
    - `connect_args={"connect_timeout": 15}` configures connection timeout only; **no PostgreSQL `lock_timeout` or `statement_timeout`** is configured.
    - `connect_write_tx()` implements busy-retry for SQLite (`773-782`) but **no retry on PostgreSQL `DeadlockDetected` (`40P01`)**.
- **Severity:** `P1`
- **Business Impact:** If a Razorpay `refund.processed` webhook and an Admin `process_refund` call hit the exact same booking concurrently across two Cloud Run instances, PostgreSQL can abort one transaction with `40P01` (`DeadlockDetected -> HTTP 500`). Financial data remains **safe and consistent** (rolled back + webhook marked `FAILED` for retry), but the admin request experiences an unnecessary `500` error.
- **Required Action:** Standardize lock order so `bookings` is always locked before `refunds` and `direct_upi_transactions`, add `options="-c lock_timeout=10000 -c statement_timeout=30000"` in PostgreSQL `connect_args`, and add bounded `40P01` retry in `connect_write_tx()`.
- **Blocks Release:** **NO** (data integrity preserved via rollback + webhook retry; fix recommended before high-volume scaling, or mitigate initially with low concurrency)

### DB-05: Connection Pool Sizing vs. Cloud Run `--max-instances`
- **Status:** `UNVERIFIED` (Requires Neon Pooler Verification)
- **Evidence:**
  - `backend/app/core/db.py:492-493`: `pool_size=5, max_overflow=10` (up to **15** connections per container).
  - `backend/deploy_cloud_run.sh:37`: `--max-instances 10` (up to **150** concurrent connections at peak).
  - Process-local locks (`_PAYMENT_VERIFY_LOCK`, `_REFUND_PROCESS_LOCK`) and in-memory rate limiters have been completely removed (`0` matches in `payments.py`), so **`max-instances=1` is NO LONGER required for financial correctness**.
  - However, workspace `.env` and live Cloud Run `DATABASE_URL` pooler status (`-pooler` Neon endpoint vs direct compute endpoint) cannot be verified against production Neon in this audit.
- **Severity:** `P1`
- **Business Impact:** Scaling to 10 Cloud Run instances against a non-pooled Neon Free/Launch compute could exhaust PostgreSQL `max_connections` and return `503`/`500` errors under traffic bursts.
- **Required Action:** Confirm Cloud Run `DATABASE_URL` targets Neon's PgBouncer `-pooler` endpoint, OR cap initial Cloud Run launch at `--max-instances=2` (max 30 connections) until pool sizing is validated against Neon tier limits.
- **Blocks Release:** **YES** (for `--max-instances 10`; **NO** if Neon `-pooler` is confirmed or initial rollout caps `--max-instances=2`)

### DB-06: Migration Runner Checksum Drift Behavior in `--apply` Mode
- **Status:** `FAIL` (Non-Blocking Hardening Gap)
- **Evidence:**
  - `backend/database/migrations/migrate.py:188-190` (`--dry-run`): detects `prev_chk != checksum` and prints `[CHECKSUM DRIFT WARNING]`.
  - `backend/database/migrations/migrate.py:207-210` (`--apply`): checks `if version in applied: skipped_count += 1; continue` **without** verifying `applied[version]["checksum_sha256"] == checksum` or aborting on drift.
- **Severity:** `P2`
- **Business Impact:** If an operator skips `--dry-run`, `--apply` will not halt on a drifted historical migration checksum.
- **Required Action:** Always execute `migrate.py --dry-run` first and inspect output for zero `[CHECKSUM DRIFT WARNING]` lines before running `--apply`. Harden `--apply` to abort on drift in `2.5.1`.
- **Blocks Release:** **NO** (mitigated by mandatory `--dry-run` gate)

### DB-07: Live Production Neon `schema_migrations` Ledger & Backup Verification
- **Status:** `BLOCKED`
- **Evidence:** Production database connections are strictly prohibited during this audit; no `psql` binary or live Neon credentials are used.
- **Severity:** `P0`
- **Business Impact:** Cannot confirm which of `001`–`005` are currently recorded in production Neon's `schema_migrations` table, nor confirm an existing verified backup/restore test.
- **Required Action:** Execute the safe pre-migration procedure in Section 3 below against a Neon recovery branch first, then on production only after backup verification succeeds.
- **Blocks Release:** **YES**

---

## 3. Safe Production Migration Procedure (Inspection-First, Zero Data Loss)

> **DO NOT run during this audit. Execute only during the authorized release window.**

1. **Create Neon Point-in-Time Recovery Branch / Snapshot:**
   - In Neon Console (or Neon CLI), create a named branch `backup-pre-250-release-<YYYYMMDD-HHMM>` from `main` prior to any schema change.
2. **Take Logical Backup (`pg_dump`):**
   - `pg_dump "$NEON_DIRECT_URL" --format=custom --no-owner --no-acl --file="roamingiq_pre_250_$(date -u +%Y%m%dT%H%M%SZ).dump"`
   - Verify archive integrity: `pg_restore --list roamingiq_pre_250_*.dump | head -n 40` and record SHA-256 checksum.
3. **Inspect Live Production Migration Ledger (Read-Only):**
   - Connect read-only to Neon and inspect:
     ```sql
     SELECT version, filename, checksum_sha256, applied_at
     FROM schema_migrations
     ORDER BY version ASC;
     ```
   - Run `PYTHONPATH=.:backend python3 backend/database/migrations/migrate.py --dry-run` against the **recovery branch first** and confirm zero `[CHECKSUM DRIFT WARNING]`.
4. **Run Pre-Migration Duplicate Integrity Checks (Read-Only on Recovery Branch):**
   ```sql
   -- 1. Check duplicate CREDIT ledger rows per booking
   SELECT booking_id, COUNT(*) FROM financial_ledger
   WHERE transaction_type = 'CREDIT' GROUP BY booking_id HAVING COUNT(*) > 1;

   -- 2. Check duplicate DEBIT ledger rows per (booking_id, transaction_id)
   SELECT booking_id, transaction_id, COUNT(*) FROM financial_ledger
   WHERE transaction_type = 'DEBIT' GROUP BY booking_id, transaction_id HAVING COUNT(*) > 1;

   -- 3. Check duplicate VERIFIED Direct UPI UTRs
   SELECT utr_number, COUNT(*) FROM direct_upi_transactions
   WHERE status = 'VERIFIED' AND utr_number IS NOT NULL AND utr_number != ''
   GROUP BY utr_number HAVING COUNT(*) > 1;

   -- 4. Check multiple active refunds per booking
   SELECT booking_id, COUNT(*) FROM refunds
   WHERE status IN ('REQUESTED','APPROVED','SUBMITTED_TO_GATEWAY','PROCESSING','GATEWAY_CONFIRMED','REFUNDED')
   GROUP BY booking_id HAVING COUNT(*) > 1;
   ```
   - If ANY query returns rows, **STOP** and reconcile historical duplicates manually before applying Migration `006`.
5. **Rehearsal on Isolated Neon Recovery Branch:**
   - Run `migrate.py --apply` against the isolated Neon recovery branch (using direct non-pooled Neon URL for DDL).
   - Verify row counts on `users`, `bookings`, `financial_ledger`, `refunds`, `direct_upi_transactions`, `operators`, `packages`, `destinations` are **100% identical** before and after migration.
   - Re-run `migrate.py --apply` a second time to verify `0 applied, 6 already applied, 0 failed`.
6. **Apply Only Genuinely Pending Migrations to Production Neon:**
   - Run `migrate.py --dry-run` on production Neon -> verify expected pending list -> run `migrate.py --apply` -> re-verify table row counts and `schema_migrations` (`001`..`006`).
   - **Never** execute `fresh_start_reset.py` or `init_clean_production_db.py` against production.
