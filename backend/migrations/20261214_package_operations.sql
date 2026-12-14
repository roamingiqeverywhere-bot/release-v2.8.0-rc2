-- RoamingIQ Holiday Package Operations foundation
-- Apply only through the approved migration runner after review.
-- Does not modify users, bookings, payments, existing package records, or supplier inventory.

CREATE TABLE IF NOT EXISTS package_service_assignments (
    id TEXT PRIMARY KEY,
    package_id TEXT NOT NULL REFERENCES packages(id) ON DELETE CASCADE,
    departure_date TEXT NOT NULL,
    service_type TEXT NOT NULL CHECK (service_type IN ('BUS','TRAIN','FLIGHT','STAY','LOCAL_TRANSPORT','ACTIVITY','EVENT')),
    operator_id TEXT,
    supplier_name TEXT NOT NULL DEFAULT '',
    service_name TEXT NOT NULL DEFAULT '',
    booking_method TEXT NOT NULL DEFAULT 'ADMIN_ASSISTED'
        CHECK (booking_method IN ('DIRECT_API','OPERATOR_PORTAL','EXTERNAL_LINK','ADMIN_ASSISTED','CUSTOMER_SELF_BOOK')),
    booking_url TEXT NOT NULL DEFAULT '',
    service_date TEXT NOT NULL DEFAULT '',
    start_datetime TEXT NOT NULL DEFAULT '',
    end_datetime TEXT NOT NULL DEFAULT '',
    quantity INTEGER NOT NULL DEFAULT 1,
    unit_cost_inr INTEGER NOT NULL DEFAULT 0,
    customer_price_inr INTEGER NOT NULL DEFAULT 0,
    currency TEXT NOT NULL DEFAULT 'INR',
    inventory_reference TEXT NOT NULL DEFAULT '',
    availability_status TEXT NOT NULL DEFAULT 'UNVERIFIED'
        CHECK (availability_status IN ('UNVERIFIED','AVAILABLE','ON_HOLD','SOLD_OUT','CANCELLED')),
    confirmation_status TEXT NOT NULL DEFAULT 'PENDING'
        CHECK (confirmation_status IN ('PENDING','REQUESTED','CONFIRMED','FAILED','CANCELLED')),
    cancellation_terms TEXT NOT NULL DEFAULT '',
    evidence_url TEXT NOT NULL DEFAULT '',
    notes TEXT NOT NULL DEFAULT '',
    created_at REAL NOT NULL,
    updated_at REAL NOT NULL
);

CREATE INDEX IF NOT EXISTS idx_package_service_assignments_departure
    ON package_service_assignments(package_id, departure_date, service_type);

CREATE INDEX IF NOT EXISTS idx_package_service_assignments_operator
    ON package_service_assignments(operator_id, confirmation_status);

CREATE TABLE IF NOT EXISTS package_booking_configs (
    package_id TEXT NOT NULL REFERENCES packages(id) ON DELETE CASCADE,
    booking_method TEXT NOT NULL DEFAULT 'ADMIN_CONFIRMED'
        CHECK (booking_method IN ('INSTANT','ADMIN_CONFIRMED','REQUEST_ONLY','EXTERNAL_CHECKOUT')),
    customer_booking_enabled INTEGER NOT NULL DEFAULT 0,
    payment_enabled INTEGER NOT NULL DEFAULT 0,
    minimum_confirmed_services INTEGER NOT NULL DEFAULT 1,
    customer_terms TEXT NOT NULL DEFAULT '',
    updated_by TEXT NOT NULL DEFAULT '',
    updated_at REAL NOT NULL,
    PRIMARY KEY (package_id)
);

CREATE TABLE IF NOT EXISTS package_booking_events (
    id TEXT PRIMARY KEY,
    package_id TEXT NOT NULL REFERENCES packages(id) ON DELETE CASCADE,
    departure_date TEXT NOT NULL,
    booking_id TEXT,
    event_type TEXT NOT NULL,
    actor_id TEXT NOT NULL DEFAULT '',
    details_json TEXT NOT NULL DEFAULT '{}',
    created_at REAL NOT NULL
);

CREATE INDEX IF NOT EXISTS idx_package_booking_events_package
    ON package_booking_events(package_id, departure_date, created_at);
