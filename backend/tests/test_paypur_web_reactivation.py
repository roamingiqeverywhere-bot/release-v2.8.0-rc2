"""Regression checks before restoring PayPur web checkout."""
import pytest

from backend.app.api.endpoints.paypur import _merchant_status_matches_tx


TX = {"order_id": "pp_ord_123", "txn_id": "txn_123", "amount_inr": 99}
PAID = {"ok": True, "status": "paid", "order_id": "pp_ord_123",
        "txn_id": "txn_123", "amount": "99.00"}


def test_authenticated_matching_payment():
    assert _merchant_status_matches_tx(PAID, TX)[0]


@pytest.mark.parametrize("field", ["order_id", "txn_id", "amount"])
def test_missing_provider_evidence_fails_closed(field):
    status = dict(PAID)
    status.pop(field)
    assert not _merchant_status_matches_tx(status, TX)[0]


@pytest.mark.parametrize("amount", ["98.99", "99.01", "NaN", "Infinity", None, "invalid"])
def test_nonmatching_amount_fails_closed(amount):
    assert not _merchant_status_matches_tx(dict(PAID, amount=amount), TX)[0]


@pytest.mark.parametrize("patch", [
    {"order_id": "other"}, {"txn_id": "other"}, {"ok": False}, {"status": "pending"},
])
def test_wrong_identity_or_status_fails_closed(patch):
    assert not _merchant_status_matches_tx(dict(PAID, **patch), TX)[0]


def test_paypur_release_gate_requires_explicit_activation(monkeypatch):
    from backend.app.api.endpoints import paypur
    monkeypatch.setattr(paypur.settings, "ENVIRONMENT", "production")
    monkeypatch.setattr(paypur.settings, "PAYPUR_ENABLED", True)
    monkeypatch.setattr(paypur.settings, "PAYPUR_API_KEY", "fixture")
    monkeypatch.setattr(paypur.settings, "PAYPUR_SIGNING_SECRET", "fixture")
    monkeypatch.setattr(paypur, "_effective_paypur_config", lambda: {"paypur_enabled": True, "paypur_base_url": "https://upi.paypur.in"})
    monkeypatch.setattr(paypur, "_get_active_gateway_settings", lambda: {"primary_gateway": "PAYPUR"})
    monkeypatch.delenv("PAYPUR_WEB_CHECKOUT_VERIFIED", raising=False)
    assert not paypur.web_checkout_ready()
    monkeypatch.setenv("PAYPUR_WEB_CHECKOUT_VERIFIED", "true")
    assert paypur.web_checkout_ready()
    monkeypatch.setattr(paypur.settings, "ENVIRONMENT", "preview")
    assert not paypur.web_checkout_ready()


@pytest.mark.parametrize("raw, expected", [
    ('{"txn_id":"provider","order_id":"order"}', "provider"),
    ('{"txn_id":"provider","order_id":"other"}', None),
    ('{"txn_id":"provider"}', None),
    ('invalid', None),
    ('null', None),
])
def test_recovery_requires_order_bound_provider_response(raw, expected):
    from backend.app.api.endpoints.paypur import _provider_transaction
    row = dict(order_id="order", response_json=raw)
    assert _provider_transaction(row).get("txn_id") == expected
    assert _provider_transaction(dict(row, txn_id="stored"))["txn_id"] == "stored"


def test_reconciliation_remains_available_when_checkout_is_paused(monkeypatch):
    from backend.app.api.endpoints import paypur
    monkeypatch.setattr(paypur.settings, "ENVIRONMENT", "production")
    monkeypatch.setattr(paypur.settings, "PAYPUR_ENABLED", False)
    monkeypatch.setattr(paypur.settings, "PAYPUR_API_KEY", "fixture")
    monkeypatch.setattr(paypur.settings, "PAYPUR_SIGNING_SECRET", "fixture")
    monkeypatch.delenv("PAYPUR_WEB_CHECKOUT_VERIFIED", raising=False)
    config = {"paypur_enabled": False, "paypur_base_url": "https://upi.paypur.in"}
    monkeypatch.setattr(paypur, "_effective_paypur_config", lambda: config)
    assert not paypur.web_checkout_ready()
    assert paypur.reconciliation_ready()
    config["paypur_base_url"] = "https://unapproved.example"
    assert not paypur.reconciliation_ready()
    assert paypur.reconcile_pending_paypur_transactions_once() == []
    config["paypur_base_url"] = "https://upi.paypur.in"
    monkeypatch.setattr(paypur.settings, "PAYPUR_SIGNING_SECRET", "")
    assert not paypur.reconciliation_ready()
    monkeypatch.setattr(paypur.settings, "PAYPUR_SIGNING_SECRET", "fixture")
    monkeypatch.setattr(paypur.settings, "ENVIRONMENT", "preview")
    assert not paypur.reconciliation_ready()
