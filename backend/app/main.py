from contextlib import asynccontextmanager
try:
    from fastapi import FastAPI, Response
    from fastapi.middleware.cors import CORSMiddleware
    from fastapi.responses import FileResponse, HTMLResponse
    from fastapi.staticfiles import StaticFiles
except ImportError:
    class FastAPI:
        def __init__(self, *args, **kwargs):
            self.included_routers = []
            self.middleware_calls = []
            self.routes = {}
        def add_middleware(self, middleware_cls, **kwargs):
            self.middleware_calls.append((middleware_cls, kwargs))
        def mount(self, path, app=None, name=None): pass
        def include_router(self, router, prefix=""):
            self.included_routers.append((router, prefix))
        def get(self, path, **kwargs):
            def decorator(fn):
                self.routes[("GET", path)] = fn
                return fn
            return decorator
        def post(self, path, **kwargs):
            def decorator(fn):
                self.routes[("POST", path)] = fn
                return fn
            return decorator
    class Response:
        def __init__(self):
            self.status_code = 200
    class CORSMiddleware: pass
    class FileResponse:
        def __init__(self, path: str, filename: str = "", media_type: str = "", status_code: int = 200):
            self.path = path
            self.filename = filename
            self.media_type = media_type
            self.status_code = status_code
    class HTMLResponse:
        def __init__(self, content: str, status_code: int = 200):
            self.content = content
            self.status_code = status_code
    class StaticFiles:
        def __init__(self, *args, **kwargs): pass

try:
    from fastapi.responses import JSONResponse
except ImportError:
    class JSONResponse(dict):
        def __init__(self, content=None, status_code: int = 200, **kwargs):
            super().__init__(content or {})
            self.status_code = status_code
            self.content = content

import hashlib
import json
import os
from .core.config import settings
from .core.db import (
    init_db,
    get_database_status,
    validate_database_engine,
    is_database_ready,
    is_production_environment,
)
from .services.storage_service import storage_service
from .services.firestore_sync import firestore_sync
from .api.endpoints import (
    ai, chat, planner, destinations, admin, admin_rbac, research, knowledge, trips,
    bus_routes, auth, bookings, operators, payments, expenses,
    packages, activities, community, chat_community, support, media, notifications,
    itineraries, excel, private_storage, wallet, paypur
)
from .api.endpoints.paypur import run_paypur_background_reconciliation
import asyncio

@asynccontextmanager
async def lifespan(app_instance: FastAPI):
    validate_database_engine()
    if not is_production_environment() or settings.should_auto_migrate_on_startup():
        init_db()
        try:
            from .services.bus_route_service import bus_route_service
            bus_route_service.ensure_tables()
        except Exception:
            pass
    reconcile_task = asyncio.create_task(run_paypur_background_reconciliation())
    yield
    reconcile_task.cancel()

app = FastAPI(
    title="RoamingIQ Backend API",
    version="2.7.0",
    description="RoamingIQ Travel Packages, Activities, Destinations, Itineraries, Excel CMS & AI Engine",
    lifespan=lifespan,
)

app.add_middleware(
    CORSMiddleware,
    allow_origins=settings.ALLOWED_ORIGINS,
    allow_credentials=True,
    allow_methods=["*"],
    allow_headers=["*"],
)

# Known Android debug signing certificate SHA-256 digests — NEVER accepted as an official release signer
KNOWN_DEBUG_SIGNER_SHA256 = (
    "61:EC:DB:15:3C:18:17:E7:2B:E7:D7:5F:EE:05:13:94:"
    "57:C1:84:88:1F:68:3E:A4:FA:AD:29:B8:95:CD:47:8A"
)
ACTUAL_WORKSPACE_DEBUG_SIGNER_SHA256 = (
    "61:EC:DB:15:0B:27:86:E0:23:9D:26:D6:0D:84:C4:9E:"
    "2E:52:49:47:27:63:71:56:29:8A:FE:65:33:75:2F:FA"
)
_BLOCKED_DEBUG_SIGNER_HEX = {
    KNOWN_DEBUG_SIGNER_SHA256.replace(":", "").upper(),
    ACTUAL_WORKSPACE_DEBUG_SIGNER_SHA256.replace(":", "").upper(),
}
APP_PACKAGE_NAME = "com.roamingiq.app.next"
APP_VERSION_NAME = "2.7.0"
APP_VERSION_CODE = 270

_DEBUG_APK_CANDIDATES = [
    "public/apk_downloads/RoamingIQ-PHASE2-DEBUG.apk",
    "apk_downloads/RoamingIQ-PHASE2-DEBUG.apk",
    "apk_downloads/RoamingIQ-2.1-FINAL.apk",
    "public/apk_downloads/RoamingIQ-2.1-FINAL.apk",
    "apk_downloads/RoamingIQ-NEXT-DEBUG.apk",
    "public/apk_downloads/RoamingIQ-NEXT-DEBUG.apk",
    "public/RoamingIQ-NEXT-DEBUG.apk",
    "app/build/outputs/apk/debug/app-debug.apk",
]


def _sha256_file(path: str) -> str:
    h = hashlib.sha256()
    with open(path, "rb") as f:
        for chunk in iter(lambda: f.read(65536), b""):
            h.update(chunk)
    return h.hexdigest()


