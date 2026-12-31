-- RoamingIQ 1.0.0 — Google Cloud SQL (PostgreSQL) Production Schema
-- Designed for high concurrency, zero-loss durability, and strict role isolation.

-- 1. Canonical Master Data: Cities
CREATE TABLE IF NOT EXISTS canonical_cities (
    id VARCHAR(64) PRIMARY KEY,
    name VARCHAR(128) NOT NULL,
    state VARCHAR(128) NOT NULL,
    aliases_json TEXT NOT NULL DEFAULT '[]',
    is_active BOOLEAN NOT NULL DEFAULT TRUE
);

-- 2. Inter-City Private Bus Routes
CREATE TABLE IF NOT EXISTS private_bus_routes (
    id VARCHAR(64) PRIMARY KEY,
    origin_city_id VARCHAR(64) NOT NULL,
    destination_city_id VARCHAR(64) NOT NULL,
    origin_name VARCHAR(128) NOT NULL,
    destination_name VARCHAR(128) NOT NULL,
    distance_km INTEGER DEFAULT 0,
    est_duration VARCHAR(64) NOT NULL DEFAULT '',
    is_active BOOLEAN NOT NULL DEFAULT TRUE,
    created_at DOUBLE PRECISION NOT NULL,
    updated_at DOUBLE PRECISION NOT NULL,
    CONSTRAINT uq_route_pair UNIQUE(origin_city_id, destination_city_id)
);

-- 3. Verified Operator Bus Schedules
CREATE TABLE IF NOT EXISTS private_bus_schedules (
    id VARCHAR(64) PRIMARY KEY,
    route_id VARCHAR(64) NOT NULL REFERENCES private_bus_routes(id) ON DELETE CASCADE,
    operator_id VARCHAR(64) NOT NULL,
    operator_name VARCHAR(128) NOT NULL,
    bus_type VARCHAR(64) NOT NULL,
    departure_time VARCHAR(32) NOT NULL,
    arrival_time VARCHAR(32) NOT NULL,
    duration VARCHAR(32) NOT NULL,
    min_fare_inr INTEGER NOT NULL,
    max_fare_inr INTEGER NOT NULL,
    typical_capacity VARCHAR(32) NOT NULL,
    data_source VARCHAR(64) NOT NULL DEFAULT 'REFERENCE_SCHEDULE',
    verification_status VARCHAR(64) NOT NULL DEFAULT 'OPERATOR_VERIFIED',
    approval_status VARCHAR(32) NOT NULL DEFAULT 'APPROVED',
    is_active BOOLEAN NOT NULL DEFAULT TRUE,
    is_live_connected BOOLEAN NOT NULL DEFAULT FALSE,
    live_available_seats INTEGER,
    booking_mode VARCHAR(64) NOT NULL DEFAULT 'ASSISTED_BOOKING',
    updated_at DOUBLE PRECISION NOT NULL,
    last_updated_iso VARCHAR(64) NOT NULL
);

-- 4. Verified Tourism Knowledge Documents
CREATE TABLE IF NOT EXISTS knowledge_documents (
    id VARCHAR(64) PRIMARY KEY,
    title VARCHAR(256) NOT NULL,
    content TEXT NOT NULL,
    source_url TEXT,
    source_type VARCHAR(64) NOT NULL DEFAULT 'unknown',
    region VARCHAR(64),
    tags_json TEXT NOT NULL DEFAULT '[]',
    verified_at VARCHAR(64),
    expires_at VARCHAR(64),
    updated_at DOUBLE PRECISION NOT NULL,
    review_status VARCHAR(32) NOT NULL DEFAULT 'VERIFIED'
);

-- 5. User Profiles & Credentials (Strict Role Separation)
CREATE TABLE IF NOT EXISTS users (
    id VARCHAR(64) PRIMARY KEY,
    email VARCHAR(255) UNIQUE NOT NULL,
    password_hash VARCHAR(255) NOT NULL,
    salt VARCHAR(64) NOT NULL,
    full_name VARCHAR(128) NOT NULL,
    phone VARCHAR(32) DEFAULT '',
    role VARCHAR(32) NOT NULL DEFAULT 'CUSTOMER', -- 'CUSTOMER', 'OPERATOR', 'ADMIN'
    status VARCHAR(32) NOT NULL DEFAULT 'ACTIVE', -- 'ACTIVE', 'SUSPENDED'
    firebase_uid VARCHAR(128) DEFAULT '',
    avatar_url TEXT DEFAULT '',
    bio TEXT DEFAULT '',
    username VARCHAR(128) DEFAULT '',
    travel_style VARCHAR(64) DEFAULT 'Adventure',
    home_city VARCHAR(128) DEFAULT 'Mumbai',
    preferred_season VARCHAR(64) DEFAULT 'Winter',
    is_verified INTEGER NOT NULL DEFAULT 0,
    created_at DOUBLE PRECISION NOT NULL
);

-- Idempotent column migrations for users
ALTER TABLE users ADD COLUMN IF NOT EXISTS firebase_uid VARCHAR(128) DEFAULT '';
ALTER TABLE users ADD COLUMN IF NOT EXISTS avatar_url TEXT DEFAULT '';
ALTER TABLE users ADD COLUMN IF NOT EXISTS bio TEXT DEFAULT '';
ALTER TABLE users ADD COLUMN IF NOT EXISTS username VARCHAR(128) DEFAULT '';
ALTER TABLE users ADD COLUMN IF NOT EXISTS travel_style VARCHAR(64) DEFAULT 'Adventure';
ALTER TABLE users ADD COLUMN IF NOT EXISTS home_city VARCHAR(128) DEFAULT 'Mumbai';
ALTER TABLE users ADD COLUMN IF NOT EXISTS preferred_season VARCHAR(64) DEFAULT 'Winter';
ALTER TABLE users ADD COLUMN IF NOT EXISTS is_verified INTEGER NOT NULL DEFAULT 0;

-- 6. Operator Business Profiles & Approval Workflow
CREATE TABLE IF NOT EXISTS operators (
    id VARCHAR(64) PRIMARY KEY,
    business_name VARCHAR(128) NOT NULL,
    category VARCHAR(64) NOT NULL, -- 'Accommodation', 'Bus Operator', 'Hostel Partner', 'Resort'
    contact_name VARCHAR(128) NOT NULL,
    contact_email VARCHAR(255) UNIQUE NOT NULL,
    password_hash VARCHAR(255) NOT NULL,
    salt VARCHAR(64) NOT NULL,
    status VARCHAR(32) NOT NULL DEFAULT 'SUBMITTED', -- 'APPROVED', 'SUBMITTED', 'SUSPENDED'
    created_at DOUBLE PRECISION NOT NULL
);

-- 7. Authoritative Bookings & Transactions
CREATE TABLE IF NOT EXISTS bookings (
    id VARCHAR(64) PRIMARY KEY,
    user_id VARCHAR(64) NOT NULL,
    operator_id VARCHAR(64) NOT NULL,
    item_id VARCHAR(64) NOT NULL DEFAULT '',
    item_title VARCHAR(255) NOT NULL,
    category VARCHAR(32) NOT NULL, -- 'STAY', 'BUS', 'PACKAGE', 'ACTIVITY'
    amount_paid_inr INTEGER NOT NULL DEFAULT 0,
    status VARCHAR(64) NOT NULL DEFAULT 'REQUESTED', -- 'REQUESTED', 'PENDING_OPERATOR_CONFIRMATION', 'ACCEPTED', 'PAYMENT_PENDING', 'PAID', 'CONFIRMED', 'REJECTED', 'CANCELLED', 'REFUND_PENDING', 'REFUNDED'
    date VARCHAR(32) NOT NULL,
    reference_number VARCHAR(64) NOT NULL,
    guest_name VARCHAR(128) NOT NULL,
    sub_item_id VARCHAR(64) DEFAULT '',
    payment_mode VARCHAR(64) DEFAULT 'UNPAID',
    passenger_count INTEGER NOT NULL DEFAULT 1,
    passenger_phone VARCHAR(32) DEFAULT '',
    notes TEXT DEFAULT '',
    reservation_expires_at DOUBLE PRECISION,
    checkout_date VARCHAR(32) NOT NULL DEFAULT '',
    created_at DOUBLE PRECISION NOT NULL
);

