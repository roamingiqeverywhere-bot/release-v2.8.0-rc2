# Merchant Observer Security Report

## 1. Security & Privacy Invariants
- **Zero Credential Exposure**: The observer never reads, collects, or transmits UPI PINs, bank passwords, OTPs, or customer personal data.
- **Strict Whitelisting**: Only notifications originating from explicitly configured, whitelisted banking application package names are processed.
- **No Direct Approval**: Incoming credit observations create verification candidates (`bankCreditObservations`) but can **never** automatically mark payments as `VERIFIED` or trigger eSIM activation without explicit admin review and confirmation of actual bank credit.
- **Device Revocation**: Administrators can instantly revoke any paired observer device from the Admin Dashboard, terminating token ingestion.
