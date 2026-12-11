import asyncio

import pytest

from backend.app.api.endpoints.bookings import CreateBookingRequest, create_booking
from backend.app.api.endpoints.operators import StayUpsertRequest, create_or_upsert_stay
from backend.app.core.auth import HTTPException
from backend.app.core.config import settings
from backend.app.core.db import connect, init_db


@pytest.fixture
def isolated_db(tmp_path, monkeypatch):
    db_path = tmp_path / "operator-ownership.db"
    monkeypatch.setattr(settings, "DATABASE_PATH", str(db_path))
    monkeypatch.setattr(settings, "ENVIRONMENT", "preview")
    init_db()
    with connect() as conn:
        conn.execute("DELETE FROM bookings")
        conn.execute("DELETE FROM stays")
        conn.execute(
            """
            INSERT INTO stays (
                id, operator_id, name, category, location, destination,
                price_per_night_inr, image_url, status, created_at, updated_at
            ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
            """,
            ("stay_owned_a", "operator_a", "Test Stay", "Resort", "Goa", "Goa",
             1500, "https://example.com/stay.jpg", "PUBLISHED", 1, 1),
        )
        conn.execute(
            """
            INSERT INTO stays (
                id, operator_id, name, category, location, destination,
                price_per_night_inr, image_url, status, created_at, updated_at
            ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
            """,
            ("stay_unassigned", "", "Unassigned Stay", "Resort", "Goa", "Goa",
             1500, "https://example.com/stay2.jpg", "PUBLISHED", 1, 1),
        )
    return db_path


def booking_payload(item_id="stay_owned_a", operator_id="operator_b"):
    return CreateBookingRequest(
        item_id=item_id,
        item_title="Client supplied title",
        category="STAY",
        amount_paid_inr=1500,
        operator_id=operator_id,
        date="2026-12-20",
        guest_name="Test Guest",
    )


def test_booking_owner_is_derived_from_inventory_not_client(isolated_db):
    result = asyncio.run(create_booking(
        booking_payload(operator_id="operator_a"),
        current_user={"user_id": "customer_1", "role": "CUSTOMER"},
    ))
    assert result["status"] == "SUCCESS"
    with connect() as conn:
        row = conn.execute(
            "SELECT operator_id FROM bookings WHERE id=?",
            (result["booking_id"],),
        ).fetchone()
    assert row["operator_id"] == "operator_a"


def test_booking_rejects_client_operator_mismatch(isolated_db):
    with pytest.raises(HTTPException) as exc:
        asyncio.run(create_booking(
            booking_payload(operator_id="operator_b"),
            current_user={"user_id": "customer_1", "role": "CUSTOMER"},
        ))
    assert exc.value.status_code == 409
    with connect() as conn:
        assert conn.execute("SELECT COUNT(*) FROM bookings").fetchone()[0] == 0


def test_booking_rejects_inventory_without_operator_owner(isolated_db):
    with pytest.raises(HTTPException) as exc:
        asyncio.run(create_booking(
            booking_payload(item_id="stay_unassigned", operator_id=""),
            current_user={"user_id": "customer_1", "role": "CUSTOMER"},
        ))
    assert exc.value.status_code == 409
    with connect() as conn:
        assert conn.execute("SELECT COUNT(*) FROM bookings").fetchone()[0] == 0


def test_operator_cannot_create_stay_without_session_operator_id(isolated_db):
    payload = StayUpsertRequest(
        name="Attempted Stay",
        location="Goa",
        destination="Goa",
        price_per_night_inr=1500,
        operator_id="operator_a",
    )
    with pytest.raises(HTTPException) as exc:
        asyncio.run(create_or_upsert_stay(
            payload,
            current_user={"role": "OPERATOR", "sub": "operator_a"},
        ))
    assert exc.value.status_code == 403
    with connect() as conn:
        assert conn.execute(
            "SELECT COUNT(*) FROM stays WHERE id NOT IN ('stay_owned_a', 'stay_unassigned')"
        ).fetchone()[0] == 0

def test_membership_booking_uses_platform_owner_and_server_price(isolated_db):
    payload = CreateBookingRequest(
        item_id="plan_lifetime",
        item_title="Client supplied membership title",
        category="MEMBERSHIP",
        amount_paid_inr=1,
        operator_id="op_packages",
        date="2026-12-30",
        guest_name="Test Guest",
    )
    result = asyncio.run(create_booking(
        payload,
        current_user={"user_id": "customer_1", "role": "CUSTOMER"},
    ))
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

