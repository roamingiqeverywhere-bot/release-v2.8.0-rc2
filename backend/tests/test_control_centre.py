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
    assert TestClient(app).get("/api/v1/hotel-discovery?q=Pune").status_code in (401,403)


@pytest.mark.parametrize("item,price,days", [
    ("plan_daily",99,1), ("plan_monthly",999,30), ("plan_six_month",4999,180),
    ("plan_yearly",10999,365), ("PACKAGE",4499,0), ("ACTIVITY",700,0),
])
def test_checkout_http_contract(admin_client, monkeypatch, item, price, days):
    """Local HTTP and database lifecycle. Razorpay network responses are fixtures."""
    import hashlib, hmac, json, time
    from unittest.mock import patch
    from backend.app.api.endpoints import payments
    from backend.app.core.config import settings
    from fastapi.testclient import TestClient
    c=admin_client
    customer=TestClient(c.app)
    v="/api/v1"
    registration=customer.post(v+"/auth/register",json=dict(email="guest@example.test",
        full_name="QA Guest",password=secrets.token_urlsafe(22))).json()
    customer.headers["Authorization"]="Bearer "+registration["token"]
    monkeypatch.setenv("RAZORPAY_TEST_USER_IDS",registration["user_id"])
    monkeypatch.setenv("RAZORPAY_LIFECYCLE_VERIFIED","true")
    for key,value in dict(RAZORPAY_KEY_ID="rzp_test_contract",RAZORPAY_KEY_SECRET=secrets.token_hex(),
                          RAZORPAY_WEBHOOK_SECRET=secrets.token_hex(),RAZORPAY_CHECKOUT_ENABLED=True).items():
        monkeypatch.setattr(settings,key,value)
    assert c.put(v+"/admin/payments/razorpay/activation",json={"enabled":True}).status_code==200
    assert customer.get(v+"/payments/test-checkout").json()["checkout_enabled"]
    assert not c.get(v+"/payments/test-checkout").json()["checkout_enabled"]
    body=dict(item_title=item,category="MEMBERSHIP" if days else item,item_id=item,
              amount_paid_inr=1,operator_id="",date="2099-12-30",guest_name="QA Guest")
    if item=="plan_daily":
        from backend.app.core.db import connect
        with connect() as db:
            dest=db.execute("SELECT id FROM destinations WHERE is_published=1 AND status='PUBLISHED' LIMIT 1").fetchone()
        assert dest
        body["sub_item_id"]=dest["id"]
    if item=="PACKAGE":
        data=dict(title="QA",category="Group",destination="Goa",description="QA",
                  cover_image_url="https://example.test/photo.jpg",price_inr=price,
                  duration_days=5,duration_nights=4,itinerary=[dict(day=1,title="Arrival")],
                  booking_window_start="2099-12-30",booking_window_end="2100-01-04",booking_window_capacity=2)
        key=c.post(v+"/packages",json=data).json()["package_id"]
        assert c.put(v+"/packages/"+key,json={"status":"PUBLISHED"}).status_code==200
        body.update(item_id=key,checkout_date="2100-01-03")
    if item=="ACTIVITY":
        data=dict(title="Session",category="Sports",location="Goa",destination="Goa",
                  duration="1 hour",price_inr=price,image_url="https://example.test/photo.jpg",
                  description="Test",available_slots=2,status="PUBLISHED",schedules=[body["date"]])
        body.update(item_id=c.post(v+"/activities",json=data).json()["activity_id"],sub_item_id=body["date"])
    result=customer.post(v+"/bookings",json=body)
    assert result.status_code==200,result.text
    booking=result.json()["booking_id"]
    invoice=v+"/bookings/"+booking+"/invoice"
    assert customer.get(invoice).status_code==403
    with patch("urllib.request.urlopen") as gateway:
        gateway.return_value.__enter__.return_value.read.return_value=json.dumps(
            dict(id="order_contract",currency="INR",amount=price*100,status="created")).encode()
        for _ in range(2):
            order=customer.post(v+"/payments/create-order",json={"booking_id":booking}).json()
            assert order["amount_paise"]==price*100 and order["mode"]=="TEST"
        assert gateway.call_count==1
    entity=dict(id="pay_contract",order_id="order_contract",currency="INR",amount=price*100,status="captured")
    monkeypatch.setattr(payments,"_fetch_razorpay_payment_details",lambda *a,**k:entity)
    payload=dict(booking_id=booking,razorpay_payment_id=entity["id"],razorpay_order_id=entity["order_id"],
        razorpay_signature=hmac.new(settings.RAZORPAY_KEY_SECRET.encode(),b"order_contract|pay_contract",hashlib.sha256).hexdigest())
    verified=customer.post(v+"/payments/verify",json=payload)
    assert verified.status_code==200,verified.text
    doc=customer.get(invoice).json()
    assert doc["invoice"]
    if item=="plan_daily":
        from backend.app.api.endpoints.payments import has_destination_itinerary_access, has_active_itinerary_subscription
        assert has_destination_itinerary_access(registration["user_id"],body["sub_item_id"])
        assert not has_destination_itinerary_access(registration["user_id"],"another-destination")
        assert not has_active_itinerary_subscription(registration["user_id"])
        assert "ticket" not in doc
    elif days:
        sub=customer.get(v+"/payments/memberships/me").json()["current_subscription"]
        assert abs(sub["expires_at"]-time.time()-days*86400)<60
        assert "ticket" not in doc
    else:
        assert doc["ticket"]["number"]=="RIQ-"+booking


