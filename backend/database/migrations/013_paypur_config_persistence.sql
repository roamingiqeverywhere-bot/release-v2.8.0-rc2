-- Add nullable admin overrides; NULL preserves environment-based defaults.
ALTER TABLE payment_gateway_settings ADD COLUMN IF NOT EXISTS paypur_enabled INTEGER;
ALTER TABLE payment_gateway_settings ADD COLUMN IF NOT EXISTS paypur_base_url TEXT;
