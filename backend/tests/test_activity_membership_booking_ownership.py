"""Regression tests for server-authoritative activity and membership booking ownership."""

import time
from datetime import date as calendar_date, timedelta

TRAVEL_DATE = (calendar_date.today() + timedelta(days=30)).isoformat()
CHECKOUT = (calendar_date.today() + timedelta(days=32)).isoformat()

import pytest

import backend.app.api.endpoints.bookings as bookings_module
from backend.app.api.endpoints.activities import ActivityCreateRequest, create_activity
from backend.app.api.endpoints.bookings import UpdateStatusRequest, update_booking_status
from backend.app.api.endpoints.bookings import CreateBookingRequest, create_booking
from backend.app.core.auth import HTTPException
from backend.app.core.config import settings
from backend.app.core.db import connect, init_db, set_postgres_connection_factory_for_testing


@pytest.fixture
def isolated_db(tmp_path, monkeypatch):
    db_path = tmp_path / "booking-ownership.db"
    monkeypatch.setattr(settings, "DATABASE_URL", "")
    monkeypatch.setattr(settings, "DATABASE_PATH", str(db_path))
    monkeypatch.setattr(settings, "ENVIRONMENT", "development")
    set_postgres_connection_factory_for_testing(None)
    init_db()

    previous_firestore_enabled = bookings_module.firestore_sync.enabled
    bookings_module.firestore_sync.enabled = False
    now = time.time()
    with connect() as conn:
        conn.execute("DELETE FROM bookings")
        conn.execute(
            """
            INSERT OR IGNORE INTO users (
                id, email, password_hash, salt, full_name, phone, role, status, created_at
            ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)
            """,
            ("customer_ownership_test", "ownership@example.test", "hash", "salt",
             "Test Customer", "", "CUSTOMER", "ACTIVE", now),
        )
        conn.execute(
            """
            INSERT OR IGNORE INTO users (
                id, email, password_hash, salt, full_name, phone, role, status, created_at
            ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)
            """,
            ("superadmin_activity_test", "superadmin-activity@example.test", "hash", "salt",
             "Test Superadmin", "", "SUPERADMIN", "ACTIVE", now),
        )
        conn.execute(
            """
            INSERT INTO activities (
                id, title, category, location, destination, duration,
                price_inr, discounted_price_inr, image_url, description,
                created_at, status, operator_id
            ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
            """,
            ("activity_owned", "Test Kayak", "Adventure", "Goa", "Goa", "2 hours",
             1500, 1200, "https://example.test/activity.jpg", "Test activity",
             now, "PUBLISHED", "operator_activity"),
        )
        conn.execute(
            """
            INSERT INTO activities (
                id, title, category, location, destination, duration,
                price_inr, discounted_price_inr, image_url, description,
                created_at, status, operator_id
            ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
            """,
            ("activity_unassigned", "Unassigned Activity", "Adventure", "Goa", "Goa", "2 hours",
             1500, 0, "https://example.test/activity2.jpg", "Unassigned activity",
             now, "PUBLISHED", ""),
        )
        conn.execute(
            """
            INSERT INTO activities (
                id, title, category, location, destination, duration,
                price_inr, discounted_price_inr, image_url, description,
                created_at, status, operator_id
            ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
            """,
            ("activity_draft", "Draft Activity", "Adventure", "Goa", "Goa", "2 hours",
             1500, 0, "https://example.test/activity3.jpg", "Draft activity",
             now, "DRAFT", "operator_activity"),
        )
        conn.execute(
            f"UPDATE activities SET available_slots=15, schedules_json='[\"{TRAVEL_DATE}\"]' WHERE id IN (?, ?)",
            ("activity_owned", "activity_unassigned"),
        )

    with connect() as conn:
        conn.execute(
            """
            INSERT INTO stays (
                id, operator_id, name, category, location, destination,
                price_per_night_inr, available_rooms, status, approval_status, image_url, created_at, updated_at
            ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
            """,
            ("stay_unassigned_quote", "", "Unassigned Stay", "Hotel", "Goa", "Goa",
             1800, 2, "PUBLISHED", "APPROVED", "", now, now),
        )
        for package_id, operator_id, operator_name, package_status in (
            ("package_owned", "operator_packages", "Test Package Operator", "PUBLISHED"),
            ("package_unassigned", "", "Unassigned Partner", "PUBLISHED"),
            ("package_official", "", "RoamingIQ Official", "PUBLISHED"),
            ("package_draft", "operator_packages", "Test Package Operator", "DRAFT"),
        ):
            conn.execute(
                """
                INSERT INTO packages (
                    id, operator_id, operator_name, title, destination, category,
                    description, cover_image_url, price_inr, discounted_price_inr,
                    duration_days, duration_nights, status, created_at, updated_at
                ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                """,
                (package_id, operator_id, operator_name, "Test Package", "Goa", "TRAVEL",
                 "Ownership test package", "", 1500, 1200, 3, 2, package_status, now, now),
            )
            conn.execute(
                """
                INSERT INTO package_departures (
                    id, package_id, departure_date, available_slots, total_capacity, status
                ) VALUES (?, ?, ?, ?, ?, ?)
                """,
                (f"departure_{package_id}", package_id, TRAVEL_DATE, 5, 5, "AVAILABLE"),
            )

    yield db_path
    bookings_module.firestore_sync.enabled = previous_firestore_enabled
    set_postgres_connection_factory_for_testing(None)


