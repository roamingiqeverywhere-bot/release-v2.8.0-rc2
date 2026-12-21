-- Add the package reservation expiry field used by the background expiry worker.
-- Additive and non-destructive: existing booking rows are preserved and remain NULL
-- until a new reservation explicitly receives an expiry timestamp.
ALTER TABLE bookings
    ADD COLUMN IF NOT EXISTS reservation_expires_at DOUBLE PRECISION;

CREATE INDEX IF NOT EXISTS idx_bookings_reservation_expires
    ON bookings(status, reservation_expires_at);
