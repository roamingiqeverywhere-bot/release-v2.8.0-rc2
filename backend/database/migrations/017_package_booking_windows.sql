-- Add a shared, admin-configured capacity pool for flexible package travel dates.
-- Existing package_departures and bookings rows are not altered.
CREATE TABLE IF NOT EXISTS package_booking_windows (
    id VARCHAR(64) PRIMARY KEY,
    package_id VARCHAR(64) NOT NULL UNIQUE REFERENCES packages(id) ON DELETE CASCADE,
    window_start_date VARCHAR(10) NOT NULL,
    window_end_date VARCHAR(10) NOT NULL,
    available_slots INTEGER NOT NULL CHECK (available_slots >= 0),
    total_capacity INTEGER NOT NULL CHECK (total_capacity >= 0),
    status VARCHAR(32) NOT NULL DEFAULT 'AVAILABLE',
    updated_at DOUBLE PRECISION NOT NULL,
    CHECK (window_end_date > window_start_date),
    CHECK (available_slots <= total_capacity)
);
CREATE INDEX IF NOT EXISTS idx_package_booking_windows_dates
    ON package_booking_windows(window_start_date, window_end_date, status);