def test_catalogue_visibility_and_explicit_expiry(admin_client):
    from backend.app.core.db import connect
    from backend.app.api.endpoints.payments import has_active_itinerary_subscription
    c=admin_client
    url="/api/v1/admin/membership-plans/plan_daily"
    data=dict(title="Day",price_inr=120,duration_days=1,credits=0,description="One day")
    for enabled in [False,True]:
        assert c.put(url,json=dict(data,is_active=enabled)).status_code==200
        plans=c.get("/api/v1/payments/memberships/plans").json()["plans"]
        assert [p["price_inr"] for p in plans if p["plan_id"]=="plan_daily"]==([120] if enabled else [])
    with connect() as db:
        db.execute("INSERT INTO membership_entitlements(id,user_id,plan_id,booking_id,status,granted_by,granted_at) VALUES ('ent','member','plan_daily','b','ACTIVE','admin',100)")
    assert has_active_itinerary_subscription("member",150)
    with connect() as db:
        db.execute("INSERT INTO user_subscriptions(user_id,plan_id,status,expires_at,created_at) VALUES ('member','plan_daily','ACTIVE',140,100)")
    assert not has_active_itinerary_subscription("member",150)


def test_sqlite_catalogue_rechecks_concurrent_column_addition(monkeypatch):
    import sqlite3
    from unittest.mock import Mock
    from backend.app.services import destination_service as ds
    monkeypatch.setattr(ds,"seed_fresh_start_destinations",lambda c:None)
    c=Mock(dialect="sqlite")
    fields=[{"name":"guide_json"},{"name":"rating"}]
    def run(sql):
        if sql.startswith("PRAGMA"):
            return Mock(fetchall=lambda:list(fields))
        if sql.startswith("ALTER"):
            fields.append({"name":"avg_cost_per_day_inr"})
            raise sqlite3.OperationalError("duplicate column name: avg_cost_per_day_inr")
    c.execute.side_effect=run
    ds.DestinationKnowledgeService()._ensure_table(c)
    fields.pop()
    c.execute.side_effect=lambda sql:run(sql) if not sql.startswith("ALTER") else (_ for _ in ()).throw(sqlite3.OperationalError("database is locked"))
    with pytest.raises(sqlite3.OperationalError,match="locked"):
        ds.DestinationKnowledgeService()._ensure_table(c)


def test_preview_does_not_expose_paid_routes_or_allow_expired_grants(admin_client,monkeypatch):
    from backend.app.api.endpoints import destinations
    from backend.app.core.db import connect
    import time
    client=admin_client
    data={"id":"test","guide":{"rich_attractions":[{"name":str(i),"description":"private"} for i in range(4)],
                   "day_itinerary":[{"title":"private"}],"transport_guide":{"by_road":"private"},
                   "local_food_guide":["private"],"stay_recommendations":["private"]}}
    monkeypatch.setattr(destinations.destination_service,"get_by_id_or_slug",lambda *args,**kwargs:data)
    from fastapi.testclient import TestClient
    public=TestClient(client.app)
    url="/api/v1/destinations/guides/"
    preview=public.get(url+"public/test")
    assert preview.status_code==200 and "private" not in preview.text
    assert "rich_attractions" not in preview.json()["guide"]
    assert public.get(url+"test").status_code==401
    user=public.post("/api/v1/auth/register",json=dict(email="guide@example.test",full_name="Guide Tester",password=secrets.token_urlsafe(20))).json()
    public.headers["Authorization"]="Bearer "+user["token"]
    assert public.get(url+"test").status_code==403
    uid=user["user_id"]
    with connect() as db:
        db.execute("INSERT INTO user_subscriptions(user_id,plan_id,status,expires_at,created_at) VALUES (?,'plan_daily','ACTIVE',?,?)",(uid,time.time()+3600,time.time()))
    assert "private" in public.get(url+"test").text
    with connect() as db:
        db.execute("UPDATE user_subscriptions SET expires_at=1 WHERE user_id=?",(uid,))
        db.execute("INSERT INTO membership_entitlements(id,user_id,plan_id,booking_id,status,granted_by,granted_at) VALUES ('old',?,'plan_daily','b','ACTIVE','admin',?)",(uid,time.time()))
    assert public.get(url+"test").status_code==403


