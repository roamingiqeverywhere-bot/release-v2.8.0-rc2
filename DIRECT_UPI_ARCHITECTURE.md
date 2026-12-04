# Direct UPI Architecture

## 1. Overview
RoamingIQ Direct UPI Architecture supports universal UPI payment collection via standard UPI URIs (`upi://pay?pa=...&pn=...&am=...&cu=INR&tn=...`), dynamic QR codes, Android UPI intents, and merchant-side bank notification observation.

## 2. Component Workflow
1. **Initiation**: Customer selects eSIM package and chooses UPI payment. RoamingIQ server generates a unique payment reference and `paymentAttempts/{id}` record with an immutable snapshot of merchant UPI ID and payee name.
2. **Presentation**: Client displays dynamic QR code, intent link, copy buttons, and Android app chooser.
3. **Customer Action**: Customer pays using Google Pay, PhonePe, Paytm, BHIM, etc., and optionally submits UTR.
4. **Bank Credit Verification**: Merchant verifies bank statement or merchant observer captures bank credit notification via secure ingestion (`ingestBankCreditObservation`).
5. **Admin Approval**: Authorized admin reviews payment and observation, confirming actual bank credit.
6. **Fulfilment**: Backend transitions payment to `VERIFIED` and triggers one-time eSIM activation via idempotency protection.
