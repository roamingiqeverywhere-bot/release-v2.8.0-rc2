-- Persist SUPERADMIN-controlled PayPur enablement and provider base URL.
-- Nullable columns preserve environment-variable fallback for installations not yet configured.
ALTER TABLE payment_gateway_settings ADD COLUMN paypur_enabled INTEGER;
ALTER TABLE payment_gateway_settings ADD COLUMN paypur_base_url TEXT;
