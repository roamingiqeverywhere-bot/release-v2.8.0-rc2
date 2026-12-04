# Direct UPI Test Report

## 1. Test Suite Coverage
- **URI & QR Generation**: Validated standard URI formatting (`upi://pay?pa=...`), correct amount encoding in paise, and special-character escaping.
- **Android Intent Resolver**: Verified app chooser compatibility and fallback handling.
- **Workflow & RBAC**: Tested customer checkout, UTR submission, admin verification, duplicate prevention, and one-time eSIM fulfilment gating.
- **Safety Lock Verification**: Confirmed live payment collection remains disabled by default.
