# RoamingIQ free-first Bus + Hotel implementation

## Scope

Implement the Bus and Hotel journeys in the existing website and FastAPI project. Keep the current app, authentication, admin portal, operator inventory, payment records, and booking history intact. Work only on `feature/website-end-to-end-booking-flow` until reviewed.

## Existing capabilities verified in the repository

- Public bus catalogue: `GET /api/v1/buses/search` and `GET /api/v1/buses/schedules`.
- Public stay catalogue: `GET /api/v1/operators/stays` and `GET /api/v1/operators/stays/{stay_id}`.
- Authenticated server-side quote: `POST /api/v1/bookings/quote` supports `BUS` and `STAY`.
- Booking creation requires a valid, unexpired, user-bound quote. The backend rejects bus quotes when live-connected seat inventory is absent.
- Existing operator stay records include gallery, amenities, room JSON, base nightly price and aggregate room count.
- Existing website has a marketplace section and demo booking modal. Preview mode is intentionally isolated from production API calls.

## Changes made in this branch

- Corrected the website bus catalogue request from the nonexistent `/bus/search` path to the existing `/buses/search` endpoint.
- Aligned bus listing availability labels with the actual API response fields (`availability_status` and `available_seats`).
- Preserved fail-closed messaging: an operator schedule or aggregate seat count is not represented as an actual seat map or reserved seat.
- Kept hotel listing metadata (rooms, amenities, gallery and rating) available to the UI so property detail and room-choice screens can be built from approved operator catalogue data.

## Delivery plan

### Phase 1 — Catalogue and responsive UI
- Bus: origin, destination, travel date, passenger count, schedule cards, operator details, fare range and clear inventory state.
- Hotel: destination, check-in/out, guests/rooms, property cards, gallery, amenities, reviews, map, room categories and cancellation terms.
- Keep mobile layouts close to the supplied RedBus / hotel booking screenshots.
- No sample result may be displayed in production when the API is unavailable.

### Phase 2 — Inventory and booking safety
- Bus seat map must be rendered only from a supplier response containing a real seat-layout payload, seat IDs, prices, availability and inventory timestamp/version.
- Seat selection must call a server-side hold/availability endpoint and revalidate before quote/payment. A count of available seats is not enough to draw or sell individual seats.
- Hotel room selection must use date-specific room inventory and rate plans. Aggregate `available_rooms` is catalogue stock, not date-specific availability.
- Extend the quote schema only after the room/rate identifiers and inventory source are established. Current quote implementation explicitly rejects `sub_item_id` for stays.
- Create booking only after the authenticated server quote succeeds; never confirm based on browser state.

### Phase 3 — Checkout and booking management
- Reuse existing authentication and booking records.
- Reuse the existing payment architecture without changing live credentials or enabling live payment mode.
- Maintain idempotent payment reconciliation, provider confirmation references, cancellation and refund state.
- Add customer My Bookings links for bus tickets and hotel vouchers after confirmed bookings exist.

### Phase 4 — Verification
- Add focused tests for public stay filtering, bus API mapping, quote ownership/expiry, inventory-unavailable rejection, room-rate validation and duplicate booking prevention.
- Run backend regression tests and website JS syntax/build checks.
- Manually test mobile and desktop search, details, seat/room selection, login, quote and booking lifecycle.
- Deploy only after preview verification; do not alter production environment or billing settings.

## Free-first provider policy

- Use existing RoamingIQ operator inventory and open-source map components first.
- Public OSM/Nominatim/OSRM endpoints are for limited development use and must respect usage policies; they are not an unlimited commercial SLA.
- No paid supplier, map, hosting or API plan may be enabled without explicit approval.
- Live third-party bus seat maps and hotel date-specific inventory require partner authorization and credentials. Until those exist, display an explicit unavailable / request-confirmation state; never label mock data as live.

## Current blockers to genuine live seat/room booking

1. No authorized bus supplier response with a real seat-layout and seat-hold contract is configured.
2. Current bus catalogue exposes schedule/fare ranges and an aggregate live seat count only; it does not expose individual seat IDs or a map.
3. Current stay catalogue exposes room JSON and aggregate stock; it does not provide date-specific rate-plan inventory.
4. Current stay quote implementation rejects room `sub_item_id`; a schema/API extension is required before a specific room type can be securely quoted.

These are provider/data-contract blockers, not frontend styling tasks. Do not bypass them with hardcoded inventory.
