import asyncio

import pytest

from app.core import admin_permissions


class _FakeConnection:
    def __init__(self, row):
        self.row = row

    def __enter__(self):
        return self

    def __exit__(self, *args):
        return False

    def execute(self, *_args):
        return self

    def fetchone(self):
        return self.row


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
def test_permission_dependency_uses_current_database_role(monkeypatch, role, permission, allowed):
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
