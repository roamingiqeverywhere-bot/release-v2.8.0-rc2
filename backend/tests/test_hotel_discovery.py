import sqlite3
from pathlib import Path
import pytest
from backend.app.services import accommodation_directory as overture, hotel_discovery as service

@pytest.fixture
def directory(tmp_path, monkeypatch):
    path=tmp_path/'discovery.db'
    def connect():
        db=sqlite3.connect(path);db.row_factory=sqlite3.Row;return db
    root=Path(__file__).parents[1]/'database/migrations'
    with connect() as db:
        for name in ('024_india_accommodation_directory.sql','025_osm_hotel_discovery.sql','026_hotel_discovery_dedup_index.sql'):
            db.executescript((root/name).read_text())
        db.execute("ALTER TABLE india_accommodation_directory ADD COLUMN website TEXT NOT NULL DEFAULT ''")
        db.execute("ALTER TABLE india_accommodation_directory ADD COLUMN phone TEXT NOT NULL DEFAULT ''")
        db.execute('CREATE TABLE saved_items(user_id TEXT,item_type TEXT,item_id TEXT)');db.execute('CREATE TABLE platform_settings(key TEXT PRIMARY KEY,value_json TEXT)');db.execute('INSERT INTO platform_settings VALUES (?,?)',('app_branding','{\"website_hotel_discovery_enabled\":true}'));db.execute('CREATE TABLE stays(id TEXT PRIMARY KEY)');db.execute("INSERT INTO stays VALUES ('operator-stay')")
    monkeypatch.setattr(service,'connect',connect);monkeypatch.setattr(overture,'connect',connect)
    return connect


def osm(**kwargs):
    return dict(source_id='node/123',name='Pune hotel',category='hotel',locality='Pune',region='Maharashtra',latitude=18.5,longitude=73.8,source_release='2026-12-27',country='IN',phone='+91 1234',website='https://example.org')|kwargs

def ot(**kwargs):
    return dict(source_id='o1',name='Pune Hostel',category='hostel',locality='Pune',region='Maharashtra',latitude=18.5,longitude=73.8,source_release='2026-12-16.0',confidence=.95,country='IN')|kwargs

def test_combined_sources_and_pagination(directory):
    service.import_osm_snapshot([osm()]);overture.import_snapshot([ot()]);res=service.search('Pune',limit=1)
    assert res['has_more'] and res['results'][0]['source']=='overture'
    second=service.search('Pune',limit=1,offset=1)['results'][0]
    assert second['source']=='osm' and second['price_inr'] is None and second['available_rooms'] is None
    assert second['booking_supported'] is False and second['availability_state']=='NOT_VERIFIED'
    assert second['planning_budget']['basis'] and second['planning_budget']['source_url']
    assert len(res['attributions'])==2 and all(a['url'].startswith('https:') for a in res['attributions'])
    assert len(service.search('Pune',source='osm')['results'])==1
    assert len(service.search('Pune',category='hostel')['results'])==1
    assert service.search('Pune',category='other')['results']==[]
    assert service.search('Pune Maharashtra')['results']
    assert service.search('%%')['results']==[]
    assert service.search("' OR 1=1 --")['results']==[]
    with directory() as db: assert db.execute('SELECT id FROM stays').fetchone()[0]=='operator-stay'

@pytest.mark.parametrize('row',[osm(country='NP'),osm(source_id='x'),osm(latitude=float('nan')),osm(category='bank'),osm(name=''),osm(source_release='today')])
def test_invalid_osm(row):
    with pytest.raises(ValueError): service.clean_osm(row)

def test_unsafe_contacts_removed(directory):
    service.import_osm_snapshot([osm(website='javascript:alert(1)',phone='x<script>')]);row=service.search('Pune')['results'][0]
    assert not row['website'] and not row['phone']

def test_atomic_source_refresh(directory):
    service.import_osm_snapshot([osm()]);overture.import_snapshot([ot()]);
    with pytest.raises(ValueError): service.import_osm_snapshot([osm(source_id='node/42'),osm(country='XX')],replace=True)
    assert len(service.search('Pune')['results'])==2
    service.import_osm_snapshot([osm(source_id='node/42',name='Pune replacement')],replace=True)
    assert {r['source_id'] for r in service.search('Pune')['results']}=={'o1','node/42'}

def test_public_route_read_only(directory):
    from fastapi import FastAPI
    from fastapi.testclient import TestClient
    from backend.app.api.endpoints.accommodation_directory import public_router, get_current_user
    app=FastAPI();app.include_router(public_router);app.dependency_overrides[get_current_user]=lambda:{"role":"ADMIN","user_id":"test-admin"};client=TestClient(app)
    service.import_osm_snapshot([osm()]);url='/hotel-discovery'
    assert client.get(url,params={'q':'Pune'}).json()['results'][0]['booking_supported'] is False
    assert client.get(url,params={'q':'Pune','source':'arbitrary'}).status_code==422
    assert client.get(url,params={'q':'Pune','limit':51}).status_code==422
    assert client.get(url).status_code==422
    assert client.post(url,json={}).status_code==405
    assert client.get(url,params={'q':'   '}).status_code==422
    with directory() as db: db.execute("UPDATE platform_settings SET value_json='{}'")
    assert client.get(url,params={'q':'Pune'}).status_code==503


