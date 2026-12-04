-- ==============================================================================
-- RoamingIQ 2.5.0 Migration 005: P0 Security Hardening (Strictly Additive)
-- ==============================================================================
-- Safe for existing production databases:
--   * Strictly additive (CREATE TABLE IF NOT EXISTS, ALTER TABLE ... ADD COLUMN
--     IF NOT EXISTS, CREATE [UNIQUE] INDEX IF NOT EXISTS).
--   * Zero DROP, TRUNCATE, or DELETE statements.
--   * Preserves all existing users, bookings, payments, refunds, ledger, and audit data.
-- ==============================================================================

-- 1. Authoritative Razorpay Payment Order Persistence (P0-1)
-- Binds each generated Razorpay order_id to its exact booking_id, owner user_id,
-- server-calculated amount (INR & paise), currency, and verified payment_id.
CREATE TABLE IF NOT EXISTS payment_orders (
    order_id VARCHAR(128) PRIMARY KEY,
    booking_id VARCHAR(64) NOT NULL,
    user_id VARCHAR(64) NOT NULL,
    gateway VARCHAR(32) NOT NULL DEFAULT 'RAZORPAY',
    amount_inr INTEGER NOT NULL,
    amount_paise INTEGER NOT NULL,
    currency VARCHAR(16) NOT NULL DEFAULT 'INR',
    status VARCHAR(32) NOT NULL DEFAULT 'CREATED',
    payment_id VARCHAR(128) DEFAULT '',
    mode VARCHAR(32) NOT NULL DEFAULT 'PRODUCTION',
    created_at DOUBLE PRECISION NOT NULL,
    verified_at DOUBLE PRECISION
);

CREATE INDEX IF NOT EXISTS idx_payment_orders_booking
    ON payment_orders(booking_id, created_at DESC);

CREATE UNIQUE INDEX IF NOT EXISTS idx_payment_orders_payment_id_unique
    ON payment_orders(payment_id)
    WHERE payment_id IS NOT NULL AND payment_id != '';

-- 2. Authoritative Refund Gateway Confirmation Tracking (P0-3)
-- Distinguishes external submission (SUBMITTED_TO_GATEWAY) from authoritative
-- gateway confirmation (GATEWAY_CONFIRMED / REFUNDED) or manual bank/UPI settlement.
ALTER TABLE refunds ADD COLUMN IF NOT EXISTS confirmation_source VARCHAR(64) DEFAULT '';
ALTER TABLE refunds ADD COLUMN IF NOT EXISTS gateway_confirmed_at DOUBLE PRECISION;

-- 3. AI Retrieval Audit Index (P0-2)
CREATE INDEX IF NOT EXISTS idx_ai_retrieval_logs_user
    ON ai_retrieval_logs(user_id, created_at DESC);
