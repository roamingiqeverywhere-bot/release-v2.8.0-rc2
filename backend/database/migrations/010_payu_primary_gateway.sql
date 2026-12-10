-- Migration 010: PayU Primary Payment Gateway Integration & Transaction Ledger
-- Strictly additive & non-destructive (no DROP, TRUNCATE, or DELETE).

CREATE TABLE IF NOT EXISTS payu_transactions (
    id VARCHAR(64) PRIMARY KEY,
    txnid VARCHAR(128) NOT NULL UNIQUE,
    booking_id VARCHAR(64) NOT NULL,
    user_id VARCHAR(64) NOT NULL,
    amount_inr DOUBLE PRECISION NOT NULL,
    original_amount_inr DOUBLE PRECISION NOT NULL DEFAULT 0,
    discount_amount_inr DOUBLE PRECISION NOT NULL DEFAULT 0,
    currency VARCHAR(16) NOT NULL DEFAULT 'INR',
    product_info VARCHAR(255) NOT NULL,
    firstname VARCHAR(128) NOT NULL DEFAULT '',
    email VARCHAR(255) NOT NULL DEFAULT '',
    phone VARCHAR(32) NOT NULL DEFAULT '',
    gateway_reference_id VARCHAR(128) DEFAULT '',
    bank_ref_num VARCHAR(128) DEFAULT '',
    payment_mode VARCHAR(64) DEFAULT '',
    status VARCHAR(32) NOT NULL DEFAULT 'INITIATED',
    verification_status VARCHAR(64) NOT NULL DEFAULT 'PENDING_VERIFICATION',
    environment VARCHAR(32) NOT NULL DEFAULT 'TEST',
    request_hash VARCHAR(256) NOT NULL DEFAULT '',
    response_hash VARCHAR(256) DEFAULT '',
    error_message TEXT DEFAULT '',
    raw_response_json TEXT DEFAULT '{}',
    callback_at DOUBLE PRECISION,
    verified_at DOUBLE PRECISION,
    created_at DOUBLE PRECISION NOT NULL,
    updated_at DOUBLE PRECISION NOT NULL
);

CREATE INDEX IF NOT EXISTS idx_payu_transactions_booking ON payu_transactions(booking_id, created_at DESC);
CREATE INDEX IF NOT EXISTS idx_payu_transactions_user ON payu_transactions(user_id, created_at DESC);
CREATE INDEX IF NOT EXISTS idx_payu_transactions_status ON payu_transactions(status, verification_status);
CREATE INDEX IF NOT EXISTS idx_payu_transactions_gateway_ref ON payu_transactions(gateway_reference_id);

CREATE TABLE IF NOT EXISTS payment_gateway_settings (
    id VARCHAR(64) PRIMARY KEY,
    primary_gateway VARCHAR(32) NOT NULL DEFAULT 'PAYU',
    payu_enabled INTEGER NOT NULL DEFAULT 1,
    payu_env VARCHAR(32) NOT NULL DEFAULT 'TEST',
    direct_upi_fallback_enabled INTEGER NOT NULL DEFAULT 1,
    merchant_key_configured INTEGER NOT NULL DEFAULT 0,
    merchant_salt_configured INTEGER NOT NULL DEFAULT 0,
    updated_by VARCHAR(64) NOT NULL DEFAULT 'SYSTEM',
    updated_at DOUBLE PRECISION NOT NULL
);

ALTER TABLE payment_orders ADD COLUMN IF NOT EXISTS gateway_txnid VARCHAR(128) DEFAULT '';
ALTER TABLE payment_orders ADD COLUMN IF NOT EXISTS gateway_ref_id VARCHAR(128) DEFAULT '';
ALTER TABLE bookings ADD COLUMN IF NOT EXISTS payment_gateway VARCHAR(32) DEFAULT 'PAYU';
