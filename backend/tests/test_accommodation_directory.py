import sqlite3
from pathlib import Path
import pytest
from backend.app.services import accommodation_directory as service

@pytest.fixture
def directory(tmp_path, monkeypatch):
    path = tmp_path / "directory.db"
    def connect():
        db = sqlite3.connect(path)
        db.row_factory = sqlite3.Row
        return db
    with connect() as db:
        db.executescript((Path(__file__).parents[1] / "database/migrations/024_india_accommodation_directory.sql").read_text())
        db.execute("ALTER TABLE india_accommodation_directory ADD COLUMN website TEXT NOT NULL DEFAULT ''")
        db.execute("ALTER TABLE india_accommodation_directory ADD COLUMN phone TEXT NOT NULL DEFAULT ''")
        db.execute("CREATE TABLE stays (id TEXT PRIMARY KEY)")
        db.execute("INSERT INTO stays VALUES ('operator-stay')")
    monkeypatch.setattr(service, "connect", connect)
    return connect

def listing(**overrides):
    return dict(source_id="test-1", name="Test property", category="hotel", locality="Pune",
                region="MH", address="Test address", postcode="411001", latitude=18.5, longitude=73.8,
                confidence=.8, operating_status="open", source_release="2026-12-16.0", country="IN", **{}) | overrides

def test_import_search_and_idempotence(directory):
    assert service.import_snapshot([listing()]) == 1
    assert service.import_snapshot([listing(name="Updated property")]) == 1
    result = service.search(q="Pune")
    assert len(result["results"]) == 1
    row = result["results"][0]
    assert row["name"] == "Updated property" and row["price_inr"] is None
    assert row["available_rooms"] is None and row["booking_supported"] is False
    assert row["availability_state"] == "NOT_VERIFIED"
    assert "Overture" in result["attribution"]
    with directory() as db:
        assert db.execute("SELECT id FROM stays").fetchone()[0] == "operator-stay"

def test_search_filters_pagination_and_literal_wildcards(directory):
    service.import_snapshot([listing(), listing(source_id="test-2", category="hostel", name="Other")])
    assert service.search(limit=1)["has_more"] is True
    assert service.search(limit=1, offset=1)["has_more"] is False
    assert len(service.search(category="hostel")["results"]) == 1
    assert service.search(q="%")["results"] == []
    assert service.search(q="' OR 1=1 --")["results"] == []

@pytest.mark.parametrize("overrides", [{"country":"NP"},{"latitude":91},{"confidence":float("nan")},
    {"operating_status":"permanently_closed"},{"name":""},{"source_release":"untrusted"}])
def test_rejects_invalid_source_rows(overrides):
    with pytest.raises(ValueError):
        service.clean(listing(**overrides))

def test_invalid_refresh_atomic(directory):
    service.import_snapshot([listing()])
    with pytest.raises(ValueError):
        service.import_snapshot([listing(source_id="different"), listing(country="PK")],replace=True)
    assert service.search()["results"][0]["source_id"] == "test-1"
    with pytest.raises(ValueError):
        service.import_snapshot([],replace=True)
    assert service.search()["results"]

def test_refresh_only_directory(directory):
    service.import_snapshot([listing()])
    service.import_snapshot([listing(source_id="new")],replace=True)
    assert [r["source_id"] for r in service.search()["results"]] == ["new"]
    with directory() as db:
        assert db.execute("SELECT COUNT(*) FROM stays").fetchone()[0] == 1

def test_endpoint_requires_admin_and_paginates(directory):
    from fastapi import FastAPI
    from fastapi.testclient import TestClient
    from backend.app.api.endpoints.accommodation_directory import router
    from backend.app.core.auth import require_admin_key
    app = FastAPI()
    app.include_router(router)
    client = TestClient(app)
    url = "/admin/accommodation-directory"
    response = client.get(url)
    assert response.status_code in (401, 403)
    # Simulate the authorization dependency only, not data or directory behavior.
    guard = router.routes[0].dependant.dependencies[0].call
    app.dependency_overrides[guard] = lambda: {"role":"SUPERADMIN"}
    service.import_snapshot([listing()])
    response = client.get(url, params={"q":"Pune"})
    assert response.status_code == 200
    assert len(response.json()["results"]) == 1
    assert client.get(url, params={"limit":101}).status_code == 422

def test_pinned_download_selects_only_india_partitions():
    from backend.scripts.extract_india_accommodation import source_files, DEFAULT_RELEASE
    urls = source_files(DEFAULT_RELEASE, (67,6,98,38))
    assert len(urls) == 2
    assert all(url.startswith("https://overturemaps-us-west-2.s3.us-west-2.amazonaws.com/") for url in urls)
    assert "part-00012-" in urls[0] and "part-00014-" in urls[1]