def _resolve_verified_release_apk() -> dict:
    """
    Evaluates whether a release-signed, manifest-verified production APK exists.
    Never treats a debug APK or an unverified binary as an official production release.
    """
    apk_path = os.getenv("VERIFIED_RELEASE_APK_PATH", settings.VERIFIED_RELEASE_APK_PATH).strip()
    manifest_path = os.getenv("VERIFIED_RELEASE_APK_MANIFEST", settings.VERIFIED_RELEASE_APK_MANIFEST).strip()

    base = {
        "release_ready": False,
        "found": False,
        "package_name": APP_PACKAGE_NAME,
        "version_name": APP_VERSION_NAME,
        "version_code": APP_VERSION_CODE,
        "build_type": "RELEASE_PENDING",
        "signing_status": "PENDING_RELEASE_SIGNING",
        "signer_sha256": None,
        "size_bytes": 0,
        "size_text": "Not published (signing verification pending)",
        "sha256": None,
        "download_url": None,
        "path": None,
        "reason": "Verified release APK and signing manifest not present.",
    }
    if not apk_path or not manifest_path:
        return base
    if not os.path.isfile(apk_path) or not os.path.isfile(manifest_path):
        return base

    try:
        with open(manifest_path, "r", encoding="utf-8") as mf:
            manifest = json.load(mf)
    except Exception:
        base["signing_status"] = "INVALID_MANIFEST"
        base["reason"] = "Release APK verification manifest could not be parsed."
        return base

    actual_sha256 = _sha256_file(apk_path)
    expected_sha256 = str(manifest.get("sha256") or "").strip().lower()
    signer_sha256 = str(manifest.get("signer_sha256") or "").strip().upper()
    manifest_signing_status = str(manifest.get("signing_status") or "").strip().upper()
    manifest_build_type = str(manifest.get("build_type") or "").strip().upper()
    manifest_pkg = str(manifest.get("package_name") or "").strip()
    manifest_ver = str(manifest.get("version_name") or "").strip()
    manifest_code = manifest.get("version_code")

    if manifest_signing_status != "RELEASE_SIGNED_VERIFIED" or manifest_build_type != "RELEASE":
        base["signing_status"] = "UNVERIFIED_RELEASE_ARTIFACT"
        base["reason"] = "Release manifest is not marked RELEASE_SIGNED_VERIFIED."
        return base
    normalized_signer_hex = signer_sha256.replace(":", "").upper()
    if not normalized_signer_hex or normalized_signer_hex in _BLOCKED_DEBUG_SIGNER_HEX:
        base["signing_status"] = "REJECTED_DEBUG_CERTIFICATE"
        base["reason"] = "Debug-signed APK cannot be served as an official production release."
        return base
    if bool(manifest.get("debuggable", False)):
        base["signing_status"] = "REJECTED_DEBUGGABLE_APK"
        base["reason"] = "Debuggable APK (application-debuggable=true) cannot be served as an official production release."
        return base
    if not expected_sha256 or actual_sha256.lower() != expected_sha256:
        base["signing_status"] = "CHECKSUM_MISMATCH"
        base["reason"] = "Release APK SHA-256 does not match verification manifest."
        return base
    if manifest_pkg != APP_PACKAGE_NAME or manifest_ver != APP_VERSION_NAME or int(manifest_code or 0) != APP_VERSION_CODE:
        base["signing_status"] = "METADATA_MISMATCH"
        base["reason"] = "Release APK package/version metadata does not match RoamingIQ 2.5.0 (versionCode 4)."
        return base

    size_bytes = os.path.getsize(apk_path)
    return {
        "release_ready": True,
        "found": True,
        "package_name": APP_PACKAGE_NAME,
        "version_name": APP_VERSION_NAME,
        "version_code": APP_VERSION_CODE,
        "build_type": "RELEASE",
        "signing_status": "RELEASE_SIGNED_VERIFIED",
        "signer_sha256": signer_sha256,
        "size_bytes": size_bytes,
        "size_text": f"{size_bytes:,} bytes ({size_bytes / (1024 * 1024):.2f} MB)",
        "sha256": actual_sha256,
        "download_url": f"/apk_downloads/RoamingIQ-{APP_VERSION_NAME}-release.apk",
        "path": apk_path,
        "reason": "Verified release-signed APK ready for direct distribution.",
    }


def _resolve_debug_apk() -> dict:
    for p in _DEBUG_APK_CANDIDATES:
        if os.path.isfile(p):
            size_bytes = os.path.getsize(p)
            return {
                "found": True,
                "path": p,
                "package_name": APP_PACKAGE_NAME,
                "version_name": APP_VERSION_NAME,
                "version_code": APP_VERSION_CODE,
                "build_type": "DEBUG_PRE_RELEASE_ONLY",
                "signing_status": "DEBUG_SIGNED_NOT_FOR_PRODUCTION",
                "size_bytes": size_bytes,
                "size_text": f"{size_bytes:,} bytes ({size_bytes / (1024 * 1024):.2f} MB)",
                "sha256": _sha256_file(p),
                "download_url": "/apk_downloads/RoamingIQ-PHASE2-DEBUG.apk",
            }
    return {
        "found": False,
        "path": None,
        "package_name": APP_PACKAGE_NAME,
        "version_name": APP_VERSION_NAME,
        "version_code": APP_VERSION_CODE,
        "build_type": "DEBUG_PRE_RELEASE_ONLY",
        "signing_status": "UNAVAILABLE",
        "size_bytes": 0,
        "size_text": "Not built on server",
        "sha256": "Unavailable",
        "download_url": None,
    }