def booking_payload(category="ACTIVITY", item_id="activity_owned", operator_id="", amount=1, date=TRAVEL_DATE):
    return CreateBookingRequest(
        item_id=item_id,
        item_title="Client supplied title",
        category=category,
        amount_paid_inr=amount,
        operator_id=operator_id,
        date=date,
        guest_name="Test Customer",
    )


def create_as_customer(payload):
    import asyncio
    return asyncio.run(create_booking(
        payload,
        current_user={"user_id": "customer_ownership_test", "role": "CUSTOMER"},
    ))


def test_admin_created_activity_is_platform_owned_and_capacity_is_released_on_cancel(isolated_db):
    import asyncio

    created = asyncio.run(create_activity(
        ActivityCreateRequest(
            title="RoamingIQ Test Kayak",
            category="Water Sports",
            location="Baga Beach",
            destination="Goa",
            duration="2 hours",
            price_inr=1500,
            discounted_price_inr=1200,
            image_url="https://example.test/kayak.jpg",
            description="Admin-managed introductory kayaking session.",
            available_slots=2,
            status="PUBLISHED",
            schedules=[TRAVEL_DATE],
        ),
        current_user={
            "user_id": "superadmin_activity_test",
            "email": "superadmin-activity@example.test",
            "role": "SUPERADMIN",
        },
    ))
    assert created["status"] == "SUCCESS"
    activity_id = created["activity_id"]
    with connect() as conn:
        activity = conn.execute(
            "SELECT operator_id, available_slots FROM activities WHERE id=?",
            (activity_id,),
        ).fetchone()
    assert activity["operator_id"] == "platform_roamingiq"
    assert activity["available_slots"] == 2

    result = create_as_customer(booking_payload(
        category="ACTIVITY",
        item_id=activity_id,
        amount=1,
        date=TRAVEL_DATE,
    ))
    assert result["status"] == "SUCCESS"
    assert result["amount_paid_inr"] == 1200
    with connect() as conn:
        activity = conn.execute(
            "SELECT available_slots FROM activities WHERE id=?",
            (activity_id,),
        ).fetchone()
        booking = conn.execute(
            "SELECT user_id, category, passenger_count, item_id FROM bookings WHERE id=?",
            (result["booking_id"],),
        ).fetchone()
    assert activity["available_slots"] == 1
    assert booking["category"] == "ACTIVITY"
    assert booking["user_id"] == "customer_ownership_test"

    with pytest.raises(HTTPException) as exc:
        create_as_customer(CreateBookingRequest(
            item_id=activity_id,
            item_title="RoamingIQ Test Kayak",
            category="ACTIVITY",
            amount_paid_inr=1,
            operator_id="",
            date=TRAVEL_DATE,
            guest_name="Test Customer",
            passenger_count=2,
        ))
    assert exc.value.status_code == 409

    asyncio.run(update_booking_status(
        booking_id=result["booking_id"],
        body=UpdateStatusRequest(status="CANCELLED", reason="Test cancellation"),
        current_user={"user_id": "customer_ownership_test", "role": "CUSTOMER"},
    ))
    with connect() as conn:
        activity = conn.execute(
            "SELECT available_slots FROM activities WHERE id=?",
            (activity_id,),
        ).fetchone()
        booking = conn.execute(
            "SELECT status FROM bookings WHERE id=?",
            (result["booking_id"],),
        ).fetchone()
    assert activity["available_slots"] == 2
    assert booking["status"] == "CANCELLED"


