-- RoamingIQ 2.5.0 Additive Migration 007
-- Strictly non-destructive (CREATE TABLE IF NOT EXISTS / CREATE INDEX IF NOT EXISTS only).
-- Preserves all historical tables, rows, and migrations 001-006 untouched.
-- Adds:
--   1. fcm_device_tokens: Multi-device FCM registration & stale-token cleanup lifecycle.
--   2. private_storage_objects: PostgreSQL metadata registry for private Firebase Storage documents
--      (invoices, operator KYC docs, support attachments, operational documents) separated cleanly
--      from Cloudinary public media_assets.

CREATE TABLE IF NOT EXISTS fcm_device_tokens (
    id VARCHAR(64) PRIMARY KEY,
    user_id VARCHAR(64) NOT NULL,
    fcm_token TEXT UNIQUE NOT NULL,
    device_id VARCHAR(128) DEFAULT '',
    device_type VARCHAR(32) NOT NULL DEFAULT 'ANDROID',
    platform VARCHAR(32) NOT NULL DEFAULT 'ANDROID',
    is_active INTEGER NOT NULL DEFAULT 1,
    created_at DOUBLE PRECISION NOT NULL,
    updated_at DOUBLE PRECISION NOT NULL
);

CREATE INDEX IF NOT EXISTS idx_fcm_device_tokens_user_active
    ON fcm_device_tokens (user_id, is_active);

CREATE INDEX IF NOT EXISTS idx_fcm_device_tokens_device
    ON fcm_device_tokens (user_id, device_id);

CREATE TABLE IF NOT EXISTS private_storage_objects (
    id VARCHAR(64) PRIMARY KEY,
    object_path TEXT UNIQUE NOT NULL,
    bucket VARCHAR(255) NOT NULL,
    category VARCHAR(64) NOT NULL,
    owner_user_id VARCHAR(64) NOT NULL,
    operator_id VARCHAR(64) DEFAULT '',
    booking_id VARCHAR(64) DEFAULT '',
    support_thread_id VARCHAR(64) DEFAULT '',
    filename VARCHAR(255) NOT NULL,
    content_type VARCHAR(128) NOT NULL,
    size_bytes INTEGER NOT NULL DEFAULT 0,
    sha256 VARCHAR(64) DEFAULT '',
    storage_provider VARCHAR(32) NOT NULL DEFAULT 'FIREBASE_STORAGE',
    visibility VARCHAR(32) NOT NULL DEFAULT 'PRIVATE',
    created_at DOUBLE PRECISION NOT NULL,
    deleted_at DOUBLE PRECISION
);

CREATE INDEX IF NOT EXISTS idx_private_storage_owner
    ON private_storage_objects (owner_user_id, deleted_at);

CREATE INDEX IF NOT EXISTS idx_private_storage_operator
    ON private_storage_objects (operator_id, deleted_at);

CREATE INDEX IF NOT EXISTS idx_private_storage_booking
    ON private_storage_objects (booking_id, deleted_at);

CREATE INDEX IF NOT EXISTS idx_private_storage_category
    ON private_storage_objects (category, deleted_at);
