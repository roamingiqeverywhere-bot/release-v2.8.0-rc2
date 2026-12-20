-- Bring PostgreSQL bus schedule schema in line with SQLite runtime schema.
-- Existing schedules retain the same default visibility as the established SQLite schema.
ALTER TABLE private_bus_schedules
    ADD COLUMN IF NOT EXISTS approval_status VARCHAR(32) NOT NULL DEFAULT 'APPROVED';
