-- Additive PayPur settings required by the admin payment controls.
-- Keep both columns nullable so existing Cloud Run environment defaults remain authoritative
-- until a Super Admin explicitly saves an override in the control centre.
ALTER TABLE payment_gateway_settings
    ADD COLUMN IF NOT EXISTS paypur_enabled BOOLEAN;

ALTER TABLE payment_gateway_settings
    ADD COLUMN IF NOT EXISTS paypur_base_url TEXT;

-- Mark admin-saved plan rows as part of the new time-based itinerary catalogue.
ALTER TABLE membership_plans
    ADD COLUMN IF NOT EXISTS catalog_version INTEGER NOT NULL DEFAULT 1;

ALTER TABLE membership_plans ALTER COLUMN catalog_version SET DEFAULT 1;
UPDATE membership_plans SET catalog_version=1 WHERE catalog_version IS NULL OR catalog_version=2;
