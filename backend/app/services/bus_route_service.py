import json
import logging
import os
import sqlite3
import time
from typing import List, Dict, Any, Optional, Tuple
from ..core.config import settings
from ..core.db import connect, is_production_environment

# Canonical City Aliases for robust spelling normalization
CANONICAL_CITIES = [
    {
        "id": "loc_beed",
        "name": "Beed",
        "state": "Maharashtra",
        "aliases": ["Bid", "Bhir", "BEED"]
    },
    {
        "id": "loc_pune",
        "name": "Pune",
        "state": "Maharashtra",
        "aliases": ["Poona", "PUN", "Swargate", "Wakad", "Shivajinagar"]
    },
    {
        "id": "loc_mumbai",
        "name": "Mumbai",
        "state": "Maharashtra",
        "aliases": ["Bombay", "BOM", "Dadar", "Bandra", "Thane", "Borivali"]
    },
    {
        "id": "loc_nashik",
        "name": "Nashik",
        "state": "Maharashtra",
        "aliases": ["Nasik", "ISK"]
    },
    {
        "id": "loc_kolhapur",
        "name": "Kolhapur",
        "state": "Maharashtra",
        "aliases": ["KOP", "Kolhapur City"]
    },
    {
        "id": "loc_nagpur",
        "name": "Nagpur",
        "state": "Maharashtra",
        "aliases": ["NAG", "Orange City"]
    },
    {
        "id": "loc_solapur",
        "name": "Solapur",
        "state": "Maharashtra",
        "aliases": ["Sholapur", "SLP"]
    },
    {
        "id": "loc_sambhajinagar",
        "name": "Chhatrapati Sambhajinagar",
        "state": "Maharashtra",
        "aliases": ["Aurangabad", "Chh. Sambhajinagar", "Chhatrapati Sambhajinagar (Aurangabad)", "Sambhajinagar", "IXU"]
    },
    {
        "id": "loc_latur",
        "name": "Latur",
        "state": "Maharashtra",
        "aliases": ["LTU"]
    },
    {
        "id": "loc_nanded",
        "name": "Nanded",
        "state": "Maharashtra",
        "aliases": ["NDC", "Nanded City"]
    },
    {
        "id": "loc_amravati",
        "name": "Amravati",
        "state": "Maharashtra",
        "aliases": ["Amraoti", "AMI"]
    },
    {
        "id": "loc_goa",
        "name": "Goa",
        "state": "Goa",
        "aliases": ["Panjim", "Mapusa", "Margao", "GOA", "Calangute", "Vasco"]
    },
    {
        "id": "loc_hyderabad",
        "name": "Hyderabad",
        "state": "Telangana",
        "aliases": ["Secunderabad", "HYD", "Cyberabad"]
    },
    {
        "id": "loc_ahmedabad",
        "name": "Ahmedabad",
        "state": "Gujarat",
        "aliases": ["Amdavad", "AMD"]
    },
    {
        "id": "loc_indore",
        "name": "Indore",
        "state": "Madhya Pradesh",
        "aliases": ["IDR"]
    },
    {
        "id": "loc_yavatmal",
        "name": "Yavatmal",
        "state": "Maharashtra",
        "aliases": ["Yeotmal", "YTL"]
    }
]

def normalize_city_identifier(input_str: str) -> Optional[Tuple[str, str]]:
    """
    Normalizes a user-supplied city string using aliases to return (city_id, canonical_name).
    E.g. 'Aurangabad' -> ('loc_sambhajinagar', 'Chhatrapati Sambhajinagar')
         'Sambhajinagar' -> ('loc_sambhajinagar', 'Chhatrapati Sambhajinagar')
         'Bid' -> ('loc_beed', 'Beed')
    """
    if not input_str:
        return None
    raw = input_str.strip().lower()
    for city in CANONICAL_CITIES:
        if raw == city["name"].lower():
            return (city["id"], city["name"])
        for alias in city["aliases"]:
            if raw == alias.lower():
                return (city["id"], city["name"])
            # Partial matching for clean prefix
            if len(raw) >= 3 and alias.lower().startswith(raw):
                return (city["id"], city["name"])
            if len(raw) >= 3 and raw.startswith(alias.lower()):
                return (city["id"], city["name"])
        if len(raw) >= 3 and city["name"].lower().startswith(raw):
            return (city["id"], city["name"])
    return None

