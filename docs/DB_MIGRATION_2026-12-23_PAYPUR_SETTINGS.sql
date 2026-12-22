-- Additive PayPur settings required by the admin payment controls.
-- Keep both columns nullable so existing Cloud Run environment defaults remain authoritative
-- until a Super Admin explicitly saves an override in the control centre.
ALTER TABLE payment_gateway_settings
    ADD COLUMN IF NOT EXISTS paypur_enabled BOOLEAN;

ALTER TABLE payment_gateway_settings
    ADD COLUMN IF NOT EXISTS paypur_base_url TEXT;
