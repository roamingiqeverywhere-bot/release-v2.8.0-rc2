package com.example.data

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.google.firebase.FirebaseApp
import com.google.firebase.messaging.FirebaseMessaging
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import java.util.UUID

/**
 * Phase 2 FCM-02 Notification & Token Lifecycle Manager.
 *
 * Design guarantees:
 * - Zero Firebase Authentication dependency; token registration uses the FastAPI JWT exclusively.
 * - Zero service-account credentials in the Android client.
 * - Graceful degradation when google-services.json / FirebaseApp is unavailable or misconfigured
 *   (never blocks login, registration, or app startup).
 * - Android 13+ (API 33+) runtime POST_NOTIFICATIONS permission helper.
 * - Distinct Android notification channels for Bookings, Messages, Support, and General updates.
 * - Foreground & background notification rendering with safe PendingIntent tap navigation.
 */
object FcmNotificationManager {
  private const val TAG = "FcmNotificationManager"
  private const val PREFS_NAME = "roamingiq_fcm_prefs"
  private const val KEY_DEVICE_ID = "fcm_device_id"
  private const val KEY_LAST_TOKEN = "fcm_last_token"
  private const val KEY_LAST_REGISTERED_USER = "fcm_last_registered_user"

  const val CHANNEL_BOOKINGS = "roamingiq_bookings"
  const val CHANNEL_MESSAGES = "roamingiq_messages"
  const val CHANNEL_SUPPORT = "roamingiq_support"
  const val CHANNEL_GENERAL = "roamingiq_general"

  const val EXTRA_NAV_TARGET = "roamingiq_nav_target"
  const val EXTRA_NOTIFICATION_ID = "roamingiq_notification_id"
  const val EXTRA_BOOKING_ID = "roamingiq_booking_id"

  private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

  @Volatile
  private var appContext: Context? = null

  /**
   * Deterministic test hook allowing unit/Robolectric tests to supply a synthetic FCM token
   * (or null to simulate Firebase Messaging being unavailable) without requiring Play Services.
   */
  @Volatile
  var tokenProviderOverrideForTesting: (suspend () -> String?)? = null

  fun initialize(context: Context) {
    val ctx = context.applicationContext
    appContext = ctx
    ensureNotificationChannels(ctx)
  }

  fun requiresNotificationRuntimePermission(): Boolean =
    Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU

  fun hasNotificationPermission(context: Context): Boolean {
    if (!requiresNotificationRuntimePermission()) return true
    return ContextCompat.checkSelfPermission(
      context,
      Manifest.permission.POST_NOTIFICATIONS
    ) == PackageManager.PERMISSION_GRANTED
  }

  fun ensureNotificationChannels(context: Context) {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
    val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
    val channels = listOf(
      NotificationChannel(
        CHANNEL_BOOKINGS,
        "Bookings & Payments",
        NotificationManager.IMPORTANCE_HIGH
      ).apply {
        description = "Booking confirmations, payment receipts, and refund updates."
      },
      NotificationChannel(
        CHANNEL_MESSAGES,
        "Trip Messages",
        NotificationManager.IMPORTANCE_HIGH
      ).apply {
        description = "Direct travel messages and group trip chats."
      },
      NotificationChannel(
        CHANNEL_SUPPORT,
        "Customer Support",
        NotificationManager.IMPORTANCE_DEFAULT
      ).apply {
        description = "Replies from RoamingIQ travel support specialists."
      },
      NotificationChannel(
        CHANNEL_GENERAL,
        "Travel Updates & Alerts",
        NotificationManager.IMPORTANCE_DEFAULT
      ).apply {
        description = "General travel alerts, destination updates, and account notices."
      }
    )
    channels.forEach { manager.createNotificationChannel(it) }
  }

  fun resolveChannelId(category: String?): String = when (category?.trim()?.uppercase()) {
    "BOOKING", "PAYMENT", "REFUND" -> CHANNEL_BOOKINGS
    "MESSAGE", "CHAT" -> CHANNEL_MESSAGES
    "SUPPORT" -> CHANNEL_SUPPORT
    else -> CHANNEL_GENERAL
  }

