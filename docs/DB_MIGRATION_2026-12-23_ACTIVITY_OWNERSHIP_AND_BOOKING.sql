-- RoamingIQ additive production schema repair: package/activity ownership and booking metadata.
-- Safe to re-run. Adds columns used by current package/activity booking endpoints.
-- Does not rewrite, delete, or reassign existing customer, booking, package, or payment records.

ALTER TABLE bookings
    ADD COLUMN IF NOT EXISTS updated_at DOUBLE PRECISION;

ALTER TABLE bookings
    ADD COLUMN IF NOT EXISTS checkout_date TEXT NOT NULL DEFAULT '';

ALTER TABLE packages
    ADD COLUMN IF NOT EXISTS operator_id TEXT NOT NULL DEFAULT '';

ALTER TABLE packages
    ADD COLUMN IF NOT EXISTS operator_name TEXT NOT NULL DEFAULT '';

ALTER TABLE activities
    ADD COLUMN IF NOT EXISTS operator_id TEXT NOT NULL DEFAULT '';

ALTER TABLE activities
    ADD COLUMN IF NOT EXISTS updated_at DOUBLE PRECISION;

ALTER TABLE operators
    ADD COLUMN IF NOT EXISTS operator_type TEXT NOT NULL DEFAULT 'STAYS_PROVIDER';

-- Post-migration verification:
SELECT table_name, column_name
FROM information_schema.columns
WHERE table_schema = 'public'
  AND (
      (table_name = 'bookings' AND column_name IN ('updated_at', 'checkout_date'))
      OR (table_name = 'packages' AND column_name IN ('operator_id', 'operator_name'))
      OR (table_name = 'activities' AND column_name IN ('operator_id', 'updated_at'))
      OR (table_name = 'operators' AND column_name = 'operator_type')
  )
ORDER BY table_name, column_name;
