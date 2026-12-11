import asyncio

import pytest

from app.core import admin_permissions


class _Result:
    def __init__(self, row):
        self.row = row

    def fetchone(self):
        return self.row


class _FakeConnection:
    def __init__(self, staff_row, grant_row=None, fail_grant=False):
        self.staff_row = staff_row
        self.grant_row = grant_row
        self.fail_grant = fail_grant

    def __enter__(self):
        return self

    def __exit__(self, *args):
        return False

    def execute(self, sql, params=()):
        if "FROM users" in sql:
            return _Result(self.staff_row)
        if "FROM admin_permission_grants" in sql:
            if self.fail_grant:
                raise RuntimeError("permission grants table unavailable")
            return _Result(self.grant_row)
        raise AssertionError(f"Unexpected SQL: {sql}")


@pytest.mark.parametrize(
    "role,permission,allowed",
    [
        ("FINANCE", "payments.read", True),
        ("FINANCE", "users.manage", False),
        ("CONTENT_MANAGER", "catalog.manage", True),
        ("CONTENT_MANAGER", "payments.read", False),
        ("SUPERADMIN", "roles.assign", True),
    ],
)
def test_named_role_dependency_uses_current_database_role(monkeypatch, role, permission, allowed):
    monkeypatch.setattr(
        "app.core.db.connect",
        lambda: _FakeConnection({"role": role, "status": "ACTIVE"}),
    )
    monkeypatch.setattr(admin_permissions, "log_security_event", lambda *args, **kwargs: None)
    guard = admin_permissions.require_admin_permission(permission)
    if allowed:
        result = asyncio.run(guard({"sub": "staff-123", "role": "ADMIN"}))
        assert result["role"] == role
        assert result["permission"] == permission
    else:
        with pytest.raises(admin_permissions.HTTPException) as exc:
            asyncio.run(guard({"sub": "staff-123", "role": "ADMIN"}))
        assert exc.value.status_code == 403


def test_generic_admin_requires_active_individual_permission_grant(monkeypatch):
    monkeypatch.setattr(
        "app.core.db.connect",
        lambda: _FakeConnection(
            {"role": "ADMIN", "status": "ACTIVE"},
            {"permission_key": "users.read"},
        ),
    )
    monkeypatch.setattr(admin_permissions, "log_security_event", lambda *args, **kwargs: None)
    result = asyncio.run(
        admin_permissions.require_admin_permission("users.read")({"sub": "staff-123"})
    )
    assert result["role"] == "ADMIN"


def test_generic_admin_denied_when_permission_not_granted(monkeypatch):
    monkeypatch.setattr(
        "app.core.db.connect",
        lambda: _FakeConnection({"role": "ADMIN", "status": "ACTIVE"}, None),
    )
    monkeypatch.setattr(admin_permissions, "log_security_event", lambda *args, **kwargs: None)
    with pytest.raises(admin_permissions.HTTPException) as exc:
        asyncio.run(
            admin_permissions.require_admin_permission("users.read")({"sub": "staff-123"})
        )
    assert exc.value.status_code == 403


def test_generic_admin_fails_closed_if_grant_lookup_fails(monkeypatch):
    monkeypatch.setattr(
        "app.core.db.connect",
        lambda: _FakeConnection({"role": "ADMIN", "status": "ACTIVE"}, fail_grant=True),
    )
    monkeypatch.setattr(admin_permissions, "log_security_event", lambda *args, **kwargs: None)
    with pytest.raises(admin_permissions.HTTPException) as exc:
        asyncio.run(
            admin_permissions.require_admin_permission("users.read")({"sub": "staff-123"})
        )
    assert exc.value.status_code == 503


def test_permission_dependency_rejects_shared_admin_key_identity(monkeypatch):
    monkeypatch.setattr(admin_permissions, "log_security_event", lambda *args, **kwargs: None)
    guard = admin_permissions.require_admin_permission("users.read")
    with pytest.raises(admin_permissions.HTTPException) as exc:
        asyncio.run(guard({"role": "ADMIN"}))
    assert exc.value.status_code == 403


def test_permission_dependency_fails_closed_when_database_is_unavailable(monkeypatch):
    def fail_connect():
        raise RuntimeError("database unavailable")
    monkeypatch.setattr("app.core.db.connect", fail_connect)
    monkeypatch.setattr(admin_permissions, "log_security_event", lambda *args, **kwargs: None)
    guard = admin_permissions.require_admin_permission("users.read")
    with pytest.raises(admin_permissions.HTTPException) as exc:
        asyncio.run(guard({"sub": "staff-123"}))
    assert exc.value.status_code == 503