-- Idempotent column migrations for bookings
ALTER TABLE bookings ADD COLUMN IF NOT EXISTS passenger_count INTEGER NOT NULL DEFAULT 1;
ALTER TABLE bookings ADD COLUMN IF NOT EXISTS passenger_phone VARCHAR(32) DEFAULT '';
ALTER TABLE bookings ADD COLUMN IF NOT EXISTS notes TEXT DEFAULT '';
ALTER TABLE bookings ADD COLUMN IF NOT EXISTS reservation_expires_at DOUBLE PRECISION;
ALTER TABLE bookings ADD COLUMN IF NOT EXISTS checkout_date VARCHAR(32) NOT NULL DEFAULT '';

-- Customer-bound, short-lived server booking quotes for stays and buses.
CREATE TABLE IF NOT EXISTS booking_quotes (
    id VARCHAR(128) PRIMARY KEY,
    user_id VARCHAR(64) NOT NULL,
    category VARCHAR(16) NOT NULL CHECK (category IN ('STAY', 'BUS')),
    item_id VARCHAR(64) NOT NULL,
    sub_item_id VARCHAR(64) NOT NULL DEFAULT '',
    travel_date VARCHAR(32) NOT NULL,
    checkout_date VARCHAR(32) NOT NULL DEFAULT '',
    passenger_count INTEGER NOT NULL CHECK (passenger_count BETWEEN 1 AND 20),
    amount_inr INTEGER NOT NULL CHECK (amount_inr > 0),
    operator_id VARCHAR(64) NOT NULL DEFAULT '',
    expires_at DOUBLE PRECISION NOT NULL,
    consumed_at DOUBLE PRECISION,
    created_at DOUBLE PRECISION NOT NULL
);
CREATE INDEX IF NOT EXISTS idx_booking_quotes_owner_expiry
    ON booking_quotes(user_id, expires_at, consumed_at);

-- 8. Custom Trip Requests
CREATE TABLE IF NOT EXISTS trip_requests (
    id VARCHAR(64) PRIMARY KEY,
    created_at DOUBLE PRECISION NOT NULL,
    owner_id VARCHAR(64),
    origin VARCHAR(128) NOT NULL,
    destination VARCHAR(128) NOT NULL,
    start_date VARCHAR(32),
    duration_days INTEGER NOT NULL,
    travellers INTEGER NOT NULL,
    budget_inr DOUBLE PRECISION,
    preferences_json TEXT NOT NULL,
    notes TEXT,
    status VARCHAR(32) NOT NULL DEFAULT 'received'
);

-- 9. Security Audit & Access Control Logs
CREATE TABLE IF NOT EXISTS security_audit_logs (
    id SERIAL PRIMARY KEY,
    timestamp DOUBLE PRECISION NOT NULL,
    event_type VARCHAR(64) NOT NULL,
    user_id VARCHAR(64),
    actor_role VARCHAR(32) NOT NULL,
    target_resource_id VARCHAR(64),
    ip_address VARCHAR(64),
    status VARCHAR(32) NOT NULL, -- 'SUCCESS', 'FORBIDDEN', 'REJECTED', 'UNAUTHORIZED'
    details TEXT
);

-- 10. Password Reset Tokens
CREATE TABLE IF NOT EXISTS password_resets (
    token VARCHAR(128) PRIMARY KEY,
    email VARCHAR(255) NOT NULL,
    expires_at DOUBLE PRECISION NOT NULL,
    used INTEGER NOT NULL DEFAULT 0
);

-- 11. AI Assistant Research Cache & Usage Analytics
CREATE TABLE IF NOT EXISTS research_cache (
    cache_key VARCHAR(128) PRIMARY KEY,
    response_json TEXT NOT NULL,
    created_at DOUBLE PRECISION NOT NULL,
    expires_at DOUBLE PRECISION NOT NULL
);

CREATE TABLE IF NOT EXISTS usage_events (
    id SERIAL PRIMARY KEY,
    created_at DOUBLE PRECISION NOT NULL,
    route VARCHAR(128) NOT NULL,
    cache_hit INTEGER NOT NULL DEFAULT 0,
    model VARCHAR(64),
    status VARCHAR(32) NOT NULL,
    query_hash VARCHAR(64),
    duration_ms INTEGER NOT NULL DEFAULT 0
);

-- 12. Rate Limiting & Idempotency
CREATE TABLE IF NOT EXISTS request_windows (
    client_key VARCHAR(128) PRIMARY KEY,
    window_start DOUBLE PRECISION NOT NULL,
    request_count INTEGER NOT NULL
);

CREATE TABLE IF NOT EXISTS idempotency_log (
    event_id VARCHAR(128) PRIMARY KEY,
    event_type VARCHAR(64) NOT NULL,
    processed_at DOUBLE PRECISION NOT NULL,
    payload_json TEXT NOT NULL DEFAULT '{}'
);

-- 13. Authoritative Travel Packages, Departures & Activities
CREATE TABLE IF NOT EXISTS packages (
    id VARCHAR(64) PRIMARY KEY,
    title VARCHAR(255) NOT NULL,
    destination VARCHAR(128) NOT NULL,
    category VARCHAR(64) NOT NULL,
    description TEXT NOT NULL,
    highlights_json TEXT NOT NULL DEFAULT '[]',
    cover_image_url TEXT NOT NULL,
    gallery_json TEXT NOT NULL DEFAULT '[]',
    price_inr INTEGER NOT NULL,
    discounted_price_inr INTEGER DEFAULT 0,
    duration_days INTEGER NOT NULL,
    duration_nights INTEGER NOT NULL,
    inclusions_json TEXT NOT NULL DEFAULT '[]',
    exclusions_json TEXT NOT NULL DEFAULT '[]',
    terms_json TEXT NOT NULL DEFAULT '[]',
    cancellation_policy TEXT DEFAULT '',
    itinerary_json TEXT NOT NULL DEFAULT '[]',
    min_group_size INTEGER DEFAULT 1,
    max_group_size INTEGER DEFAULT 20,
    booked_count INTEGER DEFAULT 0,
    is_featured INTEGER DEFAULT 0,
    is_trending INTEGER DEFAULT 0,
    is_recommended INTEGER DEFAULT 0,
    status VARCHAR(32) DEFAULT 'PUBLISHED',
    booking_deadline_days INTEGER DEFAULT 3,
    created_at DOUBLE PRECISION NOT NULL,
    updated_at DOUBLE PRECISION NOT NULL
);

CREATE TABLE IF NOT EXISTS package_departures (
    id VARCHAR(64) PRIMARY KEY,
    package_id VARCHAR(64) NOT NULL REFERENCES packages(id) ON DELETE CASCADE,
    departure_date VARCHAR(32) NOT NULL,
    available_slots INTEGER NOT NULL,
    total_capacity INTEGER NOT NULL,
    status VARCHAR(32) DEFAULT 'AVAILABLE'
);

-- Flexible package date windows use one shared capacity pool per package.
CREATE TABLE IF NOT EXISTS package_booking_windows (
    id VARCHAR(64) PRIMARY KEY,
    package_id VARCHAR(64) NOT NULL UNIQUE REFERENCES packages(id) ON DELETE CASCADE,
    window_start_date VARCHAR(10) NOT NULL,
    window_end_date VARCHAR(10) NOT NULL,
    available_slots INTEGER NOT NULL CHECK (available_slots >= 0),
    total_capacity INTEGER NOT NULL CHECK (total_capacity >= 0),
    status VARCHAR(32) NOT NULL DEFAULT 'AVAILABLE',
    updated_at DOUBLE PRECISION NOT NULL,
    CHECK (window_end_date > window_start_date),
    CHECK (available_slots <= total_capacity)
);
CREATE INDEX IF NOT EXISTS idx_package_booking_windows_dates
    ON package_booking_windows(window_start_date, window_end_date, status);

