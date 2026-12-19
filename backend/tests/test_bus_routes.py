import os
import tempfile
import unittest
from fastapi import HTTPException
from unittest.mock import patch
from backend.app.core.config import settings
from backend.app.services.bus_route_service import bus_route_service, normalize_city_identifier
from backend.app.core.db import connect
from backend.app.api.endpoints.bus_routes import (
    BusScheduleUpsertRequest,
    list_all_bus_schedules,
    upsert_bus_schedule,
    delete_bus_schedule,
)

_temp_dir = None
_orig_db_path = settings.DATABASE_PATH

def setUpModule():
    global _temp_dir
    _temp_dir = tempfile.TemporaryDirectory()
    settings.DATABASE_PATH = os.path.join(_temp_dir.name, "bus_test.db")
    bus_route_service.ensure_tables()
    bus_route_service.seed_private_bus_database()

def tearDownModule():
    global _temp_dir
    settings.DATABASE_PATH = _orig_db_path
    if _temp_dir:
        _temp_dir.cleanup()

class TestPrivateBusRoutes(unittest.IsolatedAsyncioTestCase):
    def setUp(self):
        bus_route_service.seed_private_bus_database()

    def test_legacy_schema_without_approval_status_fails_closed(self):
        original_path = settings.DATABASE_PATH
        with tempfile.TemporaryDirectory() as legacy_dir:
            settings.DATABASE_PATH = os.path.join(legacy_dir, "legacy_bus.db")
            try:
                with connect() as c:
                    c.execute("CREATE TABLE private_bus_schedules (id TEXT PRIMARY KEY)")
                # A legacy schema must not trigger an SQL error or expose
                # schedules without the approval gate.
                self.assertEqual(
                    bus_route_service.search_private_buses("Beed", "Pune"),
                    [],
                )
            finally:
                settings.DATABASE_PATH = original_path

    def test_city_normalization(self):
        # Test alias normalization for Chhatrapati Sambhajinagar / Aurangabad
        norm_aur = normalize_city_identifier("Aurangabad")
        norm_sam = normalize_city_identifier("Sambhajinagar")
        norm_chh = normalize_city_identifier("Chhatrapati Sambhajinagar")
        self.assertIsNotNone(norm_aur)
        self.assertIsNotNone(norm_sam)
        self.assertEqual(norm_aur[0], "loc_sambhajinagar")
        self.assertEqual(norm_sam[0], "loc_sambhajinagar")
        self.assertEqual(norm_chh[0], "loc_sambhajinagar")

        # Test Beed aliases
        norm_beed = normalize_city_identifier("Beed")
        norm_bid = normalize_city_identifier("Bid")
        self.assertEqual(norm_beed[0], "loc_beed")
        self.assertEqual(norm_bid[0], "loc_beed")

    def test_target_1_beed_to_pune(self):
        results = bus_route_service.search_private_buses("Beed", "Pune")
        self.assertGreaterEqual(len(results), 5)
        operators = [b["operator_name"] for b in results]
        self.assertIn("Sangitam Travels", operators)
        self.assertIn("Yuvraaj Luxury Bus", operators)
        self.assertIn("Sapna Travels", operators)
        self.assertIn("Azeem Tours & Travels", operators)
        self.assertIn("India Travels", operators)
        # Check fare range
        sangitam = next(b for b in results if b["operator_name"] == "Sangitam Travels")
        self.assertEqual(sangitam["min_fare_inr"], 649)
        self.assertEqual(sangitam["max_fare_inr"], 750)
        self.assertEqual(sangitam["typical_capacity"], "21 seats")

    def test_target_2_beed_to_mumbai(self):
        results = bus_route_service.search_private_buses("Beed", "Mumbai")
        self.assertGreaterEqual(len(results), 4)
        operators = [b["operator_name"] for b in results]
        self.assertIn("RS Yadav Smart Bus", operators)
        self.assertIn("Sahara Gold Travels", operators)
        self.assertIn("Maharaja Tours & Travels", operators)
        self.assertIn("Sapna Travels", operators)

    def test_target_3_beed_to_nashik(self):
        results = bus_route_service.search_private_buses("Beed", "Nashik")
        self.assertGreaterEqual(len(results), 3)
        operators = [b["operator_name"] for b in results]
        self.assertIn("Nisarg Travels", operators)
        self.assertIn("S.R. Travels", operators)
        self.assertIn("Humsafar Travels", operators)

    def test_target_4_beed_to_kolhapur(self):
        results = bus_route_service.search_private_buses("Beed", "Kolhapur")
        self.assertGreaterEqual(len(results), 3)
        operators = [b["operator_name"] for b in results]
        self.assertIn("Classic Bus & Transport", operators)
        self.assertIn("Sangitam Travels", operators)
        self.assertIn("Golden Tours & Travels", operators)

    def test_target_5_pune_to_goa(self):
        results = bus_route_service.search_private_buses("Pune", "Goa")
        self.assertGreaterEqual(len(results), 5)
        operators = [b["operator_name"] for b in results]
        self.assertIn("IntrCity SmartBus", operators)
        self.assertIn("Purple Bus", operators)
        self.assertIn("Kaveri Travels", operators)
        self.assertIn("Falcon Travels", operators)
        self.assertTrue(any("VRL" in op for op in operators))

    def test_target_6_pune_to_mumbai(self):
        results = bus_route_service.search_private_buses("Pune", "Mumbai")
        self.assertGreaterEqual(len(results), 5)
        operators = [b["operator_name"] for b in results]
        self.assertIn("Purple Bus", operators)
        self.assertIn("IntrCity SmartBus", operators)
        self.assertIn("Neeta Tours & Travels", operators)
        self.assertTrue(any("Cityflo" in op for op in operators))
        self.assertTrue(any("VRL" in op for op in operators))
        # Check fare range starting at 189
        lowest = min(b["min_fare_inr"] for b in results)
        self.assertEqual(lowest, 189)

    def test_target_7_pune_to_nagpur(self):
        results = bus_route_service.search_private_buses("Pune", "Nagpur")
        self.assertGreaterEqual(len(results), 4)
        operators = [b["operator_name"] for b in results]
        self.assertIn("Prasanna Purple", operators)
        self.assertIn("Kaveri Travels", operators)
        self.assertIn("Shatabdi Travels", operators)
        self.assertIn("Mahalaxmi Travels", operators)

    def test_target_8_pune_to_hyderabad(self):
        results = bus_route_service.search_private_buses("Pune", "Hyderabad")
        self.assertGreaterEqual(len(results), 4)
        operators = [b["operator_name"] for b in results]
        self.assertIn("IntrCity SmartBus", operators)
        self.assertIn("Orange Travels", operators)
        self.assertIn("Kaveri Travels", operators)
        self.assertTrue(any("SRS" in op for op in operators))

    def test_target_9_pune_to_ahmedabad(self):
        results = bus_route_service.search_private_buses("Pune", "Ahmedabad")
        self.assertGreaterEqual(len(results), 4)
        operators = [b["operator_name"] for b in results]
        self.assertIn("Prasanna Purple", operators)
        self.assertIn("IntrCity SmartBus", operators)
        self.assertIn("Kaveri Travels", operators)
        self.assertTrue(any("Shrinath" in op for op in operators))

    def test_target_10_unsupported_route_and_no_fabricated_reverse(self):
        # Beed to Goa does not exist in dataset
        results = bus_route_service.search_private_buses("Beed", "Goa")
        self.assertEqual(len(results), 0, "Unsupported route must return empty list, not mock data")

        # Pune to Beed: Dataset only has Beed -> Pune, Pune -> Beed does not exist
        # Direction matters: reverse route must NOT be fabricated!
        reverse_results = bus_route_service.search_private_buses("Pune", "Beed")
        self.assertEqual(len(reverse_results), 0, "Reverse route must not be automatically assumed")

    def test_no_msrtc_buses(self):
        summary = bus_route_service.get_all_routes_summary()
        for r in summary:
            schedules = bus_route_service.get_schedules_for_route(r["id"])
            for s in schedules:
                self.assertNotIn("MSRTC", s["operator_name"].upper())
                self.assertNotIn("ST BUS", s["operator_name"].upper())
                self.assertNotIn("SHIVSHAHI", s["operator_name"].upper())

    def test_route_summary_and_operator_counts(self):
        summary = bus_route_service.get_all_routes_summary()
        self.assertGreaterEqual(len(summary), 22) # 9 from Beed + 13 from Pune = 22 routes
        beed_pune = next(r for r in summary if r["origin_city_id"] == "loc_beed" and r["destination_city_id"] == "loc_pune")
        self.assertEqual(beed_pune["operator_count"], 5)
        pune_mumbai = next(r for r in summary if r["origin_city_id"] == "loc_pune" and r["destination_city_id"] == "loc_mumbai")
        self.assertEqual(pune_mumbai["operator_count"], 5)


