-- Migration 011: PayPur UPI Payment Gateway Integration & Transaction Ledger
-- Strictly additive & non-destructive (no DROP, TRUNCATE, or DELETE).

CREATE TABLE IF NOT EXISTS paypur_transactions (
    id VARCHAR(64) PRIMARY KEY,
    order_id VARCHAR(128) NOT NULL UNIQUE,
    txn_id VARCHAR(128) UNIQUE,
    booking_id VARCHAR(64) NOT NULL,
    user_id VARCHAR(64) NOT NULL,
    amount_inr DOUBLE PRECISION NOT NULL,
    currency VARCHAR(16) NOT NULL DEFAULT 'INR',
    product_info VARCHAR(255) NOT NULL,
    firstname VARCHAR(128) NOT NULL DEFAULT '',
    email VARCHAR(255) NOT NULL DEFAULT '',
    phone VARCHAR(32) NOT NULL DEFAULT '',
    pay_url TEXT NOT NULL DEFAULT '',
    cancel_token TEXT DEFAULT '',
    status VARCHAR(32) NOT NULL DEFAULT 'INITIATED',
    verification_status VARCHAR(64) NOT NULL DEFAULT 'PENDING_VERIFICATION',
    response_json TEXT DEFAULT '{}',
    callback_at DOUBLE PRECISION,
    verified_at DOUBLE PRECISION,
    created_at DOUBLE PRECISION NOT NULL,
    updated_at DOUBLE PRECISION NOT NULL
);

CREATE INDEX IF NOT EXISTS idx_paypur_transactions_booking ON paypur_transactions(booking_id, created_at DESC);
CREATE INDEX IF NOT EXISTS idx_paypur_transactions_user ON paypur_transactions(user_id, created_at DESC);
CREATE INDEX IF NOT EXISTS idx_paypur_transactions_status ON paypur_transactions(status, verification_status);
CREATE INDEX IF NOT EXISTS idx_paypur_transactions_txn_id ON paypur_transactions(txn_id);

ALTER TABLE payment_orders ADD COLUMN IF NOT EXISTS paypur_order_id VARCHAR(128) DEFAULT '';
ALTER TABLE payment_orders ADD COLUMN IF NOT EXISTS paypur_txn_id VARCHAR(128) DEFAULT '';
ALTER TABLE bookings ADD COLUMN IF NOT EXISTS payment_gateway VARCHAR(32) DEFAULT 'LEGACY';

-- Preserve historical booking payment classification without forcing PAYPUR onto legacy records
UPDATE bookings SET payment_gateway = 'RAZORPAY' WHERE (payment_gateway IS NULL OR payment_gateway = 'LEGACY') AND payment_mode LIKE '%RAZORPAY%';
UPDATE bookings SET payment_gateway = 'PAYU' WHERE (payment_gateway IS NULL OR payment_gateway = 'LEGACY') AND payment_mode LIKE '%PAYU%';
UPDATE bookings SET payment_gateway = 'DIRECT_UPI' WHERE (payment_gateway IS NULL OR payment_gateway = 'LEGACY') AND (payment_mode LIKE '%UPI%' OR payment_mode LIKE '%DIRECT%');
