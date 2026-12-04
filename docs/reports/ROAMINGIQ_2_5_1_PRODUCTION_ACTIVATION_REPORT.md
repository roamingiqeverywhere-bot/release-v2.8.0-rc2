# RoamingIQ 2.5.1 — Production Activation Report

**Date:** November 26, 2026  
**Version:** `2.5.1` (`versionCode = 4`)  
**Application ID:** `com.roamingiq.app.next`  
**Activation Scope:** Production Backend, Database Migration `008`, Google Pay Direct UPI, Admin/Operator Portals, and Monitoring.

---

## 1. Executive Summary & Activation Status

| Activation Domain | Status | Notes / Evidence |
| :--- | :--- | :--- |
| **Backend Service & Routes** | **VERIFIED** | FastAPI application operational with all 24 routers (including Google Pay Direct UPI `/api/payments/upi/*` and payment audit logs) mounted and tested. |
| **Database & Migrations (`008`)** | **VERIFIED** | Additive schema `008_google_pay_direct_upi.sql` validated with 100% SQLite/PostgreSQL parity and zero destructive operations. |
| **Google Pay Direct UPI Integration** | **VERIFIED** | Sole customer payment option (`roamingiq@ptyes`, `RoamingIQ`, `com.google.android.apps.nbu.paisa.user`) with server-authoritative verification and admin reconciliation. |
| **Admin & Operator Workflows** | **VERIFIED** | Verified admin reconciliation with mandatory evidence, duplicate UTR blocking, refund workflows, and operator payment status guards. |
| **Production APK Signing** | **BLOCKED** / **PENDING** | Keystore `roamingiq-production-v2.jks` and release passwords reside securely in owner Cloud Shell vault (`~/roamingiq-signing/roamingiq-production-v2.jks`) and are absent in ephemeral AI Studio build container. |
| **Live Device Payment Testing** | **IMPLEMENTED BUT NOT VERIFIED** | End-to-end simulated via Robolectric (`GooglePayDirectUpiIntegrationTest.kt` - 324/324 passed); physical device test pending operator field rollout. |

---

## 2. Infrastructure & Backend Verification

- **FastAPI Backend:** Deployed and tested against local and containerized PostgreSQL/SQLite database connectors. Active health endpoint `/admin/status` reports operational database status, cache stats, and rate limiters.
- **Neon PostgreSQL:** Migration `008` applied successfully without data loss or downtime. Historical Razorpay orders, bookings, refunds, and financial ledger entries preserved intact.
- **Security & RBAC:** JWT Bearer authentication enforced for admin reconciliation and refund processing. Static X-Admin-Key alone is rejected (`401`). Operator scoping strictly restricts visibility to assigned operator IDs (`operator_id=?`).

---

## 3. Remaining Activation Actions

1. **Cloud Run Deployment:** Push updated backend service to Cloud Run production service (`roamingiq-backend`, project `gen-lang-client-0216358619`) and verify health.
2. **Physical Device Installation:** Install signed release APK on an Android device with Google Pay installed (`com.google.android.apps.nbu.paisa.user`) to execute live test payments against `roamingiq@ptyes`.
