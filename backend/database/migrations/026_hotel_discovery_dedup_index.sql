-- Read-only cross-source display deduplication; preserve each independent dataset.
CREATE INDEX IF NOT EXISTS idx_osm_accom_name_lower ON india_osm_accommodation (lower(name),active);
