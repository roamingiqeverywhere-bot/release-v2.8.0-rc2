-- RoamingIQ Fresh Start Blueprint — Non-Destructive PostgreSQL Migration 002
-- Safe to run repeatedly on live PostgreSQL databases without dropping or altering existing data.

-- 1. Trip Expense Tracker & Split Calculator
CREATE TABLE IF NOT EXISTS trip_expenses (
    id TEXT PRIMARY KEY,
    trip_id TEXT NOT NULL DEFAULT 'general',
    user_id TEXT NOT NULL,
    title TEXT NOT NULL,
    category TEXT NOT NULL DEFAULT 'Other',
    amount_inr DOUBLE PRECISION NOT NULL,
    currency TEXT NOT NULL DEFAULT 'INR',
    paid_by TEXT NOT NULL,
    split_type TEXT NOT NULL DEFAULT 'EQUAL',
    expense_date TEXT NOT NULL DEFAULT '',
    notes TEXT DEFAULT '',
    created_at DOUBLE PRECISION NOT NULL,
    updated_at DOUBLE PRECISION NOT NULL
);

CREATE TABLE IF NOT EXISTS trip_expense_splits (
    id TEXT PRIMARY KEY,
    expense_id TEXT NOT NULL REFERENCES trip_expenses(id) ON DELETE CASCADE,
    participant_name TEXT NOT NULL,
    participant_user_id TEXT DEFAULT '',
    share_amount_inr DOUBLE PRECISION NOT NULL,
    is_settled INTEGER NOT NULL DEFAULT 0,
    settled_at DOUBLE PRECISION
);

CREATE INDEX IF NOT EXISTS idx_trip_expenses_user_trip ON trip_expenses(user_id, trip_id, created_at DESC);
CREATE INDEX IF NOT EXISTS idx_trip_expense_splits_expense ON trip_expense_splits(expense_id);

-- 2. PostgreSQL-Fed RAG Knowledge Chunks, Review Status & Retrieval Audit Logs
ALTER TABLE knowledge_documents ADD COLUMN IF NOT EXISTS review_status TEXT NOT NULL DEFAULT 'VERIFIED';
CREATE INDEX IF NOT EXISTS idx_knowledge_documents_review_status ON knowledge_documents(review_status, updated_at DESC);

CREATE TABLE IF NOT EXISTS knowledge_chunks (
    id TEXT PRIMARY KEY,
    document_id TEXT NOT NULL REFERENCES knowledge_documents(id) ON DELETE CASCADE,
    chunk_index INTEGER NOT NULL DEFAULT 0,
    title TEXT NOT NULL,
    content TEXT NOT NULL,
    region TEXT DEFAULT '',
    source_type TEXT NOT NULL DEFAULT 'admin_guide',
    tags_json TEXT NOT NULL DEFAULT '[]',
    review_status TEXT NOT NULL DEFAULT 'VERIFIED',
    updated_at DOUBLE PRECISION NOT NULL
);

CREATE INDEX IF NOT EXISTS idx_knowledge_chunks_doc ON knowledge_chunks(document_id, chunk_index);
CREATE INDEX IF NOT EXISTS idx_knowledge_chunks_region ON knowledge_chunks(region, review_status);
CREATE INDEX IF NOT EXISTS idx_knowledge_chunks_fts ON knowledge_chunks
    USING GIN (to_tsvector('english', coalesce(title, '') || ' ' || coalesce(content, '') || ' ' || coalesce(region, '')));

CREATE TABLE IF NOT EXISTS ai_retrieval_logs (
    id TEXT PRIMARY KEY,
    user_id TEXT DEFAULT 'anon',
    query_text TEXT NOT NULL,
    destination TEXT DEFAULT '',
    retrieved_doc_ids_json TEXT NOT NULL DEFAULT '[]',
    retrieved_catalog_json TEXT NOT NULL DEFAULT '[]',
    provider TEXT NOT NULL DEFAULT 'POSTGRES_RAG',
    grounded INTEGER NOT NULL DEFAULT 0,
    created_at DOUBLE PRECISION NOT NULL
);

CREATE INDEX IF NOT EXISTS idx_ai_retrieval_logs_created ON ai_retrieval_logs(created_at DESC);

-- 3. Role-Based Media Upload Governance (Admin/Operator Approval Workflow)
ALTER TABLE media_assets ADD COLUMN IF NOT EXISTS uploader_role TEXT NOT NULL DEFAULT 'ADMIN';
ALTER TABLE media_assets ADD COLUMN IF NOT EXISTS approval_status TEXT NOT NULL DEFAULT 'APPROVED';
ALTER TABLE media_assets ADD COLUMN IF NOT EXISTS target_entity_type TEXT DEFAULT '';
ALTER TABLE media_assets ADD COLUMN IF NOT EXISTS target_entity_id TEXT DEFAULT '';
ALTER TABLE media_assets ADD COLUMN IF NOT EXISTS approved_by TEXT DEFAULT '';
ALTER TABLE media_assets ADD COLUMN IF NOT EXISTS approved_at DOUBLE PRECISION;
ALTER TABLE media_assets ADD COLUMN IF NOT EXISTS rejection_reason TEXT DEFAULT '';

CREATE INDEX IF NOT EXISTS idx_media_assets_approval ON media_assets(approval_status, folder, created_at DESC);
CREATE INDEX IF NOT EXISTS idx_media_assets_target ON media_assets(target_entity_type, target_entity_id);
