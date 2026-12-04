# RoamingIQ 2.5.0 — Authoritative Payment & Booking State Transitions

**Primary Implementation:**
- `backend/app/api/endpoints/payments.py` (`SETTLABLE_PAYMENT_STATES`, `ALREADY_PAID_STATES`, `TERMINAL_NON_PAYABLE_STATES`, `_validate_booking_payable_state`)
- `backend/app/api/endpoints/bookings.py` (`update_booking_status`)

---

## 1. Root Cause Fixed

Prior to P1-2, payment endpoints checked only `status == 'PAID'` in some paths while permitting payment order creation, verification, webhook settlement, or Direct UPI settlement against bookings that had already been `CANCELLED`, `REFUNDED`, `REFUND_PENDING`, or `REJECTED`. Furthermore, `update_booking_status` did not acquire a database row lock, allowing concurrent payment verification and booking cancellation to race into inconsistent states.

---

## 2. Canonical Booking Payment State Classification

| Classification | Booking States | Order Creation | Payment Verification / Webhook / Direct UPI Settlement | Direct Status Endpoint (`POST /bookings/{id}/status`) |
|---|---|---|---|---|
| **Settleable** | `PENDING`, `PENDING_PAYMENT`, `AWAITING_PAYMENT`, `AWAITING_UPI_VERIFICATION`, `PAYMENT_FAILED`, `APPROVED` | Allowed | Allowed (transitions atomically to `PAID`) | Allowed to `CANCELLED` (serialized via `FOR UPDATE`); NEVER allowed to set `PAID` directly (`403`) |
| **Already Paid** | `PAID`, `CONFIRMED` | Rejected (`409`) | Safe idempotent retry (`200`, `duplicate_prevented=True`) ONLY if same transaction/payment ID; different payment ID rejected (`409`) | Direct `CANCELLED` rejected (`409` — must use refund workflow) |
| **Terminal / Non-Payable** | `CANCELLED`, `REFUNDED`, `REFUND_PENDING`, `REJECTED` | **Rejected (`409`)** | **Rejected (`409`)** across Razorpay `verify_payment`, Razorpay `webhook`, Direct UPI `initiate`, `reconcile`, and `admin-verify` | Transitions out of `REFUNDED` rejected (`409`); `REFUND_PENDING -> CANCELLED` rejected (`409`) |
| **Unknown / Unrecognized** | Any other status | **Rejected (`409`)** | **Rejected (`409`)** | Rejected (`422`) |

---

## 3. Channel-by-Channel Enforcement Matrix

| Endpoint / Channel | Pre-Check | Under Exclusive DB Row Lock (`connect_write_tx` + `FOR UPDATE`) | Behavior on `CANCELLED` / `REFUNDED` / `REFUND_PENDING` / `REJECTED` |
|---|---|---|---|
| `POST /api/v1/payments/create-order` | `_validate_booking_payable_state` | Read-only creation gate (booking checked before Razorpay order creation) | HTTP `409 Conflict` + audit event |
| `POST /api/v1/payments/verify` | `_validate_booking_payable_state` (before calling Razorpay API) | Re-validates `_validate_booking_payable_state` under `bookings ... FOR UPDATE` | HTTP `409 Conflict`, zero ledger/invoice writes |
| `POST /api/v1/payments/webhook/razorpay` | Signature + durable intake | `_validate_booking_payable_state` inside atomic Tx 2 under `bookings ... FOR UPDATE` | HTTP `409 Conflict`, Tx 2 rolled back, event marked `FAILED` (zero credits, booking unchanged) |
| `POST /api/v1/payments/direct-upi/initiate` | `_validate_booking_payable_state` | Inside `connect_write_tx()` with `bookings ... FOR UPDATE` | HTTP `409 Conflict` |
| `POST /api/v1/payments/direct-upi/reconcile` | Signature + Active DB Admin JWT | `_validate_booking_payable_state` inside `connect_write_tx()` with `bookings ... FOR UPDATE` | HTTP `409 Conflict`, zero settlement |
| `POST /api/v1/payments/direct-upi/{id}/admin-verify` | Active DB Admin JWT | `_validate_booking_payable_state` inside `connect_write_tx()` with `bookings ... FOR UPDATE` | HTTP `409 Conflict`, zero settlement |
| `POST /api/v1/bookings/{id}/status` | Valid status + forbids direct `PAID` (`403`) | `SELECT * FROM bookings WHERE id=? FOR UPDATE` inside `connect_write_tx()` | Blocks `PAID`/`CONFIRMED`/`REFUND_PENDING` -> `CANCELLED` (`409`) and any mutation out of `REFUNDED` (`409`) |

---

## 4. Concurrent Payment vs. Cancellation Serialization

Because both `verify_payment` (Phase 3) and `update_booking_status` acquire an exclusive lock on the exact same `bookings` row via `connect_write_tx()` + `SELECT ... FOR UPDATE` (PostgreSQL) / `BEGIN IMMEDIATE` (SQLite), concurrent payment verification and booking cancellation can only resolve in one of two valid atomic outcomes:

1. **Payment commits first:** Booking becomes `PAID`, 1 `CREDIT` ledger entry + 1 invoice created; the waiting cancellation acquires the lock, reads `status == 'PAID'`, and fails safely with HTTP `409 Conflict` directing the caller to the refund flow.
2. **Cancellation commits first:** Booking becomes `CANCELLED`; the waiting payment verification acquires the lock, reads `status == 'CANCELLED'`, and fails safely with HTTP `409 Conflict` with 0 `CREDIT` ledger entries and 0 invoices.

No hybrid state (such as a `CANCELLED` booking with a `CREDIT` ledger entry, or a `PAID` booking overwritten to `CANCELLED` without a refund) is possible.

---

## 5. Verification Evidence

- `test_p1_2_01_cancelled_booking_rejected_across_all_payment_channels` — PASSED (6/6 channels rejected with `409`, 0 credits).
- `test_p1_2_02_refunded_refund_pending_and_rejected_blocked_and_paid_retry_idempotent` — PASSED (`REFUNDED`, `REFUND_PENDING`, `REJECTED` all rejected with `409`; idempotent retry on `PAID` returned `200` with `duplicate_prevented=True`).
- `test_p1_2_03_concurrent_payment_verification_and_cancellation_race_serialized` — PASSED across 4 parallel contention rounds (strictly 100% atomic outcomes, zero corrupted hybrid states).

---

## 6. Remaining Limitations

- If a customer captures funds at Razorpay *after* cancelling a booking in-app, RoamingIQ strictly refuses to resurrect the cancelled booking (`409`) and records the webhook event as `FAILED` for operator visibility so an auto/manual gateway refund can be issued via Razorpay Dashboard without falsely confirming a cancelled reservation.