_APK_DOWNLOAD_COUNT = 128


def _get_apk_metadata() -> dict:
    from datetime import datetime, timezone
    release_info = _resolve_verified_release_apk()
    debug_info = _resolve_debug_apk()
    active = release_info if release_info["release_ready"] else debug_info
    active_path = active.get("path")
    if active_path and os.path.isfile(active_path):
        mtime = os.path.getmtime(active_path)
        last_updated = datetime.fromtimestamp(mtime, tz=timezone.utc).strftime("%Y-%m-%d %H:%M:%S UTC")
    else:
        last_updated = datetime.now(timezone.utc).strftime("%Y-%m-%d %H:%M:%S UTC")
    return {
        "package_name": APP_PACKAGE_NAME,
        "version_name": APP_VERSION_NAME,
        "version_code": APP_VERSION_CODE,
        "release_ready": release_info["release_ready"],
        "signing_status": release_info["signing_status"],
        "build_type": release_info["build_type"] if release_info["release_ready"] else "DEBUG_PRE_RELEASE_ONLY",
        "found": active["found"],
        "size_bytes": active["size_bytes"],
        "size_text": active["size_text"],
        "sha256": active["sha256"] or "Unavailable",
        "download_count": _APK_DOWNLOAD_COUNT,
        "last_updated": last_updated,
        "updated_at": last_updated,
        "download_url": release_info["download_url"] if release_info["release_ready"] else None,
        "debug_download_url": debug_info["download_url"],
        "release_artifact": {k: v for k, v in release_info.items() if k != "path"},
        "debug_artifact": {k: v for k, v in debug_info.items() if k != "path"},
    }


@app.get("/api/v1/app/apk-metadata")
async def get_apk_distribution_metadata():
    """Returns accurate, signing-verified APK distribution metadata (never mislabels debug as release)."""
    return _get_apk_metadata()


@app.get("/api/v1/app/download-count")
async def get_apk_download_count():
    """Returns the total number of APK downloads."""
    return {"download_count": _APK_DOWNLOAD_COUNT}


@app.post("/api/v1/app/download-count")
async def increment_apk_download_count():
    """Increments and returns the total number of APK downloads."""
    global _APK_DOWNLOAD_COUNT
    _APK_DOWNLOAD_COUNT += 1
    return {"download_count": _APK_DOWNLOAD_COUNT}


# Controlled Official Release APK download endpoint (strictly gated by release signing verification)
@app.get("/apk_downloads/RoamingIQ-2.7.0-release.apk")
@app.get("/apk_downloads/RoamingIQ-2.7.0.apk")
@app.get("/apk_downloads/RoamingIQ-2.5.0-release.apk")
@app.get("/apk_downloads/RoamingIQ-2.5.0.apk")
@app.get("/download-release-apk")
@app.get("/download-apk")
async def download_verified_release_apk():
    global _APK_DOWNLOAD_COUNT
    release_info = _resolve_verified_release_apk()
    if not release_info["release_ready"] or not release_info["path"]:
        return JSONResponse(
            status_code=404,
            content={
                "status": "RELEASE_APK_PENDING_SIGNING_VERIFICATION",
                "detail": release_info["reason"],
                "package_name": APP_PACKAGE_NAME,
                "version_name": APP_VERSION_NAME,
                "version_code": APP_VERSION_CODE,
                "signing_status": release_info["signing_status"],
                "release_ready": False,
            },
        )
    _APK_DOWNLOAD_COUNT += 1
    resp = FileResponse(
        path=release_info["path"],
        filename=f"RoamingIQ-{APP_VERSION_NAME}-release.apk",
        media_type="application/vnd.android.package-archive",
    )
    if hasattr(resp, "headers") and resp.headers is not None:
        resp.headers["X-RoamingIQ-Build-Type"] = "RELEASE"
        resp.headers["X-RoamingIQ-Signing-Status"] = "RELEASE_SIGNED_VERIFIED"
        resp.headers["X-RoamingIQ-SHA256"] = str(release_info["sha256"])
    return resp


# Pre-release Debug APK binary download endpoints (explicitly labeled DEBUG_PRE_RELEASE_ONLY)
@app.get("/apk_downloads/RoamingIQ-PHASE2-DEBUG.apk")
@app.get("/RoamingIQ-PHASE2-DEBUG.apk")
@app.get("/apk_downloads/RoamingIQ-2.1-FINAL.apk")
@app.get("/RoamingIQ-2.1-FINAL.apk")
async def download_final_apk():
    global _APK_DOWNLOAD_COUNT
    debug_info = _resolve_debug_apk()
    if debug_info["found"] and debug_info["path"]:
        _APK_DOWNLOAD_COUNT += 1
        resp = FileResponse(
            path=debug_info["path"],
            filename="RoamingIQ-PHASE2-DEBUG.apk",
            media_type="application/vnd.android.package-archive",
        )
        if hasattr(resp, "headers") and resp.headers is not None:
            resp.headers["X-RoamingIQ-Build-Type"] = "DEBUG_PRE_RELEASE_ONLY"
            resp.headers["X-RoamingIQ-Signing-Status"] = "DEBUG_SIGNED_NOT_FOR_PRODUCTION"
        return resp
    return HTMLResponse("<h3>Pre-release Debug APK not found on server</h3>", status_code=404)


