"""Keyless public discovery, not inventory. Separate source databases and attribution."""
from contextlib import closing
from datetime import date
import math
import json
import re
import time
from urllib.parse import urlsplit
from ..core.db import connect

OSM_ATTRIBUTION = "© OpenStreetMap contributors (ODbL)"
OSM_LICENSE = "https://www.openstreetmap.org/copyright"
OVERTURE_LICENSE = "https://docs.overturemaps.org/attribution/"
OSM_FIELDS = ("source_id", "name", "category", "locality", "region", "address", "postcode", "latitude", "longitude", "website", "phone", "source_release")
OSM_CATEGORIES = frozenset({"hotel", "hostel", "guest_house", "motel", "resort", "apartment", "chalet", "camp_site", "caravan_site", "alpine_hut", "wilderness_hut"})
NOTICE = "Discovery listings only; opening status and room availability are not verified. No hotel booking or payment through RoamingIQ. Planning budgets are India-wide guides, not property-specific quotes; check actual rates and taxes directly. Close same-name cross-source matches are collapsed in combined search; other overlaps may remain."
BUDGET_SOURCE = "https://nchm.gov.in/sites/default/files/2026-05/E%20Book%20Revenue%20Management%20%26%20Artificial%20Intelligence.pdf"
BUDGET_GUIDE = "https://indiasomeday.com/en/article/cost-traveling-india/"
STATE_CODES = dict(zip(('andaman and nicobar islands','andhra pradesh','arunachal pradesh','assam','bihar','chandigarh','chhattisgarh','delhi','goa','gujarat','haryana','himachal pradesh','jammu and kashmir','jharkhand','karnataka','kerala','ladakh','lakshadweep','madhya pradesh','maharashtra','manipur','meghalaya','mizoram','nagaland','odisha','puducherry','punjab','rajasthan','sikkim','tamil nadu','telangana','tripura','uttar pradesh','uttarakhand','west bengal','dadra and nagar haveli and daman and diu'),('an','ap','ar','as','br','ch','ct','dl','ga','gj','hr','hp','jk','jh','ka','kl','la','ld','mp','mh','mn','ml','mz','nl','or','py','pb','rj','sk','tn','tg','tr','up','uk','wb','dh')))


# Manually verified Commons file pages, exact OSM way IDs, described subject,
# coordinates, creator and commercial-use license. The mismatched Courtyard
# reference was excluded. Never infer a photo from a nearby/likewise named hotel.
REVIEWED_PHOTOS = {
    "way/211082516": {"property_name":"JW Marriott Pune", "latitude":18.532348, "longitude":73.829557,
        "image_url":"https://thumb.wikimedia.org/wikipedia/commons/thumb/b/b0/Side_view_of_JW_Marriot%2C_Pune.jpg/960px-Side_view_of_JW_Marriot%2C_Pune.jpg",
        "file_url":"https://commons.wikimedia.org/wiki/File:Side_view_of_JW_Marriot,_Pune.jpg", "author":"DesiBoy101", "license":"CC BY 4.0", "license_url":"https://creativecommons.org/licenses/by/4.0/", "caption":"Exterior, photographed 2024"},
    "way/1211582154": {"property_name":"Four Points by Sheraton", "latitude":28.528336, "longitude":77.098865,
        "image_url":"https://thumb.wikimedia.org/wikipedia/commons/thumb/b/bf/Four_Points_hotel%2C_Delhi.jpg/960px-Four_Points_hotel%2C_Delhi.jpg",
        "file_url":"https://commons.wikimedia.org/wiki/File:Four_Points_hotel,_Delhi.jpg", "author":"Ravi Dwivedi", "license":"CC BY-SA 4.0", "license_url":"https://creativecommons.org/licenses/by-sa/4.0/", "caption":"Property signage, photographed 2023"},
}


def verified_photo(row):
    p=REVIEWED_PHOTOS.get(row.get("source_id")) if row.get("source")=="osm" else None
    if not p or row.get("name", "").casefold()!=p["property_name"].casefold(): return None
    if math.hypot(row["latitude"]-p["latitude"],row["longitude"]-p["longitude"])>0.003: return None
    return {k:v for k,v in p.items() if k not in {"property_name","latitude","longitude"}}


def planning_budget(category):
    """Give contextual budgets, never fabricate a rate for a named property."""
    if category in {"hostel", "guest_house", "guesthouse", "bed_and_breakfast", "budget_hotel"}:
        return {"min_inr": 750, "max_inr": 1500, "unit": "basic room or dorm bed/night", "basis": "India budget accommodation guide", "source_url": BUDGET_GUIDE}
    if category in {"resort", "luxury_hotel", "boutique_hotel", "heritage_hotel"}:
        return {"min_inr": 8500, "max_inr": 18500, "unit": "room/night", "basis": "India higher-comfort travel budget guide; not a classification of this property", "source_url": BUDGET_GUIDE}
    if category in {"hotel", "business_hotel", "motel", "inn"}:
        return {"min_inr": 2000, "max_inr": 10000, "unit": "room/night", "basis": "India illustrative budget-to-upscale hotel segments, not a property quote", "source_url": BUDGET_SOURCE}
    return None


