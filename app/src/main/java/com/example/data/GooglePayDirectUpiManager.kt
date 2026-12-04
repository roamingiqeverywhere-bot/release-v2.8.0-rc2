package com.example.data

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.Locale

/**
 * Result parsed from the Android Google Pay (`com.google.android.apps.nbu.paisa.user`)
 * ActivityResult callback intent (`response` extra or query parameters).
 */
data class ParsedGooglePayResponse(
    val status: String,         // SUCCESS, SUBMITTED, FAILURE, CANCELLED, UNKNOWN
    val txnId: String = "",
    val txnRef: String = "",
    val approvalRefNo: String = "",
    val responseCode: String = "",
    val amount: String = "",
    val failureReason: String = "",
    val sanitizedSummary: String = ""
)

/**
 * UI & lifecycle state machine for Google Pay–Only Direct UPI checkout.
 * Client callbacks from Google Pay NEVER mark a booking PAID or CONFIRMED;
 * [PaymentPendingVerification] is the highest state reachable from client intent alone
 * until server-side Admin or bank verification confirms [PaymentConfirmed].
 */
sealed class GooglePayFlowState {
    object Idle : GooglePayFlowState()
    data class Initiating(val bookingId: String) : GooglePayFlowState()
    data class OpeningGooglePay(
        val paymentId: String,
        val bookingId: String,
        val transactionRef: String,
        val amountInr: Int,
        val upiIntentUri: String
    ) : GooglePayFlowState()
    data class WaitingForPaymentResponse(
        val paymentId: String,
        val bookingId: String,
        val transactionRef: String,
        val amountInr: Int
    ) : GooglePayFlowState()
    data class VerifyingPayment(
        val paymentId: String,
        val bookingId: String,
        val transactionRef: String
    ) : GooglePayFlowState()
    data class PaymentPendingVerification(
        val paymentId: String,
        val bookingId: String,
        val transactionRef: String,
        val upiTxnId: String,
        val message: String
    ) : GooglePayFlowState()
    data class PaymentConfirmed(
        val paymentId: String,
        val bookingId: String,
        val transactionRef: String,
        val upiTxnId: String,
        val invoiceNumber: String? = null,
        val message: String
    ) : GooglePayFlowState()
    data class PaymentFailed(
        val paymentId: String,
        val bookingId: String,
        val message: String
    ) : GooglePayFlowState()
    data class PaymentCancelled(
        val paymentId: String,
        val bookingId: String,
        val message: String
    ) : GooglePayFlowState()
    data class GooglePayUnavailable(
        val bookingId: String,
        val message: String = GooglePayDirectUpiManager.NOT_INSTALLED_MESSAGE
    ) : GooglePayFlowState()
}

object GooglePayDirectUpiManager {
    const val GOOGLE_PAY_PACKAGE = "com.google.android.apps.nbu.paisa.user"
    const val PHONEPE_PACKAGE = "com.phonepe.app"
    const val PAYTM_PACKAGE = "net.one97.paytm"
    const val BHIM_PACKAGE = "in.org.npci.upiapp"
    const val GOOGLE_PAY_APP_CODE = "GOOGLE_PAY"
    var MERCHANT_VPA = "roamingiq@dbs"
    var MERCHANT_PAYEE_NAME = "AKASH NANDKUMAR WANVE"
    var MERCHANT_BANK_NAME = "DBS Bank"
    var MERCHANT_ACCOUNT_MODE = "MERCHANT"
    const val CURRENCY = "INR"
    const val NOT_INSTALLED_MESSAGE =
        "No compatible UPI app is installed or available on this device."

    fun updateMerchantConfig(vpa: String, payeeName: String, bankName: String = MERCHANT_BANK_NAME) {
        if (vpa.isNotBlank()) MERCHANT_VPA = vpa.trim()
        if (payeeName.isNotBlank()) MERCHANT_PAYEE_NAME = payeeName.trim()
        if (bankName.isNotBlank()) MERCHANT_BANK_NAME = bankName.trim()
    }

    private val lock = Any()
    private val activeLaunchBookings = mutableSetOf<String>()

    private val _flowState = MutableStateFlow<GooglePayFlowState>(GooglePayFlowState.Idle)
    val flowState: StateFlow<GooglePayFlowState> = _flowState.asStateFlow()

    /** Test-overridable availability hook; defaults to PackageManager inspection. */
    @Volatile
    var googlePayAvailabilityOverride: ((Context) -> Boolean)? = null