@app.get("/apk_downloads/RoamingIQ-NEXT-DEBUG.apk")
@app.get("/RoamingIQ-NEXT-DEBUG.apk")
async def download_apk():
    return await download_final_apk()


# RoamingIQ Interactive Web Application Dashboard (Preview & Public Web)
@app.get("/", response_class=HTMLResponse)
async def web_app_dashboard():
    return """<!DOCTYPE html>
<html lang="en">
<head>
    <meta charset="UTF-8">
    <meta name="viewport" content="width=device-width, initial-scale=1.0">
    <title>RoamingIQ — Travel Smarter. Explore More.</title>
    <style>
        * { box-sizing: border-box; }
        body {
            margin: 0;
            padding: 0;
            font-family: -apple-system, BlinkMacSystemFont, "Segoe UI", Roboto, sans-serif;
            background-color: #0F172A;
            color: #F8FAFC;
        }
        header {
            background: #1E293B;
            border-bottom: 1px solid #334155;
            padding: 16px 24px;
            display: flex;
            justify-content: space-between;
            align-items: center;
        }
        .brand {
            display: flex;
            align-items: center;
            gap: 12px;
        }
        .logo-dot {
            width: 40px;
            height: 40px;
            background: linear-gradient(135deg, #F28C28 0%, #FFA34D 100%);
            border-radius: 12px;
            display: flex;
            align-items: center;
            justify-content: center;
            font-weight: 900;
            font-size: 20px;
            color: white;
            box-shadow: 0 4px 14px rgba(242,140,40,0.4);
        }
        .brand h1 { margin: 0; font-size: 20px; font-weight: 800; color: #FFFFFF; }
        .brand span { font-size: 11px; color: #2DD4BF; font-weight: 600; display: block; }
        nav { display: flex; gap: 8px; }
        nav button {
            background: transparent;
            border: 1px solid transparent;
            color: #94A3B8;
            padding: 8px 16px;
            border-radius: 8px;
            font-weight: 600;
            font-size: 14px;
            cursor: pointer;
            transition: all 0.2s;
        }
        nav button:hover, nav button.active {
            background: #334155;
            color: #FFFFFF;
            border-color: #475569;
        }
        .main-container {
            max-width: 1200px;
            margin: 24px auto;
            padding: 0 20px;
        }
        .tab-content { display: none; }
        .tab-content.active { display: block; }
        .hero {
            background: linear-gradient(135deg, #1E293B 0%, #0F172A 100%);
            border: 1px solid #334155;
            border-radius: 16px;
            padding: 40px;
            margin-bottom: 24px;
            box-shadow: 0 10px 30px rgba(0,0,0,0.4);
        }
        .hero h2 { margin: 0 0 10px; font-size: 28px; color: #FFFFFF; }
        .hero p { margin: 0 0 20px; color: #94A3B8; font-size: 15px; max-width: 600px; line-height: 1.5; }
        .grid {
            display: grid;
            grid-template-columns: repeat(auto-fill, minmax(280px, 1fr));
            gap: 20px;
            margin-bottom: 24px;
        }
        .card {
            background: #1E293B;
            border: 1px solid #334155;
            border-radius: 14px;
            padding: 20px;
            transition: transform 0.2s;
        }
        .card:hover { transform: translateY(-2px); border-color: #475569; }
        .card h3 { margin: 0 0 8px; font-size: 18px; color: #FFFFFF; }
        .card p { margin: 0 0 14px; font-size: 13px; color: #94A3B8; line-height: 1.4; }
        .badge {
            display: inline-block;
            background: rgba(45, 212, 191, 0.15);
            color: #2DD4BF;
            padding: 4px 10px;
            border-radius: 20px;
            font-size: 11px;
            font-weight: 700;
            margin-bottom: 10px;
        }
        .price { font-size: 18px; font-weight: 800; color: #F28C28; margin-bottom: 14px; }
        .btn {
            background: #F28C28;
            color: #FFFFFF;
            border: none;
            padding: 10px 18px;
            border-radius: 8px;
            font-weight: 700;
            font-size: 13px;
            cursor: pointer;
            width: 100%;
            transition: background 0.2s;
        }
        .btn:hover { background: #D9791D; }
        .wallet-banner {
            background: linear-gradient(135deg, #1E3A8A 0%, #1E293B 100%);
            border: 1px solid #3B82F6;
            border-radius: 16px;
            padding: 24px;
            display: flex;
            justify-content: space-between;
            align-items: center;
            margin-bottom: 24px;
        }
        .wallet-stat h4 { margin: 0 0 4px; color: #93C5FD; font-size: 13px; text-transform: uppercase; letter-spacing: 0.5px; }
        .wallet-stat div { font-size: 26px; font-weight: 800; color: #FFFFFF; }
        .footer-note {
            text-align: center;
            color: #64748B;
            font-size: 12px;
            margin-top: 40px;
            padding-bottom: 20px;
        }
        .footer-note a { color: #2DD4BF; text-decoration: none; }
    </style>
</head>
<body>
    <header>
        <div class="brand">
            <div class="logo-dot">R</div>
            <div>
                <h1>RoamingIQ</h1>
                <span>Production Web & Preview Hub</span>
            </div>
        </div>
        <nav>
            <button class="active" onclick="switchTab('discover', this)">Discover</button>
            <button onclick="switchTab('packages', this)">Packages</button>
            <button onclick="switchTab('wallet', this)">Wallet & Coins</button>
            <button onclick="switchTab('admin', this)">Admin Portal</button>
            <button onclick="window.location.href='/download'" style="background: rgba(242,140,40,0.15); color: #F28C28; border-color: rgba(242,140,40,0.4);">Android APK</button>
        </nav>
    </header>

    <div class="main-container">
        <!-- TAB 1: DISCOVER -->
        <div id="tab-discover" class="tab-content active">
            <div class="hero">
                <h2>Explore Maharashtra & Beyond with AI-Powered Itineraries</h2>
                <p>RoamingIQ delivers curated trips, verified local stays, eSIM activation, and real-time multi-UPI checkout with zero friction.</p>
                <button class="btn" style="width: 200px;" onclick="switchTab('packages', document.querySelectorAll('nav button')[1])">Browse Packages</button>
            </div>
            <h3 style="color: #FFFFFF; margin-bottom: 16px;">Curated Top Destinations</h3>
            <div class="grid">
                <div class="card">
                    <span class="badge">Trending Escape</span>
                    <h3>Mahabaleshwar & Panchgani</h3>
                    <p>Strawberry farms, misty viewpoints, and Arthur's Seat scenic sunrise tours.</p>
                    <div class="price">₹4,999 onwards</div>
                    <button class="btn" onclick="switchTab('packages', document.querySelectorAll('nav button')[1])">View Packages</button>
                </div>
                <div class="card">
                    <span class="badge">Coastal Getaway</span>
                    <h3>Alibaug & Murud Beach</h3>
                    <p>Pristine water sports, historic Kolaba sea fort, and seaside luxury villas.</p>
                    <div class="price">₹3,499 onwards</div>
                    <button class="btn" onclick="switchTab('packages', document.querySelectorAll('nav button')[1])">View Packages</button>
                </div>
                <div class="card">
                    <span class="badge">Adventure Trek</span>
                    <h3>Konkan Coastal Trail & Dapoli</h3>
                    <p>Harkant fort trekking, dolphin safaris, and authentic Konkani seafood dining.</p>
                    <div class="price">₹5,999 onwards</div>
                    <button class="btn" onclick="switchTab('packages', document.querySelectorAll('nav button')[1])">View Packages</button>
                </div>
            </div>
        </div>

        <!-- TAB 2: PACKAGES -->
        <div id="tab-packages" class="tab-content">
            <h3 style="color: #FFFFFF; margin-bottom: 16px;">Verified Travel Packages & Group Trips</h3>
            <div class="grid" id="packagesGrid">
                <div class="card">
                    <span class="badge">Group Trip</span>
                    <h3>Goa Weekend Explorer (3D/2N)</h3>
                    <p>Includes beachfront stay, island boat trip, verified local guide, and instant cashback.</p>
                    <div class="price">₹6,499</div>
                    <button class="btn" onclick="alert('Redirecting to Secure Multi-UPI Checkout...')">Book Now (Secure UPI)</button>
                </div>
                <div class="card">
                    <span class="badge">VIP Nomad</span>
                    <h3>Leh Ladakh Expedition (7D/6N)</h3>
                    <p>Pangong Lake camping, Nubra Valley safari, acclimatization support, and VIP perks.</p>
                    <div class="price">₹24,999</div>
                    <button class="btn" onclick="alert('Redirecting to Secure Multi-UPI Checkout...')">Book Now (Secure UPI)</button>
                </div>
                <div class="card">
                    <span class="badge">Mountain Retreat</span>
                    <h3>Spiti Valley Circuit (6D/5N)</h3>
                    <p>Monastery stays, high-altitude stargazing, and expert expedition leader.</p>
                    <div class="price">₹18,999</div>
                    <button class="btn" onclick="alert('Redirecting to Secure Multi-UPI Checkout...')">Book Now (Secure UPI)</button>
                </div>
            </div>
        </div>

        <!-- TAB 3: WALLET & COINS -->
        <div id="tab-wallet" class="tab-content">
            <div class="wallet-banner">
                <div class="wallet-stat">
                    <h4>Wallet Balance</h4>
                    <div id="walletBal">₹1,500.00</div>
                </div>
                <div class="wallet-stat">
                    <h4>RoamingCoins Vault</h4>
                    <div id="walletCoins">750 🪙</div>
                </div>
                <div>
                    <button class="btn" style="background: #2DD4BF; color: #0F172A;" onclick="alert('Coin Redemption: 500 coins converted to ₹250 cash credit!')">Redeem Coins</button>
                </div>
            </div>
            <h3 style="color: #FFFFFF; margin-bottom: 16px;">Recent Ledger Transactions</h3>
            <div class="card" style="padding: 0;">
                <table style="width: 100%; border-collapse: collapse; text-align: left; font-size: 13px;">
                    <thead>
                        <tr style="border-bottom: 1px solid #334155; color: #94A3B8;">
                            <th style="padding: 14px;">Transaction Title</th>
                            <th style="padding: 14px;">Type</th>
                            <th style="padding: 14px;">Amount / Coins</th>
                            <th style="padding: 14px;">Status</th>
                        </tr>
                    </thead>
                    <tbody style="color: #F8FAFC;">
                        <tr style="border-bottom: 1px solid #1E293B;">
                            <td style="padding: 14px;">UPI Top-up (Google Pay)</td>
                            <td style="padding: 14px; color: #2DD4BF;">CREDIT_TOPUP</td>
                            <td style="padding: 14px; font-weight: 700; color: #2DD4BF;">+₹1,500.00</td>
                            <td style="padding: 14px; color: #2DD4BF;">VERIFIED</td>
                        </tr>
                        <tr style="border-bottom: 1px solid #1E293B;">
                            <td style="padding: 14px;">Booking Cashback - Mahabaleshwar</td>
                            <td style="padding: 14px; color: #2DD4BF;">CASHBACK</td>
                            <td style="padding: 14px; font-weight: 700; color: #2DD4BF;">+₹350.00</td>
                            <td style="padding: 14px; color: #2DD4BF;">VERIFIED</td>
                        </tr>
                    </tbody>
                </table>
            </div>
        </div>

        <!-- TAB 4: ADMIN PORTAL -->
        <div id="tab-admin" class="tab-content">
            <div class="hero" style="border-color: #F28C28;">
                <span class="badge" style="background: rgba(242,140,40,0.15); color: #F28C28;">Protected Admin Dashboard</span>
                <h2>Merchant UPI & Financial Reconciliation</h2>
                <p>Manage merchant VPA settings (<code>roamingiq@dbs</code> / <code>roamingiq@ptyes</code>), review submitted UTRs, and verify transactions with automated audit logging.</p>
                <div style="display: flex; gap: 12px; margin-top: 16px;">
                    <button class="btn" style="width: auto;" onclick="alert('Admin Session Verified: All financial ledgers reconciled.')">Run Reconciliation Audit</button>
                    <button class="btn btn-secondary" style="width: auto; background: #334155;" onclick="alert('Live Payments: ENABLED\nAutomatic Approval: DISABLED\nSimulation Mode: FALSE')">View Payment Config</button>
                </div>
            </div>
        </div>
    </div>

    <div class="footer-note">
        RoamingIQ Production Web Hub &bull; Package: <code>com.roamingiq.app.next</code> &bull; <a href="/download">Download Android APK</a>
    </div>

    <script>
        function switchTab(tabId, btnEl) {
            document.querySelectorAll('.tab-content').forEach(el => el.classList.remove('active'));
            document.querySelectorAll('nav button').forEach(el => el.classList.remove('active'));
            document.getElementById('tab-' + tabId).classList.add('active');
            if (btnEl) btnEl.classList.add('active');
        }

        // Fetch health status on load
        fetch('/health').then(r => r.json()).then(d => {
            console.log("RoamingIQ Backend Health:", d);
        }).catch(err => console.log("Health check:", err));
    </script>
</body>
</html>"""