def test_activity_booking_uses_inventory_owner_and_server_price(isolated_db):
    result = create_as_customer(booking_payload(operator_id=""))

    assert result["status"] == "SUCCESS"
    assert result["amount_paid_inr"] == 1200
    with connect() as conn:
        row = conn.execute(
            "SELECT operator_id, amount_paid_inr, category FROM bookings WHERE id=?",
            (result["booking_id"],),
        ).fetchone()
    assert row["operator_id"] == "operator_activity"
    assert row["amount_paid_inr"] == 1200
    assert row["category"] == "ACTIVITY"


def test_activity_booking_rejects_client_operator_mismatch(isolated_db):
    with pytest.raises(HTTPException) as exc:
        create_as_customer(booking_payload(operator_id="operator_attacker"))
    assert exc.value.status_code == 409
    with connect() as conn:
        assert conn.execute("SELECT COUNT(*) FROM bookings").fetchone()[0] == 0


def test_activity_booking_rejects_unassigned_inventory(isolated_db):
    with pytest.raises(HTTPException) as exc:
        create_as_customer(booking_payload(item_id="activity_unassigned"))
    assert exc.value.status_code == 409
    with connect() as conn:
        assert conn.execute("SELECT COUNT(*) FROM bookings").fetchone()[0] == 0


def test_unassigned_stay_cannot_create_booking_quote(isolated_db):
    import asyncio
    from backend.app.api.endpoints.bookings import CreateBookingQuoteRequest, create_booking_quote

    payload = CreateBookingQuoteRequest(
        item_id="stay_unassigned_quote",
        category="STAY",
        date=TRAVEL_DATE,
        checkout_date=CHECKOUT,
        passenger_count=1,
    )
    with pytest.raises(HTTPException) as exc:
        asyncio.run(create_booking_quote(
            payload,
            current_user={"user_id": "customer_ownership_test", "role": "CUSTOMER"},
        ))
    assert exc.value.status_code == 409
    with connect() as conn:
        assert conn.execute(
            "SELECT COUNT(*) FROM booking_quotes WHERE item_id=?",
            ("stay_unassigned_quote",),
        ).fetchone()[0] == 0


def test_activity_booking_rejects_unpublished_inventory(isolated_db):
    with pytest.raises(HTTPException) as exc:
        create_as_customer(booking_payload(item_id="activity_draft"))
    assert exc.value.status_code == 404
    with connect() as conn:
        assert conn.execute("SELECT COUNT(*) FROM bookings").fetchone()[0] == 0


def test_membership_booking_uses_platform_owner_and_server_price(isolated_db):
    result = create_as_customer(
        booking_payload(
            category="MEMBERSHIP",
            item_id="plan_six_month",
            operator_id="operator_attacker",
            amount=1,
        )
    )

    assert result["status"] == "SUCCESS"
    assert result["amount_paid_inr"] == 4999
    with connect() as conn:
        row = conn.execute(
            "SELECT operator_id, amount_paid_inr, category FROM bookings WHERE id=?",
            (result["booking_id"],),
        ).fetchone()
    assert row["operator_id"] == "platform_roamingiq"
    assert row["amount_paid_inr"] == 4999
    assert row["category"] == "MEMBERSHIP"


def test_unknown_booking_category_is_rejected(isolated_db):
    with pytest.raises(HTTPException) as exc:
        create_as_customer(booking_payload(
            category="UNKNOWN",
            operator_id="operator_attacker",
            amount=1,
        ))
    assert exc.value.status_code == 422
    with connect() as conn:
        assert conn.execute("SELECT COUNT(*) FROM bookings").fetchone()[0] == 0


