# RoamingIQ 2.5.0 — Financial Concurrency & Multi-Instance Safety Audit

**Target Runtime:** Google Cloud Run (horizontally autoscaled stateless containers) + Neon PostgreSQL  
**Local/Test Parity:** SQLite 3.40.1 with `BEGIN IMMEDIATE` + `PRAGMA busy_timeout=30000`  
**Audit Scope:** Payment verification, Razorpay webhooks, Direct UPI initiation/reconciliation/admin verification, booking cancellation, refund processing, and global chat/Gemini rate limiting.

---

## 1. Root Cause Fixed

Previously, `backend/app/api/endpoints/payments.py` relied on two process-local locks (`_PAYMENT_VERIFY_LOCK = threading.Lock()` and `_REFUND_PROCESS_LOCK = threading.Lock()`), and `backend/app/core/rate_limiter.py` stored rate-limit counters in process-local Python memory. Under Cloud Run autoscaling (2+ containers), process-local locks provide **zero** cross-container mutual exclusion, allowing concurrent requests arriving at separate containers to race into duplicate credits, duplicate refunds, cancelled-booking payments, or unthrottled Gemini spend.

---

## 2. Concurrency Architecture (Before vs. After)

| Financial / Quota Operation | Before (Single-Instance Only) | After (Cross-Instance Safe) | Database Enforcement Layer |
|---|---|---|---|
| **Razorpay Payment Verification (`verify_payment`)** | `_PAYMENT_VERIFY_LOCK` (`threading.Lock`) | Removed thread lock; `connect_write_tx()` + `SELECT ... FOR UPDATE` on `bookings` and `payment_orders` | Partial unique index `idx_financial_ledger_booking_credit_unique` + `idx_payment_orders_payment_id_unique` |
| **Razorpay Webhook (`razorpay_webhook`)** | Pre-settlement `INSERT` into `idempotency_log` without lease lock | Tx 1 `idempotency_log ... FOR UPDATE` lease claim (`PROCESSING`); Tx 2 atomic `bookings`/`payment_orders`/`refunds ... FOR UPDATE` + `PROCESSED` commit | `idempotency_log(event_id)` PK + `idx_financial_ledger_booking_credit_unique` + `idx_financial_ledger_debit_tx_unique` |
| **Booking Cancellation vs. Payment (`update_booking_status`)** | Unlocked `connect()` update | `connect_write_tx()` + `SELECT * FROM bookings WHERE id=? FOR UPDATE` | Exclusive row lock serializes cancel and pay atomically |
| **Direct UPI Initiation, Reconciliation & Admin Verification** | Unlocked `connect()` updates | `connect_write_tx()` + `SELECT ... FOR UPDATE` on `direct_upi_transactions` and `bookings` | Partial unique index `idx_direct_upi_verified_utr_unique` + `idx_financial_ledger_booking_credit_unique` |
| **Refund Request & Processing (`request_refund`, `process_refund`)** | `_REFUND_PROCESS_LOCK` (`threading.Lock`) | Removed thread lock; `connect_write_tx()` + `SELECT ... FOR UPDATE` on `refunds` and `bookings` | Partial unique index `idx_refunds_active_booking_unique` + `idx_financial_ledger_debit_tx_unique` |
| **Chat & Gemini Global Rate Limiting (`rate_limiter.py`, `db.py`)** | Process-local `collections.deque` in memory | Single atomic SQL upsert `INSERT INTO request_windows ... ON CONFLICT (client_key) DO UPDATE ... RETURNING request_count` | `request_windows(client_key)` PK + `idx_request_windows_window_start`; fail-closed HTTP `503` on DB outage |

---

## 3. Database-Level Uniqueness Guarantees (Migrations 005 & 006)

All concurrency invariants are backed by PostgreSQL partial unique indexes so even anomalous retries or race conditions cannot corrupt financial totals:

1. **`idx_payment_orders_payment_id_unique`** *(Migration 005)* — Prevents any Razorpay `payment_id` from being bound to more than one order/booking.
2. **`idx_financial_ledger_booking_credit_unique`** *(Migration 006)* — Enforces strictly at most **one** `CREDIT` row per `booking_id` (`WHERE transaction_type = 'CREDIT'`).
3. **`idx_financial_ledger_debit_tx_unique`** *(Migration 006)* — Enforces strictly at most **one** `DEBIT` row per `(booking_id, transaction_id)` (`WHERE transaction_type = 'DEBIT'`).
4. **`idx_direct_upi_verified_utr_unique`** *(Migration 006)* — Enforces strictly at most **one** `VERIFIED` Direct UPI transaction per bank `utr_number`.
5. **`idx_refunds_active_booking_unique`** *(Migration 006)* — Enforces strictly at most **one** active/completed refund row per `booking_id` (`WHERE status IN ('REQUESTED','APPROVED','SUBMITTED_TO_GATEWAY','PROCESSING','GATEWAY_CONFIRMED','REFUNDED')`).

---

## 4. Deadlock & Lock-Duration Hygiene

- **External Network I/O Outside DB Locks:** All outbound Razorpay HTTPS calls (`_fetch_razorpay_payment_details`, `_fetch_razorpay_refund_details`, order creation) and post-commit Firestore syncs execute strictly **outside** `connect_write_tx()` so DB row locks are held only for millisecond-scale local SQL transactions.
- **Audit Logging Outside Write Transactions:** `log_security_event()` executes after `connect_write_tx()` commits or rolls back, preventing nested write transactions and SQLite write-lock contention.
- **Consistent Lock Ordering:** Financial endpoints consistently lock `idempotency_log` (if webhook) -> `bookings` -> child financial records (`payment_orders`, `direct_upi_transactions`, `refunds`) in a deterministic order to minimize deadlock risk.
- **Unique-Constraint Conflict Handling:** All write transactions catch PostgreSQL (`UniqueViolation` / `23505`) and SQLite (`IntegrityError`) uniqueness violations cleanly, converting them into idempotent `200` responses (when the exact same transaction already settled) or deterministic `409 Conflict` responses.

---

## 5. Static & Runtime Concurrency Verification

- **Static Check:** Confirmed `payments.py` contains **0** occurrences of `_PAYMENT_VERIFY_LOCK`, `_REFUND_PROCESS_LOCK`, `import threading`, or `threading.Lock`.
- **PostgreSQL Dialect Check (`test_p1_7_01`):** Confirmed `SELECT ... FOR UPDATE` SQL is emitted under PostgreSQL connections and `INSERT INTO request_windows ... ON CONFLICT (client_key) DO UPDATE ... RETURNING request_count` executes with **0** runtime DDL statements.
- **Multi-Session Contention Tests:**
  - `test_p1_1_03`: 6 parallel webhook deliveries -> strictly `1` settlement, `5` `duplicate_skipped`, `1` credit, `1` invoice.
  - `test_p1_2_03`: 4 parallel `verify_payment` vs. `CANCELLED` races -> 100% clean atomic serialization, `0` hybrid states.
  - `test_p1_4_01`: 8 parallel `verify_payment` calls across independent sessions -> strictly `1` credit, `1` invoice, `7` `duplicate_prevented=True`.
  - `test_p1_4_02`: 6 parallel `process_refund` calls across independent sessions -> strictly `1` `REFUNDED`, `5` HTTP `409`, `1` debit.
  - `test_p1_5_01`: 2 independent `DatabaseRateLimiter` instances -> exact shared global quota enforcement, namespace isolation, window expiration, and expired-row cleanup.

---

## 6. Remaining Limitations

- Production concurrency verification in this workspace used multi-threaded independent SQLite sessions (`BEGIN IMMEDIATE`) plus `StrictPostgresConnection` dialect enforcement (no live Neon connection permitted during this offline workspace task). A post-migration smoke check against Neon during the coordinated rollout window will confirm live PostgreSQL `FOR UPDATE` behavior under production pooling.
