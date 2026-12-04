package com.example.data

import android.app.Notification
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Build
import android.provider.Settings
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.util.Locale

data class ParsedMerchantCreditNotification(
    val bankPackage: String,
    val title: String,
    val sanitizedText: String,
    val amountInr: Int,
    val utrNumber: String,
    val observedAtEpochSec: Double
)

/**
 * Merchant Android NotificationListenerService for observing incoming UPI / Bank credit notifications
 * on the admin's designated merchant phone (`roamingiq@dbs` / DBS Bank).
 *
 * Strict Privacy & Security Rules:
 * 1. Disabled by default (`observerEnabled = false`) until explicitly enabled by an authorized admin.
 * 2. Monitors ONLY explicitly whitelisted bank/UPI packages (`WHITELISTED_PACKAGES`).
 * 3. Immediately discards any notification containing OTPs, UPI PINs, MPINs, passwords, or CVVs.
 * 4. Ignores non-credit notifications (e.g., promotional alerts, debit alerts, chat messages).
 * 5. Never marks an order PAID automatically — ingested observations only create candidate matches
 *    requiring admin verification.
 */
class MerchantUpiObserverService : NotificationListenerService() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onListenerConnected() {
        super.onListenerConnected()
        _listenerConnected.value = true
    }

    override fun onListenerDisconnected() {
        super.onListenerDisconnected()
        _listenerConnected.value = false
    }

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        if (sbn == null) return
        if (!_observerEnabledFlow.value) return

        val pkg = sbn.packageName?.trim().orEmpty()
        val extras = sbn.notification?.extras
        val title = extras?.getCharSequence(Notification.EXTRA_TITLE)?.toString().orEmpty()
        val text = extras?.getCharSequence(Notification.EXTRA_TEXT)?.toString().orEmpty()
        val bigText = extras?.getCharSequence(Notification.EXTRA_BIG_TEXT)?.toString().orEmpty()
        val body = if (bigText.length > text.length) bigText else text

        val parsed = parseAndFilterNotification(
            packageName = pkg,
            title = title,
            text = body,
            observedAtEpochSec = (sbn.postTime.takeIf { it > 0 } ?: System.currentTimeMillis()) / 1000.0
        ) ?: return

        val dedupKey = "${parsed.bankPackage}:${parsed.amountInr}:${parsed.utrNumber.ifBlank { parsed.sanitizedText.hashCode().toString() }}"
        if (!recordDedupKey(dedupKey)) return

        _recentLocalObservations.value = (listOf(parsed) + _recentLocalObservations.value).take(50)

        serviceScope.launch {
            RoamingRepository.ingestMerchantCreditObservationWithBackend(parsed)
        }
    }

    companion object {
        val DEFAULT_WHITELISTED_PACKAGES = setOf(
            "com.dbs.in.digitalbank",
            "com.google.android.apps.nbu.paisa.user",
            "com.phonepe.app",
            "net.one97.paytm",
            "in.org.npci.upiapp"
        )

        private val SENSITIVE_REGEX = Regex(
            pattern = "\\b(otp|one\\s*time\\s*password|upi\\s*pin|mpin|password|verification\\s*code|cvv|do\\s*not\\s*share)\\b",
            option = RegexOption.IGNORE_CASE
        )
        private val CREDIT_KEYWORDS = listOf("credited", "received", "credit", "paid you", "deposited", "upi")
        private val AMOUNT_REGEX = Regex(
            pattern = "(?:INR|Rs\\.?|₹)\\s*([0-9,]+(?:\\.[0-9]{1,2})?)",
            option = RegexOption.IGNORE_CASE
        )
        private val UTR_REGEX = Regex(
            pattern = "(?:UTR|RRN|Ref(?:\\s*No)?|UPI(?:\\s*Ref)?)[:\\s#-]*([0-9]{12})\\b|\\b([0-9]{12})\\b",
            option = RegexOption.IGNORE_CASE
        )

        private val _observerEnabledFlow = MutableStateFlow(false)
        val observerEnabledFlow: StateFlow<Boolean> = _observerEnabledFlow.asStateFlow()

        private val _listenerConnected = MutableStateFlow(false)
        val listenerConnectedFlow: StateFlow<Boolean> = _listenerConnected.asStateFlow()

        private val _whitelistedPackagesFlow = MutableStateFlow(DEFAULT_WHITELISTED_PACKAGES)
        val whitelistedPackagesFlow: StateFlow<Set<String>> = _whitelistedPackagesFlow.asStateFlow()

        private val _recentLocalObservations = MutableStateFlow<List<ParsedMerchantCreditNotification>>(emptyList())
        val recentLocalObservationsFlow: StateFlow<List<ParsedMerchantCreditNotification>> = _recentLocalObservations.asStateFlow()

        private val seenKeys = LinkedHashSet<String>()

        fun setObserverEnabled(enabled: Boolean) {
            _observerEnabledFlow.value = enabled
        }

        fun updateWhitelistedPackages(packages: Collection<String>) {
            val cleaned = packages.map { it.trim() }.filter { it.isNotEmpty() }.toSet()
            if (cleaned.isNotEmpty()) {
                _whitelistedPackagesFlow.value = cleaned
            }
        }

        @Synchronized
        fun recordDedupKey(key: String): Boolean {
            if (key in seenKeys) return false
            seenKeys.add(key)
            if (seenKeys.size > 500) {
                val first = seenKeys.iterator().next()
                seenKeys.remove(first)
            }
            return true
        }

        @Synchronized
        fun clearDedupCacheForTesting() {
            seenKeys.clear()
            _recentLocalObservations.value = emptyList()
        }

        /**
         * Pure function (unit-testable on JVM) that validates package whitelist, enforces
         * OTP/PIN/Password privacy rejection, verifies credit keywords, and extracts amount + 12-digit UTR.
         */
        fun parseAndFilterNotification(
            packageName: String,
            title: String,
            text: String,
            observedAtEpochSec: Double = System.currentTimeMillis() / 1000.0,
            allowedPackages: Set<String> = _whitelistedPackagesFlow.value
        ): ParsedMerchantCreditNotification? {
            val cleanPkg = packageName.trim()
            if (cleanPkg.isEmpty() || cleanPkg !in allowedPackages) return null

            val combined = "${title.trim()} ${text.trim()}".trim()
            if (combined.isEmpty()) return null

            // Privacy guard: never process or store notifications containing OTPs, PINs, passwords, or CVVs
            if (SENSITIVE_REGEX.containsMatchIn(combined)) return null

            val lower = combined.lowercase(Locale.US)
            if (CREDIT_KEYWORDS.none { it in lower }) return null

            val amtMatch = AMOUNT_REGEX.find(combined) ?: return null
            val rawAmt = amtMatch.groupValues[1].replace(",", "").substringBefore(".")
            val amountInr = rawAmt.toIntOrNull() ?: return null
            if (amountInr <= 0) return null

            val utrMatch = UTR_REGEX.find(combined)
            val utr = utrMatch?.let {
                it.groupValues.getOrNull(1)?.ifBlank { it.groupValues.getOrNull(2).orEmpty() }.orEmpty()
            }.orEmpty()

            return ParsedMerchantCreditNotification(
                bankPackage = cleanPkg,
                title = title.trim().take(80),
                sanitizedText = combined.take(240),
                amountInr = amountInr,
                utrNumber = utr,
                observedAtEpochSec = observedAtEpochSec
            )
        }

        fun isNotificationListenerPermissionGranted(context: Context): Boolean {
            val cn = ComponentName(context, MerchantUpiObserverService::class.java)
            val flat = Settings.Secure.getString(context.contentResolver, "enabled_notification_listeners") ?: return false
            return flat.split(":").any { ComponentName.unflattenFromString(it) == cn }
        }

        fun isNotificationAccessGranted(context: Context): Boolean =
            isNotificationListenerPermissionGranted(context)

        fun openNotificationListenerSettings(context: Context) {
            try {
                val intent = Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                context.startActivity(intent)
            } catch (_: Exception) {
            }
        }

        fun getDeviceId(context: Context): String {
            val androidId = try {
                Settings.Secure.getString(context.contentResolver, Settings.Secure.ANDROID_ID) ?: "device"
            } catch (_: Exception) {
                "device"
            }
            return "OBS-AND-${Build.MODEL.replace(" ", "_")}-${androidId.take(8)}"
        }
    }
}
