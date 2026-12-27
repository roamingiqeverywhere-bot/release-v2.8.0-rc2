import unittest
import sqlite3
from unittest.mock import patch
from app.core.admin_permissions import assert_admin_actor_permission

from app.core.admin_rbac import has_admin_permission, permissions_for_role


class AdminDefaultOperationalPermissionsTests(unittest.TestCase):
    def granted(self, permission):
        # Exercise actual active-grant authorization, including revocation.
        with sqlite3.connect(":memory:") as db, patch("app.core.db.connect", return_value=db), patch("app.core.admin_permissions.log_security_event"):
            db.row_factory = sqlite3.Row
            db.executescript("""
                CREATE TABLE users(id TEXT, role TEXT, status TEXT);
                INSERT INTO users VALUES ('staff','ADMIN','ACTIVE');
                CREATE TABLE admin_permission_grants(staff_user_id TEXT, permission_key TEXT, is_active INT);
            """)
            db.execute("INSERT INTO admin_permission_grants VALUES ('staff',?,1)", (permission,))
            actor = {"role":"ADMIN","sub":"staff"}
            result = assert_admin_actor_permission(actor, permission)
            db.execute("UPDATE admin_permission_grants SET is_active=0")
            from app.core.admin_permissions import HTTPException
            with self.assertRaises(HTTPException) as rejected:
                assert_admin_actor_permission(actor, permission)
            self.assertEqual(rejected.exception.status_code, 403)
            return result

    def test_normal_admin_can_open_core_admin_dashboard(self):
        self.assertTrue(self.granted("admin.dashboard.read"))
        self.assertTrue(self.granted("bookings.read"))
        self.assertTrue(self.granted("reports.financial.read"))

    def test_normal_admin_can_manage_customer_and_catalog_workflows(self):
        for permission in (
            "users.read",
            "users.manage",
            "catalog.read",
            "catalog.manage",
            "media.manage",
            "support.read",
            "support.manage",
            "memberships.manage",
            "staff.accounts.read",
            "staff.accounts.manage",
            "payments.read",
            "payments.reconcile",
            "payments.manage",
            "system.settings.manage",
        ):
            with self.subTest(permission=permission):
                self.assertTrue(self.granted(permission))

    def test_normal_admin_does_not_receive_superadmin_wildcard(self):
        self.assertNotIn("*", permissions_for_role("ADMIN"))
        self.assertTrue(self.granted("staff.accounts.manage"))
        self.assertFalse(has_admin_permission("ADMIN", "superadmin.manage"))

    def test_superadmin_and_non_admin_roles_keep_their_boundaries(self):
        self.assertTrue(has_admin_permission("SUPERADMIN", "staff.accounts.manage"))
        self.assertFalse(has_admin_permission("OPERATOR", "bookings.read"))
        self.assertFalse(has_admin_permission("UNKNOWN", "bookings.read"))


if __name__ == "__main__":
    unittest.main()
