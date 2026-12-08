# RoamingIQ PayU v2 Hosted Checkout — Sandbox Setup

## Scope and safety
- Provider: PayU v2 Hosted Checkout / non-seamless.
- Sandbox endpoints only: `https://apitest.payu.in/v2/payments` and `https://test.payu.in/v3/transaction`.
- Live payments are hard-disabled in this implementation. `PAYU_LIVE_ENABLED` is always false.
- Razorpay endpoints and records are unchanged.
- Payment amounts are read from the server-side `bookings.amount_paid_inr`; the client cannot supply an amount.
- A browser return is never treated as proof of payment. The backend calls PayU's transaction verification API and checks transaction ID, amount and successful/captured status before settlement.

## Cloud Run / sandbox environment variables
Set these only in the sandbox/staging service:
- `PAYU_SANDBOX_ENABLED=true`
- `PAYU_TEST_KEY` = PayU Test Merchant Key
- `PAYU_TEST_SALT` = PayU Test Salt
- `PAYU_CALLBACK_BASE_URL` = public HTTPS API base URL, without a trailing slash (for example, `https://api.example.com`)

Never add test or production secrets to Flutter, source control, APK assets, logs or client-side configuration. Store them in Secret Manager and reference them from the Cloud Run service.

## Backend API
1. `GET /api/v1/payu/status` — returns configuration presence only; never returns secret values.
2. `POST /api/v1/payu/checkout` — authenticated. Body: `booking_id`, `first_name`, `phone`, `address1`, `city`, `state`, `zip_code`, optional `last_name`. The backend obtains amount and owner from the booking/user database.
3. `POST /api/v1/payu/callback` — PayU success/failure/cancel return. It extracts the transaction reference, calls PayU v3 verification server-to-server, validates the verified amount and transaction reference, then settles idempotently.

The mobile app should open the returned `checkout_url` in the system browser / secure browser tab and refresh the booking/payment status from the backend after the return. Do not mark a booking paid based on the app deep link or redirect query parameters.

## Before testing
- Obtain test Key and Salt from PayU Dashboard Test Mode.
- Configure the public HTTPS callback base URL on the sandbox backend.
- Verify the PayU test account is provisioned for v2 Hosted Checkout.
- Test success, failure, cancel, duplicate callback, amount mismatch, unknown transaction, and network timeout.
- Confirm that only a server-verified successful transaction can change a booking to PAID.
- Confirm Razorpay tests and existing payment history remain unchanged.

## Production gate
Do not configure production credentials or switch endpoints until PayU approves the merchant profile, confirms the third-party travel collection/settlement model, activates requested payment methods and international acceptance, and RoamingIQ completes end-to-end sandbox and security testing. Production enablement requires a separate reviewed change.