CREATE TABLE IF NOT EXISTS activities (
    id VARCHAR(64) PRIMARY KEY,
    title VARCHAR(255) NOT NULL,
    category VARCHAR(64) NOT NULL,
    location VARCHAR(128) NOT NULL,
    destination VARCHAR(128) NOT NULL,
    duration VARCHAR(64) NOT NULL,
    price_inr INTEGER NOT NULL,
    discounted_price_inr INTEGER DEFAULT 0,
    rating DOUBLE PRECISION DEFAULT 4.8,
    difficulty VARCHAR(32) DEFAULT 'Easy',
    image_url TEXT NOT NULL,
    gallery_json TEXT NOT NULL DEFAULT '[]',
    description TEXT NOT NULL,
    highlights_json TEXT NOT NULL DEFAULT '[]',
    inclusions_json TEXT NOT NULL DEFAULT '[]',
    is_group_booking INTEGER DEFAULT 1,
    is_standalone INTEGER DEFAULT 1,
    linked_package_id VARCHAR(64) DEFAULT NULL,
    availability_type VARCHAR(32) DEFAULT 'ADMIN_MANAGED',
    available_slots INTEGER DEFAULT 15,
    schedules_json TEXT DEFAULT '[]',
    status VARCHAR(32) DEFAULT 'PUBLISHED',
    created_at DOUBLE PRECISION NOT NULL
);

-- 14. Social Community, Comments, Follows & Moderation
CREATE TABLE IF NOT EXISTS community_posts (
    id VARCHAR(64) PRIMARY KEY,
    user_id VARCHAR(64) NOT NULL,
    author_name VARCHAR(128) NOT NULL,
    author_handle VARCHAR(128) NOT NULL,
    author_avatar TEXT NOT NULL,
    is_verified_traveller INTEGER DEFAULT 0,
    post_type VARCHAR(32) DEFAULT 'PHOTO',
    caption TEXT NOT NULL,
    media_urls_json TEXT NOT NULL DEFAULT '[]',
    destination_tag VARCHAR(128) DEFAULT '',
    package_tag_id VARCHAR(64) DEFAULT '',
    package_tag_title VARCHAR(255) DEFAULT '',
    hashtags_json TEXT NOT NULL DEFAULT '[]',
    likes_count INTEGER DEFAULT 0,
    comments_count INTEGER DEFAULT 0,
    is_reported INTEGER DEFAULT 0,
    status VARCHAR(32) DEFAULT 'ACTIVE',
    created_at DOUBLE PRECISION NOT NULL
);

CREATE TABLE IF NOT EXISTS post_likes (
    post_id VARCHAR(64) NOT NULL,
    user_id VARCHAR(64) NOT NULL,
    created_at DOUBLE PRECISION NOT NULL,
    PRIMARY KEY (post_id, user_id)
);

CREATE TABLE IF NOT EXISTS post_comments (
    id VARCHAR(64) PRIMARY KEY,
    post_id VARCHAR(64) NOT NULL,
    user_id VARCHAR(64) NOT NULL,
    author_name VARCHAR(128) NOT NULL,
    author_avatar TEXT NOT NULL,
    is_verified_traveller INTEGER DEFAULT 0,
    comment_text TEXT NOT NULL,
    parent_comment_id VARCHAR(64) DEFAULT NULL,
    created_at DOUBLE PRECISION NOT NULL
);

CREATE TABLE IF NOT EXISTS user_follows (
    follower_id VARCHAR(64) NOT NULL,
    following_id VARCHAR(64) NOT NULL,
    created_at DOUBLE PRECISION NOT NULL,
    PRIMARY KEY (follower_id, following_id)
);

CREATE TABLE IF NOT EXISTS saved_posts (
    user_id VARCHAR(64) NOT NULL,
    post_id VARCHAR(64) NOT NULL,
    created_at DOUBLE PRECISION NOT NULL,
    PRIMARY KEY (user_id, post_id)
);

CREATE TABLE IF NOT EXISTS content_reports (
    id VARCHAR(64) PRIMARY KEY,
    reporter_id VARCHAR(64) NOT NULL,
    target_type VARCHAR(32) NOT NULL,
    target_id VARCHAR(64) NOT NULL,
    reason TEXT NOT NULL,
    status VARCHAR(32) DEFAULT 'PENDING',
    created_at DOUBLE PRECISION NOT NULL
);

CREATE TABLE IF NOT EXISTS blocked_users (
    user_id VARCHAR(64) NOT NULL,
    blocked_user_id VARCHAR(64) NOT NULL,
    created_at DOUBLE PRECISION NOT NULL,
    PRIMARY KEY (user_id, blocked_user_id)
);

-- 15. Messaging, Support Tickets & Group Trips
CREATE TABLE IF NOT EXISTS user_conversations (
    id VARCHAR(64) PRIMARY KEY,
    user_a_id VARCHAR(64) NOT NULL,
    user_b_id VARCHAR(64) NOT NULL,
    user_a_name VARCHAR(128) NOT NULL,
    user_b_name VARCHAR(128) NOT NULL,
    user_a_avatar TEXT NOT NULL DEFAULT '',
    user_b_avatar TEXT NOT NULL DEFAULT '',
    last_message_text TEXT DEFAULT '',
    last_message_time DOUBLE PRECISION NOT NULL,
    unread_count_a INTEGER DEFAULT 0,
    unread_count_b INTEGER DEFAULT 0,
    created_at DOUBLE PRECISION NOT NULL
);

CREATE TABLE IF NOT EXISTS chat_messages (
    id VARCHAR(64) PRIMARY KEY,
    conversation_id VARCHAR(64) NOT NULL REFERENCES user_conversations(id) ON DELETE CASCADE,
    sender_id VARCHAR(64) NOT NULL,
    sender_name VARCHAR(128) NOT NULL,
    receiver_id VARCHAR(64) NOT NULL,
    message_text TEXT NOT NULL,
    media_url TEXT DEFAULT '',
    timestamp DOUBLE PRECISION NOT NULL,
    is_delivered INTEGER DEFAULT 1,
    is_read INTEGER DEFAULT 0
);

CREATE TABLE IF NOT EXISTS support_threads (
    id VARCHAR(64) PRIMARY KEY,
    user_id VARCHAR(64) NOT NULL,
    user_name VARCHAR(128) NOT NULL,
    user_email VARCHAR(255) NOT NULL,
    subject VARCHAR(255) NOT NULL,
    category VARCHAR(64) DEFAULT 'GENERAL',
    status VARCHAR(32) DEFAULT 'OPEN',
    assigned_to VARCHAR(128) DEFAULT 'RoamingIQ Support Team',
    created_at DOUBLE PRECISION NOT NULL,
    updated_at DOUBLE PRECISION NOT NULL
);

CREATE TABLE IF NOT EXISTS support_message_reads (
    reader_id TEXT NOT NULL,
    message_id TEXT NOT NULL,
    read_at DOUBLE PRECISION NOT NULL,
    PRIMARY KEY (reader_id, message_id)
);

CREATE TABLE IF NOT EXISTS support_messages (
    id VARCHAR(64) PRIMARY KEY,
    thread_id VARCHAR(64) NOT NULL REFERENCES support_threads(id) ON DELETE CASCADE,
    sender_role VARCHAR(32) NOT NULL,
    sender_id VARCHAR(64) NOT NULL,
    sender_name VARCHAR(128) NOT NULL,
    message_text TEXT NOT NULL,
    attachment_url TEXT DEFAULT '',
    is_internal_note INTEGER DEFAULT 0,
    created_at DOUBLE PRECISION NOT NULL
);

CREATE TABLE IF NOT EXISTS group_trips (
    id VARCHAR(64) PRIMARY KEY,
    package_id VARCHAR(64) NOT NULL,
    trip_title VARCHAR(255) NOT NULL,
    destination VARCHAR(128) NOT NULL,
    departure_date VARCHAR(32) NOT NULL,
    max_capacity INTEGER NOT NULL,
    confirmed_count INTEGER DEFAULT 0,
    announcements_json TEXT DEFAULT '[]',
    status VARCHAR(32) DEFAULT 'CONFIRMED',
    created_at DOUBLE PRECISION NOT NULL
);

CREATE TABLE IF NOT EXISTS group_trip_members (
    group_trip_id VARCHAR(64) NOT NULL,
    user_id VARCHAR(64) NOT NULL,
    user_name VARCHAR(128) NOT NULL,
    user_avatar TEXT DEFAULT '',
    booking_id VARCHAR(64) NOT NULL,
    joined_at DOUBLE PRECISION NOT NULL,
    PRIMARY KEY (group_trip_id, user_id)
);

CREATE TABLE IF NOT EXISTS group_trip_messages (
    id VARCHAR(64) PRIMARY KEY,
    group_trip_id VARCHAR(64) NOT NULL REFERENCES group_trips(id) ON DELETE CASCADE,
    sender_id VARCHAR(64) NOT NULL,
    sender_name VARCHAR(128) NOT NULL,
    sender_avatar TEXT DEFAULT '',
    message_text TEXT NOT NULL,
    media_url TEXT DEFAULT '',
    created_at DOUBLE PRECISION NOT NULL
);