def test_unassigned_bus_cannot_create_booking_quote(isolated_db):
    import asyncio
    from backend.app.api.endpoints.bookings import CreateBookingQuoteRequest, create_booking_quote

    now = time.time()
    with connect() as conn:
        conn.execute(
            """
            INSERT INTO private_bus_routes (
                id, origin_city_id, destination_city_id, origin_name,
                destination_name, distance_km, est_duration, is_active,
                created_at, updated_at
            ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
            """,
            ("route_unassigned_quote", "loc_test_origin", "loc_test_destination",
             "Test Origin", "Test Destination", 100, "2h", 1, now, now),
        )
        conn.execute(
            """
            INSERT INTO private_bus_schedules (
                id, route_id, operator_id, operator_name, bus_type,
                departure_time, arrival_time, duration, min_fare_inr,
                max_fare_inr, typical_capacity, is_active, is_live_connected,
                live_available_seats, approval_status, updated_at, last_updated_iso
            ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
            """,
            ("bus_unassigned_quote", "route_unassigned_quote", "",
             "Unassigned Test Operator", "AC Sleeper", "08:00", "10:00", "2h",
             500, 700, "10 seats", 1, 1, 10, "APPROVED", now,
             "2026-12-20T00:00:00Z"),
        )

    payload = CreateBookingQuoteRequest(
        item_id="bus_unassigned_quote",
        category="BUS",
        date=TRAVEL_DATE,
        passenger_count=1,
        fare_inr=500,
    )
    with pytest.raises(HTTPException) as exc:
        asyncio.run(create_booking_quote(
            payload,
            current_user={"user_id": "customer_ownership_test", "role": "CUSTOMER"},
        ))
    assert exc.value.status_code == 409
    with connect() as conn:
        assert conn.execute(
            "SELECT COUNT(*) FROM booking_quotes WHERE item_id=?",
            ("bus_unassigned_quote",),
        ).fetchone()[0] == 0


def test_package_booking_uses_server_owner_and_discounted_price(isolated_db):
    result = create_as_customer(booking_payload(
        category="PACKAGE",
        item_id="package_owned",
        operator_id="",
        amount=1,
    ))
    assert result["status"] == "SUCCESS"
    assert result["amount_paid_inr"] == 1200
    with connect() as conn:
        row = conn.execute(
            "SELECT operator_id, amount_paid_inr, category FROM bookings WHERE id=?",
            (result["booking_id"],),
        ).fetchone()
    assert row["operator_id"] == "operator_packages"
    assert row["amount_paid_inr"] == 1200
    assert row["category"] == "PACKAGE"


def test_unassigned_package_cannot_be_booked(isolated_db):
    with pytest.raises(HTTPException) as exc:
        create_as_customer(booking_payload(
            category="PACKAGE",
            item_id="package_unassigned",
            operator_id="",
            amount=1,
        ))
    assert exc.value.status_code == 409
    with connect() as conn:
        assert conn.execute("SELECT COUNT(*) FROM bookings").fetchone()[0] == 0
        departure = conn.execute(
            "SELECT available_slots FROM package_departures WHERE id=?",
            ("departure_package_unassigned",),
        ).fetchone()
    assert departure["available_slots"] == 5


def test_roamingiq_official_package_uses_platform_owner(isolated_db):
    result = create_as_customer(booking_payload(
        category="PACKAGE",
        item_id="package_official",
        operator_id="",
        amount=1,
    ))
    assert result["status"] == "SUCCESS"
    with connect() as conn:
        row = conn.execute(
            "SELECT operator_id FROM bookings WHERE id=?",
            (result["booking_id"],),
        ).fetchone()
    assert row["operator_id"] == "platform_roamingiq"


def test_draft_package_cannot_be_booked(isolated_db):
    with pytest.raises(HTTPException) as exc:
        create_as_customer(booking_payload(
            category="PACKAGE",
            item_id="package_draft",
            operator_id="operator_packages",
            amount=1,
        ))
    assert exc.value.status_code == 404
    with connect() as conn:
        assert conn.execute("SELECT COUNT(*) FROM bookings").fetchone()[0] == 0
        departure = conn.execute(
            "SELECT available_slots FROM package_departures WHERE id=?",
            ("departure_package_draft",),
        ).fetchone()
    assert departure["available_slots"] == 5


