"""Regression tests for unpublished package visibility."""
import asyncio
import unittest
from unittest.mock import AsyncMock, patch

from backend.app.api.endpoints import packages
from backend.app.core.auth import HTTPException


class PackageDraftVisibilityTests(unittest.TestCase):
    def test_include_all_status_requires_admin_before_database_access(self):
        denied = HTTPException(status_code=403, detail="Admin permission required")

        with patch.object(packages, "require_admin_key", new=AsyncMock(side_effect=denied)) as admin_check, \
             patch.object(packages, "connect") as database_connect:
            with self.assertRaises(HTTPException):
                asyncio.run(
                    packages.list_packages(
                        include_all_status=True,
                        authorization=None,
                        x_admin_key=None,
                    )
                )

            admin_check.assert_awaited_once_with(authorization=None, x_admin_key=None)
            database_connect.assert_not_called()


    def test_package_departures_are_loaded_in_one_batch_for_admin_list(self):
        class Cursor:
            def __init__(self, rows):
                self.rows = rows

            def fetchone(self):
                return self.rows[0] if self.rows else None

            def fetchall(self):
                return self.rows

        class Connection:
            def __init__(self):
                self.calls = []

            def __enter__(self):
                return self

            def __exit__(self, *args):
                return False

            def execute(self, sql, params=()):
                self.calls.append((sql, params))
                if "FROM packages WHERE" in sql:
                    return Cursor([package_row("pkg_a"), package_row("pkg_b")])
                if "FROM package_booking_windows WHERE package_id IN" in sql:
                    return Cursor([])
                if "FROM package_departures WHERE package_id IN" in sql:
                    return Cursor([
                        {"package_id": "pkg_a", "id": "dep_a", "departure_date": "2027-01-10", "available_slots": 5, "total_capacity": 10, "status": "AVAILABLE"},
                        {"package_id": "pkg_b", "id": "dep_b", "departure_date": "2027-02-10", "available_slots": 0, "total_capacity": 10, "status": "FULL"},
                    ])
                raise AssertionError(f"Unexpected query: {sql}")

        def package_row(package_id):
            return {
                "id": package_id, "title": package_id, "destination": "India",
                "category": "Adventure", "description": "Test package",
                "highlights_json": "[]", "cover_image_url": "", "gallery_json": "[]",
                "price_inr": 1000, "discounted_price_inr": 0, "duration_days": 2,
                "duration_nights": 1, "inclusions_json": "[]", "exclusions_json": "[]",
                "terms_json": "[]", "cancellation_policy": "", "itinerary_json": "[]",
                "min_group_size": 1, "max_group_size": 10, "booked_count": 0,
                "is_featured": 0, "is_trending": 0, "is_recommended": 0,
                "status": "DRAFT", "booking_deadline_days": 3,
                "created_at": 1, "updated_at": 1,
            }

        connection = Connection()
        with (
            patch.object(packages, "require_admin_key", new=AsyncMock()),
            patch.object(packages, "connect", return_value=connection),
        ):
            result = asyncio.run(packages.list_packages(include_all_status=True, limit=200))

        self.assertEqual(len(result["packages"]), 2)
        self.assertEqual(result["packages"][0]["departures"][0]["departure_date"], "2027-01-10")
        self.assertTrue(result["packages"][0]["booking_enabled"])
        self.assertFalse(result["packages"][1]["booking_enabled"])
        self.assertEqual(len(connection.calls), 3)
        self.assertIn("package_id IN", connection.calls[1][0])
        self.assertIn("package_booking_windows", connection.calls[2][0])


if __name__ == "__main__":
    unittest.main()