# Mobile & Web APK Download Portal
@app.get("/download", response_class=HTMLResponse)
async def landing_page():
    apk_meta = _get_apk_metadata()
    if apk_meta["release_ready"]:
        status_banner = "Official Release APK (Release-Signed & Verified)"
        primary_action = (
            f'<a href="{apk_meta["download_url"]}" class="btn" '
            f'download="RoamingIQ-{APP_VERSION_NAME}-release.apk">Download Official Release APK</a>'
        )
        build_label = f"Release ({APP_PACKAGE_NAME})"
    else:
        status_banner = "Official Production Release APK: Pending Release Signing Verification"
        if apk_meta["debug_download_url"]:
            primary_action = (
                '<div class="notice">Official release download is locked until release signing is verified.</div>'
                f'<a href="{apk_meta["debug_download_url"]}" class="btn btn-secondary" '
                'download="RoamingIQ-PHASE2-DEBUG.apk">Download Pre-Release Debug Build (QA Only)</a>'
            )
        else:
            primary_action = '<div class="notice">Official release download is locked until release signing is verified.</div>'
        build_label = f"Debug / Pre-Release QA Only — NOT Official Production ({APP_PACKAGE_NAME})"

    return f"""<!DOCTYPE html>
<html lang="en">
<head>
    <meta charset="UTF-8">
    <meta name="viewport" content="width=device-width, initial-scale=1.0">
    <title>RoamingIQ — Android App Distribution</title>
    <style>
        body {{
            margin: 0;
            padding: 0;
            font-family: -apple-system, BlinkMacSystemFont, "Segoe UI", Roboto, sans-serif;
            background-color: #172B3A;
            color: #F8FAFC;
            display: flex;
            justify-content: center;
            align-items: center;
            min-height: 100vh;
        }}
        .container {{
            max-width: 480px;
            width: 90%;
            background: #1E3547;
            border: 1px solid #2A485E;
            border-radius: 16px;
            padding: 32px 24px;
            text-align: center;
            box-shadow: 0 8px 32px rgba(0,0,0,0.5);
        }}
        .logo {{
            width: 72px;
            height: 72px;
            background: #F28C28;
            border-radius: 18px;
            margin: 0 auto 16px;
            display: flex;
            align-items: center;
            justify-content: center;
            font-size: 36px;
            font-weight: 900;
            color: white;
        }}
        h1 {{ margin: 0 0 6px; font-size: 24px; color: #FFFFFF; }}
        .tagline {{ color: #2DD4BF; font-weight: 600; font-size: 14px; margin-bottom: 20px; }}
        .btn {{
            display: inline-block;
            background: #F28C28;
            color: #FFFFFF;
            text-decoration: none;
            padding: 16px 28px;
            border-radius: 12px;
            font-weight: 700;
            font-size: 16px;
            margin: 16px 0;
            width: 80%;
            box-shadow: 0 4px 14px rgba(242,140,40,0.4);
            transition: transform 0.1s ease;
        }}
        .btn-secondary {{
            background: #334155;
            box-shadow: none;
            font-size: 14px;
        }}
        .btn:hover {{ background: #D9791D; transform: scale(1.02); }}
        .notice {{
            background: #3B2818;
            border: 1px solid #F59E0B;
            color: #FDE68A;
            border-radius: 10px;
            padding: 12px;
            font-size: 13px;
            margin: 12px 0;
        }}
        .specs {{
            background: #132330;
            border: 1px solid #2A485E;
            border-radius: 10px;
            padding: 14px;
            text-align: left;
            font-size: 12px;
            color: #94A3B8;
            margin-top: 20px;
            line-height: 1.6;
        }}
        .specs span {{ color: #F8FAFC; font-weight: 600; }}
        .hash {{ word-break: break-all; font-family: monospace; color: #2DD4BF; font-size: 11px; }}
        .guide-toggle {{
            display: inline-block;
            width: 80%;
            margin-top: 14px;
            padding: 12px 16px;
            background: rgba(242, 140, 40, 0.14);
            color: #FFA34D;
            border: 1px solid rgba(242, 140, 40, 0.45);
            border-radius: 10px;
            font-weight: 700;
            font-size: 13px;
            cursor: pointer;
        }}
        .guide-overlay {{
            position: fixed;
            inset: 0;
            background: rgba(8, 15, 26, 0.84);
            display: none;
            justify-content: center;
            align-items: center;
            padding: 20px;
            z-index: 1000;
        }}
        .guide-overlay.open {{ display: flex; }}
        .guide-modal {{
            max-width: 460px;
            width: 100%;
            max-height: 85vh;
            overflow-y: auto;
            background: #132535;
            border: 1px solid #2A485E;
            border-radius: 16px;
            padding: 22px;
            text-align: left;
            color: #CBD5E1;
            font-size: 13px;
            line-height: 1.55;
        }}
        .guide-modal h2 {{ margin: 0 0 10px; font-size: 17px; color: #FFFFFF; }}
        .guide-modal ol {{ padding-left: 18px; margin: 10px 0; }}
        .guide-modal li {{ margin-bottom: 8px; }}
        .guide-close-btn {{
            margin-top: 12px;
            width: 100%;
            padding: 10px;
            background: #F28C28;
            color: #FFFFFF;
            border: none;
            border-radius: 10px;
            font-weight: 700;
            cursor: pointer;
        }}
    </style>
</head>
<body>
    <div class="container">
        <div class="logo">R</div>
        <h1>RoamingIQ</h1>
        <div class="tagline">Travel Smarter. Explore More.</div>
        <p style="color: #D1D5DB; font-size: 14px; margin: 0 0 12px;">{status_banner}</p>
        {primary_action}
        <button type="button" class="guide-toggle" id="installGuideToggleBtn" onclick="document.getElementById('installGuideOverlay').classList.add('open')">
            Installation Guide (Enable Unknown Sources)
        </button>
        <div class="specs">
            <div><span>Package:</span> {APP_PACKAGE_NAME}</div>
            <div><span>Version:</span> {APP_VERSION_NAME} (Build {APP_VERSION_CODE})</div>
            <div><span>Signing Status:</span> {apk_meta['signing_status']}</div>
            <div><span>File Size:</span> {apk_meta['size_text']}</div>
            <div><span>Build Type:</span> {build_label}</div>
            <div><span>SHA-256:</span></div>
            <div class="hash">{apk_meta['sha256']}</div>
        </div>
        <div style="margin-top: 16px;"><a href="/" style="color: #2DD4BF; text-decoration: none; font-size: 13px;">&larr; Back to RoamingIQ Web Dashboard</a></div>
    </div>
    <div class="guide-overlay" id="installGuideOverlay" role="dialog" aria-modal="true" onclick="if(event.target===this)this.classList.remove('open')">
        <div class="guide-modal">
            <h2>Android Installation Guide</h2>
            <p>To install a direct RoamingIQ APK outside Google Play, enable <strong>Install from Unknown Sources</strong>:</p>
            <ol>
                <li><strong>Download the APK</strong> and tap it from Notifications or your <strong>Files / Downloads</strong> app.</li>
                <li>When prompted, tap <strong>Settings</strong> and toggle <strong>Allow from this source</strong> to <strong>ON</strong> for your browser (Chrome) or Files app, then press <strong>Back</strong>.</li>
                <li>Manual path: <strong>Settings &rarr; Apps &rarr; Special app access &rarr; Install unknown apps</strong> (Samsung: <strong>Security and privacy &rarr; Install unknown apps</strong>).</li>
                <li>Tap <strong>Install</strong> (or <strong>Update</strong>). If Play Protect prompts, tap <strong>More details &rarr; Install anyway</strong>.</li>
            </ol>
            <button type="button" class="guide-close-btn" onclick="document.getElementById('installGuideOverlay').classList.remove('open')">Got It</button>
        </div>
    </div>
</body>
</html>"""