def test_window_pricing_and_inventory_are_atomic(isolated_db):
    with connect() as conn:
        conn.execute("""INSERT INTO package_booking_windows
          (id, package_id,window_start_date,window_end_date,total_capacity,available_slots,status,updated_at)
          VALUES ('window','package_owned',?,?,2,2,'AVAILABLE',?)""",(TRAVEL_DATE,CHECKOUT,time.time()))
    body=booking_payload(category="PACKAGE",item_id="package_owned",amount=1)
    body.checkout_date=(calendar_date.fromisoformat(TRAVEL_DATE)+timedelta(days=1)).isoformat()
    body.passenger_count=2
    assert create_as_customer(body)["amount_paid_inr"]==1200
    with pytest.raises(HTTPException) as exc:
        create_as_customer(body)
    assert exc.value.status_code==409
    with connect() as conn:
        assert conn.execute("SELECT available_slots FROM package_booking_windows WHERE id='window'").fetchone()[0]==0


@pytest.mark.parametrize("plan,price", [("plan_daily",99), ("plan_monthly",999),
                                        ("plan_six_month",4999), ("plan_yearly",10999)])
def test_historical_plan_cannot_override_current_price(isolated_db, plan, price):
    with connect() as conn:
        conn.execute("""INSERT OR REPLACE INTO membership_plans
            (plan_id,title,price_inr,duration_days,credits,description,updated_at,catalog_version)
            VALUES (?, 'Historical', 5, 5, 0, '', ?, 1)""", (plan, time.time()))
    payload = booking_payload(category="MEMBERSHIP", item_id=plan, amount=1)
    if plan == "plan_daily":
        with connect() as conn:
            dest = conn.execute("SELECT id FROM destinations WHERE is_published=1 AND status='PUBLISHED' LIMIT 1").fetchone()
        assert dest
        payload.sub_item_id = dest["id"]
    response = create_as_customer(payload)
    assert response["amount_paid_inr"] == price


@pytest.mark.parametrize("start,end,pax,total", [
    ("2026-12-30","2027-01-04",1,4499),
    ("2026-12-31","2027-01-03",2,5398),
    ("2027-01-03","2027-01-04",1,900),
])
def test_goa_window(isolated_db, monkeypatch, start, end, pax, total):
    class TripDate(calendar_date):
        @classmethod
        def today(cls):
            return cls(2026, 12, 27)
    monkeypatch.setattr(bookings_module, "date_type", TripDate)
    with connect() as conn:
        conn.execute("""UPDATE packages SET price_inr=4499, discounted_price_inr=4499,
            duration_days=6,duration_nights=5,booking_deadline_days=3 WHERE id='package_owned'""")
        conn.execute("""INSERT INTO package_booking_windows
            (id,package_id,window_start_date,window_end_date,total_capacity,available_slots,status,updated_at)
            VALUES ('window','package_owned','2026-12-30','2027-01-04',20,20,'AVAILABLE',?)""", (time.time(),))
    body = booking_payload(category="PACKAGE",item_id="package_owned",amount=1,date=start)
    body.checkout_date = end
    body.passenger_count = pax
    assert create_as_customer(body)["amount_paid_inr"] == total
    with connect() as conn:
        assert conn.execute("SELECT available_slots FROM package_booking_windows WHERE id='window'").fetchone()[0] == 20-pax


@pytest.mark.parametrize("category,item", [("PACKAGE","package_owned"), ("ACTIVITY","activity_owned")])
def test_verified_ticket_access_and_refund(isolated_db, category, item):
    import asyncio
    from backend.app.api.endpoints.bookings import get_booking_invoice
    owner = {"role":"CUSTOMER","user_id":"customer_ownership_test"}
    bid = create_as_customer(booking_payload(category=category, item_id=item))["booking_id"]
    def read(user=owner):
        return asyncio.run(get_booking_invoice(bid, user))
    with pytest.raises(HTTPException):
        read()
    with connect() as c:
        c.execute("UPDATE bookings SET status='PAID', payment_mode='RAZORPAY',reference_number='pay_fixture' WHERE id=?", (bid,))
    assert "ticket" not in read()
    with connect() as c:
        c.execute("""INSERT INTO payment_orders(order_id,booking_id,user_id,gateway,amount_inr,amount_paise,
            currency,status,payment_id,mode,created_at,verified_at)
            VALUES('order_fixture',?,?,'RAZORPAY',1200,120000,'INR','CAPTURED','pay_fixture','TEST',?,?)""",
            (bid,owner["user_id"],time.time(),time.time()))
    assert read()["ticket"]["number"] == "RIQ-" + bid
    with pytest.raises(HTTPException) as denied:
        read(dict(owner,user_id="other"))
    assert denied.value.status_code == 403
    with connect() as c:
        c.execute("UPDATE bookings SET status='REFUNDED' WHERE id=?", (bid,))
    assert "ticket" not in read()


