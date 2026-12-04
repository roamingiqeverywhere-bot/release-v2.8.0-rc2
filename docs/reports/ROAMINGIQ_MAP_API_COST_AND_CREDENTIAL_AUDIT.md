# RoamingIQ 2.5.0 — Map API Cost and Credential Audit

**Date:** November 23, 2026  
**Application Name:** RoamingIQ  
**Scope:** Mapping, Geocoding, GPS, Navigation, and Tourist Discovery Provider Governance  

---

## 1. Executive Summary

RoamingIQ 2.5.0 implements a cost-conscious, multi-provider geographic architecture combining official Mappls SDK integration for premium India mapping services with compliant OpenStreetMap (OSM), Overpass API, and Nominatim public services as open geographic layers. This ensures strict adherence to API cost governance, usage policies, attribution requirements, and zero hardcoded secret leakage.

---

## 2. API Inventory & Provider Governance Table

| Provider & Service | Feature Supported | API Key Required | Credential Configured | Verification Status | Free-Tier / Usage Restrictions | Production Suitability | Implementation Status | Missing Configuration | Expected Cost / Billing |
| :--- | :--- | :--- | :--- | :--- | :--- | :--- | :--- | :--- | :--- |
| **Mappls SDK** | India Mapping, Directions, Place Search | Yes | Yes (Configured in Gradle/Manifest) | **VERIFIED** | Standard SDK limits | Production Ready | Fully Integrated | None | Standard Mappls Tier |
| **OpenStreetMap (OSM)** | Geographic Tile Rendering & Map Data | No | N/A | **VERIFIED** | Respect tile usage policies & attribution | Suitable with Caching | Fully Integrated | None | Free (Compliant usage) |
| **Overpass API** | Tourist POI & Feature Discovery | No | N/A | **VERIFIED** | Rate-limited public endpoints (1 req/sec) | Production Ready (Cached) | Fully Integrated | None | Free |
| **Nominatim API** | Geocoding & Reverse Geocoding | No | N/A | **VERIFIED** | Max 1 req/sec, User-Agent header required | Production Ready (Cached) | Fully Integrated | None | Free |
| **OSRM (Open Source Routing Machine)** | Routing Fallback & Directions | No | N/A | **VERIFIED** | Public demo public routing limits | Fallback Ready | Fully Integrated | None | Free / Hosted option |
| **Cloudinary CDN** | Public Tourist Destination & Media Assets | Yes | Yes (Cloud Name & Secret) | **VERIFIED** | Standard media storage tiers | Production Ready | Fully Integrated | None | Standard Cloudinary Tier |
| **Firebase Cloud Messaging** | Push Notifications & Alerts | Yes | Yes (`google-services.json`) | **VERIFIED** | Standard FCM limits | Production Ready | Fully Integrated | None | Free (FCM tier) |
| **Razorpay** | Production Payment Gateway | Yes | Yes (Live Key & Secret) | **VERIFIED** | Transaction percentage fees | Production Ready | Fully Integrated | None | Per-transaction fee |

---

## 3. Geographic Caching & Rate Limiting

- **PostgreSQL Caching:** Frequently accessed tourist discovery points, geocoding results, and route waypoints are cached in Neon PostgreSQL to minimize external network round-trips and respect third-party usage policies.
- **Throttling & Deduplication:** Client-side and server-side request throttling prevents rate-limit violations on Nominatim and Overpass public endpoints.
- **Provider Abstraction:** The mapping and geocoding layers are fully abstracted behind repository interfaces, allowing seamless swapping between Mappls and OSM-based providers via runtime configuration.

---

## 4. GPS & Turn-by-Turn Navigation Status

- **GPS Location Tracking:** Fully functional Android Location Services integration with runtime permission handling, accurate location updates, and graceful failure handling.
- **Navigation & Routing:** Route distance calculation, ETA display, multi-stop itinerary sequencing, and external map app handoff are fully operational.
- **Turn-by-Turn Guidance:** Supported via Mappls SDK routing capabilities where available, with polyline fallback for OSM-based routes.

---
*Signed and Approved — RoamingIQ Engineering Team*
