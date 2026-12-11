-- Migration 012: Individual staff admin permission grants
-- Additive only. Grants are assigned to identified staff accounts and can be revoked
-- without changing the user's base role. SUPERADMIN remains the only wildcard role.

CREATE TABLE IF NOT EXISTS admin_permission_grants (
    staff_user_id VARCHAR(64) NOT NULL,
    permission_key VARCHAR(128) NOT NULL,
    granted_by VARCHAR(64) NOT NULL,
    granted_at DOUBLE PRECISION NOT NULL,
    updated_at DOUBLE PRECISION NOT NULL,
    is_active INTEGER NOT NULL DEFAULT 1,
    PRIMARY KEY (staff_user_id, permission_key)
);

CREATE INDEX IF NOT EXISTS idx_admin_permission_grants_active
    ON admin_permission_grants(staff_user_id, is_active, permission_key);