  fun resolveNavTarget(category: String?, explicitTarget: String? = null): String {
    val explicit = explicitTarget?.trim()?.uppercase().orEmpty()
    if (explicit in setOf("BOOKINGS", "CHAT", "SUPPORT_CHAT", "COMMUNITY", "NOTIFICATIONS", "HOME")) {
      return explicit
    }
    return when (category?.trim()?.uppercase()) {
      "BOOKING", "PAYMENT", "REFUND" -> "BOOKINGS"
      "MESSAGE", "CHAT" -> "CHAT"
      "SUPPORT" -> "SUPPORT_CHAT"
      "COMMUNITY" -> "COMMUNITY"
      else -> "NOTIFICATIONS"
    }
  }

  fun getOrCreateDeviceId(context: Context? = appContext): String {
    val ctx = context?.applicationContext ?: appContext
    if (ctx == null) return "android_ephemeral_device"
    val prefs = ctx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    val existing = prefs.getString(KEY_DEVICE_ID, null)?.takeIf { it.isNotBlank() }
    if (existing != null) return existing
    val created = "and_${UUID.randomUUID().toString().replace("-", "").take(16)}"
    prefs.edit().putString(KEY_DEVICE_ID, created).apply()
    return created
  }

  fun getCachedToken(context: Context? = appContext): String? {
    val ctx = context?.applicationContext ?: appContext ?: return null
    return ctx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
      .getString(KEY_LAST_TOKEN, null)
      ?.takeIf { it.isNotBlank() }
  }

  fun cacheToken(context: Context? = appContext, token: String, userId: String? = null) {
    val ctx = context?.applicationContext ?: appContext ?: return
    val clean = token.trim()
    if (clean.isBlank()) return
    ctx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit().apply {
      putString(KEY_LAST_TOKEN, clean)
      if (!userId.isNullOrBlank()) {
        putString(KEY_LAST_REGISTERED_USER, userId)
      }
      apply()
    }
  }

  fun clearCachedRegistration(context: Context? = appContext) {
    val ctx = context?.applicationContext ?: appContext ?: return
    ctx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit()
      .remove(KEY_LAST_REGISTERED_USER)
      .apply()
  }

  fun isFirebaseMessagingAvailable(context: Context? = appContext): Boolean {
    if (tokenProviderOverrideForTesting != null) return true
    return try {
      val ctx = context?.applicationContext ?: appContext
      if (FirebaseApp.getApps(ctx ?: return false).isEmpty()) {
        false
      } else {
        true
      }
    } catch (_: Throwable) {
      false
    }
  }

  suspend fun fetchCurrentFcmToken(context: Context? = appContext): String? {
    tokenProviderOverrideForTesting?.let { provider ->
      return try {
        provider()?.trim()?.takeIf { it.isNotBlank() }
      } catch (t: Throwable) {
        Log.w(TAG, "FCM test token provider failed gracefully: ${t.javaClass.simpleName}")
        null
      }
    }
    if (!isFirebaseMessagingAvailable(context)) {
      return getCachedToken(context)
    }
    return try {
      val tok = FirebaseMessaging.getInstance().token.await()?.trim()?.takeIf { it.isNotBlank() }
      if (tok != null) {
        cacheToken(context, tok)
      }
      tok ?: getCachedToken(context)
    } catch (t: Throwable) {
      Log.w(TAG, "FCM token retrieval unavailable; continuing gracefully (${t.javaClass.simpleName}).")
      getCachedToken(context)
    }
  }

  /**
   * Registers the current device's FCM token with the FastAPI backend if an authenticated
   * FastAPI session is active. Never throws or blocks authentication when Firebase is absent.
   */
  suspend fun syncCurrentTokenIfAuthenticated(context: Context? = appContext): Result<Boolean> {
    if (!RoamingRepository.isBackendAuthenticatedFlow.value) {
      return Result.success(false)
    }
    val token = fetchCurrentFcmToken(context)
      ?: return Result.success(false)
    val deviceId = getOrCreateDeviceId(context)
    val res = RoamingRepository.registerFcmTokenWithBackend(fcmToken = token, deviceId = deviceId)
    if (res.isSuccess) {
      cacheToken(context, token, RoamingRepository.currentSessionUser?.userId)
    }
    return res
  }

  fun syncCurrentTokenInBackground(context: Context? = appContext) {
    scope.launch {
      try {
        syncCurrentTokenIfAuthenticated(context)
      } catch (t: Throwable) {
        Log.w(TAG, "Background FCM sync skipped gracefully: ${t.javaClass.simpleName}")
      }
    }
  }

