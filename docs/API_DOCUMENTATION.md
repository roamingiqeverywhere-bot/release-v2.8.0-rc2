# RoamingIQ 2.5.0 — Backend API Documentation

**Base URL (Production Cloud Run):** `https://roamingiq-backend-82441088428.asia-south1.run.app`
**API Prefix:** `/api/v1`
**Authentication:** Bearer JWT (`Authorization: Bearer <token>`) issued via `/api/v1/auth/*` (or Firebase ID token exchange).
**Roles:** `CUSTOMER` (`USER`), `OPERATOR`, `ADMIN`, `SUPERADMIN`.

---

## 1. Health & Platform Configuration
| Method | Endpoint | Auth | Description |
|---|---|---|---|
| `GET` | `/health` | Public | Liveness probe and backend version (`2.5.0`) |
| `GET` | `/api/v1/admin/branding/public` | Public | Read active DB-backed app branding (`app_name`, colors, logo, welcome banner, support contact) |
| `GET` | `/api/v1/admin/branding` | `ADMIN` | Read full branding settings from PostgreSQL |
| `PUT` | `/api/v1/admin/branding` | `ADMIN` | Update and persist app branding settings in PostgreSQL |

## 2. Authentication & Accounts (`/api/v1/auth`, `/api/v1/users`)
| Method | Endpoint | Auth | Description |
|---|---|---|---|
| `POST` | `/api/v1/auth/register` | Public | Register a new customer account |
| `POST` | `/api/v1/auth/login` | Public | Email/password login returning JWT |
| `POST` | `/api/v1/auth/firebase` | Public | Exchange Firebase ID token for RoamingIQ JWT |
| `GET` | `/api/v1/auth/me` | Authenticated | Current user profile & role |
| `GET` | `/api/v1/users` | `ADMIN` | List users with status and role |
| `PATCH` | `/api/v1/users/{user_id}/status` | `ADMIN` | Activate or suspend user account |

## 3. Destinations (`/api/v1/destinations`) — 100% PostgreSQL-Backed
| Method | Endpoint | Auth | Description |
|---|---|---|---|
| `GET` | `/api/v1/destinations` | Public / `ADMIN` | List destinations (`limit`, `offset`, `status`, `state`, `search`). Public sees `PUBLISHED` only; Admin can inspect `DRAFT`/`ARCHIVED`. |
| `GET` | `/api/v1/destinations/{id}` | Public / `ADMIN` | Fetch single destination including coordinates, highlights, best season, gallery, budget |
| `GET` | `/api/v1/destinations/{id}/preview` | `ADMIN` | Admin preview of draft/published destination |
| `POST` | `/api/v1/destinations` | `ADMIN` | Create destination record in PostgreSQL |
| `PUT` | `/api/v1/destinations/{id}` | `ADMIN` | Update destination fields, coordinates, images, SEO/display order |
| `PATCH` | `/api/v1/destinations/{id}/status` | `ADMIN` | Transition lifecycle status (`DRAFT` / `PUBLISHED` / `ARCHIVED`) |
| `DELETE` | `/api/v1/destinations/{id}` | `ADMIN` | Delete destination (returns `409 Conflict` if referenced by active packages, activities, itineraries, or stays) |

## 4. Packages (`/api/v1/packages`) & Activities (`/api/v1/activities`)
| Method | Endpoint | Auth | Description |
|---|---|---|---|
| `GET` | `/api/v1/packages` | Public | List packages (`destination`, `category`, `limit`, `offset`) |
| `POST` | `/api/v1/packages` | `ADMIN` | Create package and invalidate API cache |
| `PUT` | `/api/v1/packages/{id}` | `ADMIN` | Update package and invalidate API cache |
| `DELETE` | `/api/v1/packages/{id}` | `ADMIN` | Delete package and invalidate API cache |
| `GET` | `/api/v1/activities` | Public | List activities (`destination`, `category`, `limit`, `offset`) |
| `POST` | `/api/v1/activities` | `ADMIN` | Create activity and invalidate API cache |
| `PUT` | `/api/v1/activities/{id}` | `ADMIN` | Update activity and invalidate API cache |
| `DELETE` | `/api/v1/activities/{id}` | `ADMIN` | Delete activity and invalidate API cache |

## 5. Itinerary Builder (`/api/v1/itineraries`)
| Method | Endpoint | Auth | Description |
|---|---|---|---|
| `GET` | `/api/v1/itineraries` | Public / `ADMIN` | List curated itineraries (`destination_id`, `status`, `limit`, `offset`). Public sees `PUBLISHED` only. |
| `GET` | `/api/v1/itineraries/{id}` | Public / `ADMIN` | Fetch full day-wise itinerary (`days_json`, inclusions, exclusions, pricing) |
| `POST` | `/api/v1/itineraries` | `ADMIN` | Create day-wise itinerary in PostgreSQL |
| `PUT` | `/api/v1/itineraries/{id}` | `ADMIN` | Update itinerary structure and day plans |
| `PATCH` | `/api/v1/itineraries/{id}/status` | `ADMIN` | Publish, draft, or archive itinerary |
| `DELETE` | `/api/v1/itineraries/{id}` | `ADMIN` | Delete itinerary |

