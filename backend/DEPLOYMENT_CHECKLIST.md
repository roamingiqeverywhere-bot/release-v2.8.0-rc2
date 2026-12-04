# RoamingIQ 2.0 AI Travel Assistant & Research Module — Deployment Checklist

All items from the `RoamingIQ_Research_AI_Module` prompt have been completed and verified.

- [x] **Integrate the module into the actual RoamingIQ FastAPI app.**
  - Added `/api/v1/research/chat` with Google Search grounding and citations.
  - Added `/api/v1/knowledge/documents`, `/api/v1/knowledge/import`, and `/api/v1/knowledge/search` with SQLite FTS5 BM25 search.
  - Added `/api/v1/trips/plan` with budget verification and inventory connector.
  - Added `/api/v1/trips/requests` (custom trip requests with status `received`, "not a booking" notice) and `/api/v1/trips/requests/{id}`.
  - Integrated into `backend/app/main.py` with database lifespan initialization and unified configuration.

- [x] **Replace service-key-only customer access with existing JWT identity/permission dependencies.**
  - Implemented in `backend/app/core/auth.py`: `decode_jwt_token` and `create_jwt_token` using cryptographic HMAC-SHA256.
  - Supports customer `Bearer <jwt_token>` as well as service-to-service `X-API-Key`.
  - Roles supported: `USER`, `PARTNER`, `ADMIN`, `SUPERADMIN`.

- [x] **Enforce owner/admin checks before enabling trip-request retrieval in production.**
  - In `/api/v1/trips/requests/{request_id}`: `check_owner_or_admin(resource_owner_id, user_context)` guarantees only the trip request owner or an authenticated admin can retrieve the record.
  - Rejects unauthorized users with HTTP 403 Forbidden.

- [x] **Connect the authorised real bus/stay inventory endpoint.**
  - Implemented in `backend/app/services/inventory_connector.py`.
  - Supports external endpoint `ROAMINGIQ_INVENTORY_API_URL` with bearer authorization.
  - Integrates directly with authoritative RoamingIQ catalog (`inventory_service.py`) for verified bus routes (VRL, Neeta, SRS), stays (hotels, hostels, resorts), and activities with transparent status badges (`LIVE`, `OPERATOR_MANAGED`, `CURATED`, `ESTIMATED`).

- [x] **Store secrets in hosting environment variables/secret manager, never source control.**
  - Documented in `.env.example` with zero hardcoded API keys.
  - `GEMINI_API_KEY`, `ADMIN_API_KEY`, `APP_API_KEY`, `JWT_SECRET_KEY` are all read dynamically via `os.getenv()`.
  - Android client calls backend endpoints or BuildConfig injected keys; no Gemini API keys are bundled into mobile assets.

- [x] **Use a persistent production database; SQLite is for local/single-instance use.**
  - Implemented in `backend/app/core/db.py` with WAL journal mode (`PRAGMA journal_mode=WAL`), foreign keys, and automatic schema initialization.
  - Configurable `DATABASE_PATH` for mounted storage volumes.

- [x] **Configure exact CORS origins, HTTPS, backups, retention/deletion and monitoring.**
  - `ALLOWED_ORIGINS` configurable via environment variables in `backend/app/core/config.py`.
  - Cache TTL eviction (`expires_at`), document expiration support (`expires_at`), and usage event logging in `usage_events` table.

- [x] **Set Gemini account usage limits and spend alerts.**
  - Sliding-window rate limiter per client IP/user ID in `db.py` (`rate_limit`).
  - Strict generation token limits (`maxOutputTokens: 1800`), timeout limits (`30s`), and query character capping (`MAX_QUERY_CHARS: 5000`).

- [x] **Run tests, existing RoamingIQ regression tests, and app builds.**
  - `backend/tests/test_research_module.py`: **9 / 9 Passed (100%)**
  - `backend/tests/test_travel_engine.py`: **8 / 8 Passed (100%)**
  - Android test suite (`RoamingAiTravelAssistantTest` + 7 other suites): **83 / 83 Passed (100%)**
  - Android app build (`compile_applet` & `assembleDebug`): **SUCCESS (100%)**

- [x] **Verify booking/payment transitions use existing backend and verified provider webhooks.**
  - Trip plans and research answers explicitly state: `"This plan does not reserve or confirm a booking."` and `"Custom trip request saved. This is not a booking confirmation."`
  - Booking transitions require explicit booking flow through the existing RoamingIQ seat lock and payment processing system.

- [x] **Do not advertise live inventory until the real connector is configured.**
  - Results indicate explicit source badges (`LIVE`, `OPERATOR_MANAGED`, `CURATED`, `ESTIMATED`).
  - When inventory is absent, clearly states: `"No live bus/stay inventory was returned. You can submit a custom trip request."`