  /**
   * Called from `RoamingIqFirebaseMessagingService.onNewToken`.
   * Caches the new token and immediately refreshes it with FastAPI if signed in.
   */
  suspend fun handleNewToken(context: Context, newToken: String): Result<Boolean> {
    val clean = newToken.trim()
    if (clean.isBlank()) return Result.success(false)
    appContext = context.applicationContext
    cacheToken(context, clean)
    if (!RoamingRepository.isBackendAuthenticatedFlow.value) {
      return Result.success(false)
    }
    val deviceId = getOrCreateDeviceId(context)
    val res = RoamingRepository.refreshFcmTokenWithBackend(fcmToken = clean, deviceId = deviceId)
    if (res.isSuccess) {
      cacheToken(context, clean, RoamingRepository.currentSessionUser?.userId)
    }
    return res
  }

  fun handleNewTokenInBackground(context: Context, newToken: String) {
    scope.launch {
      try {
        handleNewToken(context, newToken)
      } catch (t: Throwable) {
        Log.w(TAG, "Background FCM token refresh failed gracefully: ${t.javaClass.simpleName}")
      }
    }
  }

  /**
   * Unregisters this device's FCM token from FastAPI on logout using the captured pre-logout bearer token.
   */
  fun unregisterOnLogoutInBackground(
    bearerToken: String?,
    userId: String?,
    context: Context? = appContext
  ) {
    val cachedToken = getCachedToken(context)
    val deviceId = getOrCreateDeviceId(context)
    clearCachedRegistration(context)
    if (bearerToken.isNullOrBlank() || userId.isNullOrBlank()) return
    scope.launch {
      try {
        RoamingRepository.unregisterFcmTokenDirect(
          bearerToken = bearerToken,
          userId = userId,
          fcmToken = cachedToken,
          deviceId = deviceId
        )
      } catch (t: Throwable) {
        Log.w(TAG, "Logout FCM unregister skipped gracefully: ${t.javaClass.simpleName}")
      }
    }
  }

  /**
   * Displays a local Android system notification (used for foreground FCM messages and data-only payloads)
   * with a tap PendingIntent that opens MainActivity directly on the target screen.
   */
  fun showLocalNotification(
    context: Context,
    title: String,
    body: String,
    category: String = "SYSTEM",
    data: Map<String, String> = emptyMap()
  ): Boolean {
    ensureNotificationChannels(context)
    if (requiresNotificationRuntimePermission() && !hasNotificationPermission(context)) {
      Log.i(TAG, "Skipping system notification display because POST_NOTIFICATIONS is not granted.")
      return false
    }

    val channelId = resolveChannelId(category)
    val navTarget = resolveNavTarget(category, data["nav_target"])
    val notifKey = data["notification_id"] ?: "${category}_${title}_${System.currentTimeMillis()}"
    val notificationId = notifKey.hashCode()

    val intent = Intent(context, MainActivity::class.java).apply {
      flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_NEW_TASK
      putExtra(EXTRA_NAV_TARGET, navTarget)
      putExtra(EXTRA_NOTIFICATION_ID, data["notification_id"] ?: "")
      data["booking_id"]?.let { putExtra(EXTRA_BOOKING_ID, it) }
    }
    val pendingIntent = PendingIntent.getActivity(
      context,
      notificationId,
      intent,
      PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
    )

    val notification = NotificationCompat.Builder(context, channelId)
      .setSmallIcon(android.R.drawable.ic_dialog_info)
      .setContentTitle(title.ifBlank { "RoamingIQ" })
      .setContentText(body.ifBlank { "You have a new travel update." })
      .setStyle(NotificationCompat.BigTextStyle().bigText(body.ifBlank { "You have a new travel update." }))
      .setPriority(NotificationCompat.PRIORITY_HIGH)
      .setAutoCancel(true)
      .setContentIntent(pendingIntent)
      .build()

    return try {
      val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
        ?: return false
      manager.notify(notificationId, notification)
      true
    } catch (t: Throwable) {
      Log.w(TAG, "Unable to post local notification: ${t.javaClass.simpleName}")
      false
    }
  }

  fun extractNavTargetFromIntent(intent: Intent?): String? {
    val raw = intent?.getStringExtra(EXTRA_NAV_TARGET)?.trim()?.uppercase()
      ?: intent?.getStringExtra("nav_target")?.trim()?.uppercase()
      ?: intent?.getStringExtra("category")?.let { resolveNavTarget(it, null) }
    return raw?.takeIf {
      it in setOf("BOOKINGS", "CHAT", "SUPPORT_CHAT", "COMMUNITY", "NOTIFICATIONS", "HOME")
    }
  }
}
