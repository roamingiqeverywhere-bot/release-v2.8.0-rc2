# RoamingIQ — Smart Travel Experiences (`v2.7.0`, Build `270`)

RoamingIQ is a native **Android (Kotlin + Jetpack Compose)** travel planning, India destination discovery, AI itinerary, booking, and traveler community platform backed by a **FastAPI** server (`backend/`).

---

## Architecture Overview

- **Android App (`app/`)**: Kotlin, Jetpack Compose, Material 3, Coil, Retrofit/OkHttp, Credential Manager, Robolectric UI tests.
  - Application ID: `com.roamingiq.app.next`
  - Version: `2.7.0` (`versionCode = 270`, single source of truth via `AppVersionInfo`)
  - Primary 5-tab navigation: **Home**, **Explore**, **Plan**, **My Trips**, **Profile** (+ **Connect** for Traveler Stories & Messages).
- **Backend (`backend/`)**: FastAPI, SQLite (local/dev) & PostgreSQL/Neon (production), additive SQL migrations (`001`–`009`), server-side Gemini AI Planner, and destination catalog seeding.

---

## 1. Backend Setup & Local Verification

### Configure Environment Variables
1. Copy `.env.example` (or `backend/.env.example`) to `.env` — **never commit `.env`**.
2. Set required server secrets:
   - `GEMINI_API_KEY` — Server-side only (never bundled in Android `BuildConfig`).
   - `DATABASE_URL` — PostgreSQL/Neon connection string in production (defaults to local SQLite in dev).
   - `JWT_SECRET_KEY`, `ADMIN_API_KEY`, `RAZORPAY_KEY_ID`, `RAZORPAY_KEY_SECRET`, `DIRECT_UPI_VPA`.
   - `ALLOWED_ORIGINS` — Comma-separated explicit origins (wildcard `*` is disabled).

### Run Database Migrations & Seed 30 India Destinations
```bash
python3 backend/database/migrate.py --validate
python3 backend/scripts/seed_destinations.py
```

### Run Backend Unit Tests & Smoke Tests
```bash
python3 -m unittest discover -s backend/tests
python3 backend/scripts/smoke_test.py --local
```
To run the smoke test against a live deployed Cloud Run server:
```bash
python3 backend/scripts/smoke_test.py --base-url https://roamingiq-backend-824410808428.asia-south1.run.app
```

---

## 2. Android Build & Automated Tests

### Prerequisites
- Android Studio (Koala or newer), JDK 17, Android SDK Platform 36.
- Configure secrets in **AI Studio Secrets** or your CI/CD secret store (do not commit keystores or `.env` files).

### Run Android Unit & Compose UI Tests (Robolectric)
```bash
gradle :app:testDebugUnitTest
```

### Build Debug / Release APK
```bash
gradle :app:assembleDebug
# For signed release builds (using externally provided signing credentials):
gradle :app:assembleRelease
```

---

## 3. Hidden Staff & Diagnostic Shortcuts

- **Staff Portals (Admin / Partner Operator)**: Hidden from the public customer Login screen. Tap the **RoamingIQ logo 5 times** (or long-press) on Login to reveal Admin and Partner Operator portal entry buttons.
- **Release Diagnostics Banner**: Hidden in release builds by default. Tap the version footer (`RoamingIQ v2.7.0 (Build 270)`) on **Profile** 7 times to toggle diagnostic environment indicators.

---

## 4. Documentation & Reports

- Project assumptions & environment notes: [`ASSUMPTIONS.md`](ASSUMPTIONS.md)
- Release changelog: [`CHANGELOG.md`](CHANGELOG.md)
- Historical audit and milestone reports: [`docs/reports/`](docs/reports/)