class PrivateBusRouteService:
    logger = logging.getLogger(__name__)

    def __init__(self):
        if not is_production_environment() or settings.should_auto_migrate_on_startup():
            try:
                self.ensure_tables()
            except Exception:
                pass
        if not is_production_environment() or settings.should_seed_on_startup():
            try:
                self.seed_private_bus_database()
            except Exception:
                pass

    def ensure_tables(self, force: bool = False):
        if is_production_environment() and not (force or settings.should_auto_migrate_on_startup()):
            return
        with connect() as c:
            if getattr(c, "dialect", "sqlite") == "postgresql" and not force:
                return
            c.executescript("""
            CREATE TABLE IF NOT EXISTS canonical_cities (
                id TEXT PRIMARY KEY,
                name TEXT NOT NULL,
                state TEXT NOT NULL,
                aliases_json TEXT NOT NULL DEFAULT '[]',
                is_active INTEGER NOT NULL DEFAULT 1
            );

            CREATE TABLE IF NOT EXISTS private_bus_routes (
                id TEXT PRIMARY KEY,
                origin_city_id TEXT NOT NULL,
                destination_city_id TEXT NOT NULL,
                origin_name TEXT NOT NULL,
                destination_name TEXT NOT NULL,
                distance_km INTEGER DEFAULT 0,
                est_duration TEXT NOT NULL DEFAULT '',
                is_active INTEGER NOT NULL DEFAULT 1,
                created_at REAL NOT NULL,
                updated_at REAL NOT NULL,
                UNIQUE(origin_city_id, destination_city_id)
            );

            CREATE TABLE IF NOT EXISTS private_bus_schedules (
                id TEXT PRIMARY KEY,
                route_id TEXT NOT NULL,
                operator_id TEXT NOT NULL,
                operator_name TEXT NOT NULL,
                bus_type TEXT NOT NULL,
                vehicle_type TEXT NOT NULL DEFAULT '',
                departure_time TEXT NOT NULL,
                arrival_time TEXT NOT NULL,
                duration TEXT NOT NULL,
                min_fare_inr INTEGER NOT NULL,
                max_fare_inr INTEGER NOT NULL,
                typical_capacity TEXT NOT NULL,
                data_source TEXT NOT NULL DEFAULT 'REFERENCE_SCHEDULE',
                verification_status TEXT NOT NULL DEFAULT 'OPERATOR_VERIFIED',
                approval_status TEXT NOT NULL DEFAULT 'APPROVED',
                is_active INTEGER NOT NULL DEFAULT 1,
                is_live_connected INTEGER NOT NULL DEFAULT 0,
                live_available_seats INTEGER,
                booking_mode TEXT NOT NULL DEFAULT 'ASSISTED_BOOKING',
                updated_at REAL NOT NULL,
                last_updated_iso TEXT NOT NULL,
                FOREIGN KEY(route_id) REFERENCES private_bus_routes(id) ON DELETE CASCADE
            );
            """)

    def seed_private_bus_database(self, force: bool = False):
        if is_production_environment() and not (force or settings.should_seed_on_startup()):
            return
        fresh_clean = os.getenv("ROAMINGIQ_FRESH_START_CLEAN", "").strip().lower() in ("1", "true", "yes")
        now = time.time()
        iso_date = "2026-10-31T09:00:00Z"

        with connect() as c:
            # Seed canonical cities
            for city in CANONICAL_CITIES:
                c.execute("""
                INSERT OR IGNORE INTO canonical_cities (id, name, state, aliases_json, is_active)
                VALUES (?, ?, ?, ?, 1)
                """, (city["id"], city["name"], city["state"], json.dumps(city["aliases"])))

            if fresh_clean and not force:
                return

            # If routes already exist, skip re-seeding
            existing_count = c.execute("SELECT COUNT(*) FROM private_bus_schedules").fetchone()[0]
            if existing_count > 0:
                return

            # SEED DATA: All records from Reference Image 1 (Beed Source)
            beed_routes = [
                {
                    "dest_id": "loc_pune", "dest_name": "Pune", "dist": 250, "dur": "7h 00m",
                    "schedules": [
                        ("op_sangitam", "Sangitam Travels", "AC Sleeper", "10:00 PM", "05:30 AM", "7h 30m", 649, 750, "21 seats"),
                        ("op_yuvraaj", "Yuvraaj Luxury Bus", "AC Sleeper", "10:30 PM", "05:00 AM", "6h 30m", 571, 700, "31 seats"),
                        ("op_sapna", "Sapna Travels", "AC Sleeper", "07:30 PM", "02:59 AM", "7h 29m", 1200, 1400, "30 seats"),
                        ("op_azeem", "Azeem Tours & Travels", "AC Sleeper", "10:00 PM", "05:00 AM", "7h 00m", 800, 950, "30 seats"),
                        ("op_india", "India Travels", "AC Seater/Sleeper", "08:30 PM", "04:00 AM", "7h 30m", 700, 850, "30 seats")
                    ]
                },
                {
                    "dest_id": "loc_mumbai", "dest_name": "Mumbai", "dist": 390, "dur": "9h 30m",
                    "schedules": [
                        ("op_rsyadav", "RS Yadav Smart Bus", "AC Sleeper", "09:30 PM", "07:00 AM", "9h 30m", 750, 950, "32 seats"),
                        ("op_saharagold", "Sahara Gold Travels", "AC Sleeper", "08:45 PM", "06:30 AM", "9h 45m", 700, 900, "30 seats"),
                        ("op_maharaja", "Maharaja Tours & Travels", "AC Sleeper", "09:00 PM", "06:45 AM", "9h 45m", 750, 1000, "36 seats"),
                        ("op_sapna", "Sapna Travels", "AC Sleeper", "10:00 PM", "07:00 AM", "9h 00m", 800, 1100, "30 seats")
                    ]
                },
                {
                    "dest_id": "loc_nashik", "dest_name": "Nashik", "dist": 270, "dur": "6h 30m",
                    "schedules": [
                        ("op_nisarg", "Nisarg Travels", "AC Seater", "07:00 AM", "01:30 PM", "6h 30m", 500, 650, "40 seats"),
                        ("op_sr", "S.R. Travels", "AC Seater/Sleeper", "09:00 PM", "03:30 AM", "6h 30m", 600, 800, "30 seats"),
                        ("op_humsafar", "Humsafar Travels", "AC Sleeper", "10:30 PM", "04:45 AM", "6h 15m", 650, 850, "32 seats")
                    ]
                },
                {
                    "dest_id": "loc_kolhapur", "dest_name": "Kolhapur", "dist": 380, "dur": "9h 00m",
                    "schedules": [
                        ("op_classic", "Classic Bus & Transport", "AC Sleeper", "09:00 PM", "05:56 AM", "8h 56m", 745, 950, "30 seats"),
                        ("op_sangitam", "Sangitam Travels", "AC Sleeper", "08:30 PM", "05:30 AM", "9h 00m", 700, 900, "32 seats"),
                        ("op_golden", "Golden Tours & Travels", "AC Sleeper", "09:15 PM", "06:00 AM", "8h 45m", 750, 1000, "30 seats")
                    ]
                },
                {
                    "dest_id": "loc_nagpur", "dest_name": "Nagpur", "dist": 480, "dur": "9h 30m",
                    "schedules": [
                        ("op_khurana", "Khurana Travel Services", "AC Sleeper", "09:00 PM", "06:30 AM", "9h 30m", 1400, 1800, "36 seats"),
                        ("op_akshay", "Akshay Tours & Travels", "AC Sleeper", "08:45 PM", "06:15 AM", "9h 30m", 1300, 1700, "32 seats")
                    ]
                },
                {
                    "dest_id": "loc_solapur", "dest_name": "Solapur", "dist": 180, "dur": "4h 00m",
                    "schedules": [
                        ("op_hans", "Hans Travels", "AC Seater", "09:50 AM", "01:30 PM", "3h 40m", 519, 650, "40 seats"),
                        ("op_yuvraaj", "Yuvraaj Travels", "AC Seater", "01:30 PM", "05:30 PM", "4h 00m", 550, 700, "32 seats")
                    ]
                },
                {
                    "dest_id": "loc_sambhajinagar", "dest_name": "Chhatrapati Sambhajinagar", "dist": 130, "dur": "4h 30m",
                    "schedules": [
                        ("op_sangitam", "Sangitam Travels", "AC Seater", "08:00 AM", "12:30 PM", "4h 30m", 450, 600, "40 seats"),
                        ("op_azeem", "Azeem Tours & Travels", "AC Sleeper", "09:00 PM", "01:30 AM", "4h 30m", 600, 750, "32 seats")
                    ]
                },
                {
                    "dest_id": "loc_latur", "dest_name": "Latur", "dist": 130, "dur": "4h 00m",
                    "schedules": [
                        ("op_india", "India Travels", "AC Seater", "07:30 AM", "11:30 AM", "4h 00m", 400, 550, "40 seats"),
                        ("op_nisarg", "Nisarg Travels", "AC Seater", "02:30 PM", "06:30 PM", "4h 00m", 450, 600, "32 seats")
                    ]
                },
                {
                    "dest_id": "loc_nanded", "dest_name": "Nanded", "dist": 220, "dur": "5h 30m",
                    "schedules": [
                        ("op_maharaja", "Maharaja Tours & Travels", "AC Sleeper", "08:30 PM", "02:00 AM", "5h 30m", 650, 850, "32 seats"),
                        ("op_sr", "S.R. Travels", "AC Seater", "06:30 AM", "12:00 PM", "5h 30m", 500, 700, "40 seats")
                    ]
                }
            ]

            for r in beed_routes:
                route_id = f"route_beed_{r['dest_id'].replace('loc_', '')}"
                c.execute("""
                INSERT OR IGNORE INTO private_bus_routes (id, origin_city_id, destination_city_id, origin_name, destination_name, distance_km, est_duration, is_active, created_at, updated_at)
                VALUES (?, 'loc_beed', ?, 'Beed', ?, ?, ?, 1, ?, ?)
                """, (route_id, r["dest_id"], r["dest_name"], r["dist"], r["dur"], now, now))

                for idx, s in enumerate(r["schedules"]):
                    sched_id = f"sch_beed_{r['dest_id'].replace('loc_', '')}_{idx+1}"
                    c.execute("""
                    INSERT OR IGNORE INTO private_bus_schedules (
                        id, route_id, operator_id, operator_name, bus_type, departure_time, arrival_time, duration,
                        min_fare_inr, max_fare_inr, typical_capacity, data_source, verification_status, is_active,
                        is_live_connected, live_available_seats, booking_mode, updated_at, last_updated_iso
                    ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, 'REFERENCE_SCHEDULE', 'OPERATOR_VERIFIED', 1, 0, NULL, 'ASSISTED_BOOKING', ?, ?)
                    """, (
                        sched_id, route_id, s[0], s[1], s[2], s[3], s[4], s[5], s[6], s[7], s[8], now, iso_date
                    ))

            # SEED DATA: All records from Reference Image 2 (Pune Source)
            pune_routes = [
                {
                    "dest_id": "loc_mumbai", "dest_name": "Mumbai", "dist": 150, "dur": "3h 30m",
                    "schedules": [
                        ("op_purple", "Purple Bus", "AC Seater / AC Sleeper", "03:20 AM", "06:50 AM", "3h 30m", 189, 999, "20 - 42 seats"),
                        ("op_intrcity", "IntrCity SmartBus", "AC Sleeper", "05:00 AM", "08:30 AM", "3h 30m", 350, 999, "36 seats"),
                        ("op_vrl", "VRL Travels", "AC Sleeper", "10:30 AM", "02:30 PM", "4h 00m", 450, 999, "36 seats"),
                        ("op_neeta", "Neeta Tours & Travels", "AC Seater / AC Sleeper", "08:15 PM", "11:45 PM", "3h 30m", 250, 850, "40 seats"),
                        ("op_cityflo", "Cityflo (private)", "AC Seater", "06:00 AM", "09:15 AM", "3h 15m", 189, 650, "32 seats")
                    ]
                },
                {
                    "dest_id": "loc_nashik", "dest_name": "Nashik", "dist": 210, "dur": "5 - 7 hours",
                    "schedules": [
                        ("op_prasanna", "Prasanna Purple", "AC Seater / AC Sleeper", "11:30 PM", "05:30 AM", "6h 00m", 495, 800, "20 - 40 seats"),
                        ("op_shrinath", "Shrinath Travels", "AC Sleeper", "08:00 AM", "01:30 PM", "5h 30m", 500, 800, "36 seats"),
                        ("op_kaveri", "Kaveri Travels", "AC Seater / AC Sleeper", "01:00 PM", "07:00 PM", "6h 00m", 550, 800, "36 seats"),
                        ("op_orange", "Orange Travels", "AC Sleeper", "09:30 PM", "03:30 AM", "6h 00m", 600, 800, "32 seats")
                    ]
                },
                {
                    "dest_id": "loc_nagpur", "dest_name": "Nagpur", "dist": 710, "dur": "14 - 16 hours",
                    "schedules": [
                        ("op_prasanna", "Prasanna Purple", "AC Sleeper", "04:00 PM", "06:30 AM", "14h 30m", 1000, 1600, "24 - 40 seats"),
                        ("op_kaveri", "Kaveri Travels", "AC Sleeper", "07:00 PM", "10:00 AM", "15h 00m", 1100, 1600, "36 seats"),
                        ("op_shatabdi", "Shatabdi Travels", "AC Sleeper", "10:00 PM", "01:30 PM", "15h 30m", 1000, 1500, "36 seats"),
                        ("op_mahalaxmi", "Mahalaxmi Travels", "AC Sleeper", "05:30 PM", "08:30 AM", "15h 00m", 1100, 1600, "32 seats")
                    ]
                },
                {
                    "dest_id": "loc_amravati", "dest_name": "Amravati", "dist": 550, "dur": "11 - 12 hours",
                    "schedules": [
                        ("op_prasanna", "Prasanna Purple", "AC Seater / AC Sleeper", "04:30 PM", "03:30 AM", "11h 00m", 639, 1000, "24 - 40 seats"),
                        ("op_intrcity", "IntrCity SmartBus", "AC Sleeper", "06:30 PM", "05:30 AM", "11h 00m", 750, 1000, "36 seats"),
                        ("op_kaveri", "Kaveri Travels", "AC Sleeper", "08:30 PM", "08:00 AM", "11h 30m", 700, 1000, "36 seats"),
                        ("op_svr", "SVR Travels", "AC Seater / AC Sleeper", "05:30 PM", "05:00 AM", "11h 30m", 650, 950, "32 seats")
                    ]
                },
                {
                    "dest_id": "loc_goa", "dest_name": "Goa", "dist": 440, "dur": "10 - 12 hours",
                    "schedules": [
                        ("op_intrcity", "IntrCity SmartBus", "AC Sleeper", "06:00 PM", "04:30 AM", "10h 30m", 900, 1500, "20 - 40 seats"),
                        ("op_purple", "Purple Bus", "AC Sleeper", "07:30 PM", "06:00 AM", "10h 30m", 950, 1500, "36 seats"),
                        ("op_kaveri", "Kaveri Travels", "AC Sleeper", "08:00 PM", "06:30 AM", "10h 30m", 900, 1450, "36 seats"),
                        ("op_falcon", "Falcon Travels", "AC Sleeper", "09:30 PM", "08:00 AM", "10h 30m", 950, 1500, "32 seats"),
                        ("op_vrl", "VRL Travels (private)", "AC Sleeper", "09:00 PM", "07:30 AM", "10h 30m", 1000, 1500, "36 seats")
                    ]
                },
                {
                    "dest_id": "loc_hyderabad", "dest_name": "Hyderabad", "dist": 560, "dur": "10 - 12 hours",
                    "schedules": [
                        ("op_intrcity", "IntrCity SmartBus", "AC Sleeper", "07:00 PM", "05:30 AM", "10h 30m", 900, 1500, "24 - 40 seats"),
                        ("op_orange", "Orange Travels", "AC Sleeper", "08:30 PM", "07:00 AM", "10h 30m", 950, 1500, "36 seats"),
                        ("op_kaveri", "Kaveri Travels", "AC Sleeper", "09:30 PM", "08:30 AM", "11h 00m", 900, 1400, "36 seats"),
                        ("op_srs", "SRS Travels (private)", "AC Sleeper", "08:00 PM", "06:30 AM", "10h 30m", 900, 1450, "36 seats")
                    ]
                },
                {
                    "dest_id": "loc_kolhapur", "dest_name": "Kolhapur", "dist": 230, "dur": "6 - 8 hours",
                    "schedules": [
                        ("op_rk", "RK Travels", "AC Seater / AC Sleeper", "06:30 AM", "12:30 PM", "6h 00m", 400, 850, "30 - 42 seats"),
                        ("op_vishal", "Vishal Travels", "AC Seater / AC Sleeper", "10:00 AM", "04:30 PM", "6h 30m", 450, 900, "36 seats"),
                        ("op_kaveri", "Kaveri Travels", "AC Sleeper", "06:00 PM", "12:30 AM", "6h 30m", 500, 900, "36 seats"),
                        ("op_vrl", "VRL Travels (private)", "AC Sleeper", "09:30 PM", "04:00 AM", "6h 30m", 550, 900, "36 seats")
                    ]
                },
                {
                    "dest_id": "loc_solapur", "dest_name": "Solapur", "dist": 250, "dur": "4 - 6 hours",
                    "schedules": [
                        ("op_balaji", "Balaji Travels", "AC Seater / AC Sleeper", "07:00 AM", "11:30 AM", "4h 30m", 350, 650, "30 - 40 seats"),
                        ("op_kaveri", "Kaveri Travels", "AC Sleeper", "12:00 PM", "05:00 PM", "5h 00m", 450, 700, "36 seats"),
                        ("op_sai", "Sai Travels", "AC Seater / AC Sleeper", "06:30 PM", "11:00 PM", "4h 30m", 400, 700, "36 seats"),
                        ("op_vishal", "Vishal Travels", "AC Sleeper", "09:00 PM", "01:30 AM", "4h 30m", 450, 700, "36 seats"),
                        ("op_svr", "SVR Travels", "AC Seater", "08:00 AM", "12:30 PM", "4h 30m", 350, 600, "40 seats")
                    ]
                },
                {
                    "dest_id": "loc_latur", "dest_name": "Latur", "dist": 330, "dur": "6 - 8 hours",
                    "schedules": [
                        ("op_kaveri", "Kaveri Travels", "AC Sleeper", "08:00 PM", "02:30 AM", "6h 30m", 500, 1000, "30 - 40 seats"),
                        ("op_sai", "Sai Travels", "AC Sleeper", "09:30 PM", "04:00 AM", "6h 30m", 550, 1000, "36 seats"),
                        ("op_rk", "RK Travels", "AC Sleeper", "10:30 PM", "05:30 AM", "7h 00m", 550, 1000, "36 seats"),
                        ("op_balaji", "Balaji Travels (private)", "AC Sleeper", "09:00 PM", "03:30 AM", "6h 30m", 500, 950, "36 seats")
                    ]
                },
                {
                    "dest_id": "loc_nanded", "dest_name": "Nanded", "dist": 440, "dur": "8 - 10 hours",
                    "schedules": [
                        ("op_kaveri", "Kaveri Travels", "AC Sleeper", "08:30 PM", "05:00 AM", "8h 30m", 600, 1200, "30 - 40 seats"),
                        ("op_shatabdi", "Shatabdi Travels", "AC Sleeper", "10:00 PM", "06:30 AM", "8h 30m", 650, 1200, "36 seats"),
                        ("op_sai", "Sai Travels", "AC Sleeper", "09:00 PM", "05:30 AM", "8h 30m", 600, 1150, "36 seats"),
                        ("op_balaji", "Balaji Travels (private)", "AC Sleeper", "09:30 PM", "06:00 AM", "8h 30m", 600, 1100, "36 seats")
                    ]
                },
                {
                    "dest_id": "loc_ahmedabad", "dest_name": "Ahmedabad", "dist": 660, "dur": "10 - 12 hours",
                    "schedules": [
                        ("op_prasanna", "Prasanna Purple", "AC Sleeper", "06:30 PM", "05:00 AM", "10h 30m", 856, 1400, "24 - 40 seats"),
                        ("op_intrcity", "IntrCity SmartBus", "AC Sleeper", "08:00 PM", "06:30 AM", "10h 30m", 950, 1400, "36 seats"),
                        ("op_kaveri", "Kaveri Travels", "AC Sleeper", "09:30 PM", "08:00 AM", "10h 30m", 900, 1400, "36 seats"),
                        ("op_shrinath", "Shrinath Travels (private)", "AC Sleeper", "07:15 PM", "05:45 AM", "10h 30m", 856, 1350, "36 seats")
                    ]
                },
                {
                    "dest_id": "loc_indore", "dest_name": "Indore", "dist": 590, "dur": "10 - 12 hours",
                    "schedules": [
                        ("op_shatabdi", "Shatabdi Travels", "AC Seater / AC Sleeper", "05:30 PM", "04:00 AM", "10h 30m", 700, 1200, "24 - 40 seats"),
                        ("op_kaveri", "Kaveri Travels", "AC Sleeper", "08:00 PM", "06:30 AM", "10h 30m", 800, 1200, "36 seats"),
                        ("op_prasanna", "Prasanna Travels", "AC Sleeper", "10:00 PM", "08:30 AM", "10h 30m", 750, 1200, "36 seats"),
                        ("op_jagadamba", "Jagadamba Travels (private)", "AC Seater / AC Sleeper", "06:30 PM", "05:00 AM", "10h 30m", 700, 1150, "36 seats")
                    ]
                },
                {
                    "dest_id": "loc_yavatmal", "dest_name": "Yavatmal", "dist": 580, "dur": "12 - 14 hours",
                    "schedules": [
                        ("op_prasanna", "Prasanna Purple", "AC Seater / AC Sleeper", "06:30 PM", "07:00 AM", "12h 30m", 849, 1300, "24 - 40 seats"),
                        ("op_kaveri", "Kaveri Travels", "AC Sleeper", "08:30 PM", "09:00 AM", "12h 30m", 900, 1300, "36 seats"),
                        ("op_mahalaxmi", "Mahalaxmi Travels (private)", "AC Seater / AC Sleeper", "07:30 PM", "08:00 AM", "12h 30m", 850, 1250, "32 seats")
                    ]
                }
            ]

            for r in pune_routes:
                route_id = f"route_pune_{r['dest_id'].replace('loc_', '')}"
                c.execute("""
                INSERT OR IGNORE INTO private_bus_routes (id, origin_city_id, destination_city_id, origin_name, destination_name, distance_km, est_duration, is_active, created_at, updated_at)
                VALUES (?, 'loc_pune', ?, 'Pune', ?, ?, ?, 1, ?, ?)
                """, (route_id, r["dest_id"], r["dest_name"], r["dist"], r["dur"], now, now))

                for idx, s in enumerate(r["schedules"]):
                    sched_id = f"sch_pune_{r['dest_id'].replace('loc_', '')}_{idx+1}"
                    c.execute("""
                    INSERT OR IGNORE INTO private_bus_schedules (
                        id, route_id, operator_id, operator_name, bus_type, departure_time, arrival_time, duration,
                        min_fare_inr, max_fare_inr, typical_capacity, data_source, verification_status, is_active,
                        is_live_connected, live_available_seats, booking_mode, updated_at, last_updated_iso
                    ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, 'REFERENCE_SCHEDULE', 'OPERATOR_VERIFIED', 1, 0, NULL, 'ASSISTED_BOOKING', ?, ?)
                    """, (
                        sched_id, route_id, s[0], s[1], s[2], s[3], s[4], s[5], s[6], s[7], s[8], now, iso_date
                    ))

    def search_private_buses(self, origin: str, destination: str, date: str = "") -> List[Dict[str, Any]]:
        norm_orig = normalize_city_identifier(origin)
        norm_dest = normalize_city_identifier(destination)

        if not norm_orig or not norm_dest:
            return []

        orig_id, _ = norm_orig
        dest_id, _ = norm_dest

        with connect() as c:
            # Older production schemas may be missing the approval column added
            # by migration 003. Never bypass approval filtering in that state:
            # return no inventory until the schema is migrated, rather than 500.
            schedule_columns = {
                row["name"] for row in c.execute(
                    "PRAGMA table_info(private_bus_schedules)"
                ).fetchall()
            }
            if "approval_status" not in schedule_columns:
                self.logger.error(
                    "Private bus search unavailable: private_bus_schedules.approval_status "
                    "is missing; apply the approved database migration before serving inventory."
                )
                return []

            rows = c.execute("""
            SELECT
                s.id,
                s.route_id,
                r.origin_name AS origin,
                r.destination_name AS destination,
                r.origin_city_id,
                r.destination_city_id,
                s.operator_id,
                s.operator_name,
                s.bus_type,
                s.departure_time,
                s.arrival_time,
                s.duration,
                s.min_fare_inr,
                s.max_fare_inr,
                s.typical_capacity,
                s.data_source,
                s.verification_status,
                s.is_active,
                s.is_live_connected,
                s.live_available_seats,
                s.booking_mode,
                s.last_updated_iso
            FROM private_bus_schedules s
            JOIN private_bus_routes r ON s.route_id = r.id
            WHERE r.origin_city_id = ?
              AND r.destination_city_id = ?
              AND r.is_active = 1
              AND s.is_active = 1
              AND coalesce(s.approval_status, 'APPROVED') = 'APPROVED'
            ORDER BY s.min_fare_inr ASC
            """, (orig_id, dest_id)).fetchall()

            return [dict(row) for row in rows]

    def get_all_routes_summary(self) -> List[Dict[str, Any]]:
        with connect() as c:
            routes = c.execute("""
            SELECT
                r.id,
                r.origin_city_id,
                r.destination_city_id,
                r.origin_name,
                r.destination_name,
                r.distance_km,
                r.est_duration,
                r.is_active,
                r.updated_at,
                COUNT(s.id) AS operator_count,
                MIN(s.min_fare_inr) AS lowest_indicative_fare,
                MAX(s.max_fare_inr) AS highest_indicative_fare
            FROM private_bus_routes r
            LEFT JOIN private_bus_schedules s ON r.id = s.route_id AND s.is_active = 1
            GROUP BY r.id
            ORDER BY r.origin_name ASC, r.destination_name ASC
            """).fetchall()

            return [dict(r) for r in routes]

    def get_schedules_for_route(self, route_id: str) -> List[Dict[str, Any]]:
        with connect() as c:
            rows = c.execute("""
            SELECT * FROM private_bus_schedules
            WHERE route_id = ?
            ORDER BY min_fare_inr ASC
            """, (route_id,)).fetchall()
            return [dict(r) for r in rows]

    def update_schedule_status(self, schedule_id: str, is_active: bool, verification_status: Optional[str] = None) -> bool:
        with connect() as c:
            if verification_status:
                c.execute("""
                UPDATE private_bus_schedules
                SET is_active = ?, verification_status = ?, updated_at = ?, last_updated_iso = ?
                WHERE id = ?
                """, (1 if is_active else 0, verification_status, time.time(), "2026-10-31T09:00:00Z", schedule_id))
            else:
                c.execute("""
                UPDATE private_bus_schedules
                SET is_active = ?, updated_at = ?, last_updated_iso = ?
                WHERE id = ?
                """, (1 if is_active else 0, time.time(), "2026-10-31T09:00:00Z", schedule_id))
            return c.total_changes > 0

    def toggle_route_active(self, route_id: str, is_active: bool) -> bool:
        with connect() as c:
            c.execute("""
            UPDATE private_bus_routes
            SET is_active = ?, updated_at = ?
            WHERE id = ?
            """, (1 if is_active else 0, time.time(), route_id))
            return c.total_changes > 0

bus_route_service = PrivateBusRouteService()
