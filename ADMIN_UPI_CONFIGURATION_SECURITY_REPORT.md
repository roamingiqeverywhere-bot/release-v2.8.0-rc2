# Admin-Controlled Merchant UPI Configuration Security Report

## 1. Security Invariants & Access Control
- **Super-Admin Authorization**: Only authenticated super-administrators with valid JWT bearer tokens and reauthentication confirmation can update merchant UPI credentials.
- **No Hardcoded Secrets**: Credentials and VPA configurations reside dynamically in Firestore and are fetched server-side; none are bundled into Android APKs or static website assets.
- **Immutable Payment Attempts**: Pending or historical payment attempts reference the exact merchant UPI snapshot active at their creation time, preventing retrospective URI modification attacks.
- **Manual Verification Mandate**: Automated callback success or customer UTR submissions are strictly classified as unverified claims; final settlement requires explicit admin bank statement confirmation.