class TestBusInventoryTruth(unittest.IsolatedAsyncioTestCase):
    async def test_missing_live_inventory_is_not_estimated(self):
        with connect() as c:
            row = c.execute(
                "SELECT id, live_available_seats, is_live_connected FROM private_bus_schedules LIMIT 1"
            ).fetchone()
            schedule_id = row["id"]
            original_live_seats = row["live_available_seats"]
            original_live_connected = row["is_live_connected"]
            c.execute(
                "UPDATE private_bus_schedules SET live_available_seats=NULL, is_live_connected=0 WHERE id=?",
                (schedule_id,),
            )

        try:
            response = await list_all_bus_schedules()
            schedule = next(item for item in response["buses"] if item["id"] == schedule_id)
            self.assertIsNone(schedule["available_seats"])
            self.assertEqual(schedule["availability_status"], "UNAVAILABLE")
        finally:
            # Do not leak the temporary inventory state into later seeded tests.
            with connect() as c:
                c.execute(
                    "UPDATE private_bus_schedules SET live_available_seats=?, is_live_connected=? WHERE id=?",
                    (original_live_seats, original_live_connected, schedule_id),
                )

    async def test_schedule_metadata_edit_preserves_live_inventory(self):
        with connect() as c:
            row = c.execute(
                """SELECT s.*, r.origin_name AS test_origin, r.destination_name AS test_destination
                   FROM private_bus_schedules s
                   JOIN private_bus_routes r ON r.id=s.route_id
                   LIMIT 1"""
            ).fetchone()
            original = dict(row)
            schedule_id = row["id"]
            c.execute(
                "UPDATE private_bus_schedules SET live_available_seats=7, is_live_connected=1 WHERE id=?",
                (schedule_id,),
            )

        request = BusScheduleUpsertRequest(
            id=schedule_id,
            operator_id=row["operator_id"],
            operator_name=row["operator_name"],
            origin=row["test_origin"],
            destination=row["test_destination"],
            bus_type=row["bus_type"],
            departure_time=row["departure_time"],
            arrival_time=row["arrival_time"],
            duration=row["duration"],
            price_inr=int(row["min_fare_inr"]),
            total_seats=30,
            is_active=True,
        )
        try:
            await upsert_bus_schedule(
                request,
                current_user={"role": "ADMIN", "operator_id": "admin", "sub": "admin"},
            )

            with connect() as c:
                updated = c.execute(
                    "SELECT live_available_seats, is_live_connected FROM private_bus_schedules WHERE id=?",
                    (schedule_id,),
                ).fetchone()
            self.assertEqual(updated["live_available_seats"], 7)
            self.assertEqual(updated["is_live_connected"], 1)
        finally:
            # This test edits a seeded schedule. Restore the complete fixture so
            # later route/fare tests cannot observe the test's temporary changes.
            restore_columns = (
                "operator_id", "operator_name", "bus_type", "vehicle_type",
                "departure_time", "arrival_time", "duration", "min_fare_inr",
                "max_fare_inr", "typical_capacity", "data_source",
                "verification_status", "approval_status", "is_active",
                "is_live_connected", "live_available_seats", "booking_mode",
                "updated_at", "last_updated_iso",
            )
            assignments = ", ".join(f"{column}=?" for column in restore_columns)
            values = [original[column] for column in restore_columns]
            with connect() as c:
                c.execute(
                    f"UPDATE private_bus_schedules SET {assignments} WHERE id=?",
                    (*values, schedule_id),
                )

    async def test_schedule_upsert_supports_legacy_schema_without_vehicle_type(self):
        original_path = settings.DATABASE_PATH
        with tempfile.TemporaryDirectory() as legacy_dir:
            settings.DATABASE_PATH = os.path.join(legacy_dir, "legacy_bus.db")
            try:
                bus_route_service.ensure_tables()
                with connect() as c:
                    c.execute("ALTER TABLE private_bus_schedules DROP COLUMN vehicle_type")

                request = BusScheduleUpsertRequest(
                    operator_id="operator_legacy",
                    operator_name="Legacy Bus Operator",
                    origin="Pune",
                    destination="Goa",
                    bus_type="AC Sleeper",
                    departure_time="09:00 PM",
                    arrival_time="07:00 AM",
                    duration="10h",
                    price_inr=900,
                    total_seats=36,
                    is_active=True,
                )
                with patch("backend.app.api.endpoints.bus_routes.log_security_event"):
                    result = await upsert_bus_schedule(
                        request,
                        current_user={"role": "ADMIN", "operator_id": "admin", "sub": "admin"},
                    )

                self.assertEqual(result["status"], "success")
                with connect() as c:
                    saved = c.execute(
                        "SELECT bus_type, approval_status FROM private_bus_schedules WHERE id=?",
                        (result["schedule"]["id"],),
                    ).fetchone()
                    columns = {
                        row["name"] for row in c.execute(
                            "PRAGMA table_info(private_bus_schedules)"
                        ).fetchall()
                    }
                self.assertEqual(saved["bus_type"], "AC Sleeper")
                self.assertEqual(saved["approval_status"], "APPROVED")
                self.assertNotIn("vehicle_type", columns)
            finally:
                settings.DATABASE_PATH = original_path

    async def test_bus_schedule_writes_require_explicit_operator_identity(self):
        request = BusScheduleUpsertRequest(
            operator_name="Unassigned Operator",
            origin="Pune",
            destination="Goa",
            bus_type="AC Sleeper",
        )
        with self.assertRaises(HTTPException) as operator_error:
            await upsert_bus_schedule(
                request,
                current_user={
                    "role": "OPERATOR",
                    "sub": "operator-from-jwt-subject",
                    "operator_type": "BUS_PROVIDER",
                },
            )
        self.assertEqual(operator_error.exception.status_code, 403)

        with self.assertRaises(HTTPException) as admin_error:
            await upsert_bus_schedule(
                request,
                current_user={"role": "ADMIN", "sub": "admin"},
            )
        self.assertEqual(admin_error.exception.status_code, 422)

    async def test_bus_schedule_delete_does_not_use_jwt_subject_as_operator_identity(self):
        with connect() as c:
            row = c.execute("SELECT id, operator_id FROM private_bus_schedules LIMIT 1").fetchone()
            schedule_id = row["id"]
        with self.assertRaises(HTTPException) as error:
            await delete_bus_schedule(
                schedule_id,
                current_user={
                    "role": "OPERATOR",
                    "sub": row["operator_id"],
                    "operator_type": "BUS_PROVIDER",
                },
            )
        self.assertEqual(error.exception.status_code, 403)
        with connect() as c:
            still_exists = c.execute(
                "SELECT id FROM private_bus_schedules WHERE id=?",
                (schedule_id,),
            ).fetchone()
        self.assertIsNotNone(still_exists)

if __name__ == '__main__':
    unittest.main()