-- 16. Notifications, Media, Direct UPI, Invoices, Ledger & Memberships
CREATE TABLE IF NOT EXISTS fcm_tokens (
    user_id VARCHAR(64) PRIMARY KEY,
    fcm_token TEXT NOT NULL,
    device_type VARCHAR(32) DEFAULT 'ANDROID',
    updated_at DOUBLE PRECISION NOT NULL
);

CREATE TABLE IF NOT EXISTS notifications (
    id VARCHAR(64) PRIMARY KEY,
    user_id VARCHAR(64) NOT NULL,
    title VARCHAR(255) NOT NULL,
    body TEXT NOT NULL,
    category VARCHAR(64) NOT NULL DEFAULT 'SYSTEM',
    data_json TEXT DEFAULT '{}',
    is_read INTEGER DEFAULT 0,
    created_at DOUBLE PRECISION NOT NULL
);

CREATE TABLE IF NOT EXISTS user_unlocks (
    user_id VARCHAR(64) NOT NULL,
    destination_id VARCHAR(64) NOT NULL,
    unlocked_at DOUBLE PRECISION NOT NULL,
    PRIMARY KEY (user_id, destination_id)
);

CREATE TABLE IF NOT EXISTS user_subscriptions (
    user_id VARCHAR(64) PRIMARY KEY,
    plan_id VARCHAR(64) NOT NULL,
    status VARCHAR(32) NOT NULL DEFAULT 'ACTIVE',
    expires_at DOUBLE PRECISION NOT NULL,
    created_at DOUBLE PRECISION NOT NULL
);

CREATE TABLE IF NOT EXISTS media_assets (
    id VARCHAR(64) PRIMARY KEY,
    public_id VARCHAR(255) UNIQUE NOT NULL,
    secure_url TEXT NOT NULL,
    folder VARCHAR(64) NOT NULL DEFAULT 'community',
    resource_type VARCHAR(32) NOT NULL DEFAULT 'image',
    storage_provider VARCHAR(32) NOT NULL DEFAULT 'CLOUDINARY',
    uploader_id VARCHAR(64) NOT NULL,
    filename VARCHAR(255) NOT NULL,
    mime_type VARCHAR(64) NOT NULL,
    size_bytes INTEGER NOT NULL DEFAULT 0,
    created_at DOUBLE PRECISION NOT NULL
);

CREATE TABLE IF NOT EXISTS invoices (
    id VARCHAR(64) PRIMARY KEY,
    invoice_number VARCHAR(64) UNIQUE NOT NULL,
    booking_id VARCHAR(64) UNIQUE NOT NULL,
    user_id VARCHAR(64) NOT NULL,
    customer_name VARCHAR(128) NOT NULL,
    item_title VARCHAR(255) NOT NULL,
    category VARCHAR(32) NOT NULL,
    base_amount_inr INTEGER NOT NULL,
    tax_amount_inr INTEGER NOT NULL,
    fee_amount_inr INTEGER NOT NULL,
    total_amount_inr INTEGER NOT NULL,
    payment_status VARCHAR(32) NOT NULL DEFAULT 'PAID',
    issued_at DOUBLE PRECISION NOT NULL
);

CREATE TABLE IF NOT EXISTS direct_upi_transactions (
    id VARCHAR(64) PRIMARY KEY,
    booking_id VARCHAR(64) NOT NULL,
    user_id VARCHAR(64) NOT NULL,
    customer_name VARCHAR(128) NOT NULL,
    upi_id VARCHAR(128) NOT NULL,
    payee_name VARCHAR(128) NOT NULL,
    amount_inr INTEGER NOT NULL,
    reference_number VARCHAR(64) NOT NULL,
    utr_number VARCHAR(128) DEFAULT '',
    status VARCHAR(64) NOT NULL DEFAULT 'AWAITING_UPI_VERIFICATION',
    initiated_by VARCHAR(64) NOT NULL,
    verified_by VARCHAR(64) DEFAULT '',
    bank_reference VARCHAR(128) DEFAULT '',
    admin_notes TEXT DEFAULT '',
    created_at DOUBLE PRECISION NOT NULL,
    verified_at DOUBLE PRECISION
);

CREATE TABLE IF NOT EXISTS financial_ledger (
    id VARCHAR(64) PRIMARY KEY,
    booking_id VARCHAR(64) NOT NULL,
    transaction_id VARCHAR(64) NOT NULL,
    payment_method VARCHAR(32) NOT NULL,
    amount_inr INTEGER NOT NULL,
    transaction_type VARCHAR(32) NOT NULL DEFAULT 'CREDIT',
    reference_id VARCHAR(128) NOT NULL,
    initiated_by VARCHAR(64) NOT NULL DEFAULT '',
    confirmed_by VARCHAR(64) NOT NULL DEFAULT '',
    created_at DOUBLE PRECISION NOT NULL
);

CREATE TABLE IF NOT EXISTS membership_entitlements (
    id VARCHAR(64) PRIMARY KEY,
    user_id VARCHAR(64) NOT NULL,
    plan_id VARCHAR(64) NOT NULL,
    booking_id VARCHAR(64) NOT NULL,
    status VARCHAR(32) NOT NULL DEFAULT 'ACTIVE',
    granted_by VARCHAR(64) NOT NULL,
    granted_at DOUBLE PRECISION NOT NULL
);

CREATE TABLE IF NOT EXISTS stays (
    id VARCHAR(64) PRIMARY KEY,
    operator_id VARCHAR(64) NOT NULL,
    name VARCHAR(255) NOT NULL,
    category VARCHAR(64) NOT NULL,
    location VARCHAR(128) NOT NULL,
    destination VARCHAR(128) NOT NULL,
    price_per_night_inr INTEGER NOT NULL,
    rating DOUBLE PRECISION DEFAULT 4.7,
    image_url TEXT NOT NULL,
    gallery_json TEXT NOT NULL DEFAULT '[]',
    amenities_json TEXT NOT NULL DEFAULT '[]',
    description TEXT DEFAULT '',
    rooms_json TEXT NOT NULL DEFAULT '[]',
    available_rooms INTEGER DEFAULT 5,
    is_verified INTEGER DEFAULT 1,
    status VARCHAR(32) DEFAULT 'PUBLISHED',
    created_at DOUBLE PRECISION NOT NULL,
    updated_at DOUBLE PRECISION NOT NULL
);

CREATE TABLE IF NOT EXISTS saved_items (
    user_id VARCHAR(64) NOT NULL,
    item_id VARCHAR(64) NOT NULL,
    item_type VARCHAR(32) NOT NULL,
    title VARCHAR(255) DEFAULT '',
    subtitle VARCHAR(255) DEFAULT '',
    image_url TEXT DEFAULT '',
    price_label VARCHAR(64) DEFAULT '',
    created_at DOUBLE PRECISION NOT NULL,
    PRIMARY KEY (user_id, item_id, item_type)
);

CREATE TABLE IF NOT EXISTS saved_itineraries (
    id VARCHAR(64) PRIMARY KEY,
    user_id VARCHAR(64) NOT NULL,
    title VARCHAR(255) NOT NULL,
    destination VARCHAR(128) NOT NULL,
    origin VARCHAR(128) DEFAULT 'Pune',
    duration_days INTEGER NOT NULL,
    travellers_count INTEGER DEFAULT 2,
    budget_inr INTEGER NOT NULL,
    plan_json TEXT NOT NULL,
    created_at DOUBLE PRECISION NOT NULL
);

CREATE TABLE IF NOT EXISTS membership_plans (
    plan_id VARCHAR(64) PRIMARY KEY,
    title VARCHAR(128) NOT NULL,
    price_inr INTEGER NOT NULL,
    duration_days INTEGER NOT NULL,
    credits INTEGER NOT NULL,
    description TEXT NOT NULL,
    features_json TEXT DEFAULT '[]',
    is_active INTEGER DEFAULT 1,
    updated_at DOUBLE PRECISION NOT NULL
);

CREATE TABLE IF NOT EXISTS membership_audit_logs (
    id VARCHAR(64) PRIMARY KEY,
    actor_id VARCHAR(64) NOT NULL,
    action VARCHAR(64) NOT NULL,
    details TEXT NOT NULL,
    timestamp DOUBLE PRECISION NOT NULL
);

