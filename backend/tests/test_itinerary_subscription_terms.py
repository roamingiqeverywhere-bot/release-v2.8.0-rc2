import unittest

from app.api.endpoints.payments import MEMBERSHIP_PLANS, _membership_expiry_timestamp


class ItinerarySubscriptionTermsTests(unittest.TestCase):
    def test_customer_subscription_catalog_matches_requested_prices_and_terms(self):
        expected = {
            "plan_daily": (99, 1),
            "plan_monthly": (999, 30),
            "plan_six_month": (4999, 180),
            "plan_yearly": (10999, 365),
        }
        self.assertEqual(set(MEMBERSHIP_PLANS), set(expected))
        for plan_id, (price, duration_days) in expected.items():
            with self.subTest(plan_id=plan_id):
                self.assertEqual(MEMBERSHIP_PLANS[plan_id]["price_inr"], price)
                self.assertEqual(MEMBERSHIP_PLANS[plan_id]["duration_days"], duration_days)
                self.assertEqual(MEMBERSHIP_PLANS[plan_id]["credits"], 0)

    def test_active_subscription_is_extended_from_existing_expiry(self):
        now = 1_000.0
        existing_expiry = 10_000.0
        self.assertEqual(
            _membership_expiry_timestamp("ACTIVE", existing_expiry, 30, now),
            existing_expiry + 30 * 86400,
        )

    def test_expired_or_cancelled_subscription_starts_from_now(self):
        now = 1_000.0
        expected = now + 30 * 86400
        self.assertEqual(_membership_expiry_timestamp("ACTIVE", 900, 30, now), expected)
        self.assertEqual(_membership_expiry_timestamp("CANCELLED", 10_000, 30, now), expected)


if __name__ == "__main__":
    unittest.main()
