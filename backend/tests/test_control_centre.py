"""Control Centre HTTP tests against a disposable database, never the configured DSN."""
import secrets
import pytest

@pytest.fixture
def admin_client(tmp_path,monkeypatch):
    from backend.app.core.config import settings
    from backend.app.core.db import init_db
    from backend.app.main import app
    from backend.scripts.bootstrap_admin import provision_initial_admin
    from fastapi.testclient import TestClient
    email,password="staff@example.test",secrets.token_urlsafe(24)+"Zz1!"
    for key,value in dict(ENVIRONMENT="preview",DATABASE_URL="",DATABASE_PATH=str(tmp_path/"test.db"),
                          JWT_SECRET_KEY=secrets.token_hex(32),BOOTSTRAP_ADMIN_EMAIL=email,
                          BOOTSTRAP_ADMIN_PASSWORD=password).items():
        monkeypatch.setenv(key,value)
        if hasattr(settings,key):
            monkeypatch.setattr(settings,key,value)
    init_db()
    provision_initial_admin(role="SUPERADMIN")
    client=TestClient(app)
    login=client.post("/api/v1/auth/admin/login",json=dict(email=email,password=password))
    assert login.status_code==200
    client.headers["Authorization"]="Bearer "+login.json()["token"]
    return client


def test_package_roundtrip(admin_client):
    c=admin_client
    base="/api/v1/packages"
    data=dict(title="Window",category="Group",destination="Goa",description="Test",
              cover_image_url="https://example.test/photo.jpg",price_inr=4499,
              duration_days=5,duration_nights=4,itinerary=[dict(day=1,title="Arrival")],
              booking_window_start="2099-12-30",booking_window_end="2100-01-04",booking_window_capacity=20)
    result=c.post(base,json=data)
    assert result.status_code==200,result.text
    key=result.json()["package_id"]
    path=base+"/"+key
    assert c.put(path,json=dict(status="PUBLISHED",booking_window_capacity=18,title="Edited")).status_code==200
    item=next(x for x in c.get(base).json()["packages"] if x["id"]==key)
    assert item["title"]=="Edited" and item["booking_window"]["available_slots"]==18
    assert c.put(path,json=dict(status="DRAFT")).status_code==200
    assert not any(x["id"]==key for x in c.get(base).json()["packages"])
    assert c.delete(path).status_code==200


def test_activity_visibility_and_support(admin_client):
    c=admin_client
    url="/api/v1/activities"
    result=c.post(url,json=dict(title="Session",category="Sports",location="Goa",destination="Goa",
        duration="1 hour",price_inr=100,image_url="https://example.test/photo.jpg",description="Test",
        availability_type="ENQUIRY_ONLY",available_slots=0))
    assert result.status_code==200,result.text
    key=result.json()["activity_id"]
    path=url+"/"+key
    assert c.put(path,json=dict(title="Updated",gallery=["https://example.test/gallery.jpg"])).status_code==200
    def visible():
        return [x for x in c.get(url).json()["activities"] if x["id"]==key]
    assert visible()[0]["title"]=="Updated" and len(visible()[0]["gallery"])==1
    for enabled in (False,True):
        assert c.put("/api/v1/admin/services",json={"services":{"activities":enabled}}).status_code==200
        assert bool(visible())==enabled
    assert c.put(path,json={"status":"DRAFT"}).status_code==200 and not visible()
    assert c.delete(path).status_code==200
    url="/api/v1/support/threads"
    data=c.post(url,json=dict(subject="Question",message="Help"))
    assert data.status_code==200,data.text
    thread=url+"/"+data.json()["thread_id"]
    assert c.post(thread+"/reply",json={"message_text":"Answered"}).status_code==200
    assert c.put(thread+"/status",json={"status":"RESOLVED"}).status_code==200
    assert "Answered" in c.get(thread).text and "RESOLVED" in c.get(thread).text


def test_guide_and_admin_access(admin_client):
    from backend.app.core.db import connect
    c=admin_client
    base="/api/v1/destinations"
    result=c.post(base,json=dict(name="Test Place",overview="First",guide={"days":[1]},status="DRAFT"))
    assert result.status_code==200
    key=result.json()["destination"]["id"]
    path=base+"/"+key
    assert c.put(path,json={"overview":"Edited"}).status_code==200
    assert c.patch(path+"/status",json={"status":"PUBLISHED"}).status_code==200
    assert "Edited" in c.get(base+"/catalog?search=Test%20Place").text
    assert c.patch(path+"/status",json={"status":"ARCHIVED"}).status_code==200
    assert key in c.get(base+"/admin/list?status=ARCHIVED").text
    assert key not in c.get(base+"/catalog").text
    with connect() as db:
        assert db.execute("SELECT guide_json FROM destinations WHERE id=?",(key,)).fetchone()[0].find("days")!=-1
        assert db.execute("SELECT COUNT(*) FROM security_audit_logs WHERE target_resource_id=?",(key,)).fetchone()[0]>=3
        db.execute("UPDATE users SET status='SUSPENDED' WHERE role='SUPERADMIN'")
    assert c.get("/api/v1/admin/bookings/page").status_code==403
    assert c.get("/api/v1/admin/bookings").status_code==403


def test_preflight_requires_admin_even_when_public_disabled(admin_client,monkeypatch):
    from backend.app.api.endpoints import accommodation_directory as directory
    from fastapi.testclient import TestClient
    from backend.app.main import app
    path="/api/v1/admin/accommodation-directory/preview?q=Pune"
    monkeypatch.setattr(directory,"public_search",lambda q,**kw:{"results":[],"limit":kw["limit"]})
    assert TestClient(app).get(path).status_code in (401,403)
    assert admin_client.get(path).json()=={"results":[],"limit":25}
    assert TestClient(app).get("/api/v1/hotel-discovery?q=Pune").status_code==503
