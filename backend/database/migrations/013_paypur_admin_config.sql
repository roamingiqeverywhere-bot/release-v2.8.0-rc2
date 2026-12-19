-- Persist SUPERADMIN-controlled PayPur enablement and provider base URL.
-- Nullable columns preserve environment-variable fallback for installations not yet configured.
-- IF NOT EXISTS is translated by the migration runner for SQLite and native on PostgreSQL.
ALTER TABLE payment_gateway_settings ADD COLUMN IF NOT EXISTS paypur_enabled INTEGER;
ALTER TABLE payment_gateway_settings ADD COLUMN IF NOT EXISTS paypur_base_url TEXT;