def test_photo_only_for_verified_property():
    row = dict(source="osm", source_id="way/211082516", name="JW Marriott Pune", latitude=18.532348, longitude=73.829557)
    p=service.verified_photo(row)
    assert p["author"]=="DesiBoy101" and p["license"]=="CC BY 4.0"
    assert service.verified_photo(row|{"name":"Different hotel"}) is None
    assert service.verified_photo(row|{"latitude":25}) is None
    assert service.verified_photo(row|{"source":"overture"}) is None


def test_conservative_cross_source_dedup_preserves_originals(directory):
    service.import_osm_snapshot([osm()]);overture.import_snapshot([ot(name="Pune hotel",category="hotel"),ot(source_id="o2",name="Pune hotel",category="hotel",latitude=19.0)])
    results=service.search("Pune")["results"]
    assert {r["source_id"] for r in results}=={"node/123","o2"}
    assert len(service.search("Pune",source="overture")["results"])==2


def test_overture_source_contact_fields(directory):
    overture.import_snapshot([ot(website="https://example.org",phone="+91 12345")])
    row=service.search("Pune",source="overture")["results"][0]
    assert row["website"]=="https://example.org" and row["phone"]=="+91 12345"
    overture.import_snapshot([ot(website="javascript:bad",phone="bad")])
    row=service.search("Pune",source="overture")["results"][0]
    assert not row["website"] and not row["phone"]


def test_dedup_does_not_hide_richer_overture_contact(directory):
    service.import_osm_snapshot([osm(website="",phone="")]);overture.import_snapshot([ot(name="Pune hotel",category="hotel",phone="+91 1234567890",website="https://example.org")]);
    assert {r["source_id"] for r in service.search("Pune")["results"]}=={"node/123","o1"}

def test_directory_migrations_runner_parses_executable_ddl():
    # The ordered migration runner splits on semicolons even in SQL comments.
    # Guard the new migrations against a comment fragment becoming executable SQL.
    from backend.database.migrations.migrate import validate_migration_sql
    root=Path(__file__).parents[1]/'database/migrations'
    statements=[s for version in range(24,28) for s in validate_migration_sql(next(root.glob(f'{version:03d}_*.sql')))]
    assert len(statements)==11
    assert all(s.startswith(('CREATE TABLE IF NOT EXISTS','CREATE INDEX IF NOT EXISTS','ALTER TABLE')) for s in statements)


def test_sort_across_pages_and_real_bookmarks(directory):
    service.import_osm_snapshot([osm(),osm(source_id="node/124",name="Pune Resort",category="resort")]);overture.import_snapshot([ot()])
    assert service.search("Pune",sort="price_asc",limit=1)["results"][0]["category"]=="hostel"
    assert service.search("Pune",sort="price_desc",limit=1)["results"][0]["category"]=="resort"
    with directory() as db:
        db.execute("INSERT INTO saved_items VALUES ('u1','HOTEL_DIRECTORY','osm:node/123')")
    assert service.search("Pune",sort="popularity",limit=1)["results"][0]["source_id"]=="node/123"

def test_daily_pass_restricts_location_before_search_and_pagination(directory):
    service.import_osm_snapshot([
        osm(name="Central guest house"),
        osm(source_id="node/789",name="Pune Plaza",locality="Mumbai"),
        osm(source_id="node/790",name="Pune Villa",region="Goa"),
    ])
    overture.import_snapshot([ot(),ot(source_id="o2",locality="Delhi",name="Pune Road")])
    scope={"name":"Pune","state":"Maharashtra"}
    for order in ("relevance","price_asc","price_desc","popularity"):
        rows=[service.search("Pune",scoped_to=scope,sort=order,limit=1,offset=i)["results"] for i in range(3)]
        assert {row["source_id"] for page in rows for row in page}=={"node/123","o1"}
        assert not rows[2]
    assert not service.search("Mumbai",scoped_to=scope)["results"]
    assert service.search("Central",scoped_to=scope)["results"][0]["locality"]=="Pune"
    assert {x["source_id"] for x in service.search("Goa",scoped_to={"name":"Goa"})["results"]}=={"node/790"}


def test_free_directory_is_public_but_guide_route_remains_protected(directory):
    from fastapi import FastAPI
    from fastapi.testclient import TestClient
    from backend.app.api.endpoints.accommodation_directory import public_router
    app=FastAPI();app.include_router(public_router);client=TestClient(app)
    service.import_osm_snapshot([osm()])
    response=client.get('/hotel-discovery/public',params={'q':'Pune'})
    assert response.status_code==200
    assert response.json()['results'][0]['booking_supported'] is False
    assert client.get('/hotel-discovery',params={'q':'Pune','destination_id':'pune'}).status_code in (401,403)
    assert client.get('/hotel-discovery/public',params={'q':'Pune','limit':51}).status_code==422
    assert client.post('/hotel-discovery/public',json={}).status_code==405
    with directory() as db: db.execute("UPDATE platform_settings SET value_json='{}'")
    assert client.get('/hotel-discovery/public',params={'q':'Pune'}).status_code==503
