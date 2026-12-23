"""Centralized permission policy for RoamingIQ staff administration.

This module is intentionally additive. Existing admin routes remain protected by
require_admin_key until each route is migrated to an explicit permission.
"""
from typing import Any, Dict, FrozenSet

ROLE_PERMISSIONS: Dict[str, FrozenSet[str]] = {
    "SUPERADMIN": frozenset({"*"}),
    # ADMIN is the day-to-day RoamingIQ operations role. It can manage customer,
    # package, activity, booking, support, payment and subscription workflows.
    # Day-to-day ADMIN can create/deactivate normal ADMIN staff accounts through
    # staff.accounts.*. SUPERADMIN-only RBAC screens still control explicit grants.
    "ADMIN": frozenset({
        "admin.dashboard.read",
        "users.read", "users.manage",
        "operators.read", "operators.manage",
        "bookings.read", "bookings.manage",
        "payments.read", "payments.reconcile", "payments.manage",
        "reports.financial.read", "reports.operational.read",
        "catalog.read", "catalog.manage",
        "media.read", "media.manage",
        "community.read", "community.moderate",
        "support.read", "support.manage",
        "system.alerts.read",
        "system.settings.manage",
        "notifications.manage",
        "memberships.manage",
        "staff.accounts.read", "staff.accounts.manage",
    }),
    "FINANCE": frozenset({
        "admin.dashboard.read",
        "bookings.read",
        "payments.read", "payments.reconcile",
        "refunds.read", "refunds.manage",
        "reports.financial.read",
    }),
    "OPERATIONS": frozenset({
        "admin.dashboard.read",
        "bookings.read", "bookings.manage",
        "operators.read", "operators.manage",
        "inventory.read", "inventory.manage",
        "support.read", "support.manage",
        "reports.operational.read",
        "system.alerts.read",
    }),
    "CONTENT_MANAGER": frozenset({
        "admin.dashboard.read",
        "catalog.read", "catalog.manage",
        "media.read", "media.manage",
        "community.read", "community.moderate",
    }),
    # Operators use the separate operator portal and ownership checks.
    "OPERATOR": frozenset(),
}

KNOWN_STAFF_ROLES = frozenset(ROLE_PERMISSIONS)


def normalize_staff_role(role: Any) -> str:
    return str(role or "").strip().upper()


def has_admin_permission(role: Any, permission: str) -> bool:
    """Return False for unknown roles/permissions; never grant by default."""
    normalized = normalize_staff_role(role)
    if not permission or normalized not in ROLE_PERMISSIONS:
        return False
    permissions = ROLE_PERMISSIONS[normalized]
    return "*" in permissions or permission in permissions


def permissions_for_role(role: Any) -> list[str]:
    normalized = normalize_staff_role(role)
    if normalized not in ROLE_PERMISSIONS:
        return []
    permissions = ROLE_PERMISSIONS[normalized]
    return ["*"] if "*" in permissions else sorted(permissions)


# Explicit allowlist: wildcard and role-management permissions are never grantable.
ASSIGNABLE_ADMIN_PERMISSIONS = frozenset({
    "admin.dashboard.read", "users.read", "users.manage", "operators.read", "operators.manage",
    "bookings.read", "bookings.manage", "payments.read", "payments.reconcile", "payments.manage", "refunds.read",
    "refunds.manage", "reports.financial.read", "reports.operational.read", "catalog.read",
    "catalog.manage", "media.read", "media.manage", "community.read", "community.moderate",
    "inventory.read", "inventory.manage", "support.read", "support.manage", "system.alerts.read",
    "system.alerts.manage", "system.settings.manage", "notifications.manage", "memberships.manage",
    "staff.accounts.read", "staff.accounts.manage",
})