    fun resetForTesting() {
        synchronized(lock) {
            activeLaunchBookings.clear()
        }
        googlePayAvailabilityOverride = null
        _flowState.value = GooglePayFlowState.Idle
    }

    fun clearStateForBooking(bookingId: String? = null) {
        if (bookingId == null) {
            _flowState.value = GooglePayFlowState.Idle
            return
        }
        val matches = when (val s = _flowState.value) {
            is GooglePayFlowState.Initiating -> s.bookingId == bookingId
            is GooglePayFlowState.OpeningGooglePay -> s.bookingId == bookingId
            is GooglePayFlowState.WaitingForPaymentResponse -> s.bookingId == bookingId
            is GooglePayFlowState.VerifyingPayment -> s.bookingId == bookingId
            is GooglePayFlowState.PaymentPendingVerification -> s.bookingId == bookingId
            is GooglePayFlowState.PaymentConfirmed -> s.bookingId == bookingId
            is GooglePayFlowState.PaymentFailed -> s.bookingId == bookingId
            is GooglePayFlowState.PaymentCancelled -> s.bookingId == bookingId
            is GooglePayFlowState.GooglePayUnavailable -> s.bookingId == bookingId
            GooglePayFlowState.Idle -> false
        }
        if (matches) {
            _flowState.value = GooglePayFlowState.Idle
        }
    }

    fun setFlowState(state: GooglePayFlowState) {
        _flowState.value = state
    }

    /**
     * Checks whether Google Pay (`com.google.android.apps.nbu.paisa.user`) is installed
     * AND capable of handling a `upi://pay` Intent on this Android device.
     */
    fun isGooglePayInstalled(context: Context): Boolean {
        googlePayAvailabilityOverride?.let { return it(context) }
        return isUpiPackageInstalled(context, GOOGLE_PAY_PACKAGE)
    }

