# Direct UPI Security Report

## 1. Security Principles & Invariants
- **No Client Trust**: Customer return callbacks, UTR submissions, or screenshots never constitute financial settlement.
- **Manual Bank Verification**: Verification requires authorized admin confirmation of actual bank credit or trusted bank observer matching.
- **Immutable Snapshots**: Payment attempts preserve an immutable snapshot of the merchant UPI ID and payee name active when the payment QR was generated.
- **Privacy & Safety**: No UPI PINs, passwords, OTPs, or customer credentials are ever requested, collected, or stored.
- **Idempotency**: Firestore transactions prevent duplicate approvals and repeated eSIM activations.