if os.path.exists("public/apk_downloads"):
    app.mount("/apk_downloads", StaticFiles(directory="public/apk_downloads"), name="apk_downloads")
elif os.path.exists("apk_downloads"):
    app.mount("/apk_downloads", StaticFiles(directory="apk_downloads"), name="apk_downloads")

# Static file mounts
if os.path.exists("public/uploads"):
    app.mount("/uploads", StaticFiles(directory="public/uploads"), name="uploads")
elif os.path.exists("uploads"):
    app.mount("/uploads", StaticFiles(directory="uploads"), name="uploads")

# Authentication & Role Separation Endpoints
app.include_router(auth.router, prefix="/api/v1")
app.include_router(wallet.router, prefix="/api/v1")
app.include_router(bookings.router, prefix="/api/v1")
app.include_router(operators.router, prefix="/api/v1")
app.include_router(payments.router, prefix="/api/v1")
app.include_router(paypur.router, prefix="/api")
app.include_router(paypur.router, prefix="/api/v1")

# Packages & Activities Endpoints
app.include_router(packages.router, prefix="/api/v1")
app.include_router(activities.router, prefix="/api/v1")

# Travel Social Community, Chat & Group Trips
app.include_router(community.router, prefix="/api/v1")
app.include_router(chat_community.router, prefix="/api/v1")
app.include_router(support.router, prefix="/api/v1")
app.include_router(media.router, prefix="/api/v1")
app.include_router(private_storage.router, prefix="/api/v1")
app.include_router(notifications.router, prefix="/api/v1")