def clean_osm(record):
    def field(key, maxlen):
        return str(record.get(key) or "").strip()[:maxlen]
    sid, name, category, release = (field("source_id", 80), field("name", 300), field("category", 100), field("source_release", 10))
    if not re.fullmatch(r"(?:node|way|relation)/[1-9][0-9]*", sid) or not name or category not in OSM_CATEGORIES:
        raise ValueError("Invalid OSM identity, name or category")
    date.fromisoformat(release)
    if record.get("country") != "IN":
        raise ValueError("Not explicitly in India extract")
    lat, lon = float(record["latitude"]), float(record["longitude"])
    if not (math.isfinite(lat) and math.isfinite(lon) and 6 <= lat <= 38 and 67 <= lon <= 98):
        raise ValueError("Invalid OSM coordinate")
    website = field("website", 500)
    try:
        url = urlsplit(website)
        if url.scheme not in ("http", "https") or not url.hostname or url.username or url.password:
            website = ""
    except ValueError:
        website = ""
    phone = field("phone", 80)
    if phone and not re.fullmatch(r"[+0-9 ()\-;.]+", phone):
        phone = ""
    return sid, name, category, field("locality", 150), field("region", 100), field("address", 500), field("postcode", 30), lat, lon, website, phone, release


def import_osm_snapshot(records, *, replace=False):
    rows = {}
    for record in records:
        row = clean_osm(record)
        if row[0] in rows:
            raise ValueError("Duplicate OSM identity")
        rows[row[0]] = row
    if not rows or len({r[-1] for r in rows.values()}) != 1:
        raise ValueError("Empty or mixed-release OSM import")
    fields = ",".join(OSM_FIELDS)
    values = ",".join("?" for _ in range(len(OSM_FIELDS) + 2))
    updates = ",".join(f"{c}=excluded.{c}" for c in OSM_FIELDS[1:])
    base = f"INSERT INTO india_osm_accommodation ({fields},imported_at,active) VALUES ({values}) ON CONFLICT(source_id) DO UPDATE SET {updates},imported_at=excluded.imported_at,active=1"
    now = time.time()
    with closing(connect()) as db, db:
        if replace:
            db.execute("UPDATE india_osm_accommodation SET active=0")
        ordered = list(rows.values())
        for start in range(0,len(ordered),50):
            chunk=ordered[start:start+50]
            sql=base.replace(f"VALUES ({values})", "VALUES "+",".join(f"({values})" for _ in chunk),1)
            db.execute(sql,tuple(v for r in chunk for v in (*r,now,1)))
    return len(rows)


def public_enabled():
    with closing(connect()) as db:
        row=db.execute("SELECT value_json FROM platform_settings WHERE key='app_branding'").fetchone()
    if not row: return False
    try: return json.loads(row['value_json']).get('website_hotel_discovery_enabled') is True
    except (ValueError,TypeError,AttributeError): return False


