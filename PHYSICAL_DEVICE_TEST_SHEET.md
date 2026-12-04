# RoamingIQ 2.1.5 Physical Device Test Sheet

Please follow these steps on a real Android 14+ device.

## 1. Installation
- [ ] **Fresh Install**: Install `RoamingIQ-2.1.5-release-signed.apk`.
- [ ] **Upgrade Path**: Install version 2.1.4, then install 2.1.5 over it. Verify app doesn't crash.

## 2. Customer Journey
- [ ] **Registration**: Register with a new email.
- [ ] **Data Isolation**: Go to "My Trips". Verify it is empty.
- [ ] **Profile**: Change display name and upload a photo (if available).
- [ ] **Search**: Search for "Beed -> Pune" bus.
- [ ] **Booking**: Request a seat. Verify "Pending Confirmation" status.
- [ ] **Stay Search**: Search for hotels in Goa.
- [ ] **Stay Booking**: Request a room.

## 3. Operator Workflows
- [ ] **Login**: Log in via Operator Portal path with `partner@beachhousegoa.in` (use partner2026 for test).
- [ ] **Action**: View pending requests. Accept the stay booking request from step 2.
- [ ] **Verification**: Log back in as customer. Verify status changed to "ACCEPTED" or "PAYMENT PENDING".

## 4. Admin Portal
- [ ] **Login**: Log in via Admin Central path with `admin@roamingiq.in` (use admin2026 for test).
- [ ] **Operator Management**: View list of operators. Approve a 'SUBMITTED' operator.
- [ ] **Audit**: Go to Security Logs. Verify your login and approval actions are recorded.

## 5. System Stability
- [ ] **Persistence**: Kill the app from multitasking. Re-open. Verify you are still logged in.
- [ ] **Logout**: Log out. Verify you return to login screen and cannot access "My Trips".
- [ ] **Restart**: Reboot the phone. Verify data integrity on first launch.