CREATE TABLE IF NOT EXISTS platform_settings (
    key VARCHAR(128) PRIMARY KEY,
    value_json TEXT NOT NULL DEFAULT '{}',
    updated_at DOUBLE PRECISION NOT NULL
);

CREATE TABLE IF NOT EXISTS trip_credit_wallets (
    user_id VARCHAR(64) PRIMARY KEY,
    total_credits_granted INTEGER NOT NULL DEFAULT 0,
    used_credits INTEGER NOT NULL DEFAULT 0,
    updated_at DOUBLE PRECISION NOT NULL
);

ALTER TABLE trip_requests ADD COLUMN IF NOT EXISTS proposal_json TEXT DEFAULT '';
ALTER TABLE trip_requests ADD COLUMN IF NOT EXISTS admin_notes TEXT DEFAULT '';
ALTER TABLE trip_requests ADD COLUMN IF NOT EXISTS assigned_consultant VARCHAR(128) DEFAULT '';
ALTER TABLE trip_requests ADD COLUMN IF NOT EXISTS updated_at DOUBLE PRECISION;
ALTER TABLE knowledge_documents ADD COLUMN IF NOT EXISTS review_status VARCHAR(32) NOT NULL DEFAULT 'VERIFIED';

-- Indexes for high performance & referential lookups
CREATE INDEX IF NOT EXISTS idx_bookings_user ON bookings(user_id);
CREATE INDEX IF NOT EXISTS idx_bookings_operator ON bookings(operator_id);
CREATE INDEX IF NOT EXISTS idx_bookings_status ON bookings(status);
CREATE INDEX IF NOT EXISTS idx_bus_schedules_route ON private_bus_schedules(route_id);
CREATE INDEX IF NOT EXISTS idx_security_audit_ts ON security_audit_logs(timestamp);
CREATE INDEX IF NOT EXISTS idx_direct_upi_booking ON direct_upi_transactions(booking_id);
CREATE INDEX IF NOT EXISTS idx_direct_upi_status ON direct_upi_transactions(status);
CREATE INDEX IF NOT EXISTS idx_ledger_booking ON financial_ledger(booking_id);
CREATE INDEX IF NOT EXISTS idx_ledger_txn ON financial_ledger(transaction_id);
CREATE INDEX IF NOT EXISTS idx_entitlements_user ON membership_entitlements(user_id);
CREATE INDEX IF NOT EXISTS idx_posts_created ON community_posts(status, created_at DESC);
CREATE INDEX IF NOT EXISTS idx_chat_conv_ts ON chat_messages(conversation_id, timestamp);
CREATE INDEX IF NOT EXISTS idx_support_user ON support_threads(user_id);
CREATE INDEX IF NOT EXISTS idx_notifications_user ON notifications(user_id);
CREATE INDEX IF NOT EXISTS idx_stays_dest ON stays(destination, status);
CREATE INDEX IF NOT EXISTS idx_stays_operator ON stays(operator_id, status);
CREATE INDEX IF NOT EXISTS idx_saved_items_user ON saved_items(user_id);
CREATE INDEX IF NOT EXISTS idx_saved_itineraries_user ON saved_itineraries(user_id);

-- Fresh Start Blueprint Tables (Migration 002 Parity)
CREATE TABLE IF NOT EXISTS trip_expenses (
    id VARCHAR(64) PRIMARY KEY,
    trip_id VARCHAR(64) NOT NULL DEFAULT 'general',
    user_id VARCHAR(64) NOT NULL,
    title VARCHAR(255) NOT NULL,
    category VARCHAR(64) NOT NULL DEFAULT 'Other',
    amount_inr DOUBLE PRECISION NOT NULL,
    currency VARCHAR(16) NOT NULL DEFAULT 'INR',
    paid_by VARCHAR(128) NOT NULL,
    split_type VARCHAR(32) NOT NULL DEFAULT 'EQUAL',
    expense_date VARCHAR(32) NOT NULL DEFAULT '',
    notes TEXT DEFAULT '',
    created_at DOUBLE PRECISION NOT NULL,
    updated_at DOUBLE PRECISION NOT NULL
);

CREATE TABLE IF NOT EXISTS trip_expense_splits (
    id VARCHAR(64) PRIMARY KEY,
    expense_id VARCHAR(64) NOT NULL REFERENCES trip_expenses(id) ON DELETE CASCADE,
    participant_name VARCHAR(128) NOT NULL,
    participant_user_id VARCHAR(64) DEFAULT '',
    share_amount_inr DOUBLE PRECISION NOT NULL,
    is_settled INTEGER NOT NULL DEFAULT 0,
    settled_at DOUBLE PRECISION
);

CREATE TABLE IF NOT EXISTS knowledge_chunks (
    id VARCHAR(64) PRIMARY KEY,
    document_id VARCHAR(64) NOT NULL REFERENCES knowledge_documents(id) ON DELETE CASCADE,
    chunk_index INTEGER NOT NULL DEFAULT 0,
    title VARCHAR(255) NOT NULL,
    content TEXT NOT NULL,
    region VARCHAR(128) DEFAULT '',
    source_type VARCHAR(64) NOT NULL DEFAULT 'admin_guide',
    tags_json TEXT NOT NULL DEFAULT '[]',
    review_status VARCHAR(32) NOT NULL DEFAULT 'VERIFIED',
    updated_at DOUBLE PRECISION NOT NULL
);

CREATE TABLE IF NOT EXISTS ai_retrieval_logs (
    id VARCHAR(64) PRIMARY KEY,
    user_id VARCHAR(64) DEFAULT 'anon',
    query_text TEXT NOT NULL,
    destination VARCHAR(128) DEFAULT '',
    retrieved_doc_ids_json TEXT NOT NULL DEFAULT '[]',
    retrieved_catalog_json TEXT NOT NULL DEFAULT '[]',
    provider VARCHAR(64) NOT NULL DEFAULT 'POSTGRES_RAG',
    grounded INTEGER NOT NULL DEFAULT 0,
    created_at DOUBLE PRECISION NOT NULL
);

ALTER TABLE media_assets ADD COLUMN IF NOT EXISTS uploader_role VARCHAR(32) NOT NULL DEFAULT 'ADMIN';
ALTER TABLE media_assets ADD COLUMN IF NOT EXISTS approval_status VARCHAR(32) NOT NULL DEFAULT 'APPROVED';
ALTER TABLE media_assets ADD COLUMN IF NOT EXISTS target_entity_type VARCHAR(64) DEFAULT '';
ALTER TABLE media_assets ADD COLUMN IF NOT EXISTS target_entity_id VARCHAR(64) DEFAULT '';
ALTER TABLE media_assets ADD COLUMN IF NOT EXISTS approved_by VARCHAR(64) DEFAULT '';
ALTER TABLE media_assets ADD COLUMN IF NOT EXISTS approved_at DOUBLE PRECISION;
ALTER TABLE media_assets ADD COLUMN IF NOT EXISTS rejection_reason TEXT DEFAULT '';

CREATE INDEX IF NOT EXISTS idx_trip_expenses_user_trip ON trip_expenses(user_id, trip_id, created_at DESC);
CREATE INDEX IF NOT EXISTS idx_trip_expense_splits_expense ON trip_expense_splits(expense_id);
CREATE INDEX IF NOT EXISTS idx_knowledge_chunks_doc ON knowledge_chunks(document_id, chunk_index);
CREATE INDEX IF NOT EXISTS idx_media_assets_approval ON media_assets(approval_status, folder, created_at DESC);

-- Complete DB Integration Tables (Migration 003 Parity)
CREATE TABLE IF NOT EXISTS destinations (
    id VARCHAR(64) PRIMARY KEY,
    slug VARCHAR(128) NOT NULL UNIQUE,
    name VARCHAR(255) NOT NULL,
    state VARCHAR(128) NOT NULL DEFAULT '',
    country VARCHAR(128) NOT NULL DEFAULT 'India',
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
    verified_date VARCHAR(32) NOT NULL DEFAULT '',
    status VARCHAR(32) NOT NULL DEFAULT 'DRAFT',
    review_status VARCHAR(32) NOT NULL DEFAULT 'VERIFIED',
    is_published INTEGER NOT NULL DEFAULT 0,
    created_at DOUBLE PRECISION NOT NULL,
    updated_at DOUBLE PRECISION NOT NULL
);

