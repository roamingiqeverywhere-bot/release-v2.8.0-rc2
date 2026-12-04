-- ==============================================================================
-- RoamingIQ 2.5.0 & 2.6 Additive Migration 008: Google Pay UPI & Intelligence Center
-- ==============================================================================
-- Strictly additive, idempotent, backward-compatible, non-destructive DDL:
--   * Zero DROP, TRUNCATE, or DELETE statements.
--   * Preserves all historical Razorpay and Direct UPI transactions, bookings,
--     invoices, refunds, and financial ledger entries untouched.
--   * Adds Google Pay direct UPI attempt metadata, verification lifecycle,
--     30-minute reservation expiration tracking, immutable payment_audit_logs,
--     system_alerts, and performance analytical indexes.
-- ==============================================================================

ALTER TABLE direct_upi_transactions ADD COLUMN IF NOT EXISTS transaction_ref VARCHAR(128) DEFAULT '';
ALTER TABLE direct_upi_transactions ADD COLUMN IF NOT EXISTS currency VARCHAR(16) NOT NULL DEFAULT 'INR';
ALTER TABLE direct_upi_transactions ADD COLUMN IF NOT EXISTS payment_app VARCHAR(32) NOT NULL DEFAULT 'GOOGLE_PAY';
ALTER TABLE direct_upi_transactions ADD COLUMN IF NOT EXISTS payment_app_package VARCHAR(128) NOT NULL DEFAULT 'com.google.android.apps.nbu.paisa.user';
ALTER TABLE direct_upi_transactions ADD COLUMN IF NOT EXISTS upi_txn_id VARCHAR(128) DEFAULT '';
ALTER TABLE direct_upi_transactions ADD COLUMN IF NOT EXISTS gpay_response_status VARCHAR(64) DEFAULT '';
ALTER TABLE direct_upi_transactions ADD COLUMN IF NOT EXISTS gpay_approval_ref_no VARCHAR(128) DEFAULT '';
ALTER TABLE direct_upi_transactions ADD COLUMN IF NOT EXISTS gpay_raw_response TEXT DEFAULT '';
ALTER TABLE direct_upi_transactions ADD COLUMN IF NOT EXISTS verification_status VARCHAR(64) NOT NULL DEFAULT 'PENDING_VERIFICATION';
ALTER TABLE direct_upi_transactions ADD COLUMN IF NOT EXISTS initiated_at DOUBLE PRECISION;
ALTER TABLE direct_upi_transactions ADD COLUMN IF NOT EXISTS response_received_at DOUBLE PRECISION;
ALTER TABLE direct_upi_transactions ADD COLUMN IF NOT EXISTS failure_reason TEXT DEFAULT '';
ALTER TABLE direct_upi_transactions ADD COLUMN IF NOT EXISTS reconciliation_evidence TEXT DEFAULT '';
ALTER TABLE direct_upi_transactions ADD COLUMN IF NOT EXISTS updated_at DOUBLE PRECISION;
ALTER TABLE direct_upi_transactions ADD COLUMN IF NOT EXISTS expires_at DOUBLE PRECISION;

ALTER TABLE bookings ADD COLUMN IF NOT EXISTS reservation_expires_at DOUBLE PRECISION;

CREATE TABLE IF NOT EXISTS payment_audit_logs (
    id VARCHAR(64) PRIMARY KEY,
    payment_id VARCHAR(64) NOT NULL,
    booking_id VARCHAR(64) NOT NULL,
    actor_id VARCHAR(64) DEFAULT '',
    actor_role VARCHAR(32) NOT NULL DEFAULT 'SYSTEM',
    event_type VARCHAR(64) NOT NULL,
    previous_status VARCHAR(64) DEFAULT '',
    new_status VARCHAR(64) DEFAULT '',
    details_json TEXT NOT NULL DEFAULT '{}',
    created_at DOUBLE PRECISION NOT NULL
);

CREATE TABLE IF NOT EXISTS system_alerts (
    id TEXT PRIMARY KEY,
    category TEXT NOT NULL,
    severity TEXT NOT NULL DEFAULT 'WARNING',
    message TEXT NOT NULL,
    details_json TEXT DEFAULT '{}',
    status TEXT NOT NULL DEFAULT 'UNREAD',
    created_at REAL NOT NULL,
    resolved_at REAL,
    resolved_by TEXT
);

CREATE UNIQUE INDEX IF NOT EXISTS idx_direct_upi_transaction_ref_unique
    ON direct_upi_transactions(transaction_ref)
    WHERE transaction_ref IS NOT NULL AND transaction_ref != '';

CREATE INDEX IF NOT EXISTS idx_direct_upi_verification_status
    ON direct_upi_transactions(verification_status, created_at DESC);

CREATE INDEX IF NOT EXISTS idx_direct_upi_expires_at
    ON direct_upi_transactions(expires_at);

CREATE INDEX IF NOT EXISTS idx_bookings_reservation_expires
    ON bookings(status, reservation_expires_at);

CREATE INDEX IF NOT EXISTS idx_payment_audit_logs_payment
    ON payment_audit_logs(payment_id, created_at DESC);

CREATE INDEX IF NOT EXISTS idx_payment_audit_logs_booking
    ON payment_audit_logs(booking_id, created_at DESC);

CREATE INDEX IF NOT EXISTS idx_system_alerts_status_severity ON system_alerts(status, severity);
CREATE INDEX IF NOT EXISTS idx_system_alerts_category ON system_alerts(category);
CREATE INDEX IF NOT EXISTS idx_system_alerts_created_at ON system_alerts(created_at);

CREATE INDEX IF NOT EXISTS idx_bookings_status_created ON bookings(status, created_at);
CREATE INDEX IF NOT EXISTS idx_bookings_operator_status ON bookings(operator_id, status);
CREATE INDEX IF NOT EXISTS idx_direct_upi_status_verified ON direct_upi_transactions(verification_status, created_at);
CREATE INDEX IF NOT EXISTS idx_users_created_at ON users(created_at);
