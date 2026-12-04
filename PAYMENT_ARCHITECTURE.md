# Payment Architecture: Paytm UPI (UPIPay Adapter + Firebase & FastAPI)

## 1. Architecture Overview
RoamingIQ integrates Paytm Business UPI payments using a secure server-to-server adapter pattern aligned with the `upipay` specification. All payment creation, status verification, cryptographic checksum validation, and state transitions execute within trusted Firebase Cloud Functions / FastAPI backend endpoints.

## 2. Component Interaction Flow
1. **Initiation**: Client calls `POST /api/v1/payments/paytm/create` with `booking_id` or `item_id`.
2. **Server Validation**: Backend validates ownership, checks active pricing from catalog, calculates amount in paise, and generates a unique payment attempt record (`paymentAttempts/{id}`).
3. **Checkout**: Backend interacts with Paytm Business API (via UPIPay adapter spec) to generate a secure payment URL / intent.
4. **Callback & Verification**: Paytm posts to `POST /api/v1/payments/paytm/callback`. Backend verifies cryptographic checksums, queries the Paytm Status API server-to-server, and atomically updates payment status to `VERIFIED` only upon unambiguous confirmation.
5. **Fulfilment**: `VERIFIED` status unlocks eSIM activation and booking confirmation.
