# RoamingIQ 2.0 AI Travel Assistant & Research Engine (FastAPI)

Production-grade, source-aware travel intelligence service, Google Search grounded research, and trip-planning engine.

## Features
- **Grounded Research AI**: Source-grounded research chat with Google Search grounding and citations via Gemini REST API.
- **Local Knowledge Base & FTS5**: SQLite full-text search (BM25) over curated destination documents with license attribution and verification dates.
- **Natural Language Intent Parsing**: Extracts origin, destination, duration, budget, group dynamics, and activity intensity.
- **Proximity-Based Day-by-Day Itineraries**: Daily activity schedules with morning, afternoon, evening, and night slots with rest periods and meal recommendations.
- **Deterministic Budget Calculator**: Explicit breakdown of Stay, Transport, Activities, Meals, and 10% emergency buffer with over-budget alerts and actionable cost-saving tips.
- **Authoritative Inventory Binding**: Integrates directly with real RoamingIQ bus routes, verified stays, activities, and packages with `LIVE`, `OPERATOR_MANAGED`, `CURATED`, or `ESTIMATED` status badges. Only use real and actual inventory. A listing is not a booking; use existing RoamingIQ booking/payment workflows and verified provider webhooks.
- **Custom Trip Requests**: Submits custom trip requests with owner ID, budget, dates, and preferences with owner authorization enforcement.
- **Customer JWT & Service Key Auth**: Validates customer JWT identity and enforces owner/admin permissions.
- **Sliding-Window Rate Limiting & TTL Cache**: Protects resources, caches non-sensitive itinerary plans and research answers, and tracks cache hit metrics.
- **Admin Governance & Review**: Content moderation, cache purging, prompt versioning, and provider status telemetry.

## Quick Start

### 1. Local Environment
```bash
cd backend
python3 -m venv venv
source venv/bin/activate
pip install -r requirements.txt
cp .env.example .env
uvicorn backend.app.main:app --reload --port 8000
```

### 2. Docker Container
```bash
docker build -t roamingiq-ai-backend .
docker run -p 8000:8000 --env-file .env roamingiq-ai-backend
```

### 3. API Endpoints
- `GET /health`: Healthcheck endpoint with service status (never exposes secrets).
- `POST /api/v1/research/chat`: Source-grounded research chat with citations.
- `POST /api/v1/knowledge/documents`: Add/update knowledge document (admin).
- `POST /api/v1/knowledge/import`: Batch import knowledge documents (admin).
- `GET /api/v1/knowledge/search?q=...`: Search knowledge documents with BM25 ranking.
- `POST /api/v1/trips/plan`: Trip plan builder with deterministic budget validation and inventory connector.
- `POST /api/v1/trips/requests`: Submit custom-trip requests (not a booking).
- `GET /api/v1/trips/requests/{request_id}`: Retrieve trip request with customer owner/admin authorization.
- `POST /api/v1/chat`: Conversational travel assistant endpoint.
- `POST /api/v1/plan`: Complete structured day-by-day itinerary generation.
- `GET /api/v1/destinations`: List source-aware destination guides.
- `GET /api/v1/admin/usage`: Usage events, cache hits, and latency statistics.
- `POST /api/v1/admin/cache/clear`: Clear research cache and rate limits.
- `GET /api/v1/admin/status`: Provider telemetry, cache metrics, and rate limit info.
