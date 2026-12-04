-- Migration 009: AI Planner saved_trips persistence & Explore destination metadata fields
-- Strictly additive & non-destructive (no DROP, TRUNCATE, or DELETE).

CREATE TABLE IF NOT EXISTS saved_trips (
    id TEXT PRIMARY KEY,
    user_id TEXT NOT NULL,
    title TEXT NOT NULL,
    destination TEXT NOT NULL,
    params_json TEXT NOT NULL DEFAULT '{}',
    itinerary_json TEXT NOT NULL DEFAULT '{}',
    created_at DOUBLE PRECISION NOT NULL
);

CREATE INDEX IF NOT EXISTS idx_saved_trips_user_created
    ON saved_trips (user_id, created_at DESC);

ALTER TABLE destinations ADD COLUMN IF NOT EXISTS avg_cost_per_day_inr INTEGER NOT NULL DEFAULT 2500;
ALTER TABLE destinations ADD COLUMN IF NOT EXISTS rating REAL NOT NULL DEFAULT 4.6;
