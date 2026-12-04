-- RoamingIQ Production Schema Migration: 001_roamingiq_production_schema.sql
-- Compatible with Neon Serverless PostgreSQL / Cloud SQL PostgreSQL.
-- Non-destructive: Uses CREATE TABLE IF NOT EXISTS, ALTER TABLE ... ADD COLUMN IF NOT EXISTS,
-- and CREATE INDEX IF NOT EXISTS. Zero DROP or TRUNCATE operations.

-- 1. Canonical Master Data: Cities
CREATE TABLE IF NOT EXISTS canonical_cities (
    id VARCHAR(64) PRIMARY KEY,
    name VARCHAR(128) NOT NULL,
    state VARCHAR(128) NOT NULL,
    aliases_json TEXT NOT NULL DEFAULT '[]',
    is_active INTEGER NOT NULL DEFAULT 1
);

-- 2. Inter-City Private Bus Routes (Preserved Historical & Operational Data)
CREATE TABLE IF NOT EXISTS private_bus_routes (
    id VARCHAR(64) PRIMARY KEY,
    origin_city_id VARCHAR(64) NOT NULL,
    destination_city_id VARCHAR(64) NOT NULL,
    origin_name VARCHAR(128) NOT NULL,
    destination_name VARCHAR(128) NOT NULL,
    distance_km INTEGER DEFAULT 0,
    est_duration VARCHAR(64) NOT NULL DEFAULT '',
    is_active INTEGER NOT NULL DEFAULT 1,
    created_at DOUBLE PRECISION NOT NULL,
    updated_at DOUBLE PRECISION NOT NULL,
    CONSTRAINT uq_route_pair UNIQUE(origin_city_id, destination_city_id)
);

-- 3. Verified Operator Bus Schedules (Preserved)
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
    is_active INTEGER NOT NULL DEFAULT 1,
    is_live_connected INTEGER NOT NULL DEFAULT 0,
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
    updated_at DOUBLE PRECISION NOT NULL
);

-- 5. User Profiles & Credentials (Strict Role Separation: CUSTOMER, OPERATOR, ADMIN)
CREATE TABLE IF NOT EXISTS users (
    id VARCHAR(64) PRIMARY KEY,
    email VARCHAR(255) UNIQUE NOT NULL,
    password_hash VARCHAR(255) NOT NULL,
    salt VARCHAR(64) NOT NULL,
    full_name VARCHAR(128) NOT NULL,
    phone VARCHAR(32) DEFAULT '',
    role VARCHAR(32) NOT NULL DEFAULT 'CUSTOMER',
    status VARCHAR(32) NOT NULL DEFAULT 'ACTIVE',
    created_at DOUBLE PRECISION NOT NULL,
    firebase_uid VARCHAR(128) DEFAULT '',
    avatar_url TEXT DEFAULT '',
    bio TEXT DEFAULT '',
    username VARCHAR(128) DEFAULT '',
    travel_style VARCHAR(64) DEFAULT 'Adventure',
    home_city VARCHAR(128) DEFAULT 'Mumbai',
    preferred_season VARCHAR(64) DEFAULT 'Winter',
    is_verified INTEGER NOT NULL DEFAULT 0
);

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
    category VARCHAR(64) NOT NULL,
    contact_name VARCHAR(128) NOT NULL,
    contact_email VARCHAR(255) UNIQUE NOT NULL,
    password_hash VARCHAR(255) NOT NULL,
    salt VARCHAR(64) NOT NULL,
    status VARCHAR(32) NOT NULL DEFAULT 'SUBMITTED',
    created_at DOUBLE PRECISION NOT NULL
);

-- 7. Authoritative Bookings & Transactions (Supports Packages, Activities, Stays, Bus)
CREATE TABLE IF NOT EXISTS bookings (
    id VARCHAR(64) PRIMARY KEY,
    user_id VARCHAR(64) NOT NULL,
    operator_id VARCHAR(64) NOT NULL,
    item_id VARCHAR(64) NOT NULL DEFAULT '',
    item_title VARCHAR(255) NOT NULL,
    category VARCHAR(32) NOT NULL,
    amount_paid_inr INTEGER NOT NULL DEFAULT 0,
    status VARCHAR(64) NOT NULL DEFAULT 'REQUESTED',
    date VARCHAR(32) NOT NULL,
    reference_number VARCHAR(64) NOT NULL,
    guest_name VARCHAR(128) NOT NULL,
    sub_item_id VARCHAR(64) DEFAULT '',
    payment_mode VARCHAR(64) DEFAULT 'UNPAID',
    created_at DOUBLE PRECISION NOT NULL,
    passenger_count INTEGER NOT NULL DEFAULT 1,
    passenger_phone VARCHAR(32) DEFAULT '',
    notes TEXT DEFAULT ''
);

ALTER TABLE bookings ADD COLUMN IF NOT EXISTS passenger_count INTEGER NOT NULL DEFAULT 1;
ALTER TABLE bookings ADD COLUMN IF NOT EXISTS passenger_phone VARCHAR(32) DEFAULT '';
ALTER TABLE bookings ADD COLUMN IF NOT EXISTS notes TEXT DEFAULT '';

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
    status VARCHAR(32) NOT NULL,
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

-- 13. Travel Packages, Departures & Activities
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

-- Performance & Integrity Indexes (16 core runtime indexes + 5 operational indexes)
CREATE INDEX IF NOT EXISTS idx_bookings_user_created ON bookings(user_id, created_at DESC);
CREATE INDEX IF NOT EXISTS idx_bookings_operator_status ON bookings(operator_id, status);
CREATE INDEX IF NOT EXISTS idx_direct_upi_booking ON direct_upi_transactions(booking_id);
CREATE INDEX IF NOT EXISTS idx_direct_upi_status ON direct_upi_transactions(status, created_at DESC);
CREATE INDEX IF NOT EXISTS idx_ledger_booking ON financial_ledger(booking_id);
CREATE INDEX IF NOT EXISTS idx_ledger_txn ON financial_ledger(transaction_id);
CREATE INDEX IF NOT EXISTS idx_entitlements_user ON membership_entitlements(user_id, status);
CREATE INDEX IF NOT EXISTS idx_posts_created ON community_posts(status, created_at DESC);
CREATE INDEX IF NOT EXISTS idx_comments_post ON post_comments(post_id, created_at ASC);
CREATE INDEX IF NOT EXISTS idx_chat_conv_ts ON chat_messages(conversation_id, timestamp ASC);
CREATE INDEX IF NOT EXISTS idx_support_user ON support_threads(user_id, updated_at DESC);
CREATE INDEX IF NOT EXISTS idx_notifications_user ON notifications(user_id, created_at DESC);
CREATE INDEX IF NOT EXISTS idx_stays_dest ON stays(destination, status);
CREATE INDEX IF NOT EXISTS idx_stays_operator ON stays(operator_id, status);
CREATE INDEX IF NOT EXISTS idx_saved_items_user ON saved_items(user_id, created_at DESC);
CREATE INDEX IF NOT EXISTS idx_users_firebase_uid ON users(firebase_uid);
CREATE INDEX IF NOT EXISTS idx_bus_schedules_route ON private_bus_schedules(route_id);
CREATE INDEX IF NOT EXISTS idx_security_audit_ts ON security_audit_logs(timestamp);
CREATE INDEX IF NOT EXISTS idx_saved_itineraries_user ON saved_itineraries(user_id);