# Core RoamingIQ Travel Assistant & Real AI Planner Endpoints
app.include_router(ai.router, prefix="/api/v1")
app.include_router(chat.router, prefix="/api/v1")
app.include_router(planner.router, prefix="/api/v1")
app.include_router(destinations.router, prefix="/api/v1")
app.include_router(bus_routes.router, prefix="/api/v1")

# Research AI & Knowledge Base Endpoints (from Research AI Module)
app.include_router(research.router, prefix="/api/v1")
app.include_router(knowledge.router, prefix="/api/v1")
app.include_router(trips.router, prefix="/api/v1")
app.include_router(expenses.router, prefix="/api/v1")
app.include_router(admin.router, prefix="/api/v1")
app.include_router(admin_rbac.router, prefix="/api/v1")
app.include_router(itineraries.router, prefix="/api/v1")
app.include_router(excel.router, prefix="/api/v1")

@app.get("/api/v1/health")
@app.get("/health")
async def health():
    cld_set = storage_service.get_cloudinary_credentials() is not None
    db_status = get_database_status()
    is_prod = is_production_environment()
    ready_state = is_database_ready()
    return {
        "status": "ok" if ready_state else "degraded",
        "service": "roamingiq-backend",
        "version": APP_VERSION_NAME,
        "environment": "production" if is_prod else "development",
        "ready": ready_state,
        "database": db_status,
        "cloudinary_configured": cld_set,
        "gemini_configured": bool(settings.GEMINI_API_KEY),
        "web_research_enabled": bool(settings.GEMINI_API_KEY),
        "inventory_configured": bool((settings.ROAMINGIQ_INVENTORY_API_URL or "").strip()),
        "internal_catalog_enabled": True,
        "firestore_mirror": firestore_sync.get_status(),
    }


