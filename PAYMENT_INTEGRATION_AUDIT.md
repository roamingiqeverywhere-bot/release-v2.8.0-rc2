# Payment Integration Audit: Paytm UPI (UPIPay + Firebase / FastAPI)

## 1. Executive Summary
This audit document inspects the existing RoamingIQ architecture (FastAPI backend on Cloud Run, Firebase Firestore, Android Jetpack Compose client, Admin portal) and details the integration plan for Paytm Business UPI payments via the `upipay` SDK adapter pattern, while keeping live payments disabled (`paymentsEnabled = false`, `livePaymentsEnabled = false`, sandbox mode default).

## 2. Existing Infrastructure & Configuration Inspection
- **Firebase Project**: `ai-studio-android-remixroa-2ba76e78-01d8-4822-a356-c4f6b7614b40`
- **Backend Runtime**: Python FastAPI (`backend/app`) deployed on Google Cloud Run (`asia-south1`, `roamingiq-backend`).
- **Database**: Firebase Firestore + SQLite local test backing.
- **Authentication**: Firebase Auth & JWT bearer tokens (`get_current_user`, admin RBAC).
- **Existing Payments**: Google Pay Direct UPI integration (`google_pay_upi.py`), Razorpay historical orders (`payment_orders`).

## 3. Scope of Modifications & New Files
### Modified Files
- `backend/app/main.py`: Mount Paytm UPI payment router.
- `backend/app/core/db.py`: Add `payment_settings`, `payment_attempts`, `payment_events`, `payment_audit_logs` tables and non-destructive columns.
- Admin dashboard (`AdminPortalScreen.kt` & `admin.py`): Add Paytm UPI management section.

### New Files
- `backend/app/api/endpoints/paytm_upi.py`: Server-side Paytm UPI payment endpoints (`createPaytmPayment`, `verifyPaytmPayment`, `getPaytmPaymentStatus`, `reconcilePaytmPayment`, etc.).
- `PAYMENT_INTEGRATION_AUDIT.md`
- `PAYMENT_ARCHITECTURE.md`
- `PAYTM_CONFIGURATION_GUIDE.md`
- `PAYMENT_SECURITY_REPORT.md`
- `PAYMENT_TEST_REPORT.md`
- `PAYMENT_ROLLBACK_GUIDE.md`

## 4. Security Risks & Mitigations
- **Risk**: Client-supplied amount tampering.
  - *Mitigation*: Server calculates authoritative price from Firestore package/membership catalog.
- **Risk**: Unverified browser redirect treated as successful payment.
  - *Mitigation*: Strict server-to-server Paytm Status API verification and cryptographic checksum validation.
- **Risk**: Exposed merchant credentials.
  - *Mitigation*: Stored exclusively in Firebase Secret Manager / environment variables; never exposed to client apps.

## 5. Rollback Plan
If issues arise, toggle `paymentsEnabled = false` and `livePaymentsEnabled = false` via admin settings or environment variables, falling back to Google Pay Direct UPI or manual verification mode without affecting core booking/eSIM workflows.
