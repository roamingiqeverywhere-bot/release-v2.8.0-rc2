package com.example.data

import android.util.Log
import com.google.firebase.messaging.FirebaseMessagingService
import com.google.firebase.messaging.RemoteMessage

/**
 * RoamingIQ Firebase Cloud Messaging Service (Phase 2 FCM-02).
 *
 * - Handles token rotation via `onNewToken` and syncs securely to FastAPI `/api/v1/notifications/refresh-token`.
 * - Handles foreground and data-only push messages via `onMessageReceived` and routes tap actions cleanly.
 * - Requires zero Firebase Authentication and contains zero service-account credentials.
 */
class RoamingIqFirebaseMessagingService : FirebaseMessagingService() {

  override fun onNewToken(token: String) {
    super.onNewToken(token)
    Log.i(TAG, "Received rotated FCM device token (length=${token.length}); scheduling backend sync.")
    FcmNotificationManager.handleNewTokenInBackground(applicationContext, token)
  }

  override fun onMessageReceived(message: RemoteMessage) {
    super.onMessageReceived(message)
    handleRemotePayload(
      title = message.notification?.title ?: message.data["title"] ?: "RoamingIQ",
      body = message.notification?.body ?: message.data["body"] ?: "You have a new travel notification.",
      data = message.data
    )
  }

  /**
   * Package-visible helper so Robolectric unit tests can verify notification rendering and
   * category/channel routing deterministically without needing Google Play Services IPC.
   */
  internal fun handleRemotePayload(
    title: String,
    body: String,
    data: Map<String, String> = emptyMap()
  ): Boolean {
    val category = data["category"] ?: "SYSTEM"
    return FcmNotificationManager.showLocalNotification(
      context = applicationContext,
      title = title,
      body = body,
      category = category,
      data = data
    )
  }

  companion object {
    private const val TAG = "RoamingIqFcmService"
  }
}