def test_appearance_publish_restore_audit_and_scope(admin_client):
    from fastapi.testclient import TestClient
    from backend.app.core.db import connect
    c = admin_client
    anon = TestClient(c.app)
    path = "/api/v1/admin/branding/appearance"
    public = "/api/v1/admin/branding/public"
    initial = c.get(path).json()
    assert initial["current"]["preset"] == "signature"
    assert anon.get(path).status_code in (401,403)
    payload = dict(action="publish", version=0, preset="luxury", primary="#102040", accent="#ab9343")
    assert anon.put(path, json=payload).status_code in (401,403)
    customer = anon.post("/api/v1/auth/register",json=dict(email="a@example.test",full_name="Customer",password=secrets.token_urlsafe(20))).json()
    anon.headers["Authorization"]="Bearer "+customer["token"]
    assert anon.put(path,json=payload).status_code==403
    del anon.headers["Authorization"]
    for invalid in [dict(primary="url(x)"),dict(preset="missing"),dict(version=True)]:
        assert c.put(path,json={**payload,**invalid}).status_code==422
    before=anon.get(public).json()["branding"]
    assert c.put(path,json={"action":"restore","version":0}).status_code==409
    for i,name in enumerate(("luxury","nature","minimal","signature")):
        result=c.put(path,json={**payload,"version":i,"preset":name})
        assert result.status_code==200,result.text
        assert result.json()["version"]==i+1
        brand=anon.get(public).json()["branding"]
        assert brand["website_appearance"]["preset"]==name
        assert brand["website_appearance"]["primary"]=="#102040"
        assert {**brand,"website_appearance":before["website_appearance"]}==before
    assert c.put(path,json=payload).status_code==409
    assert c.put(path,json={"action":"restore","version":4}).json()["current"]["preset"]=="minimal"
    with connect() as db:
        assert db.execute("SELECT COUNT(*) FROM security_audit_logs WHERE event_type='WEBSITE_APPEARANCE'").fetchone()[0]==5


def test_festival_campaigns_and_layout_restore(admin_client):
    c = admin_client
    path = "/api/v1/admin/branding/appearance"
    public = "/api/v1/admin/branding/public"
    initial = c.get(public).json()["branding"]
    version = c.get(path).json()["version"]
    payload = dict(action="publish", version=version, primary="#852047", accent="#148282", preset="holi")
    for bad in ("arbitrary", [], None):
        assert c.put(path, json={**payload, "layout": bad}).status_code == 422
    layouts = ("packages", "hotels", "activities", "planner", "passes", "ads", "balanced")
    for i, key in enumerate(("sankranti", "carnival", "holi", "baisakhi", "maharashtra", "yoga",
                             "ratha", "freedom", "ganesh", "diwali", "pushkar", "christmas")):
        focus = layouts[i % len(layouts)]
        response = c.put(path, json={**payload, "version": version+i, "layout": focus, "preset": key})
        assert response.status_code == 200
        brand = c.get(public).json()["branding"]
        assert brand["website_appearance"] == dict(preset=key, layout=focus, primary="#852047", accent="#148282", mode="manual", seasonal=True, windows=[])
        assert {**brand, "website_appearance": initial["website_appearance"]} == initial
    restored = c.put(path, json={"action":"restore", "version":version+12}).json()["current"]
    assert (restored["preset"], restored["layout"]) == ("pushkar", "planner")

def test_calendar_schedule_saved_and_validated(admin_client):
    path="/api/v1/admin/branding/appearance"
    state=admin_client.get(path).json()
    payload={"action":"publish","version":state["version"],"preset":"signature","primary":"#bd4207","accent":"#09645b","mode":"auto","seasonal":True,"windows":[{"preset":"diwali","start":"2027-10-28","end":"2027-11-02"}]}
    invalid={**payload,"windows":[{"preset":"diwali","start":"2027-11-02","end":"2027-10-28"}]}
    assert admin_client.put(path,json=invalid).status_code==422
    result=admin_client.put(path,json=payload)
    assert result.status_code==200
    assert result.json()["current"]["mode"]=="auto"
    assert result.json()["current"]["windows"]==payload["windows"]


def test_seasonal_presets_keep_business_focus(admin_client):
    path = "/api/v1/admin/branding/appearance"
    version = admin_client.get(path).json()["version"]
    for preset in ("summer", "monsoon", "winter"):
        result = admin_client.put(path, json=dict(action="publish", version=version,
                                  primary="#143266", accent="#015add", layout="packages", preset=preset))
        assert result.status_code == 200
        version = result.json()["version"]
        brand = admin_client.get("/api/v1/admin/branding/public").json()["branding"]["website_appearance"]
        assert (brand["preset"], brand["layout"]) == (preset, "packages")
    assert admin_client.put(path, json={"action":"restore", "version":version}).json()["current"]["preset"] == "monsoon"
