-- Source-supplied public business contact fields, blank when not provided.
ALTER TABLE india_accommodation_directory ADD COLUMN IF NOT EXISTS website TEXT NOT NULL DEFAULT '';
ALTER TABLE india_accommodation_directory ADD COLUMN IF NOT EXISTS phone TEXT NOT NULL DEFAULT '';
