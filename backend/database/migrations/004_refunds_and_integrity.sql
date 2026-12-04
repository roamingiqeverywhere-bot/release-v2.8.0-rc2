-- ============================================================================
-- RoamingIQ 2.5.0 — Refunds Lifecycle & Schema Integrity Migration
-- Migration ID: 004_refunds_and_integrity.sql
-- Strictly additive & idempotent (0 DROP TABLE, 0 TRUNCATE, 0 DELETE FROM).
-- Preserves all existing production tables, users, operators, bookings,
-- payments, financial ledgers, invoices, entitlements, chat/support history,
-- and Cloudinary media records.
-- ============================================================================

-- 1. Authoritative Refunds Lifecycle Table
CREATE TABLE IF NOT EXISTS refunds (
    id VARCHAR(64) PRIMARY KEY,
    booking_id VARCHAR(64) NOT NULL,
    user_id VARCHAR(64) NOT NULL,
    payment_transaction_id VARCHAR(128) DEFAULT '',
    payment_method VARCHAR(32) NOT NULL DEFAULT 'DIRECT_UPI',
    amount_inr INTEGER NOT NULL,
    reason TEXT NOT NULL DEFAULT '',
    status VARCHAR(32) NOT NULL DEFAULT 'REQUESTED',
    gateway_refund_id VARCHAR(128) DEFAULT '',
    requested_by VARCHAR(64) NOT NULL,
    processed_by VARCHAR(64) DEFAULT '',
    admin_notes TEXT DEFAULT '',
    created_at DOUBLE PRECISION NOT NULL,
    updated_at DOUBLE PRECISION NOT NULL,
    processed_at DOUBLE PRECISION
);

CREATE INDEX IF NOT EXISTS idx_refunds_booking ON refunds(booking_id, status);
CREATE INDEX IF NOT EXISTS idx_refunds_user ON refunds(user_id, created_at DESC);
CREATE INDEX IF NOT EXISTS idx_refunds_status ON refunds(status, created_at DESC);

-- 2. Ensure Profile & Booking Columns Exist Without Runtime ALTER TABLE
ALTER TABLE users ADD COLUMN IF NOT EXISTS firebase_uid VARCHAR(128) DEFAULT '';
ALTER TABLE users ADD COLUMN IF NOT EXISTS avatar_url TEXT DEFAULT '';
ALTER TABLE users ADD COLUMN IF NOT EXISTS bio TEXT DEFAULT '';

ALTER TABLE bookings ADD COLUMN IF NOT EXISTS passenger_count INTEGER NOT NULL DEFAULT 1;
ALTER TABLE bookings ADD COLUMN IF NOT EXISTS passenger_phone VARCHAR(32) DEFAULT '';
ALTER TABLE bookings ADD COLUMN IF NOT EXISTS notes TEXT DEFAULT '';