def search(q, *, source="all", category="", limit=25, offset=0, sort="relevance", scoped_to=None):
    q=q.strip()
    if sort not in {"relevance", "price_asc", "price_desc", "popularity"}:
        raise ValueError("Invalid sort")
    if not 2 <= len(q) <= 160 or source not in {"all", "osm", "overture"} or not 1 <= limit <= 50 or not 0 <= offset <= 100000:
        raise ValueError("Invalid search")
    tokens=q.lower().split()[:8]
    filters=["active=1"]
    args=[]
    state_code=STATE_CODES.get(q.lower())
    if scoped_to is not None:
        # Constrain both source queries before sorting or paging. A property
        # name or street containing a city name is not evidence of location.
        location = str(scoped_to.get("name") or "").strip().lower()
        if not location:
            raise ValueError("Missing destination scope")
        state = str(scoped_to.get("state") or "").strip().lower()
        if location in STATE_CODES:
            code = STATE_CODES[location]
            filters.append("lower(region) IN (?, ?, ?)")
            args.extend([location, code, "in-"+code])
        else:
            filters.append("lower(locality)=?")
            args.append(location)
            if state:
                code = STATE_CODES.get(state, state)
                filters.append("lower(region) IN (?, ?, ?)")
                args.extend([state,code,"in-"+code])
        if q.lower()==location:
            tokens=[]
    elif state_code:
        filters.append("(lower(region) IN (?, ?, ?) OR lower(locality)=? OR lower(address) LIKE ? ESCAPE '!')")
        args.extend([state_code,"in-"+state_code,q.lower(),q.lower(),"%"+q.lower()+"%"] )
        tokens=[]
    for token in tokens:
        escaped=token.replace("!","!!").replace("%","!%").replace("_","!_")
        fields=("name","locality","region","address","postcode")
        filters.append("("+" OR ".join(f"lower({c}) LIKE ? ESCAPE '!'" for c in fields)+")")
        args.extend(["%"+escaped+"%"]*len(fields))
    if category:
        # Normalized public categories, retain native source category in results.
        categories={"hotel":("hotel","business_hotel","luxury_hotel","budget_hotel","boutique_hotel","heritage_hotel","motel","inn"),"hostel":("hostel","youth_hostel"),"resort":("resort","beach_resort","ski_resort"),"guest_house":("guest_house","guesthouse","bed_and_breakfast","homestay"),"other":None}
        if category not in categories: raise ValueError("Invalid category")
        group=categories[category]
        if group is None:
            group=tuple(c for g in categories.values() if g for c in g)
            filters.append("category NOT IN ("+",".join("?" for _ in group)+")")
        else: filters.append("category IN ("+",".join("?" for _ in group)+")")
        args.extend(group)
    where=" AND ".join(filters)
    exact_where="active=1 AND lower(locality)=?"
    cols="source_id,name,category,locality,region,address,postcode,latitude,longitude,source_release"
    parts=[]; params=[]
    if source in ("all","overture"):
        # Prefer OSM only for an explicitly nearby exact-name match in combined view;
        # original Overture records remain independently searchable and licensed.
        dedup = ""
        if source == "all":
            dedup = " AND NOT EXISTS (SELECT 1 FROM india_osm_accommodation AS o WHERE o.active=1 AND lower(o.name)=lower(india_accommodation_directory.name) AND abs(o.latitude-india_accommodation_directory.latitude)<0.001 AND abs(o.longitude-india_accommodation_directory.longitude)<0.001 AND o.category=india_accommodation_directory.category AND (o.website<>'' OR india_accommodation_directory.website='') AND (o.phone<>'' OR india_accommodation_directory.phone=''))"
        parts.append(f"SELECT {cols}, website, phone, 'overture' AS source, confidence AS quality FROM india_accommodation_directory WHERE {{criteria}}{dedup}")
        params.extend(args)
    if source in ("all","osm"):
        parts.append(f"SELECT {cols}, website, phone, 'osm' AS source, 0.9 AS quality FROM india_osm_accommodation WHERE {{criteria}}")
        params.extend(args)
    # Stable pagination; no external service invocation or persisted cross-source merge.
    relevance = "CASE WHEN lower(locality)=? THEN 0 WHEN lower(region) IN (?,?,?) THEN 1 WHEN lower(name)=? THEN 2 WHEN lower(locality)=? THEN 3 ELSE 4 END, quality DESC, name, source, source_id"
    budget = """CASE WHEN category IN ('hostel','guest_house','guesthouse','bed_and_breakfast','budget_hotel') THEN 750
        WHEN category IN ('resort','luxury_hotel','boutique_hotel','heritage_hotel') THEN 8500
        WHEN category IN ('hotel','business_hotel','motel','inn') THEN 2000 ELSE NULL END"""
    # Sort the complete matching inventory before LIMIT/OFFSET, not the current page.
    order = relevance
    if sort in ("price_asc", "price_desc"):
        order = f"CASE WHEN ({budget}) IS NULL THEN 1 ELSE 0 END, ({budget}) " + ("ASC" if sort == "price_asc" else "DESC") + ", " + relevance
    popularity = "(SELECT COUNT(DISTINCT si.user_id) FROM saved_items si WHERE si.item_type='HOTEL_DIRECTORY' AND si.item_id=results.source || ':' || results.source_id)"
    if sort == "popularity":
        order = popularity + " DESC, " + relevance
    sql="SELECT * FROM ("+" UNION ALL ".join(parts)+") AS results ORDER BY "+order+" LIMIT ? OFFSET ?"

    ranking=(q.lower(),q.lower(),state_code or "__no_state__", "in-"+state_code if state_code else "__no_state__",q.lower(),"near "+q.lower(),limit+1,offset)
    with closing(connect()) as db:
        # Only use an exact-city page when it fills every requested position
        # plus the lookahead row. Otherwise retain the full relevance ranking.
        rows=[]
        if sort=="relevance" and scoped_to is None and not category and len(q.split())==1:
            rows=db.execute(sql.format(criteria=exact_where), (q.lower(),)*len(parts)+ranking).fetchall()
        if len(rows)<=limit:
            rows=db.execute(sql.format(criteria=where), (*params,*ranking)).fetchall()
    results=[]
    for item in rows[:limit]:
        row=dict(item); row.pop("quality",None)
        row.update(booking_supported=False,price_inr=None,available_rooms=None,availability_state="NOT_VERIFIED",planning_budget=planning_budget(row["category"]),photo=verified_photo(row))
        results.append(row)
    return {"results":results,"has_more":len(rows)>limit,"offset":offset,"limit":limit,"notice":NOTICE,"sort":sort,"popularity_basis":"Number of distinct RoamingIQ users who saved this listing; ties use relevance.",
            "attributions":[{"label":OSM_ATTRIBUTION,"url":OSM_LICENSE},{"label":"Overture Maps Foundation","url":OVERTURE_LICENSE}]}
