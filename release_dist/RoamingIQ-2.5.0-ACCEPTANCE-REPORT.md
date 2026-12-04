# RoamingIQ 2.5.0 — Final Acceptance Report (Including Messaging & Support Repair)

## 1. Production Non-Interference Confirmation
All live production infrastructure, services, and user records remain **100% untouched and NOT redeployed**:

| Production Service | Status | Verification |
|---|---|---|
| Live Cloud Run Service (`https://roamingiq-backend-824410808428.asia-south1.run.app`) | **NOT DEPLOYED / UNTOUCHED** | Zero Cloud Run redeployments, restarts, or live traffic modifications. Backend source fixes are staged locally in `backend/` awaiting separate deployment approval. |
| Production Neon PostgreSQL Database | **UNTOUCHED** | Zero schema migrations, inserts, updates, or deletions. Backend pytest suite ran exclusively against isolated temporary SQLite databases. |
| Firebase Project & Auth (`gen-lang-client-0216358619`) | **UNTOUCHED** | Existing customer accounts and `com.roamingiq.app.next` registration unchanged. |
| Cloudinary Media Pipeline (`faiap5dl`) | **UNTOUCHED** | Backend-signed upload pipeline preserved for Admin/Operator image uploads. |

---

## 2. Production Backend URL & Connectivity Verification (Read-Only)
- `https://roamingiq-backend-824410808428.asia-south1.run.app`: Verified production URL embedded in `app-debug.apk`.
- `https://roamingiq-backend-82441088428.asia-south1.run.app`: Stale 11-digit typo URL blocked/cleared automatically by `BackendClient.INVALID_TYPO_PROD_HOST`.
- **DEX Markers Verified**: `https://roamingiq-backend-824410808428.asia-south1.run.app`, `LenientBooleanJsonAdapter`, `SupportCenterScreen`, and zero hardcoded fake `sup_gen`.

---

## 3. Messaging & Support Repair Summary

### A. Android Frontend Fixes (Included in Rebuilt Debug APK)
1. **Lenient Boolean Deserialization (`BackendClient.kt`)**:
   - Registered `LenientBooleanJsonAdapter` in Moshi for both primitive `boolean` and boxed `Boolean` to seamlessly deserialize live PostgreSQL/FastAPI integer JSON (`0`/`1`) as well as native booleans (`true`/`false`), fixing parsing crashes on `POST /api/v1/chat/messages`, `GET /api/v1/chat/conversations/{id}/messages`, `GET /api/v1/support/threads/{id}`, and `GET /api/v1/notifications/me`.
   - Aligned `BackendSupportThreadDto` with live backend fields (`user_name`, `user_email`, `messages_count`) and added `target_user_id` to `BackendSupportThreadCreateRequest`.
2. **Real Server-Backed Customer Support (`SupportCenterScreen.kt`, `MainActivity.kt`, `RoamingRepository.kt`, `Models.kt`)**:
   - Removed the hardcoded fake `conv_01` seed from `RoamingRepository.supportConversations` and the hardcoded `"sup_gen"` fallback in `MainActivity.kt`.
   - Added dedicated `SupportCenterScreen` for `Screen.SUPPORT_CHAT` with real `GET/POST /api/v1/support/threads`, refresh button, truthful loading/error/retry states, and text-only ticket creation.
3. **Support Dialog Refresh, Error Handling & Role Isolation (`SupportChatDialog.kt`)**:
   - Surfaces fetch failures with a `Retry` banner instead of swallowing errors, adds manual Refresh (`support_dialog_refresh_button`) + safe 8s live polling, auto-scrolls to newest messages, sends `WAITING_FOR_CUSTOMER` on Admin public replies, and hides private admin notes from both `CUSTOMER` and `OPERATOR` roles.
4. **Direct Text-Only Chat (`DirectChatScreen.kt`)**:
   - Strictly text-only (`mediaUrl = null`, zero user attachment controls), adds manual Refresh buttons (`chat_list_refresh_button`, `chat_thread_refresh_button`), safe 8s active polling, immediate local `unreadCount = 0` reset when messages load, conversation refresh on Back, message deduplication, and auto-scroll.
5. **Admin Support Inbox & Booking Support (`AdminPortalScreen.kt`)**:
   - Removed local fake `"conv_<bookingId>"` thread fabrication in booking cards and `BookingDetailsEditorDialog`; opens existing server thread or creates a genuine server thread via `POST /api/v1/support/threads` with `target_user_id`.
   - Enhanced Admin Support Inbox with Refresh (`admin_support_refresh_button`), `IN_PROGRESS`/`CLOSED` filter chips, customer name display (`user_name`), and message counts.
6. **Operator-to-Admin Support (`OperatorPortalScreen.kt`)**:
   - Added 5th tab `"Support"` (`operator_tab_Support`) wired to `GET/POST /api/v1/support/threads` (`category = "OPERATOR_SUPPORT"`) and `SupportChatDialog(actorRole = "OPERATOR")`, text-only and role-isolated.
7. **Notification Category Mapping (`NotificationsScreen.kt`)**:
   - Mapped `MESSAGE` category cleanly alongside `COMMUNITY`/`CHAT`.

