-- RoamingIQ public operator application intake and admin review.
CREATE TABLE IF NOT EXISTS operator_applications (
 id TEXT PRIMARY KEY, business_name TEXT NOT NULL, category TEXT NOT NULL,
 contact_name TEXT NOT NULL, contact_email TEXT NOT NULL, phone TEXT NOT NULL,
 city TEXT NOT NULL, website TEXT NOT NULL DEFAULT '', message TEXT NOT NULL DEFAULT '',
 status TEXT NOT NULL DEFAULT 'PENDING', admin_notes TEXT NOT NULL DEFAULT '',
 reviewed_by TEXT NOT NULL DEFAULT '', created_at DOUBLE PRECISION NOT NULL,
 updated_at DOUBLE PRECISION NOT NULL, reviewed_at DOUBLE PRECISION
);
CREATE INDEX IF NOT EXISTS idx_operator_applications_status_created ON operator_applications(status, created_at);
