-- ODbL source stored independently of the Overture permissive dataset.
CREATE TABLE IF NOT EXISTS india_osm_accommodation (
    source_id TEXT PRIMARY KEY, name TEXT NOT NULL, category TEXT NOT NULL,
    locality TEXT NOT NULL DEFAULT '', region TEXT NOT NULL DEFAULT '',
    address TEXT NOT NULL DEFAULT '', postcode TEXT NOT NULL DEFAULT '',
    latitude DOUBLE PRECISION NOT NULL, longitude DOUBLE PRECISION NOT NULL,
    website TEXT NOT NULL DEFAULT '', phone TEXT NOT NULL DEFAULT '',
    source_release TEXT NOT NULL, imported_at DOUBLE PRECISION NOT NULL,
    active INTEGER NOT NULL DEFAULT 1
);
CREATE INDEX IF NOT EXISTS idx_osm_accom_category ON india_osm_accommodation (active, category);
CREATE INDEX IF NOT EXISTS idx_osm_accom_locality ON india_osm_accommodation (locality, region);
CREATE INDEX IF NOT EXISTS idx_osm_accom_coords ON india_osm_accommodation (latitude, longitude);