CREATE TABLE IF NOT EXISTS itineraries (
    id VARCHAR(64) PRIMARY KEY,
    title VARCHAR(255) NOT NULL,
    destination_id VARCHAR(64) DEFAULT '',
    destination_name VARCHAR(255) NOT NULL DEFAULT '',
    package_id VARCHAR(64) DEFAULT '',
    duration_days INTEGER NOT NULL DEFAULT 1,
    summary TEXT NOT NULL DEFAULT '',
    days_json TEXT NOT NULL DEFAULT '[]',
    cover_image_url TEXT NOT NULL DEFAULT '',
    tags_json TEXT NOT NULL DEFAULT '[]',
    status VARCHAR(32) NOT NULL DEFAULT 'DRAFT',
    is_published INTEGER NOT NULL DEFAULT 0,
    created_by VARCHAR(64) NOT NULL DEFAULT 'admin',
    created_at DOUBLE PRECISION NOT NULL,
    updated_at DOUBLE PRECISION NOT NULL
);

CREATE TABLE IF NOT EXISTS excel_import_jobs (
    id VARCHAR(64) PRIMARY KEY,
    module VARCHAR(64) NOT NULL,
    filename VARCHAR(255) NOT NULL DEFAULT '',
    actor_id VARCHAR(64) NOT NULL DEFAULT 'admin',
    conflict_policy VARCHAR(32) NOT NULL DEFAULT 'SKIP',
    status VARCHAR(32) NOT NULL DEFAULT 'COMPLETED',
    total_rows INTEGER NOT NULL DEFAULT 0,
    inserted_rows INTEGER NOT NULL DEFAULT 0,
    updated_rows INTEGER NOT NULL DEFAULT 0,
    skipped_rows INTEGER NOT NULL DEFAULT 0,
    failed_rows INTEGER NOT NULL DEFAULT 0,
    row_report_json TEXT NOT NULL DEFAULT '[]',
    created_at DOUBLE PRECISION NOT NULL
);

ALTER TABLE knowledge_documents ADD COLUMN IF NOT EXISTS category VARCHAR(64) NOT NULL DEFAULT 'GENERAL';
ALTER TABLE knowledge_documents ADD COLUMN IF NOT EXISTS file_format VARCHAR(32) NOT NULL DEFAULT 'MANUAL';
ALTER TABLE knowledge_documents ADD COLUMN IF NOT EXISTS filename VARCHAR(255) NOT NULL DEFAULT '';
ALTER TABLE knowledge_documents ADD COLUMN IF NOT EXISTS content_hash VARCHAR(128) NOT NULL DEFAULT '';
ALTER TABLE knowledge_documents ADD COLUMN IF NOT EXISTS version INTEGER NOT NULL DEFAULT 1;
ALTER TABLE knowledge_documents ADD COLUMN IF NOT EXISTS processing_status VARCHAR(32) NOT NULL DEFAULT 'PROCESSED';
ALTER TABLE knowledge_documents ADD COLUMN IF NOT EXISTS is_enabled INTEGER NOT NULL DEFAULT 1;
ALTER TABLE knowledge_documents ADD COLUMN IF NOT EXISTS chunk_size INTEGER NOT NULL DEFAULT 600;
ALTER TABLE knowledge_documents ADD COLUMN IF NOT EXISTS chunk_count INTEGER NOT NULL DEFAULT 0;
ALTER TABLE knowledge_documents ADD COLUMN IF NOT EXISTS created_at DOUBLE PRECISION;

ALTER TABLE activities ADD COLUMN IF NOT EXISTS operator_id VARCHAR(64) NOT NULL DEFAULT '';
ALTER TABLE activities ADD COLUMN IF NOT EXISTS updated_at DOUBLE PRECISION;
ALTER TABLE bookings ADD COLUMN IF NOT EXISTS operational_notes TEXT NOT NULL DEFAULT '';
ALTER TABLE bookings ADD COLUMN IF NOT EXISTS updated_at DOUBLE PRECISION;
ALTER TABLE stays ADD COLUMN IF NOT EXISTS approval_status VARCHAR(32) NOT NULL DEFAULT 'APPROVED';
ALTER TABLE private_bus_schedules ADD COLUMN IF NOT EXISTS approval_status VARCHAR(32) NOT NULL DEFAULT 'APPROVED';
ALTER TABLE private_bus_schedules ADD COLUMN IF NOT EXISTS vehicle_type VARCHAR(64) NOT NULL DEFAULT 'BUS';
ALTER TABLE private_bus_schedules ADD COLUMN IF NOT EXISTS updated_at DOUBLE PRECISION;

CREATE INDEX IF NOT EXISTS idx_destinations_status_pub ON destinations(status, is_published, updated_at DESC);
CREATE INDEX IF NOT EXISTS idx_destinations_state ON destinations(state, name);
CREATE INDEX IF NOT EXISTS idx_itineraries_dest ON itineraries(destination_id, status);
CREATE INDEX IF NOT EXISTS idx_itineraries_pkg ON itineraries(package_id, status);
CREATE INDEX IF NOT EXISTS idx_itineraries_pub ON itineraries(is_published, updated_at DESC);
CREATE INDEX IF NOT EXISTS idx_excel_jobs_module_created ON excel_import_jobs(module, created_at DESC);
CREATE INDEX IF NOT EXISTS idx_knowledge_docs_enabled_cat ON knowledge_documents(is_enabled, category, review_status);
CREATE INDEX IF NOT EXISTS idx_knowledge_docs_hash ON knowledge_documents(content_hash);
CREATE INDEX IF NOT EXISTS idx_stays_approval ON stays(approval_status, status);
CREATE INDEX IF NOT EXISTS idx_bus_schedules_approval ON private_bus_schedules(approval_status, is_active);
CREATE INDEX IF NOT EXISTS idx_activities_operator ON activities(operator_id, status);

-- Refunds Lifecycle & Integrity Parity (Migration 004 Parity)
CREATE TABLE IF NOT EXISTS refunds (
    id VARCHAR(64) PRIMARY KEY,
    booking_id VARCHAR(64) NOT NULL,
    user_id VARCHAR(64) NOT NULL,
    payment_transaction_id VARCHAR(128) DEFAULT '',
    payment_method VARCHAR(32) NOT NULL DEFAULT 'DIRECT_UPI',
    amount_inr INTEGER NOT NULL,
    reason TEXT NOT NULL DEFAULT '',
    status VARCHAR(32) NOT NULL DEFAULT 'REQUESTED',
    gateway_refund_id VARCHAR(128) DEFAULT '',
    requested_by VARCHAR(64) NOT NULL,
    processed_by VARCHAR(64) DEFAULT '',
    admin_notes TEXT DEFAULT '',
    created_at DOUBLE PRECISION NOT NULL,
    updated_at DOUBLE PRECISION NOT NULL,
    processed_at DOUBLE PRECISION
);

CREATE INDEX IF NOT EXISTS idx_refunds_booking ON refunds(booking_id, status);
CREATE INDEX IF NOT EXISTS idx_refunds_user ON refunds(user_id, created_at DESC);
CREATE INDEX IF NOT EXISTS idx_refunds_status ON refunds(status, created_at DESC);

ALTER TABLE users ADD COLUMN IF NOT EXISTS firebase_uid VARCHAR(128) DEFAULT '';
ALTER TABLE users ADD COLUMN IF NOT EXISTS avatar_url TEXT DEFAULT '';
ALTER TABLE users ADD COLUMN IF NOT EXISTS bio TEXT DEFAULT '';
ALTER TABLE bookings ADD COLUMN IF NOT EXISTS passenger_count INTEGER NOT NULL DEFAULT 1;
ALTER TABLE bookings ADD COLUMN IF NOT EXISTS passenger_phone VARCHAR(32) DEFAULT '';
ALTER TABLE bookings ADD COLUMN IF NOT EXISTS notes TEXT DEFAULT '';

-- P0 Security Hardening Parity (Migration 005 Parity)
CREATE TABLE IF NOT EXISTS payment_orders (
    order_id VARCHAR(128) PRIMARY KEY,
    booking_id VARCHAR(64) NOT NULL,
    user_id VARCHAR(64) NOT NULL,
    gateway VARCHAR(32) NOT NULL DEFAULT 'RAZORPAY',
    amount_inr INTEGER NOT NULL,
    amount_paise INTEGER NOT NULL,
    currency VARCHAR(16) NOT NULL DEFAULT 'INR',
    status VARCHAR(32) NOT NULL DEFAULT 'CREATED',
    payment_id VARCHAR(128) DEFAULT '',
    mode VARCHAR(32) NOT NULL DEFAULT 'PRODUCTION',
    created_at DOUBLE PRECISION NOT NULL,
    verified_at DOUBLE PRECISION
);

