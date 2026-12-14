# RoamingIQ Holiday Package Operations

## Scope
Operationalise the existing Pune-origin Hampi, Gokarna, Goa and Malvan–Tarkarli listings for the 25 December 2026–10 January 2027 holiday window. This is an operations layer on the existing production database, not a replacement database.

## Proposed departure calendar
| Package | Departure | Return | Duration | Planning note |
|---|---|---|---|---|
| Hampi | 2026-12-25 | 2026-12-27 | 3D/2N | Christmas heritage break |
| Goa | 2026-12-29 | 2027-01-01 | 4D/3N | New Year event-led; verify event dates, tickets and transport |
| Gokarna | 2027-01-03 | 2027-01-05 | 3D/2N | Coastal trek and beaches |
| Malvan–Tarkarli | 2027-01-08 | 2027-01-10 | 3D/2N | Konkan coast and marine activities |

These are proposed operating dates, not confirmed transport timetables or supplier inventory. Goa is deliberately 4D/3N to include the New Year night without compressing travel and activity time; package duration and price must be revised before sale.

## Admin workflow
1. Select package and departure.
2. Assign services independently: BUS, TRAIN, FLIGHT, STAY, LOCAL_TRANSPORT, ACTIVITY, EVENT.
3. For each service set supplier/operator, service date/time, quantity, supplier cost, customer price, inventory reference, cancellation terms, evidence and booking method.
4. Supported booking methods: direct API, operator portal, external booking link, admin-assisted, customer self-book.
5. Record availability separately from confirmation. A fare search or operator quote is not a confirmed booking.
6. Calculate landed per-person cost, taxes/fees, contingency and RoamingIQ margin. Display a timestamped fare validity window.
7. Enable customer booking only after the required service set has been verified. Enable payment only after booking readiness and payment flow checks pass.
8. After supplier confirmation, record supplier references and issue customer itinerary, tickets, hotel vouchers, activity confirmations, emergency contacts and receipt.
9. Cancellation/refund events must be auditable and must not overwrite original supplier evidence.

## Booking readiness gates
- No transport fare is treated as live unless it has a dated source, travel date, passenger count, class/type, baggage/seat conditions and a validity timestamp.
- No stay is sellable without room type, occupancy, meal plan, check-in/out dates, cancellation terms and written/operator confirmation.
- No activity/event is included without operator, capacity, price, permissions/safety requirements and date/time confirmation.
- Do not create a departure inventory row until the admin has entered actual capacity and confirmed service availability.
- Keep customer booking and payment disabled by default. The current four package prices are preliminary and must not be represented as complete holiday package prices.

## Photo and media requirements
Each package needs a rights-cleared cover image and a curated gallery. Store stable HTTPS asset URLs in the existing package cover/gallery fields. Record source, licence/permission, attribution and verification date in media evidence. Do not scrape copyrighted images or publish search thumbnails as owned assets.

## Production safety
- Use the existing Neon production project and existing package/operator/stay/booking tables.
- Do not create another database.
- Do not mutate users, existing bookings, payment records or current package IDs as part of the schema rollout.
- Apply the companion SQL migration through the approved migration process after review; it is intentionally not applied by this change.
- The new tables are additive and reference existing package IDs. Operator ID remains optional until supplier onboarding is complete.

## Known prerequisites from production inspection (2026-12-14)
- Existing package records exist for all four destinations.
- Existing operator, stay, private bus route and private bus schedule tables were empty at inspection.
- Package cover image URLs and galleries were empty at inspection.
- There were no holiday departure inventories created for these four packages at inspection.
- Train/flight supplier integration and booking credentials are not established by this document.
