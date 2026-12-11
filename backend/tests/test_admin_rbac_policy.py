from app.core.admin_rbac import (
    KNOWN_STAFF_ROLES,
    has_admin_permission,
    permissions_for_role,
)


def test_superadmin_has_wildcard_permission():
    assert has_admin_permission("SUPERADMIN", "any.future.permission")
    assert permissions_for_role("SUPERADMIN") == ["*"]


def test_finance_role_is_limited_to_financial_workflows():
    assert has_admin_permission("FINANCE", "payments.read")
    assert has_admin_permission("FINANCE", "refunds.manage")
    assert not has_admin_permission("FINANCE", "users.manage")
    assert not has_admin_permission("FINANCE", "catalog.manage")


def test_content_manager_cannot_access_financial_workflows():
    assert has_admin_permission("CONTENT_MANAGER", "catalog.manage")
    assert has_admin_permission("CONTENT_MANAGER", "community.moderate")
    assert not has_admin_permission("CONTENT_MANAGER", "payments.read")


def test_operator_has_no_admin_permissions():
    assert "OPERATOR" in KNOWN_STAFF_ROLES
    assert permissions_for_role("OPERATOR") == []
    assert not has_admin_permission("OPERATOR", "bookings.read")


def test_unknown_roles_and_empty_permissions_fail_closed():
    assert not has_admin_permission("UNKNOWN_ROLE", "admin.dashboard.read")
    assert not has_admin_permission("ADMIN", "")
    assert permissions_for_role("UNKNOWN_ROLE") == []


def test_role_matching_is_case_and_whitespace_insensitive():
    assert has_admin_permission(" finance ", "payments.read")


def test_generic_admin_has_no_permissions_until_explicit_grants_exist():
    assert permissions_for_role("ADMIN") == []
    assert not has_admin_permission("ADMIN", "users.read")
    assert not has_admin_permission("ADMIN", "payments.read")
