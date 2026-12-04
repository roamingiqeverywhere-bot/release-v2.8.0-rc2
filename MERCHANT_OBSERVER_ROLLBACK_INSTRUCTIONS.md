# Merchant Observer Rollback Instructions

## 1. Emergency Rollback Procedure
If any issue arises with the Merchant UPI Observer module:
1. Navigate to Admin Dashboard → Payment Management → Bank Observer.
2. Toggle `observerEnabled = false` and `automaticPaymentApproval = false`.
3. Revoke registered merchant observer devices.
4. If necessary, disable notification listener access in the Android device system settings.
5. All existing bookings, user profiles, eSIM inventory, and manual payment verification workflows remain fully functional and unaffected.