CREATE INDEX IF NOT EXISTS idx_payment_orders_booking ON payment_orders(booking_id, created_at DESC);
CREATE UNIQUE INDEX IF NOT EXISTS idx_payment_orders_payment_id_unique ON payment_orders(payment_id) WHERE payment_id IS NOT NULL AND payment_id != '';

ALTER TABLE refunds ADD COLUMN IF NOT EXISTS confirmation_source VARCHAR(64) DEFAULT '';
ALTER TABLE refunds ADD COLUMN IF NOT EXISTS gateway_confirmed_at DOUBLE PRECISION;

CREATE INDEX IF NOT EXISTS idx_ai_retrieval_logs_user ON ai_retrieval_logs(user_id, created_at DESC);

-- P1 Financial Integrity & Global Concurrency Parity (Migration 006 Parity)
ALTER TABLE idempotency_log ADD COLUMN IF NOT EXISTS status VARCHAR(32) NOT NULL DEFAULT 'PROCESSED';
ALTER TABLE idempotency_log ADD COLUMN IF NOT EXISTS attempt_count INTEGER NOT NULL DEFAULT 1;
ALTER TABLE idempotency_log ADD COLUMN IF NOT EXISTS last_error TEXT DEFAULT '';
ALTER TABLE idempotency_log ADD COLUMN IF NOT EXISTS locked_at DOUBLE PRECISION;
ALTER TABLE idempotency_log ADD COLUMN IF NOT EXISTS updated_at DOUBLE PRECISION;
CREATE INDEX IF NOT EXISTS idx_idempotency_log_status_locked ON idempotency_log(status, locked_at);

CREATE UNIQUE INDEX IF NOT EXISTS idx_financial_ledger_booking_credit_unique
    ON financial_ledger(booking_id, transaction_type)
    WHERE transaction_type = 'CREDIT';
CREATE UNIQUE INDEX IF NOT EXISTS idx_financial_ledger_debit_tx_unique
    ON financial_ledger(booking_id, transaction_id, transaction_type)
    WHERE transaction_type = 'DEBIT';
CREATE UNIQUE INDEX IF NOT EXISTS idx_direct_upi_verified_utr_unique
    ON direct_upi_transactions(utr_number)
    WHERE status = 'VERIFIED' AND utr_number IS NOT NULL AND utr_number != '';
CREATE UNIQUE INDEX IF NOT EXISTS idx_refunds_active_booking_unique
    ON refunds(booking_id)
    WHERE status IN ('REQUESTED', 'APPROVED', 'SUBMITTED_TO_GATEWAY', 'PROCESSING', 'GATEWAY_CONFIRMED', 'REFUNDED');
CREATE INDEX IF NOT EXISTS idx_request_windows_window_start ON request_windows(window_start);

-- Phase 2 FCM Multi-Device & Private Firebase Storage Parity (Migration 007 Parity)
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

CREATE INDEX IF NOT EXISTS idx_fcm_device_tokens_user_active ON fcm_device_tokens(user_id, is_active);
CREATE INDEX IF NOT EXISTS idx_fcm_device_tokens_device ON fcm_device_tokens(user_id, device_id);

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

CREATE INDEX IF NOT EXISTS idx_private_storage_owner ON private_storage_objects(owner_user_id, deleted_at);
CREATE INDEX IF NOT EXISTS idx_private_storage_operator ON private_storage_objects(operator_id, deleted_at);
CREATE INDEX IF NOT EXISTS idx_private_storage_booking ON private_storage_objects(booking_id, deleted_at);
CREATE INDEX IF NOT EXISTS idx_private_storage_category ON private_storage_objects(category, deleted_at);

-- Google Pay Direct UPI Integration Parity (Migration 008 Parity)
ALTER TABLE direct_upi_transactions ADD COLUMN IF NOT EXISTS transaction_ref VARCHAR(128) DEFAULT '';
ALTER TABLE direct_upi_transactions ADD COLUMN IF NOT EXISTS currency VARCHAR(16) NOT NULL DEFAULT 'INR';
ALTER TABLE direct_upi_transactions ADD COLUMN IF NOT EXISTS payment_app VARCHAR(32) NOT NULL DEFAULT 'GOOGLE_PAY';
ALTER TABLE direct_upi_transactions ADD COLUMN IF NOT EXISTS payment_app_package VARCHAR(128) NOT NULL DEFAULT 'com.google.android.apps.nbu.paisa.user';
ALTER TABLE direct_upi_transactions ADD COLUMN IF NOT EXISTS upi_txn_id VARCHAR(128) DEFAULT '';
ALTER TABLE direct_upi_transactions ADD COLUMN IF NOT EXISTS gpay_response_status VARCHAR(64) DEFAULT '';
ALTER TABLE direct_upi_transactions ADD COLUMN IF NOT EXISTS gpay_approval_ref_no VARCHAR(128) DEFAULT '';
ALTER TABLE direct_upi_transactions ADD COLUMN IF NOT EXISTS gpay_raw_response TEXT DEFAULT '';
ALTER TABLE direct_upi_transactions ADD COLUMN IF NOT EXISTS verification_status VARCHAR(64) NOT NULL DEFAULT 'PENDING_VERIFICATION';
ALTER TABLE direct_upi_transactions ADD COLUMN IF NOT EXISTS initiated_at DOUBLE PRECISION;
ALTER TABLE direct_upi_transactions ADD COLUMN IF NOT EXISTS response_received_at DOUBLE PRECISION;
ALTER TABLE direct_upi_transactions ADD COLUMN IF NOT EXISTS failure_reason TEXT DEFAULT '';
ALTER TABLE direct_upi_transactions ADD COLUMN IF NOT EXISTS reconciliation_evidence TEXT DEFAULT '';
ALTER TABLE direct_upi_transactions ADD COLUMN IF NOT EXISTS updated_at DOUBLE PRECISION;
ALTER TABLE direct_upi_transactions ADD COLUMN IF NOT EXISTS expires_at DOUBLE PRECISION;

ALTER TABLE bookings ADD COLUMN IF NOT EXISTS reservation_expires_at DOUBLE PRECISION;

CREATE TABLE IF NOT EXISTS payment_audit_logs (
    id VARCHAR(64) PRIMARY KEY,
    payment_id VARCHAR(64) NOT NULL,
    booking_id VARCHAR(64) NOT NULL,
    actor_id VARCHAR(64) DEFAULT '',
    actor_role VARCHAR(32) NOT NULL DEFAULT 'SYSTEM',
    event_type VARCHAR(64) NOT NULL,
    previous_status VARCHAR(64) DEFAULT '',
    new_status VARCHAR(64) DEFAULT '',
    details_json TEXT NOT NULL DEFAULT '{}',
    created_at DOUBLE PRECISION NOT NULL
);

CREATE UNIQUE INDEX IF NOT EXISTS idx_direct_upi_transaction_ref_unique
    ON direct_upi_transactions(transaction_ref)
    WHERE transaction_ref IS NOT NULL AND transaction_ref != '';
CREATE INDEX IF NOT EXISTS idx_direct_upi_verification_status ON direct_upi_transactions(verification_status, created_at DESC);
CREATE INDEX IF NOT EXISTS idx_direct_upi_expires_at ON direct_upi_transactions(expires_at);
CREATE INDEX IF NOT EXISTS idx_bookings_reservation_expires ON bookings(status, reservation_expires_at);
CREATE INDEX IF NOT EXISTS idx_payment_audit_logs_payment ON payment_audit_logs(payment_id, created_at DESC);
CREATE INDEX IF NOT EXISTS idx_payment_audit_logs_booking ON payment_audit_logs(booking_id, created_at DESC);

CREATE TABLE IF NOT EXISTS system_alerts (
    id VARCHAR(64) PRIMARY KEY,
    category VARCHAR(64) NOT NULL,
    severity VARCHAR(32) NOT NULL DEFAULT 'WARNING',
    message TEXT NOT NULL,
    details_json TEXT DEFAULT '{}',
    status VARCHAR(32) NOT NULL DEFAULT 'UNREAD',
    created_at DOUBLE PRECISION NOT NULL,
    resolved_at DOUBLE PRECISION,
    resolved_by VARCHAR(64)
);