## 6. Stays (`/api/v1/stays`), Transport (`/api/v1/bus-routes`) & Operator Portal (`/api/v1/operators`)
| Method | Endpoint | Auth | Description |
|---|---|---|---|
| `GET` | `/api/v1/stays` | Public | List approved/published stays (`destination`, `limit`, `offset`) |
| `POST` | `/api/v1/stays` | `ADMIN` / `OPERATOR` | Admin creations auto-approve (`APPROVED`); Operator creations enter `PENDING_APPROVAL` |
| `POST` | `/api/v1/admin/stays/{stay_id}/approval` | `ADMIN` | Approve or reject operator-submitted stay (`APPROVED` / `REJECTED`) |
| `GET` | `/api/v1/bus-routes` | Public | List approved bus schedules (`origin`, `destination`, `limit`, `offset`, returns `{"buses": [...]}`) |
| `POST` | `/api/v1/bus-routes` | `ADMIN` / `OPERATOR` | Admin creations auto-approve; Operator creations enter `PENDING_APPROVAL` |
| `POST` | `/api/v1/admin/buses/{bus_id}/approval` | `ADMIN` | Approve or reject operator-submitted bus schedule |
| `GET` | `/api/v1/operators/me/inventory` | `OPERATOR` | Fetch operator's own stays and bus schedules |
| `PATCH` | `/api/v1/operators/me/profile` | `OPERATOR` | Update operator business profile details |
| `PATCH` | `/api/v1/operators/stays/{stay_id}/availability` | `OPERATOR` | Update room availability & nightly rate (ownership enforced) |
| `PATCH` | `/api/v1/operators/buses/{bus_id}/availability` | `OPERATOR` | Update available seats & active status (ownership enforced) |
| `PATCH` | `/api/v1/operators/bookings/{booking_id}/notes` | `OPERATOR` | Attach operational notes to assigned booking (ownership enforced) |
| `GET` | `/api/v1/operators/me/reports` | `OPERATOR` | Real DB-aggregated booking, revenue, and occupancy metrics for the operator |

## 7. Excel Import & Export Engine (`/api/v1/excel`)
Supported modules: `destinations`, `packages`, `activities`, `itineraries`, `stays`, `transport`.

| Method | Endpoint | Auth | Description |
|---|---|---|---|
| `GET` | `/api/v1/excel/modules` | `ADMIN` | List supported modules, schemas, required columns, and template download paths |
| `GET` | `/api/v1/excel/templates/{module}` | `ADMIN` | Download valid `.xlsx` template with headers and example row |
| `POST` | `/api/v1/excel/preview/{module}` | `ADMIN` | Parse `.xlsx` (Base64 or multipart), apply optional `column_mapping`, return row-level validation preview without mutating DB |
| `POST` | `/api/v1/excel/import/{module}` | `ADMIN` | Atomic `.xlsx` import with duplicate policy (`SKIP`, `REJECT`, `UPDATE`) and audit logging to `excel_import_jobs` |
| `GET` | `/api/v1/excel/jobs` | `ADMIN` | List historical import jobs with inserted/updated/skipped/error counts |
| `GET` | `/api/v1/excel/export/{module}` | `ADMIN` | Export live PostgreSQL module table as `.xlsx` |

## 8. AI Knowledge & Grounded RAG (`/api/v1/knowledge`, `/api/v1/ai`)
| Method | Endpoint | Auth | Description |
|---|---|---|---|
| `GET` | `/api/v1/knowledge` | `ADMIN` | List knowledge documents (`review_status`, `is_enabled`, `version`, `processing_status`, `source_type`) |
| `POST` | `/api/v1/knowledge/upsert` | `ADMIN` | Create/update text knowledge entry |
| `POST` | `/api/v1/knowledge/upload` | `ADMIN` | Upload `.pdf`, `.txt`, `.md`, `.docx`, or `.xlsx` (Base64 or multipart), extract text, deduplicate via SHA-256 `content_hash`, increment version, persist in PostgreSQL |
| `PATCH` | `/api/v1/knowledge/{doc_id}/status` | `ADMIN` | Update `review_status` (`VERIFIED`, `UNDER_REVIEW`, `REJECTED`) |
| `PATCH` | `/api/v1/knowledge/{doc_id}/enabled` | `ADMIN` | Enable or disable a document for AI RAG retrieval |
| `POST` | `/api/v1/knowledge/{doc_id}/reprocess` | `ADMIN` | Re-extract/re-index document chunks and bump `version` |
| `POST` | `/api/v1/ai/plan` | Authenticated | Generate travel itinerary/answers strictly grounded in enabled & verified PostgreSQL knowledge documents + catalog |

## 9. Bookings, Direct UPI Payments, Reports, Media RBAC & Messaging
| Method | Endpoint | Auth | Description |
|---|---|---|---|
| `GET` / `POST` | `/api/v1/bookings` | Authenticated | Create and list customer bookings persisted in PostgreSQL |
| `POST` | `/api/v1/payments/upi/initiate` | Authenticated | Create Direct UPI payment request & UTR submission |
| `POST` | `/api/v1/payments/upi/{id}/verify` | `ADMIN` | Admin verification creating `financial_ledger` & `invoices` records |
| `GET` | `/api/v1/admin/reports` | `ADMIN` | Date-filtered real DB analytics (`start_date`, `end_date`) |
| `GET` | `/api/v1/admin/reports/export` | `ADMIN` | Download admin analytics report as `csv` or `xlsx` |
| `POST` | `/api/v1/media/upload` | `SUPERADMIN` / `ADMIN` / `OPERATOR` | Role-gated Cloudinary media upload (`CUSTOMER` rejected with `403`; `OPERATOR` restricted to assigned listing photos with `PENDING_APPROVAL`) |
| `GET` / `POST` | `/api/v1/chat/conversations`, `/api/v1/chat/messages` | Authenticated | Direct text-only customer-to-customer messaging |
| `GET` / `POST` | `/api/v1/support/threads`, `/api/v1/support/threads/{id}/messages` | Authenticated | Customer/Operator-to-Admin support threads with unread tracking |
