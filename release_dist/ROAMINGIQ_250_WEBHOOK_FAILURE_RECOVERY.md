# RoamingIQ 2.5.0 — Razorpay Webhook Failure & Crash Recovery Specification

**Endpoint:** `POST /api/v1/payments/webhook/razorpay`  
**Primary Implementation:** `backend/app/api/endpoints/payments.py` (`razorpay_webhook`, `_settle_webhook_payment_in_tx`, `_fail_webhook_payment_in_tx`, `_settle_webhook_refund_in_tx`)  
**Schema Backing:** `idempotency_log` (extended additively by `backend/database/migrations/006_p1_financial_integrity.sql`)

---

## 1. Root Cause Fixed

Previously, `razorpay_webhook` inserted `event_id` into `idempotency_log` *before* settlement executed. If settlement failed (transient DB error, network blip, worker OOM/restart, or rejected state), the `event_id` was already recorded as processed, causing all subsequent Razorpay retries to return `duplicate_skipped` and permanently drop revenue/refund reconciliation.

---

## 2. Durable State Machine

Every Razorpay webhook delivery passes through signature verification (HMAC-SHA256 using `RAZORPAY_WEBHOOK_SECRET`, fail-closed in production) before touching the database, then follows a strict four-state lifecycle persisted in `idempotency_log`:

| State | Meaning | `locked_at` | Behavior on Next Delivery of Same `event_id` |
|---|---|---|---|
| `RECEIVED` | Event durably recorded upon intake before lease acquisition | `NULL` | Immediately claimed into `PROCESSING` in Tx 1 |
| `PROCESSING` (fresh: `now - locked_at < timeout`) | Another worker actively holds the processing lease | Epoch seconds | Returns `200 {"status": "duplicate_skipped", "processing_state": "PROCESSING", "in_progress": true}` (zero duplicate execution) |
| `PROCESSING` (stale: `now - locked_at >= timeout`) | Prior worker crashed or timed out before committing | Stale epoch | Lease is reclaimed (`attempt_count + 1`, fresh `locked_at`), `RAZORPAY_WEBHOOK_CRASH_RECOVERY` audit logged, and settlement runs cleanly |
| `PROCESSED` | Settlement and state update committed together atomically | `NULL` | Returns `200 {"status": "duplicate_skipped", "processing_state": "PROCESSED"}` (zero duplicate ledger/invoice/booking writes) |
| `FAILED` | Settlement rolled back due to exception or HTTP conflict | `NULL` | Remains retryable; next delivery reclaims `PROCESSING` (`attempt_count + 1`) and re-attempts settlement |

Default stale lease timeout: `WEBHOOK_PROCESSING_TIMEOUT_SECONDS = 120` (configurable via environment variable).

---

## 3. Three-Transaction Atomicity Protocol

1. **Transaction 1 (Durable Intake + Lease Claim):**
   - `INSERT OR IGNORE INTO idempotency_log (..., status='RECEIVED', attempt_count=0, locked_at=NULL)`.
   - `SELECT * FROM idempotency_log WHERE event_id=? FOR UPDATE` (serializes concurrent deliveries across all Cloud Run containers).
   - If `status == 'PROCESSED'` or fresh `PROCESSING`, return `duplicate_skipped` immediately.
   - Otherwise update `status='PROCESSING'`, `attempt_count = COALESCE(attempt_count, 0) + 1`, `locked_at = now`, `last_error = ''` and commit Tx 1.

2. **Transaction 2 (Atomic Financial Settlement + Finalization):**
   - Re-locks `idempotency_log` row `FOR UPDATE` and re-verifies `status != 'PROCESSED'`.
   - Locks the target `bookings` / `payment_orders` / `refunds` rows `FOR UPDATE`.
   - Executes `_settle_webhook_payment_in_tx` (`payment.captured`), `_fail_webhook_payment_in_tx` (`payment.failed`), or `_settle_webhook_refund_in_tx` (`refund.processed`), including booking state validation, payment order capture, invoice generation, membership/entitlement activation, and `financial_ledger` insert.
   - Updates `idempotency_log` to `status='PROCESSED'`, `processed_at=finish_ts`, `locked_at=NULL`, `last_error=''` **inside the exact same transaction**.
   - Commits Tx 2 atomically: either **all** financial writes + `PROCESSED` succeed together, or **none** of them persist.

3. **Transaction 3 (Failure Recording — Only on Exception in Tx 2):**
   - Tx 2 automatically rolls back all booking, invoice, ledger, order, and refund mutations.
   - Tx 3 updates `idempotency_log` (`WHERE event_id=? AND status != 'PROCESSED'`) to `status='FAILED'`, `last_error=<truncated detail>`, `locked_at=NULL`, `updated_at=now`.
   - Writes `RAZORPAY_WEBHOOK_FAILED` audit entry and returns the appropriate error status (`409` for state conflicts, `500` for transient errors) so Razorpay's retry schedule re-delivers the event.

---

## 4. Backward Compatibility for Existing Production Rows

Migration `006` adds `status VARCHAR(32) NOT NULL DEFAULT 'PROCESSED'` to `idempotency_log`. Every historical webhook row already stored in production Neon prior to Migration `006` automatically defaults to `PROCESSED`, guaranteeing zero accidental reprocessing of previously settled payments or refunds.

---

## 5. Verification Evidence

- `test_p1_1_01_webhook_settlement_failure_marks_failed_and_succeeds_on_retry`: Verified simulated transient DB error marks `FAILED` with `0` ledger entries and `PENDING_PAYMENT` booking, then exact `event_id` retry transitions `FAILED -> PROCESSING -> PROCESSED` (`attempt_count=2`, `1` credit, `1` invoice).
- `test_p1_1_02_duplicate_webhook_after_processed_skipped_zero_duplicates`: Verified duplicate delivery returns `duplicate_skipped` with strictly `1` credit and `1` invoice.
- `test_p1_1_03_concurrent_duplicate_webhooks_single_settlement`: Verified 6 concurrent threads delivering the identical `event_id` produce strictly `1` `processed`, `5` `duplicate_skipped`, `1` credit, and `1` invoice.
- `test_p1_1_04_stale_processing_lease_crash_recovery_and_active_lease_protection`: Verified active `PROCESSING` lease is never stolen, while a lease older than `WEBHOOK_PROCESSING_TIMEOUT_SECONDS` recovers cleanly (`recovered_from_crash=True`) and logs `RAZORPAY_WEBHOOK_CRASH_RECOVERY`.
- `test_p1_7_01_migration_006_postgres_parity_for_update_and_zero_runtime_ddl`: Verified PostgreSQL `SELECT ... FOR UPDATE` emission and zero runtime DDL during webhook settlement.

---

## 6. Operational Recovery Runbook

- **Inspect stuck/failed events:** `SELECT event_id, event_type, status, attempt_count, last_error, locked_at, updated_at FROM idempotency_log WHERE status IN ('FAILED', 'PROCESSING') ORDER BY updated_at DESC;`
- **Automatic recovery:** Any event in `FAILED` succeeds automatically on Razorpay retry; any worker crash stuck in `PROCESSING` self-heals once `now - locked_at >= WEBHOOK_PROCESSING_TIMEOUT_SECONDS` (default 120s).
- **Remaining limitation:** If Razorpay exhausts its webhook retry window during an extended outage, an operator can safely replay the signed webhook payload from the Razorpay Dashboard; the `FAILED` / stale `PROCESSING` event will settle idempotently without manual DB edits.
