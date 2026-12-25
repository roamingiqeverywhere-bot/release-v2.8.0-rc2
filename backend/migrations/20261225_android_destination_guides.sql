-- Store detailed Android-curated destination guides separately from public previews.
ALTER TABLE destinations ADD COLUMN IF NOT EXISTS guide_json TEXT NOT NULL DEFAULT '{}';
