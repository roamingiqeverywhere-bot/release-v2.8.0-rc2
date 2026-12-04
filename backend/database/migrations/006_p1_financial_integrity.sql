-- ==============================================================================
-- RoamingIQ 2.5.0 Migration 006: P1 Financial Integrity & Global Concurrency
-- ==============================================================================
-- Strictly additive, idempotent, backward-compatible, non-destructive DDL:
--   * Zero DROP, TRUNCATE, or DELETE statements.
--   * Preserves all existing users, bookings, payments, refunds, ledger,
--     idempotency records, and audit logs.
--   * Pre-existing idempotency_log rows default to status='PROCESSED' so already-
--     settled events remain protected against replay.
-- ==============================================================================

-- 1. Durable Webhook Event State Machine (P1-1)
-- Tracks explicit lifecycle states: RECEIVED, PROCESSING, PROCESSED, FAILED,
-- plus retry count, error diagnostics, and crash-recovery lease timestamp.
ALTER TABLE idempotency_log ADD COLUMN IF NOT EXISTS status VARCHAR(32) NOT NULL DEFAULT 'PROCESSED';
ALTER TABLE idempotency_log ADD COLUMN IF NOT EXISTS attempt_count INTEGER NOT NULL DEFAULT 1;
ALTER TABLE idempotency_log ADD COLUMN IF NOT EXISTS last_error TEXT DEFAULT '';
ALTER TABLE idempotency_log ADD COLUMN IF NOT EXISTS locked_at DOUBLE PRECISION;
ALTER TABLE idempotency_log ADD COLUMN IF NOT EXISTS updated_at DOUBLE PRECISION;

CREATE INDEX IF NOT EXISTS idx_idempotency_log_status_locked
    ON idempotency_log(status, locked_at);

-- 2. Database-Enforced Cross-Instance Financial Integrity Uniqueness (P1-4)
-- Prevents concurrent multi-instance double-credit, double-debit, duplicate UTR
-- settlement, or duplicate active refund records even across independent Cloud Run containers.
CREATE UNIQUE INDEX IF NOT EXISTS idx_financial_ledger_booking_credit_unique
    ON financial_ledger(booking_id, transaction_type)
    WHERE transaction_type = 'CREDIT';

CREATE UNIQUE INDEX IF NOT EXISTS idx_financial_ledger_debit_tx_unique
    ON financial_ledger(booking_id, transaction_id, transaction_type)
    WHERE transaction_type = 'DEBIT';

CREATE UNIQUE INDEX IF NOT EXISTS idx_direct_upi_verified_utr_unique
    ON direct_upi_transactions(utr_number)
    WHERE status = 'VERIFIED' AND utr_number IS NOT NULL AND utr_number != '';

CREATE UNIQUE INDEX IF NOT EXISTS idx_refunds_active_booking_unique
    ON refunds(booking_id)
    WHERE status IN ('REQUESTED', 'APPROVED', 'SUBMITTED_TO_GATEWAY', 'PROCESSING', 'GATEWAY_CONFIRMED', 'REFUNDED');

-- 3. Global Rate Limiter Expiration Cleanup Index (P1-5)
CREATE INDEX IF NOT EXISTS idx_request_windows_window_start
    ON request_windows(window_start);