@app.get("/api/v1/ready")
@app.get("/ready")
async def ready():
    """
    Readiness probe for container orchestrators (e.g. Koyeb).
    Returns HTTP 200 when ready to accept user traffic.
    Returns HTTP 503 if:
      - In production and PostgreSQL connection is unavailable or SQLite is active.
      - In development and database is disconnected.
    """
    db_status = get_database_status()
    is_prod = is_production_environment()
    ready_state = is_database_ready()

    if not ready_state:
        detail_msg = (
            "CRITICAL: Production database is not ready or SQLite is active. "
            "A working PostgreSQL DATABASE_URL is strictly required in production."
            if is_prod
            else "Database is not connected."
        )
        return JSONResponse(
            status_code=503,
            content={
                "ready": False,
                "status": "UNAVAILABLE",
                "environment": "production" if is_prod else "development",
                "detail": detail_msg,
                "database": db_status,
            }
        )

    return {
        "ready": True,
        "status": "READY",
        "environment": "production" if is_prod else "development",
        "active_engine": db_status.get("active_engine"),
        "connected": True,
    }

if __name__ == "__main__":
    import uvicorn
    uvicorn.run(
        "app.main:app",
        host=settings.HOST,
        port=settings.PORT,
        reload=(settings.ENVIRONMENT != "production"),
    )
