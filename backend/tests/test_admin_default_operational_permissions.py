import unittest

from app.core.admin_rbac import has_admin_permission, permissions_for_role


class AdminDefaultOperationalPermissionsTests(unittest.TestCase):
    def test_normal_admin_can_open_core_admin_dashboard(self):
        self.assertTrue(has_admin_permission("ADMIN", "admin.dashboard.read"))
        self.assertTrue(has_admin_permission("ADMIN", "bookings.read"))
        self.assertTrue(has_admin_permission("ADMIN", "reports.financial.read"))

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
                self.assertTrue(has_admin_permission("ADMIN", permission))

    def test_normal_admin_does_not_receive_superadmin_wildcard(self):
        self.assertNotIn("*", permissions_for_role("ADMIN"))
        self.assertTrue(has_admin_permission("ADMIN", "staff.accounts.manage"))
        self.assertFalse(has_admin_permission("ADMIN", "superadmin.manage"))

    def test_superadmin_and_non_admin_roles_keep_their_boundaries(self):
        self.assertTrue(has_admin_permission("SUPERADMIN", "staff.accounts.manage"))
        self.assertFalse(has_admin_permission("OPERATOR", "bookings.read"))
        self.assertFalse(has_admin_permission("UNKNOWN", "bookings.read"))


if __name__ == "__main__":
    unittest.main()