### B. Backend Source Changes Staged Locally (Awaiting Separate Deployment Approval — NOT Deployed)
1. `backend/app/core/auth.py`: Preserves `full_name` / `business_name` in `get_current_user()` from JWT claims.
2. `backend/app/api/endpoints/support.py`: Adds optional `target_user_id` for Admin-initiated threads targeting a customer/operator, preserves actual caller `sender_role` (`CUSTOMER`/`OPERATOR`/`ADMIN`/`SUPERADMIN`), resolves real user name/email from `users`, serializes native boolean `is_internal_note` + `customer_name` alias, enforces text-only for non-admins, and dispatches `fcm_service.send_notification(..., category="SUPPORT")` safely outside DB transactions.
3. `backend/app/api/endpoints/chat_community.py`: Serializes native booleans for `is_delivered`/`is_read`, enforces text-only non-admin direct messages, rejects blank/self/missing-recipient requests, resolves real `sender_name` from `users`, and dispatches `fcm_service.send_notification(..., category="MESSAGE")`.
4. `backend/app/services/fcm_service.py`: Serializes `notifications.is_read` as native Python `bool`.
5. `backend/tests/test_messaging_and_support_repair.py`: Isolated SQLite regression tests (6/6 passed).

---

## 4. Automated Test Results (Local JVM / Robolectric & Isolated SQLite Only)
> **Important Distinction**: These results verify automated Android JVM/Robolectric tests (using live backend integer-boolean JSON payloads) and isolated local SQLite backend tests. They are **NOT** live production end-to-end device tests against Cloud Run + Neon PostgreSQL.

- **Android Suite (`gradle :app:testDebugUnitTest`)**: **297 tests across 28 suites — 297 passed, 0 failed, 0 errors, 0 skipped**
  - `MessagingAndSupportRepairTest`: **6/6 passed** (live `0`/`1` integer JSON parsing for direct chat, support threads, and notifications; direct chat unread reset & refresh; customer support without `conv_01`/`sup_gen`; admin `target_user_id` & `WAITING_FOR_CUSTOMER`; operator Support tab & private note isolation).
  - `RoamingIQ250FrontendAcceptanceTest`: **24/24 passed**.
- **Backend Suite (`python3 -m unittest discover -s backend/tests -p "test_*.py"`)**: **140 tests — 139 passed, 1 skipped, 0 failed, 0 errors**
  - `test_messaging_and_support_repair.py`: **6/6 passed** (customer↔customer text-only DM lifecycle/unread/privacy/notifications, validation, customer↔admin support & internal note isolation, admin-initiated `target_user_id`, operator↔admin support & role authorization, JWT `full_name` & notification read state).

---

## 5. Final Verified APK & Source Archive
- **APK**: `release_dist/RoamingIQ-2.5.0-DEBUG.apk` (also synced to `apk_downloads/RoamingIQ-2.5.0-DEBUG.apk` and `public/apk_downloads/RoamingIQ-2.5.0-DEBUG.apk`)
  - **Package ID (`aapt2`)**: `com.roamingiq.app.next`
  - **Version (`aapt2`)**: `versionName = 2.5.0`, `versionCode = 4`
  - **SDK (`aapt2`)**: `minSdkVersion = 24`, `targetSdkVersion = 36`, `compileSdkVersion = 36`
  - **Size**: `36,260,613` bytes (~34.58 MB)
  - **APK SHA-256**: `cc410a2e6c4d9b28ee7be39b7aceea7556dc9bcfc7b05f7d063fdff6c6a71cfd`
  - **Signature (`apksigner`)**: Verified APK Signature Scheme v2 (`CN=Android Debug, O=Android, C=US`, SHA-256 `61ecdb150b2786e0239d26d60d84c49e2e52494727637156298afe6533752ffa`)
- **Complete Source Export**: `release_dist/RoamingIQ-2.5.0-SOURCE.zip` (also synced to `apk_downloads/` and `public/apk_downloads/`)
  - **Files**: `298` files (`0` secrets, private signing keys, caches, DB files, or APKs)
  - **Size**: `5,792,247` bytes (~5.52 MB)
  - **Source ZIP SHA-256**: `8496e602bb60a2df240d8c9f37344a0d22779ff25fbbc0244535f497d63f4f70`

---

## 6. Live Production End-to-End Verification Status
- **Not Yet Live-Verified**: Because no physical Android device/emulator is attached here and production Cloud Run has **not** been redeployed per your approval boundary:
  1. Installing the rebuilt APK against the **current live Cloud Run** immediately resolves the Moshi integer-boolean crash, hardcoded `conv_01`/`sup_gen`, fake booking thread IDs, unread reset, refresh, and Operator Support UI.
  2. Features requiring the staged backend source fixes — real JWT `full_name` resolution, in-app/FCM notifications on new direct/support messages, Admin-initiated `target_user_id` threads, non-admin `media_url` stripping on the server, and `OPERATOR` `sender_role` persistence — require your separate approval to deploy the 4 modified files in `backend/` to Cloud Run.
