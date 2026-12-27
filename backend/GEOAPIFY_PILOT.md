# Geoapify nearby-attractions readiness pilot

This branch adds an **admin-only** provider adapter and leaves the existing curated destination search, booking, payment, Android, and public website flows unchanged. It is deliberately disabled by default. Place records are never automatically saved to the catalogue, shown as RoamingIQ packages, represented as bookable, or used to unlock paid guide content.

## Enablement checklist (preview backend only)

1. Register a dedicated free-plan project at [Geoapify MyProjects](https://myprojects.geoapify.com/). Review [current plan and attribution requirements](https://www.geoapify.com/pricing/) and [Places API documentation](https://apidocs.geoapify.com/docs/places/). As of 2026-12-27 the free plan allows commercial use with attribution, has 3,000 credits/day shared by the account, and requires no payment card. Do not upgrade or enable a paid plan.
2. Store the project key in the **preview backend's secret manager** under `GEOAPIFY_API_KEY`. Do not place it in source, URLs shared with customers, frontend JS, screenshots, logs, or chat. Restrict secret access to the backend service. Keep `GEOAPIFY_PILOT_ENABLED=false` in production.
3. Ensure request/exception tracing does not expose the provider query string (Geoapify authenticates via a query parameter). Use a single preview backend process/instance and set `GEOAPIFY_PILOT_ENABLED=true` there only. This branch limits the pilot to 100 attempted one-credit requests per UTC day **per process**, with no retry and one request per second. Restarts and multiple workers do not share this limit. Never rely on it as a distributed production quota; additionally enforce an account-wide quota (or keep the pilot disabled) before scaling.
4. Authenticate as an existing admin (using the same auth as other admin endpoints). GET `/api/v1/destinations/admin/geoapify/places?destination_id=goa`. Repeat for Ratnagiri and Devgad using their exact published IDs/slugs. Only published catalogue entries marked VERIFIED and having valid stored coordinates can be queried; missing coordinates do not fall back to guessed locations. Geoapify receives a fixed public destination coordinates/radius query, not personal data. The 10 km pilot radius is intentionally limited and not guaranteed to cover an entire city/state.
5. Compare results with RoamingIQ's curated guides; confirm locations, labels and coverage. The response includes the required Geoapify/OSM credit links. When eventually displaying data, show attribution near the results and distinguish external discoveries from verified catalogue entries. Review additional source-specific licensing before any persistence or public display. A successful response is not proof of accurate or bookable inventory.
6. Test invalid/empty responses, quota exhaustion and missing-key behavior and ensure curated search continues unchanged. The free tier provides best-effort support. Any upstream error or quota failure returns a safe status with no places; no private error or key is returned. Do not enable a public endpoint until live coverage, privacy/terms, shared throttling, and user-facing fallback and attribution have been verified.

## Test locally (no API key or paid CI needed)

```sh
python -m unittest backend.tests.test_geoapify_service backend.tests.test_travel_provider_aggregator -v
```

Fixture-based tests mock the upstream HTTP transport. They exercise request construction, no-key/disabled behavior, coordinate validation, basic rate limits, safe errors, attribution, exact catalogue IDs and actual FastAPI admin authorization. They do not verify real Geoapify access or live data availability.
