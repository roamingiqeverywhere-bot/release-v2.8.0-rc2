-- ============================================================================
-- RoamingIQ 2.5.0 — Complete Fresh-Start Database-Driven Integration Migration
-- Migration ID: 003_complete_db_integration_schema.sql
-- Strictly additive & idempotent (0 DROP TABLE, 0 TRUNCATE, 0 DELETE FROM).
-- Preserves all existing production tables, users, operators, bookings,
-- payments, financial ledgers, invoices, entitlements, chat/support history,
-- and Cloudinary media records.
-- ============================================================================

-- 1. Persistent Destinations Master Table (Single Source of Truth)
CREATE TABLE IF NOT EXISTS destinations (
    id TEXT PRIMARY KEY,
    slug TEXT NOT NULL UNIQUE,
    name TEXT NOT NULL,
    state TEXT NOT NULL DEFAULT '',
    country TEXT NOT NULL DEFAULT 'India',
    latitude DOUBLE PRECISION,
    longitude DOUBLE PRECISION,
    overview TEXT NOT NULL DEFAULT '',
    description TEXT NOT NULL DEFAULT '',
    history_culture TEXT NOT NULL DEFAULT '',
    highlights_json TEXT NOT NULL DEFAULT '[]',
    categories_json TEXT NOT NULL DEFAULT '[]',
    tags_json TEXT NOT NULL DEFAULT '[]',
    cover_image_url TEXT NOT NULL DEFAULT '',
    gallery_json TEXT NOT NULL DEFAULT '[]',
    top_attractions_json TEXT NOT NULL DEFAULT '[]',
    famous_foods_json TEXT NOT NULL DEFAULT '[]',
    popular_stay_areas_json TEXT NOT NULL DEFAULT '[]',
    best_seasons TEXT NOT NULL DEFAULT '',
    weather_notes TEXT NOT NULL DEFAULT '',
    local_experiences_json TEXT NOT NULL DEFAULT '[]',
    transport_access TEXT NOT NULL DEFAULT '',
    safety_tips_json TEXT NOT NULL DEFAULT '[]',
    source_url TEXT NOT NULL DEFAULT '',
    license_attribution TEXT NOT NULL DEFAULT 'RoamingIQ Editorial',
    verified_date TEXT NOT NULL DEFAULT '',
    status TEXT NOT NULL DEFAULT 'DRAFT',
    review_status TEXT NOT NULL DEFAULT 'VERIFIED',
    is_published INTEGER NOT NULL DEFAULT 0,
    created_at DOUBLE PRECISION NOT NULL,
    updated_at DOUBLE PRECISION NOT NULL
);

CREATE INDEX IF NOT EXISTS idx_destinations_status_pub ON destinations(status, is_published, updated_at DESC);
CREATE INDEX IF NOT EXISTS idx_destinations_state ON destinations(state, name);

-- 2. Admin Day-Wise Itinerary Builder Table
CREATE TABLE IF NOT EXISTS itineraries (
    id TEXT PRIMARY KEY,
    title TEXT NOT NULL,
    destination_id TEXT DEFAULT '',
    destination_name TEXT NOT NULL DEFAULT '',
    package_id TEXT DEFAULT '',
    duration_days INTEGER NOT NULL DEFAULT 1,
    summary TEXT NOT NULL DEFAULT '',
    days_json TEXT NOT NULL DEFAULT '[]',
    cover_image_url TEXT NOT NULL DEFAULT '',
    tags_json TEXT NOT NULL DEFAULT '[]',
    status TEXT NOT NULL DEFAULT 'DRAFT',
    is_published INTEGER NOT NULL DEFAULT 0,
    created_by TEXT NOT NULL DEFAULT 'admin',
    created_at DOUBLE PRECISION NOT NULL,
    updated_at DOUBLE PRECISION NOT NULL
);

CREATE INDEX IF NOT EXISTS idx_itineraries_dest ON itineraries(destination_id, status);
CREATE INDEX IF NOT EXISTS idx_itineraries_pkg ON itineraries(package_id, status);
CREATE INDEX IF NOT EXISTS idx_itineraries_pub ON itineraries(is_published, updated_at DESC);