    fun isUpiPackageInstalled(context: Context, packageName: String): Boolean {
        val pm = context.packageManager ?: return false
        val pkgInstalled = try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                pm.getPackageInfo(packageName, PackageManager.PackageInfoFlags.of(0))
            } else {
                @Suppress("DEPRECATION")
                pm.getPackageInfo(packageName, 0)
            }
            true
        } catch (_: Exception) {
            false
        }
        if (!pkgInstalled) return false

        val probeUri = Uri.parse("upi://pay?pa=$MERCHANT_VPA&pn=$MERCHANT_PAYEE_NAME&am=1&cu=$CURRENCY")
        val probeIntent = Intent(Intent.ACTION_VIEW, probeUri).setPackage(packageName)
        val resolved = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            pm.resolveActivity(probeIntent, PackageManager.ResolveInfoFlags.of(0))
        } else {
            @Suppress("DEPRECATION")
            pm.resolveActivity(probeIntent, 0)
        }
        return resolved != null
    }

    fun isAnyUpiAppInstalled(context: Context): Boolean {
        googlePayAvailabilityOverride?.let { return it(context) }
        val pm = context.packageManager ?: return false
        val probeUri = Uri.parse("upi://pay?pa=$MERCHANT_VPA&pn=$MERCHANT_PAYEE_NAME&am=1&cu=$CURRENCY")
        val probeIntent = Intent(Intent.ACTION_VIEW, probeUri)
        val resolvedList = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            pm.queryIntentActivities(probeIntent, PackageManager.ResolveInfoFlags.of(0))
        } else {
            @Suppress("DEPRECATION")
            pm.queryIntentActivities(probeIntent, 0)
        }
        if (resolvedList.isNotEmpty()) return true
        return listOf(GOOGLE_PAY_PACKAGE, PHONEPE_PACKAGE, PAYTM_PACKAGE, BHIM_PACKAGE).any {
            isUpiPackageInstalled(context, it)
        }
    }

    /**
     * Builds the canonical UPI deep-link URI targeting the active merchant VPA (`roamingiq@dbs`,
     * `AKASH NANDKUMAR WANVE`, `INR`).
     */
    fun buildUpiUri(
        merchantVpa: String = MERCHANT_VPA,
        payeeName: String = MERCHANT_PAYEE_NAME,
        transactionRef: String,
        transactionNote: String,
        amountInr: Int,
        currency: String = CURRENCY
    ): Uri {
        val cleanVpa = merchantVpa.trim().ifBlank { MERCHANT_VPA }
        val cleanPayee = payeeName.trim().ifBlank { MERCHANT_PAYEE_NAME }
        val cleanNote = transactionNote.trim().ifBlank { "RoamingIQ $transactionRef" }.take(50)
        return Uri.Builder()
            .scheme("upi")
            .authority("pay")
            .appendQueryParameter("pa", cleanVpa)
            .appendQueryParameter("pn", cleanPayee)
            .appendQueryParameter("tr", transactionRef.trim())
            .appendQueryParameter("tn", cleanNote)
            .appendQueryParameter("am", amountInr.coerceAtLeast(1).toString())
            .appendQueryParameter("cu", currency.trim().ifBlank { CURRENCY }.uppercase(Locale.US))
            .build()
    }

    fun createGooglePayIntent(upiUriString: String): Intent {
        val uri = Uri.parse(upiUriString)
        return Intent(Intent.ACTION_VIEW, uri).apply {
            setPackage(GOOGLE_PAY_PACKAGE)
        }
    }

    fun packageForAppKey(appKey: String): String? = when (appKey.uppercase(Locale.US)) {
        "GPAY", "GOOGLE_PAY" -> GOOGLE_PAY_PACKAGE
        "PHONEPE" -> PHONEPE_PACKAGE
        "PAYTM" -> PAYTM_PACKAGE
        "BHIM_DIRECT" -> BHIM_PACKAGE
        else -> null
    }

    fun createUpiIntent(upiUriString: String, appKey: String): Intent {
        val uri = Uri.parse(upiUriString)
        val intent = Intent(Intent.ACTION_VIEW, uri)
        val pkg = packageForAppKey(appKey)
        if (!pkg.isNullOrBlank()) {
            intent.setPackage(pkg)
        }
        return intent
    }

    /**
     * Creates an actionable UPI launch Intent:
     * - For `"BHIM"` or `"ANY_UPI"`, always returns `Intent.createChooser(Intent(ACTION_VIEW, uri), "Pay with UPI")`
     *   so the user can select any installed UPI app (Google Pay, PhonePe, Paytm, BHIM, bank UPI apps).
     * - For a specific shortcut (`"GPAY"`, `"PHONEPE"`, `"PAYTM"`), targets that package if installed;
     *   if not installed on the device, falls back to `Intent.createChooser` if another UPI app is installed.
     */
    fun createLaunchIntentWithChooserFallback(
        context: Context,
        upiUriString: String,
        appKey: String
    ): Intent {
        val uri = Uri.parse(upiUriString)
        val genericIntent = Intent(Intent.ACTION_VIEW, uri)
        if (appKey.uppercase(Locale.US) in setOf("BHIM", "ANY_UPI", "CHOOSER")) {
            return Intent.createChooser(genericIntent, "Pay ₹ via UPI App")
        }
        val pkg = packageForAppKey(appKey)
        if (!pkg.isNullOrBlank() && isUpiPackageInstalled(context, pkg)) {
            return Intent(Intent.ACTION_VIEW, uri).setPackage(pkg)
        }
        if (!pkg.isNullOrBlank() && googlePayAvailabilityOverride?.invoke(context) == true) {
            return Intent(Intent.ACTION_VIEW, uri).setPackage(pkg)
        }
        return Intent.createChooser(genericIntent, "Pay via UPI App")
    }

    /**
     * Generates a valid ISO/IEC 18004 QR Code Version-7 (45x45) or Version-6 (41x41) boolean matrix
     * for a UPI payment URI using a pure-Kotlin Byte-mode Reed-Solomon ECC level L encoder.
     */
    fun generateUpiQrMatrix(payload: String): Array<BooleanArray> {
        return PureKotlinQrEncoder.encodeByteModeLevelL(payload)
    }

    /**
     * Prevents rapid double-taps from triggering concurrent initiations/launches.
     */
    fun tryAcquireLaunchGuard(bookingId: String): Boolean = synchronized(lock) {
        if (bookingId in activeLaunchBookings) return false
        activeLaunchBookings.add(bookingId)
        true
    }

    fun releaseLaunchGuard(bookingId: String) {
        synchronized(lock) {
            activeLaunchBookings.remove(bookingId)
        }
    }

    /**
     * Parses Android `ActivityResult` returned by Google Pay into normalized fields while
     * stripping any sensitive query fields before constructing `sanitizedSummary`.
     */
    fun parseUpiActivityResponse(data: Intent?, resultCode: Int): ParsedGooglePayResponse {
        val rawResponse = data?.getStringExtra("response")
            ?: data?.extras?.getString("response")
            ?: ""

        if (rawResponse.isBlank()) {
            val status = data?.getStringExtra("Status")
                ?: data?.getStringExtra("status")
                ?: ""
            if (status.isBlank()) {
                return if (resultCode == Activity.RESULT_CANCELED) {
                    ParsedGooglePayResponse(
                        status = "CANCELLED",
                        failureReason = "Payment cancelled before completion in Google Pay.",
                        sanitizedSummary = "resultCode=RESULT_CANCELED"
                    )
                } else {
                    ParsedGooglePayResponse(
                        status = "UNKNOWN",
                        failureReason = "No response payload returned by Google Pay.",
                        sanitizedSummary = "resultCode=$resultCode&empty_response=true"
                    )
                }
            }
            return normalizeStatusAndFields(
                rawStatus = status,
                txnId = data?.getStringExtra("txnId").orEmpty(),
                txnRef = data?.getStringExtra("txnRef").orEmpty(),
                approvalRefNo = data?.getStringExtra("ApprovalRefNo").orEmpty(),
                responseCode = data?.getStringExtra("responseCode").orEmpty(),
                amount = data?.getStringExtra("am").orEmpty(),
                resultCode = resultCode
            )
        }

        val pairs = parseQueryPairs(rawResponse)
        val rawStatus = pairs["status"] ?: pairs["Status"] ?: ""
        val txnId = pairs["txnid"] ?: pairs["txnId"] ?: ""
        val txnRef = pairs["txnref"] ?: pairs["txnRef"] ?: pairs["tr"] ?: ""
        val approvalRef = pairs["approvalrefno"] ?: pairs["ApprovalRefNo"] ?: ""
        val responseCode = pairs["responsecode"] ?: pairs["responseCode"] ?: ""
        val amount = pairs["am"] ?: pairs["amount"] ?: ""

        return normalizeStatusAndFields(
            rawStatus = rawStatus,
            txnId = txnId,
            txnRef = txnRef,
            approvalRefNo = approvalRef,
            responseCode = responseCode,
            amount = amount,
            resultCode = resultCode
        )
    }

    private fun normalizeStatusAndFields(
        rawStatus: String,
        txnId: String,
        txnRef: String,
        approvalRefNo: String,
        responseCode: String,
        amount: String,
        resultCode: Int
    ): ParsedGooglePayResponse {
        val upper = rawStatus.trim().uppercase(Locale.US)
        val normalized = when {
            upper in setOf("SUCCESS", "COMPLETED") -> "SUCCESS"
            upper in setOf("SUBMITTED", "PENDING") -> "SUBMITTED"
            upper in setOf("FAILURE", "FAILED", "DECLINED", "ERROR") -> "FAILURE"
            upper in setOf("CANCELLED", "CANCELED", "ABORTED") -> "CANCELLED"
            resultCode == Activity.RESULT_CANCELED && upper.isBlank() -> "CANCELLED"
            else -> "UNKNOWN"
        }

        val failureReason = when (normalized) {
            "CANCELLED" -> "Google Pay transfer was cancelled by user."
            "FAILURE" -> if (responseCode.isNotBlank()) "Google Pay transaction failed (code $responseCode)." else "Google Pay transaction failed."
            "UNKNOWN" -> "Unrecognized or incomplete Google Pay response; queued for verification."
            else -> ""
        }

        val summaryParts = buildList {
            add("status=$normalized")
            if (txnId.isNotBlank()) add("txnId=${txnId.trim()}")
            if (txnRef.isNotBlank()) add("txnRef=${txnRef.trim()}")
            if (approvalRefNo.isNotBlank()) add("approvalRefNo=${approvalRefNo.trim()}")
            if (responseCode.isNotBlank()) add("responseCode=${responseCode.trim()}")
            if (amount.isNotBlank()) add("am=${amount.trim()}")
        }.joinToString("&")

        return ParsedGooglePayResponse(
            status = normalized,
            txnId = txnId.trim(),
            txnRef = txnRef.trim(),
            approvalRefNo = approvalRefNo.trim(),
            responseCode = responseCode.trim(),
            amount = amount.trim(),
            failureReason = failureReason,
            sanitizedSummary = summaryParts
        )
    }

    private fun parseQueryPairs(raw: String): Map<String, String> {
        val out = linkedMapOf<String, String>()
        raw.split("&").forEach { part ->
            val idx = part.indexOf('=')
            if (idx > 0) {
                val key = Uri.decode(part.substring(0, idx).trim())
                val value = Uri.decode(part.substring(idx + 1).trim())
                if (key.isNotBlank()) {
                    out[key] = value
                    out[key.lowercase(Locale.US)] = value
                }
            }
        }
        return out
    }
}
