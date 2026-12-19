-- Additive, non-destructive server booking quote persistence.
-- Quotes are bound to one customer, expire after ten minutes, and can be consumed once.
CREATE TABLE IF NOT EXISTS booking_quotes (
    id TEXT PRIMARY KEY,
    user_id TEXT NOT NULL,
    category TEXT NOT NULL CHECK (category IN ('STAY','BUS')),
    item_id TEXT NOT NULL,
    sub_item_id TEXT NOT NULL DEFAULT '',
    travel_date TEXT NOT NULL,
    checkout_date TEXT NOT NULL DEFAULT '',
    passenger_count INTEGER NOT NULL CHECK (passenger_count BETWEEN 1 AND 20),
    amount_inr INTEGER NOT NULL CHECK (amount_inr > 0),
    operator_id TEXT NOT NULL DEFAULT '',
    expires_at DOUBLE PRECISION NOT NULL,
    consumed_at DOUBLE PRECISION,
    created_at DOUBLE PRECISION NOT NULL
);

CREATE INDEX IF NOT EXISTS idx_booking_quotes_owner_expiry
    ON booking_quotes(user_id, expires_at, consumed_at);

ALTER TABLE bookings ADD COLUMN checkout_date TEXT NOT NULL DEFAULT '';
