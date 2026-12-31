import time
import unittest
import tempfile
import os
import sys
from pathlib import Path

repo_root = Path(__file__).resolve().parent.parent.parent
if str(repo_root) not in sys.path:
    sys.path.insert(0, str(repo_root))

from backend.app.core.auth import create_jwt_token
from backend.app.core.config import settings
from backend.app.core.db import connect, init_db
from backend.app.main import health
from backend.app.api.endpoints.admin import (
    admin_monitoring_summary,
    admin_business_intelligence,
    list_system_alerts,
    resolve_system_alert,
    export_csv_report,
)


class TestRoamingIQ26(unittest.IsolatedAsyncioTestCase):
    def setUp(self):
        self._tmp_dir = tempfile.TemporaryDirectory()
        self._db_path = os.path.join(self._tmp_dir.name, "roamingiq_26_test.db")
        self._orig_db_path = settings.DATABASE_PATH
        self._orig_db_url = settings.DATABASE_URL
        self._orig_env = settings.ENVIRONMENT
        self._orig_jwt = settings.JWT_SECRET_KEY

        settings.DATABASE_PATH = self._db_path
        settings.DATABASE_URL = ""
        settings.ENVIRONMENT = "development"
        settings.JWT_SECRET_KEY = "test_26_jwt_secret_key"

        init_db(force_ddl=True, force_seed=True)
        now = time.time()

        with connect() as c:
            c.execute(
                """
                INSERT OR REPLACE INTO users (id, email, password_hash, salt, full_name, role, status, created_at)
                VALUES
                    ('usr_admin_26', 'admin26@roamingiq.test', 'h', 's', 'Admin 26', 'ADMIN', 'ACTIVE', ?),
                    ('usr_cust_26', 'cust26@roamingiq.test', 'h', 's', 'Customer 26', 'CUSTOMER', 'ACTIVE', ?)
                """,
                (now, now),
            )
            c.execute(
                """
                INSERT OR REPLACE INTO bookings (
                    id, user_id, operator_id, item_id, item_title, category,
                    amount_paid_inr, status, date, reference_number, guest_name,
                    payment_mode, created_at
                ) VALUES
                    ('BK_26_1', 'usr_cust_26', 'op_beachhouse', 'stay_goa_1', 'Goa Beach Resort', 'STAY', 6400, 'PAID', '2026-12-15', 'REF-26-1', 'Customer 26', 'GOOGLE_PAY_DIRECT_UPI', ?)
                """,
                (now,),
            )
            c.execute(
                """
                INSERT OR REPLACE INTO system_alerts (
                    id, category, severity, message, details_json, status, created_at
                ) VALUES
                    ('alt_1', 'PAYMENT_FAILURE', 'WARNING', 'Payment initiation failure spike detected', '{}', 'UNREAD', ?)
                """,
                (now,),
            )

        self.admin_auth = f"Bearer {create_jwt_token({'sub': 'usr_admin_26', 'user_id': 'usr_admin_26', 'email': 'admin26@roamingiq.test', 'role': 'ADMIN'})}"

    def tearDown(self):
        settings.DATABASE_PATH = self._orig_db_path
        settings.DATABASE_URL = self._orig_db_url
        settings.ENVIRONMENT = self._orig_env
        settings.JWT_SECRET_KEY = self._orig_jwt
        self._tmp_dir.cleanup()

    async def test_01_health_endpoints(self):
        h = await health()
        self.assertIn(h["status"], ["ok", "OPERATIONAL"])

    async def test_02_admin_monitoring_summary(self):
        summary = await admin_monitoring_summary()
        self.assertEqual(summary["status"], "SUCCESS")
        self.assertEqual(summary["service_status"], "OPERATIONAL")
        self.assertIn("metrics", summary)
        self.assertEqual(summary["metrics"]["total_bookings"], 1)

    async def test_monitoring_missing_alert_table_reports_degraded(self):
        # Isolated temporary SQLite fixture, never the production database.
        with connect() as c:
            c.execute("DROP TABLE system_alerts")
        summary = await admin_monitoring_summary()
        self.assertEqual(summary["status"], "SUCCESS")
        self.assertEqual(summary["service_status"], "DEGRADED")
        self.assertIsNone(summary["metrics"]["active_system_alerts"])
        self.assertFalse(summary["metrics"]["alerts_available"])
        self.assertEqual(summary["metrics"]["total_bookings"], 1)

    async def test_03_business_intelligence_analytics(self):
        analytics = await admin_business_intelligence(start_date=None, end_date=None)
        self.assertEqual(analytics["status"], "SUCCESS")
        # A status label by itself is not settlement evidence.
        self.assertEqual(analytics["revenue_analytics"]["total_verified_revenue_inr"], 0)
        with connect() as c:
            c.execute("""INSERT INTO financial_ledger(id,booking_id,transaction_id,payment_method,amount_inr,transaction_type,reference_id,initiated_by,confirmed_by,created_at)
                         VALUES ('l26','BK_26_1','tx26','PAYPUR',6400,'CREDIT','r26','user','system',?)""",(time.time(),))
        analytics = await admin_business_intelligence(start_date=None, end_date=None)
        self.assertEqual(analytics["revenue_analytics"]["total_verified_revenue_inr"], 6400)
        self.assertEqual(analytics["booking_analytics"]["total_bookings"], 1)
        self.assertEqual(analytics["customer_analytics"]["total_registered_customers"], 1)

    async def test_operator_reports_require_verified_money(self):
        from backend.app.api.endpoints.operators import get_operator_reports,get_operator_settlements
        actor={"operator_id":"op_beachhouse","role":"OPERATOR"}
        with connect() as c:
            c.execute("UPDATE bookings SET status='ACCEPTED' WHERE id='BK_26_1'")
        self.assertEqual((await get_operator_reports(actor))["gross_revenue_inr"],0)
        self.assertEqual((await get_operator_settlements(actor))["net_payable_inr"],0)
        with connect() as c:
            c.execute("UPDATE bookings SET status='CONFIRMED' WHERE id='BK_26_1'")
            for key,kind,amount in [('test_credit','CREDIT',6400),('test_refund','DEBIT',400)]:
                c.execute("""INSERT INTO financial_ledger(id,booking_id,transaction_id,payment_method,amount_inr,transaction_type,reference_id,created_at)
                             VALUES (?,'BK_26_1',?,'PAYPUR',?,?,?,?)""",(key,key,amount,kind,key,time.time()))
        self.assertEqual((await get_operator_reports(actor))["gross_revenue_inr"],6400)
        estimate=await get_operator_settlements(actor)
        self.assertEqual(estimate["total_gross_volume_inr"],6000)
        self.assertEqual(estimate["settlement_status"],"UNVERIFIED")
        self.assertEqual((await get_operator_settlements({"operator_id":"different"}))["net_payable_inr"],0)

    async def test_04_system_alerts_lifecycle(self):
        alerts = await list_system_alerts(status="UNREAD")
        self.assertEqual(len(alerts["alerts"]), 1)
        alt_id = alerts["alerts"][0]["id"]

        resolved = await resolve_system_alert(alt_id, admin_auth={"user_id": "usr_admin_26", "role": "ADMIN"})
        self.assertEqual(resolved["alert"]["status"], "RESOLVED")

    async def test_05_csv_report_export_with_sanitization(self):
        resp = await export_csv_report(report_type="bookings", start_date=None, end_date=None)
        self.assertEqual(resp.status_code, 200)
        content = resp.body.decode("utf-8")
        self.assertIn("Booking ID", content)
        self.assertIn("BK_26_1", content)


if __name__ == "__main__":
    unittest.main()