-- 3. Excel Bulk Import Audit & History Table
CREATE TABLE IF NOT EXISTS excel_import_jobs (
    id TEXT PRIMARY KEY,
    module TEXT NOT NULL,
    filename TEXT NOT NULL DEFAULT '',
    actor_id TEXT NOT NULL DEFAULT 'admin',
    conflict_policy TEXT NOT NULL DEFAULT 'SKIP',
    status TEXT NOT NULL DEFAULT 'COMPLETED',
    total_rows INTEGER NOT NULL DEFAULT 0,
    inserted_rows INTEGER NOT NULL DEFAULT 0,
    updated_rows INTEGER NOT NULL DEFAULT 0,
    skipped_rows INTEGER NOT NULL DEFAULT 0,
    failed_rows INTEGER NOT NULL DEFAULT 0,
    row_report_json TEXT NOT NULL DEFAULT '[]',
    created_at DOUBLE PRECISION NOT NULL
);

CREATE INDEX IF NOT EXISTS idx_excel_jobs_module_created ON excel_import_jobs(module, created_at DESC);

-- 4. Additive AI Knowledge Document Lifecycle & Ingestion Metadata
ALTER TABLE knowledge_documents ADD COLUMN IF NOT EXISTS category TEXT NOT NULL DEFAULT 'GENERAL';
ALTER TABLE knowledge_documents ADD COLUMN IF NOT EXISTS file_format TEXT NOT NULL DEFAULT 'MANUAL';
ALTER TABLE knowledge_documents ADD COLUMN IF NOT EXISTS filename TEXT NOT NULL DEFAULT '';
ALTER TABLE knowledge_documents ADD COLUMN IF NOT EXISTS content_hash TEXT NOT NULL DEFAULT '';
ALTER TABLE knowledge_documents ADD COLUMN IF NOT EXISTS version INTEGER NOT NULL DEFAULT 1;
ALTER TABLE knowledge_documents ADD COLUMN IF NOT EXISTS processing_status TEXT NOT NULL DEFAULT 'PROCESSED';
ALTER TABLE knowledge_documents ADD COLUMN IF NOT EXISTS is_enabled INTEGER NOT NULL DEFAULT 1;
ALTER TABLE knowledge_documents ADD COLUMN IF NOT EXISTS chunk_size INTEGER NOT NULL DEFAULT 600;
ALTER TABLE knowledge_documents ADD COLUMN IF NOT EXISTS chunk_count INTEGER NOT NULL DEFAULT 0;
ALTER TABLE knowledge_documents ADD COLUMN IF NOT EXISTS created_at DOUBLE PRECISION;

CREATE INDEX IF NOT EXISTS idx_knowledge_docs_enabled_cat ON knowledge_documents(is_enabled, category, review_status);
CREATE INDEX IF NOT EXISTS idx_knowledge_docs_hash ON knowledge_documents(content_hash);

-- 5. Additive Operator Assignment, Approval Workflow & Operational Notes Columns
ALTER TABLE activities ADD COLUMN IF NOT EXISTS operator_id TEXT NOT NULL DEFAULT '';
ALTER TABLE activities ADD COLUMN IF NOT EXISTS updated_at DOUBLE PRECISION;
ALTER TABLE bookings ADD COLUMN IF NOT EXISTS operational_notes TEXT NOT NULL DEFAULT '';
ALTER TABLE bookings ADD COLUMN IF NOT EXISTS updated_at DOUBLE PRECISION;
ALTER TABLE stays ADD COLUMN IF NOT EXISTS approval_status TEXT NOT NULL DEFAULT 'APPROVED';
ALTER TABLE private_bus_schedules ADD COLUMN IF NOT EXISTS approval_status TEXT NOT NULL DEFAULT 'APPROVED';
ALTER TABLE private_bus_schedules ADD COLUMN IF NOT EXISTS vehicle_type TEXT NOT NULL DEFAULT 'BUS';
ALTER TABLE private_bus_schedules ADD COLUMN IF NOT EXISTS updated_at DOUBLE PRECISION;

CREATE INDEX IF NOT EXISTS idx_stays_approval ON stays(approval_status, status);
CREATE INDEX IF NOT EXISTS idx_bus_schedules_approval ON private_bus_schedules(approval_status, is_active);
CREATE INDEX IF NOT EXISTS idx_activities_operator ON activities(operator_id, status);