def test_enquiry_and_exact_activity_inventory(isolated_db):
    import json
    from backend.app.api.endpoints.activities import valid_session
    slot = TRAVEL_DATE + " 09:00-12:00"
    assert not valid_session(TRAVEL_DATE + " 12:00-09:00")
    assert not valid_session("09:00-12:00")
    with connect() as c:
        c.execute("UPDATE activities SET schedules_json=?, availability_type='ENQUIRY_ONLY' WHERE id='activity_owned'", (json.dumps([slot]),))
    req = booking_payload()
    req.sub_item_id = slot
    with pytest.raises(HTTPException) as exc:
        create_as_customer(req)
    assert exc.value.status_code == 409
    with connect() as c:
        c.execute("UPDATE activities SET availability_type='ADMIN_MANAGED' WHERE id='activity_owned'")
    with pytest.raises(HTTPException) as exc:
        create_as_customer(booking_payload())
    assert exc.value.status_code == 409
    create_as_customer(req)
    with pytest.raises(HTTPException) as exc:
        create_as_customer(req)
    assert exc.value.status_code == 409
    with connect() as c:
        row = c.execute("SELECT item_title,sub_item_id FROM bookings WHERE item_id='activity_owned'").fetchone()
        assert tuple(row) == ("Test Kayak", slot)
        assert c.execute("SELECT available_slots FROM activities WHERE id='activity_owned'").fetchone()[0] == 14


@pytest.mark.parametrize("end,total", [("2027-01-04",8998),("2027-01-03",6748)])
def test_four_night_offer_in_five_night_window(isolated_db, monkeypatch, end, total):
    class TripDate(calendar_date):
        @classmethod
        def today(cls):
            return cls(2026,12,28)
    monkeypatch.setattr(bookings_module, "date_type", TripDate)
    with connect() as c:
        c.execute("""UPDATE packages SET duration_nights=4,duration_days=5,price_inr=4499,
            discounted_price_inr=0,booking_deadline_days=3 WHERE id='package_owned'""")
        c.execute("""INSERT INTO package_booking_windows
            (id,package_id,window_start_date,window_end_date,total_capacity,available_slots,status,updated_at)
            VALUES ('window','package_owned','2026-12-30','2027-01-04',20,20,'AVAILABLE',?)""", (time.time(),))
    req = booking_payload(category="PACKAGE",item_id="package_owned",date="2026-12-31")
    req.checkout_date = end
    req.passenger_count = 2
    assert create_as_customer(req)["amount_paid_inr"] == total
    with pytest.raises(HTTPException) as exc:
        create_as_customer(req)
    assert exc.value.status_code == 409
    with connect() as c:
        assert c.execute("SELECT available_slots FROM package_booking_windows WHERE id='window'").fetchone()[0] == 18


def test_booking_filters_pages_and_privacy(isolated_db):
    from backend.app.api.endpoints.admin import booking_page, booking_history
    with connect() as c:
        for i in range(29):
            c.execute("""INSERT INTO bookings(id,user_id,operator_id,item_title,category,status,date,
                    reference_number,guest_name,created_at,amount_paid_inr)
                    VALUES (?, 'test','op','Kayak','ACTIVITY',?,?,'ref','Tester',1,?)""",
                      (f"page_{i}", "PAID" if i == 0 else "REQUESTED",TRAVEL_DATE,i))
    first = booking_page(q="kAyAK",travel=TRAVEL_DATE,status="PENDING")
    second = booking_page(q="Tester",status="PENDING",offset=25)
    assert first["more"] and not second["more"]
    assert len({r["id"] for r in first["bookings"]+second["bookings"]}) == 28
    assert "passenger_phone" not in first["bookings"][0]
    assert booking_page(status="CONFIRMED",q="ref")["bookings"][0]["id"] == "page_0"
    assert booking_page(q="%")["bookings"] == []
    assert booking_page(sort="amount",q="Kayak")["bookings"][0]["amount_paid_inr"] == 28
    assert booking_history("page_0") == {"payments":[],"events":[]}
    with pytest.raises(HTTPException):
        booking_page(sort="arbitrary")
