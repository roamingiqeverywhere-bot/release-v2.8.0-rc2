"""Tests for flexible package date-window validation."""
import unittest
from datetime import date

from backend.app.api.endpoints.bookings import validate_package_booking_window
from backend.app.core.auth import HTTPException


class PackageBookingWindowValidationTests(unittest.TestCase):
    def setUp(self):
        self.window = {
            "window_start_date": "2027-01-01",
            "window_end_date": "2027-01-10",
            "status": "AVAILABLE",
        }

    def test_accepts_valid_range_with_exact_package_duration(self):
        start, end = validate_package_booking_window(
            "2027-01-03", "2027-01-05", 2, 3, self.window,
            today=date(2026, 12, 24),
        )
        self.assertEqual(start, date(2027, 1, 3))
        self.assertEqual(end, date(2027, 1, 5))

    def test_rejects_start_before_admin_window(self):
        with self.assertRaises(HTTPException):
            validate_package_booking_window(
                "2026-12-31", "2027-01-02", 2, 0, self.window,
                today=date(2026, 12, 24),
            )

    def test_rejects_checkout_after_admin_window(self):
        with self.assertRaises(HTTPException):
            validate_package_booking_window(
                "2027-01-09", "2027-01-11", 2, 0, self.window,
                today=date(2026, 12, 24),
            )

    def test_rejects_wrong_duration(self):
        with self.assertRaises(HTTPException):
            validate_package_booking_window(
                "2027-01-03", "2027-01-06", 2, 0, self.window,
                today=date(2026, 12, 24),
            )

    def test_rejects_reversed_dates(self):
        with self.assertRaises(HTTPException):
            validate_package_booking_window(
                "2027-01-05", "2027-01-03", 2, 0, self.window,
                today=date(2026, 12, 24),
            )

    def test_rejects_past_start(self):
        with self.assertRaises(HTTPException):
            validate_package_booking_window(
                "2026-12-20", "2026-12-22", 2, 0,
                {"window_start_date": "2026-12-01", "window_end_date": "2027-01-10"},
                today=date(2026, 12, 24),
            )

    def test_enforces_booking_deadline(self):
        with self.assertRaises(HTTPException):
            validate_package_booking_window(
                "2027-01-02", "2027-01-04", 2, 3, self.window,
                today=date(2027, 1, 1),
            )


if __name__ == "__main__":
    unittest.main()
