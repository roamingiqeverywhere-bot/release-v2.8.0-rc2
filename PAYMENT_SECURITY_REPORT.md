# Payment Security Report

## 1. Security Invariants
- **No Client Trust**: Client-side amounts or status claims are ignored. Authoritative amounts are computed server-side from catalog pricing.
- **Server-to-Server Verification**: Callbacks and browser redirects are untrusted until verified via direct Paytm Status API calls and checksum verification.
- **Secret Management**: Credentials (`PAYTM_MERCHANT_KEY`, `PAYTM_MERCHANT_ID`) are stored in Firebase Secret Manager and never exposed to client applications or logs.
- **Idempotency & RBAC**: Strict idempotency keys prevent double processing, and RBAC ensures only authorized admins access payment administration and audits.
