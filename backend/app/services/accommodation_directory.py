"""Read-only open-data directory. Never treated as sellable stays."""
from contextlib import closing
import re
import time
from typing import Iterable
from urllib.parse import urlsplit
from ..core.db import connect

ATTRIBUTION = "Overture Maps Foundation, overturemaps.org"
LICENSE_URL = "https://docs.overturemaps.org/attribution/"
NOTICE = "Directory listing only. Opening status, rates and room availability have not been verified by RoamingIQ."
COLUMNS = ("source_id", "name", "category", "locality", "region", "address", "postcode",
           "latitude", "longitude", "confidence", "operating_status", "website", "phone", "source_release")

def clean(record):
    if record.get("country") != "IN":
        raise ValueError("Non-India record")
    def field(k, maximum):
        value = str(record.get(k) or "").strip()
        if len(value) > maximum:
            raise ValueError(f"Field too long: {k}")
        return value
    sid, name, cat = field("source_id", 100), field("name", 300), field("category", 100)
    release = field("source_release", 32)
    lat, lon, confidence = (float(record[k]) for k in ("latitude", "longitude", "confidence"))
    status = field("operating_status", 40) or "unknown"
    if not sid or not name or not re.fullmatch(r"[a-z0-9_]+", cat) or not re.fullmatch(r"\d{4}-\d{2}-\d{2}\.\d+", release):
        raise ValueError("Missing/invalid source identity")
    if not (6 <= lat <= 38 and 67 <= lon <= 98 and 0 < confidence <= 1):
        raise ValueError("Invalid coordinates/confidence")
    if status == "permanently_closed":
        raise ValueError("Closed listing")
    website=str(record.get("website") or "").strip()[:500]
    try:
        parsed=urlsplit(website)
        if parsed.scheme not in ("http","https") or not parsed.hostname or parsed.username or parsed.password: website=""
    except ValueError: website=""
    phone=str(record.get("phone") or "").strip()[:80]
    if phone and not re.fullmatch(r"[+0-9 ()\-;.]+",phone): phone=""
    return (sid, name, cat, field("locality", 150), field("region", 100), field("address", 500),
            field("postcode", 30), lat, lon, confidence, status, website, phone, release)

def import_snapshot(rows: Iterable[dict], *, replace: bool = False):
    """Validate whole release before atomic import; preview subsets must never replace."""
    records = {}
    for row in rows:
        cleaned = clean(row)
        if cleaned[0] in records:
            raise ValueError("Duplicate source ID")
        records[cleaned[0]] = cleaned
    if not records:
        raise ValueError("Refusing empty import")
    if len({row[-1] for row in records.values()}) != 1:
        raise ValueError("Mixed source releases")
    # Keep this detached from operator stays and bookings.
    now = time.time()
    fields = ", ".join(COLUMNS)
    values = ", ".join("?" for _ in range(len(COLUMNS) + 2))
    updates = ", ".join(f"{c}=excluded.{c}" for c in COLUMNS[1:])
    sql = f"INSERT INTO india_accommodation_directory ({fields}, imported_at, active) VALUES ({values}) ON CONFLICT(source_id) DO UPDATE SET {updates}, imported_at=excluded.imported_at, active=1"
    with closing(connect()) as db, db:
        if replace:
            # Atomic refresh of open-data rows only, retaining removed rows as inactive.
            db.execute("UPDATE india_accommodation_directory SET active=0")
        batch = list(records.values())
        for start in range(0, len(batch), 50):
            chunk = batch[start:start + 50]
            placeholders = ", ".join(f"({values})" for _ in chunk)
            statement = sql.replace(f"VALUES ({values})", f"VALUES {placeholders}", 1)
            params = tuple(value for row in chunk for value in (*row, now, 1))
            db.execute(statement, params)
    return len(records)

def search(*, q="", category="", limit=30, offset=0):
    if not 1 <= limit <= 100 or not 0 <= offset <= 1000000:
        raise ValueError("Invalid pagination")
    filters, args = ["active=1"], []
    if q.strip():
        escaped = q.strip().lower().replace("!", "!!").replace("%", "!%").replace("_", "!_")
        term = "%" + escaped + "%"
        filters.append("(lower(name) LIKE ? ESCAPE '!' OR lower(locality) LIKE ? ESCAPE '!' OR lower(region) LIKE ? ESCAPE '!' OR lower(address) LIKE ? ESCAPE '!' OR lower(postcode) LIKE ? ESCAPE '!')")
        args.extend([term] * 5)
    if category:
        filters.append("category = ?")
        args.append(category)
    where = " AND ".join(filters)
    with closing(connect()) as db:
        rows = db.execute(f"SELECT {', '.join(COLUMNS)} FROM india_accommodation_directory WHERE {where} ORDER BY confidence DESC, name, source_id LIMIT ? OFFSET ?", (*args, limit + 1, offset)).fetchall()
    results = [dict(row) for row in rows[:limit]]
    for row in results:
        row.update({"booking_supported": False, "price_inr": None, "available_rooms": None,
                    "availability_state": "NOT_VERIFIED", "source": "Overture Places"})
    return {"results": results, "has_more": len(rows) > limit, "offset": offset, "limit": limit,
            "attribution": ATTRIBUTION, "license_url": LICENSE_URL, "notice": NOTICE}
