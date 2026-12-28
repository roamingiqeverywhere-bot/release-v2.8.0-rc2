-- Separate discovery dataset: never writes to sellable inventory.
CREATE TABLE IF NOT EXISTS india_accommodation_directory (
    source_id TEXT PRIMARY KEY,
    name TEXT NOT NULL,
    category TEXT NOT NULL,
    locality TEXT NOT NULL DEFAULT '',
    region TEXT NOT NULL DEFAULT '',
    address TEXT NOT NULL DEFAULT '',
    postcode TEXT NOT NULL DEFAULT '',
    latitude DOUBLE PRECISION NOT NULL,
    longitude DOUBLE PRECISION NOT NULL,
    confidence DOUBLE PRECISION NOT NULL,
    operating_status TEXT NOT NULL DEFAULT 'unknown',
    source_release TEXT NOT NULL,
    imported_at DOUBLE PRECISION NOT NULL,
    active INTEGER NOT NULL DEFAULT 1
);
CREATE INDEX IF NOT EXISTS idx_india_accom_category ON india_accommodation_directory (active, category);
CREATE INDEX IF NOT EXISTS idx_india_accom_city ON india_accommodation_directory (locality, region);
CREATE INDEX IF NOT EXISTS idx_india_accom_coordinates ON india_accommodation_directory (latitude, longitude);
