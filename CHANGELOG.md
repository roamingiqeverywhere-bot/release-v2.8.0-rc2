# Changelog — RoamingIQ

## [2.7.0] — Build 270 (All-Steps Fix Pack)

### Step 1 — Critical Bug & Consistency Fixes
- **Single Version Source (`AppVersionInfo.kt`)**: Unified app version across `app/build.gradle.kts` (`versionCode = 270`, `versionName = "2.7.0"`), `backend/app/main.py`, Profile footer, and diagnostics — removed stale `v2.1.1` / `v2.5.0` strings.
- **Splash Screen Polish**: Fixed double tagline rendering on `SplashAdventureScreen` and placed a light `RoamingCream` (`#FFF6E9`) badge surface behind the logo on dark navy backgrounds for crisp contrast.
- **Support Inbox Reliability**: Added SQLite table guard and single-query `LEFT JOIN` on `GET /api/v1/support/threads`, plus a 10-second timeout, `LoadingSkeleton`, `ErrorState` with Retry, and an `EmptyState` with prominent **New request** CTA in `SupportCenterScreen`.
- **Booking Count Parity**: Aligned `RoamingRepository.getActiveBookingsForUser()` and `getUserStats()` to exclude all terminal states (`CANCELLED`, `CANCELED`, `REJECTED`, `REFUNDED`, `EXPIRED`, `FAILED`) and refreshed bookings/posts on Profile load so Profile and My Trips match exactly.
- **Profile Bottom Padding**: Added generous bottom `contentPadding` on `ProfileScreen` to prevent the Trip Credit Wallet card from clipping behind the bottom navigation bar.

### Step 2 — Production Surface Cleanup & Design System
- **Release Diagnostics Gating**: Added `shouldShowEnvironmentBanner()` so `EnvironmentStatusBanner` and Profile environment pills stay hidden in release builds unless explicitly unlocked via a hidden 7-tap gesture on the Profile version footer.
- **Hidden Staff Login Portals**: Hid Admin and Partner Operator portal buttons from the default public customer `LoginScreen`; staff unlock via 5-tap or long-press on the RoamingIQ brand mark.
- **Decluttered Home Top Bar**: Reduced Home top actions from 5 icons to 3 (`Notifications`, `Saved`, `Connect`) so the header tagline never truncates.
- **Shared Design System Components**: Added `RoamingSpacing` tokens (`Theme.kt`) and reusable `AppHeader`, `AppButton`, `AppCard`, `AppChip`, `EmptyState`, `ErrorState`, `LoadingSkeleton`, and `BrandedDestinationImage` (`CommonComponents.kt`), adopted across Home, Explore, Plan, My Trips, Support, Connect, and Profile.

### Step 3 — Server-Side AI Trip Planner & Saved Trips
- **Database Migration `009_saved_trips_and_destination_fields.sql`**: Additive migration adding `saved_trips` table and `avg_cost_per_day_inr` / `rating` columns to `destinations`.
- **Gemini Backend Service (`ai_planner_service.py` & `endpoints/ai.py`)**: Added `POST /api/v1/ai/itinerary`, `POST /api/v1/ai/chat`, and `GET/POST/DELETE /api/v1/ai/saved-trips` using server-only `GEMINI_API_KEY`, strict schema validation with 1 automatic JSON retry, 24-hour response cache, 20 requests/day per-user rate limit, 30s timeout, and friendly offline fallback.
- **Clean AI UX**: Removed technical `"Smart Offline Rules Active: Live Gemini API unconfigured..."` warnings from `TravelAssistantChatView` and `ItineraryPlannerScreen`, and wired Plan Builder, AI Concierge, and Saved Trips to the backend.

### Step 4 — India Destinations Catalog & Branded Visuals
- **30 Seeded India Destinations (`backend/scripts/seed_destinations.py`)**: Idempotent seed script covering 6 categories (`Beach`, `Heritage`, `Hill`, `Adventure`, `Spiritual`, `Wildlife`) plus `GET /api/v1/destinations/catalog` pagination and real total count.
- **Branded Destination Cards**: Replaced broken/stock Unsplash photos with `BrandedDestinationImage` fallback cards and wired `DestinationDetailScreen` **"Plan with AI"** CTA to open `ItineraryPlannerScreen` pre-filled with the selected destination.
- **Explore Polish**: Added horizontal category scroll edge fade, real server count summary, and **Load More Destinations** pagination.

### Step 5 — Connect Hub (Community + Messages)
- **Activated Connect (`SocialCommunityScreen.kt`)**: Replaced the Community "Coming Soon" stub with a unified **Connect** screen featuring **Traveler Stories** and **Messages** tabs, post creation (text + up to 4 photos via zero-permission Android Photo Picker), likes, comments, share, and report/block moderation.
- **Backend Community Hardening**: Updated `POST /api/v1/community/posts` to enforce max 4 photos, allow text-only posts, and remove hardcoded Unsplash defaults.

### Step 6 — Security, Testing & Repo Hygiene
- **Security Cleanup**: Removed `my-upload-key.jks.enc`, `apk_downloads/`, `public/apk_downloads/`, and old 2.5.0 release ZIPs; redacted hardcoded Firebase API key in `CLOUD_PROVISIONING_RUNBOOK.md` and personal UPI VPA in `.env.example`; tightened `.gitignore` and locked CORS origins in `backend/app/core/config.py`.
- **Automated Verification**: Added `backend/tests/test_ai_planner_and_destinations.py`, `backend/scripts/smoke_test.py`, and Android `RoamingIQFixPackTest.kt`.
- **Repo Organization**: Archived legacy milestone markdown reports into `docs/reports/` and updated `README.md` and `ASSUMPTIONS.md`.