CREATE INDEX IF NOT EXISTS idx_system_alerts_status_severity ON system_alerts(status, severity);
CREATE INDEX IF NOT EXISTS idx_system_alerts_category ON system_alerts(category);
CREATE INDEX IF NOT EXISTS idx_system_alerts_created_at ON system_alerts(created_at);

CREATE TABLE IF NOT EXISTS user_wallets (
    user_id VARCHAR(64) PRIMARY KEY,
    balance_inr DOUBLE PRECISION DEFAULT 0.0,
    reward_coins INTEGER DEFAULT 0,
    linked_upi_id VARCHAR(128) DEFAULT '',
    member_tier VARCHAR(64) DEFAULT 'Explorer',
    total_km_explored INTEGER DEFAULT 0,
    visited_places_json TEXT DEFAULT '[]',
    updated_at DOUBLE PRECISION NOT NULL
);

CREATE TABLE IF NOT EXISTS wallet_transactions (
    id VARCHAR(64) PRIMARY KEY,
    user_id VARCHAR(64) NOT NULL,
    amount_inr DOUBLE PRECISION DEFAULT 0.0,
    coins_changed INTEGER DEFAULT 0,
    txn_type VARCHAR(64) NOT NULL,
    description TEXT DEFAULT '',
    created_at DOUBLE PRECISION NOT NULL
);

CREATE INDEX IF NOT EXISTS idx_wallet_transactions_user ON wallet_transactions(user_id, created_at DESC);

-- PayU Primary Gateway Integration (Migration 010 Parity)
CREATE TABLE IF NOT EXISTS payu_transactions (
    id VARCHAR(64) PRIMARY KEY,
    txnid VARCHAR(128) NOT NULL UNIQUE,
    booking_id VARCHAR(64) NOT NULL,
    user_id VARCHAR(64) NOT NULL,
    amount_inr DOUBLE PRECISION NOT NULL,
    original_amount_inr DOUBLE PRECISION NOT NULL DEFAULT 0,
    discount_amount_inr DOUBLE PRECISION NOT NULL DEFAULT 0,
    currency VARCHAR(16) NOT NULL DEFAULT 'INR',
    product_info VARCHAR(255) NOT NULL,
    firstname VARCHAR(128) NOT NULL DEFAULT '',
    email VARCHAR(255) NOT NULL DEFAULT '',
    phone VARCHAR(32) NOT NULL DEFAULT '',
    gateway_reference_id VARCHAR(128) DEFAULT '',
    bank_ref_num VARCHAR(128) DEFAULT '',
    payment_mode VARCHAR(64) DEFAULT '',
    status VARCHAR(32) NOT NULL DEFAULT 'INITIATED',
    verification_status VARCHAR(64) NOT NULL DEFAULT 'PENDING_VERIFICATION',
    environment VARCHAR(32) NOT NULL DEFAULT 'TEST',
    request_hash VARCHAR(256) NOT NULL DEFAULT '',
    response_hash VARCHAR(256) DEFAULT '',
    error_message TEXT DEFAULT '',
    raw_response_json TEXT DEFAULT '{}',
    callback_at DOUBLE PRECISION,
    verified_at DOUBLE PRECISION,
    created_at DOUBLE PRECISION NOT NULL,
    updated_at DOUBLE PRECISION NOT NULL
);

CREATE INDEX IF NOT EXISTS idx_payu_transactions_booking ON payu_transactions(booking_id, created_at DESC);
CREATE INDEX IF NOT EXISTS idx_payu_transactions_user ON payu_transactions(user_id, created_at DESC);
CREATE INDEX IF NOT EXISTS idx_payu_transactions_status ON payu_transactions(status, verification_status);
CREATE INDEX IF NOT EXISTS idx_payu_transactions_gateway_ref ON payu_transactions(gateway_reference_id);

CREATE TABLE IF NOT EXISTS payment_gateway_settings (
    id VARCHAR(64) PRIMARY KEY,
    primary_gateway VARCHAR(32) NOT NULL DEFAULT 'PAYU',
    payu_enabled INTEGER NOT NULL DEFAULT 1,
    payu_env VARCHAR(32) NOT NULL DEFAULT 'TEST',
    direct_upi_fallback_enabled INTEGER NOT NULL DEFAULT 1,
    merchant_key_configured INTEGER NOT NULL DEFAULT 0,
    merchant_salt_configured INTEGER NOT NULL DEFAULT 0,
    updated_by VARCHAR(64) NOT NULL DEFAULT 'SYSTEM',
    updated_at DOUBLE PRECISION NOT NULL
);

CREATE TABLE IF NOT EXISTS paypur_transactions (
    id VARCHAR(64) PRIMARY KEY,
    order_id VARCHAR(128) NOT NULL UNIQUE,
    txn_id VARCHAR(128) UNIQUE,
    booking_id VARCHAR(64) NOT NULL,
    user_id VARCHAR(64) NOT NULL,
    amount_inr DOUBLE PRECISION NOT NULL,
    currency VARCHAR(16) NOT NULL DEFAULT 'INR',
    product_info VARCHAR(255) NOT NULL,
    firstname VARCHAR(128) NOT NULL DEFAULT '',
    email VARCHAR(255) NOT NULL DEFAULT '',
    phone VARCHAR(32) NOT NULL DEFAULT '',
    pay_url TEXT NOT NULL DEFAULT '',
    cancel_token TEXT DEFAULT '',
    status VARCHAR(32) NOT NULL DEFAULT 'INITIATED',
    verification_status VARCHAR(64) NOT NULL DEFAULT 'PENDING_VERIFICATION',
    response_json TEXT DEFAULT '{}',
    callback_at DOUBLE PRECISION,
    verified_at DOUBLE PRECISION,
    created_at DOUBLE PRECISION NOT NULL,
    updated_at DOUBLE PRECISION NOT NULL
);

CREATE INDEX IF NOT EXISTS idx_paypur_transactions_booking ON paypur_transactions(booking_id, created_at DESC);
CREATE INDEX IF NOT EXISTS idx_paypur_transactions_user ON paypur_transactions(user_id, created_at DESC);
CREATE INDEX IF NOT EXISTS idx_paypur_transactions_status ON paypur_transactions(status, verification_status);
CREATE INDEX IF NOT EXISTS idx_paypur_transactions_txn_id ON paypur_transactions(txn_id);

ALTER TABLE payment_orders ADD COLUMN IF NOT EXISTS paypur_order_id VARCHAR(128) DEFAULT '';
ALTER TABLE payment_orders ADD COLUMN IF NOT EXISTS paypur_txn_id VARCHAR(128) DEFAULT '';

-- Individual permissions granted to normal admin staff accounts.
CREATE TABLE IF NOT EXISTS admin_permission_grants (
    staff_user_id VARCHAR(64) NOT NULL,
    permission_key VARCHAR(128) NOT NULL,
    granted_by VARCHAR(64) NOT NULL,
    granted_at DOUBLE PRECISION NOT NULL,
    updated_at DOUBLE PRECISION NOT NULL,
    is_active INTEGER NOT NULL DEFAULT 1,
    PRIMARY KEY (staff_user_id, permission_key)
);


-- Admin-configured flexible travel window with one shared capacity pool.
-- Existing package_departures and historical bookings remain unchanged.
CREATE TABLE IF NOT EXISTS package_booking_windows (
    id VARCHAR(64) PRIMARY KEY,
    package_id VARCHAR(64) NOT NULL UNIQUE REFERENCES packages(id) ON DELETE CASCADE,
    window_start_date VARCHAR(10) NOT NULL,
    window_end_date VARCHAR(10) NOT NULL,
    available_slots INTEGER NOT NULL CHECK (available_slots >= 0),
    total_capacity INTEGER NOT NULL CHECK (total_capacity >= 0),
    status VARCHAR(32) NOT NULL DEFAULT 'AVAILABLE',
    updated_at DOUBLE PRECISION NOT NULL,
    CHECK (window_end_date > window_start_date),
    CHECK (available_slots <= total_capacity)
);
CREATE INDEX IF NOT EXISTS idx_package_booking_windows_dates
    ON package_booking_windows(window_start_date, window_end_date, status);
