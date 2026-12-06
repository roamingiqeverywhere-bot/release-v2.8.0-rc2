package com.example.ui.screens

import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.AppEnvironment
import com.example.data.BookingRecord
import com.example.data.DirectUpiTransaction
import com.example.data.GooglePayDirectUpiManager
import com.example.data.GooglePayFlowState
import com.example.data.ParsedGooglePayResponse
import com.example.data.RoamingRepository
import com.example.ui.theme.*
import kotlinx.coroutines.launch

@Composable
fun DirectUpiPaymentDialog(
  booking: BookingRecord,
  onPaymentSubmitted: (DirectUpiTransaction) -> Unit,
  onDismiss: () -> Unit,
  itemTitleOverride: String? = null,
  categoryOverride: String? = null,
  planId: String? = null
) {
  val context = LocalContext.current
  val coroutineScope = rememberCoroutineScope()
  val activeEnv by RoamingRepository.activeEnvironmentFlow.collectAsState()
  val flowState by GooglePayDirectUpiManager.flowState.collectAsState()
  val activeUpiConfig by RoamingRepository.activeUpiConfigFlow.collectAsState()
  val isDemoBlocked = activeEnv == AppEnvironment.DEMO

  var currentTxn by remember(booking.bookingId) { mutableStateOf<DirectUpiTransaction?>(null) }
  var isBusy by remember(booking.bookingId) { mutableStateOf(false) }
  var isRefreshing by remember(booking.bookingId) { mutableStateOf(false) }
  var errorMessage by remember(booking.bookingId) { mutableStateOf<String?>(null) }
  var infoMessage by remember(booking.bookingId) { mutableStateOf<String?>(null) }
  var googlePayUnavailable by remember(booking.bookingId) { mutableStateOf(false) }
  var utrInput by remember(booking.bookingId) { mutableStateOf("") }
  var isSubmittingUtr by remember(booking.bookingId) { mutableStateOf(false) }

  fun copyToClipboard(label: String, text: String) {
    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
    cm?.setPrimaryClip(ClipData.newPlainText(label, text))
    infoMessage = "Copied $label: $text"
    Toast.makeText(context, "Copied $label: $text", Toast.LENGTH_SHORT).show()
  }

  LaunchedEffect(booking.bookingId) {
    GooglePayDirectUpiManager.clearStateForBooking(booking.bookingId)
    RoamingRepository.fetchActiveUpiConfigWithBackend()
    if (!isDemoBlocked && !RoamingRepository.backendAuthToken.isNullOrBlank()) {
      RoamingRepository.fetchBookingPaymentStatusWithBackend(booking.bookingId)
        .onSuccess { resp ->
          val dto = resp.latest_payment
          if (dto != null) {
            val mapped = DirectUpiTransaction(
              transactionId = dto.payment_id.ifBlank { dto.transaction_id },
              bookingId = dto.booking_id.ifBlank { booking.bookingId },
              customerId = dto.user_id.ifBlank { booking.userId },
              customerName = dto.customer_name.ifBlank { booking.guestName },
              upiAccountId = "upi_01",
              upiIdUsed = dto.merchant_vpa.ifBlank { GooglePayDirectUpiManager.MERCHANT_VPA },
              payeeName = dto.payee_name.ifBlank { GooglePayDirectUpiManager.MERCHANT_PAYEE_NAME },
              amountInr = if (dto.amount_inr > 0) dto.amount_inr else booking.amountPaidInr,
              referenceNumber = dto.reference_number.ifBlank { dto.transaction_ref },
              userSubmittedUtr = dto.utr_number.ifBlank { dto.upi_txn_id },
              status = when (dto.verification_status.uppercase()) {
                "SUCCESS", "VERIFIED" -> "VERIFIED"
                "FAILED", "CANCELLED", "REJECTED" -> "REJECTED"
                else -> "AWAITING_VERIFICATION"
              },
              transactionRef = dto.transaction_ref,
              verificationStatus = dto.verification_status.ifBlank { "INITIATED" }.uppercase(),
              upiTxnId = dto.upi_txn_id,
              gpayResponseStatus = dto.gpay_response_status,
              gpayApprovalRefNo = dto.gpay_approval_ref_no,
              failureReason = dto.failure_reason,
              reconciliationEvidence = dto.reconciliation_evidence,
              itemTitle = dto.item_title ?: booking.itemTitle,
              category = dto.category ?: booking.category,
              bookingStatus = dto.booking_status ?: booking.status,
              invoiceNumber = dto.invoice_number,
              verificationAutomated = dto.verification_automated
            )
            currentTxn = mapped
            if (mapped.userSubmittedUtr.isNotBlank() && utrInput.isBlank()) {
              utrInput = mapped.userSubmittedUtr
            }
            when (mapped.verificationStatus) {
              "SUCCESS" -> GooglePayDirectUpiManager.setFlowState(
                GooglePayFlowState.PaymentConfirmed(
                  paymentId = mapped.transactionId,
                  bookingId = booking.bookingId,
                  transactionRef = mapped.transactionRef,
                  upiTxnId = mapped.upiTxnId,
                  invoiceNumber = mapped.invoiceNumber,
                  message = "Payment verified and booking confirmed."
                )
              )
              "PENDING_VERIFICATION" -> GooglePayDirectUpiManager.setFlowState(
                GooglePayFlowState.PaymentPendingVerification(
                  paymentId = mapped.transactionId,
                  bookingId = booking.bookingId,
                  transactionRef = mapped.transactionRef,
                  upiTxnId = mapped.upiTxnId,
                  message = "Payment submitted — Pending Admin/Bank Verification."
                )
              )
              "CANCELLED" -> GooglePayDirectUpiManager.setFlowState(
                GooglePayFlowState.PaymentCancelled(
                  paymentId = mapped.transactionId,
                  bookingId = booking.bookingId,
                  message = mapped.failureReason.ifBlank { "Payment cancelled in UPI app." }
                )
              )
              "FAILED" -> GooglePayDirectUpiManager.setFlowState(
                GooglePayFlowState.PaymentFailed(
                  paymentId = mapped.transactionId,
                  bookingId = booking.bookingId,
                  message = mapped.failureReason.ifBlank { "UPI payment failed." }
                )
              )
            }
          } else {
            // Proactively create an authoritative server-side payment attempt so Dynamic QR & unique reference are ready immediately
            RoamingRepository.initiateGooglePayUpiWithBackend(
              booking = booking,
              itemTitleOverride = itemTitleOverride,
              categoryOverride = categoryOverride,
              planId = planId,
              forceNewAttempt = false
            ).onSuccess { initiated ->
              currentTxn = initiated
            }
          }
        }
    }
  }

  val googlePayLauncher = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.StartActivityForResult()
  ) { activityResult ->
    val activeTxn = currentTxn
    GooglePayDirectUpiManager.releaseLaunchGuard(booking.bookingId)
    if (activeTxn == null) {
      isBusy = false
      return@rememberLauncherForActivityResult
    }
    val parsed = GooglePayDirectUpiManager.parseUpiActivityResponse(
      data = activityResult.data,
      resultCode = activityResult.resultCode
    )
    if (parsed.txnId.isNotBlank() && utrInput.isBlank()) {
      utrInput = parsed.txnId
    }
    GooglePayDirectUpiManager.setFlowState(
      GooglePayFlowState.VerifyingPayment(
        paymentId = activeTxn.transactionId,
        bookingId = booking.bookingId,
        transactionRef = activeTxn.transactionRef
      )
    )
    isBusy = true
    errorMessage = null
    infoMessage = null
    coroutineScope.launch {
      val res = RoamingRepository.submitGooglePayUpiResponseWithBackend(
        paymentId = activeTxn.transactionId,
        transactionRef = activeTxn.transactionRef.ifBlank { activeTxn.referenceNumber },
        parsed = parsed
      )
      isBusy = false
      res.onSuccess { updated ->
        currentTxn = updated
        when (updated.verificationStatus.uppercase()) {
          "SUCCESS" -> {
            GooglePayDirectUpiManager.setFlowState(
              GooglePayFlowState.PaymentConfirmed(
                paymentId = updated.transactionId,
                bookingId = booking.bookingId,
                transactionRef = updated.transactionRef,
                upiTxnId = updated.upiTxnId,
                invoiceNumber = updated.invoiceNumber,
                message = "Payment verified and booking confirmed."
              )
            )
            infoMessage = "Payment verified! Booking ${updated.bookingId} is confirmed."
          }
          "CANCELLED" -> {
            val msg = updated.failureReason.ifBlank { "Payment cancelled in UPI app. You can retry or scan the QR below." }
            GooglePayDirectUpiManager.setFlowState(
              GooglePayFlowState.PaymentCancelled(updated.transactionId, booking.bookingId, msg)
            )
            errorMessage = msg
          }
          "FAILED" -> {
            val msg = updated.failureReason.ifBlank { "UPI transfer failed. Please retry or use another UPI app." }
            GooglePayDirectUpiManager.setFlowState(
              GooglePayFlowState.PaymentFailed(updated.transactionId, booking.bookingId, msg)
            )
            errorMessage = msg
          }
          "MANUAL_REVIEW" -> {
            GooglePayDirectUpiManager.setFlowState(
              GooglePayFlowState.PaymentPendingVerification(
                paymentId = updated.transactionId,
                bookingId = booking.bookingId,
                transactionRef = updated.transactionRef,
                upiTxnId = updated.upiTxnId,
                message = "Returned from UPI app — enter your 12-digit UTR below or tap Refresh Status after review."
              )
            )
            infoMessage = "Returned from UPI app. Submit your 12-digit UTR / UPI Ref No below for faster verification."
          }
          else -> {
            GooglePayDirectUpiManager.setFlowState(
              GooglePayFlowState.PaymentPendingVerification(
                paymentId = updated.transactionId,
                bookingId = booking.bookingId,
                transactionRef = updated.transactionRef,
                upiTxnId = updated.upiTxnId,
                message = "Payment submitted — Pending Bank/Admin Verification."
              )
            )
            infoMessage = "Payment submitted — Pending Verification. Final confirmation awaits server/bank verification."
          }
        }
      }.onFailure { err ->
        errorMessage = err.message ?: "Unable to record UPI response."
      }
    }
  }

  fun launchUpiAppCheckout(appKey: String, forceNewAttempt: Boolean) {
    if (isDemoBlocked || isBusy) return
    if (appKey != "QR_UPI" && GooglePayDirectUpiManager.googlePayAvailabilityOverride != null && !GooglePayDirectUpiManager.isAnyUpiAppInstalled(context)) {
      googlePayUnavailable = true
      errorMessage = GooglePayDirectUpiManager.NOT_INSTALLED_MESSAGE
      GooglePayDirectUpiManager.setFlowState(
        GooglePayFlowState.GooglePayUnavailable(
          bookingId = booking.bookingId,
          message = GooglePayDirectUpiManager.NOT_INSTALLED_MESSAGE
        )
      )
      return
    }
    if (!GooglePayDirectUpiManager.tryAcquireLaunchGuard(booking.bookingId)) return

    errorMessage = null
    infoMessage = null
    googlePayUnavailable = false

    isBusy = true
    GooglePayDirectUpiManager.setFlowState(GooglePayFlowState.Initiating(booking.bookingId))

    coroutineScope.launch {
      val existing = currentTxn
      val initRes = if (existing != null && existing.verificationStatus == "INITIATED" && !forceNewAttempt) {
        Result.success(existing)
      } else {
        RoamingRepository.initiateGooglePayUpiWithBackend(
          booking = booking,
          itemTitleOverride = itemTitleOverride,
          categoryOverride = categoryOverride,
          planId = planId,
          forceNewAttempt = forceNewAttempt
        )
      }
      initRes.onSuccess { initiated ->
        currentTxn = initiated
        val activeVpa = GooglePayDirectUpiManager.MERCHANT_VPA.ifBlank { initiated.upiIdUsed }
        val activePayee = GooglePayDirectUpiManager.MERCHANT_PAYEE_NAME.ifBlank { initiated.payeeName }
        val txRef = initiated.transactionRef.ifBlank { initiated.referenceNumber.ifBlank { booking.bookingId } }
        val intentUriStr = GooglePayDirectUpiManager.buildUpiUri(
          merchantVpa = activeVpa,
          payeeName = activePayee,
          transactionRef = txRef,
          transactionNote = "RoamingIQ ${initiated.referenceNumber.ifBlank { booking.bookingId }}",
          amountInr = initiated.amountInr
        ).toString()

        if (appKey == "QR_UPI") {
          GooglePayDirectUpiManager.releaseLaunchGuard(booking.bookingId)
          isBusy = false
          infoMessage = "Dynamic UPI QR ready for Ref $txRef (₹${initiated.amountInr} → $activeVpa). Scan from any phone or copy details below."
          return@onSuccess
        }

        GooglePayDirectUpiManager.setFlowState(
          GooglePayFlowState.OpeningGooglePay(
            paymentId = initiated.transactionId,
            bookingId = booking.bookingId,
            transactionRef = txRef,
            amountInr = initiated.amountInr,
            upiIntentUri = intentUriStr
          )
        )
        try {
          val intent = GooglePayDirectUpiManager.createLaunchIntentWithChooserFallback(
            context = context,
            upiUriString = intentUriStr,
            appKey = appKey
          )
          GooglePayDirectUpiManager.setFlowState(
            GooglePayFlowState.WaitingForPaymentResponse(
              paymentId = initiated.transactionId,
              bookingId = booking.bookingId,
              transactionRef = txRef,
              amountInr = initiated.amountInr
            )
          )
          isBusy = false
          googlePayLauncher.launch(intent)
        } catch (_: ActivityNotFoundException) {
          GooglePayDirectUpiManager.releaseLaunchGuard(booking.bookingId)
          googlePayUnavailable = true
          errorMessage = "No compatible UPI app found on this device. Scan the Dynamic UPI QR or copy the UPI ID below."
          isBusy = false
        } catch (ex: Exception) {
          GooglePayDirectUpiManager.releaseLaunchGuard(booking.bookingId)
          errorMessage = ex.message ?: "Unable to launch UPI app."
          isBusy = false
        }
      }.onFailure { err ->
        GooglePayDirectUpiManager.releaseLaunchGuard(booking.bookingId)
        isBusy = false
        errorMessage = err.message ?: "Unable to initiate UPI payment."
        GooglePayDirectUpiManager.setFlowState(
          GooglePayFlowState.PaymentFailed(
            paymentId = currentTxn?.transactionId.orEmpty(),
            bookingId = booking.bookingId,
            message = errorMessage.orEmpty()
          )
        )
      }
    }
  }

  val activeVpa = GooglePayDirectUpiManager.MERCHANT_VPA.ifBlank { "roamingiq@dbs" }
  val activePayee = GooglePayDirectUpiManager.MERCHANT_PAYEE_NAME.ifBlank { "AKASH NANDKUMAR WANVE" }
  val activeBank = activeUpiConfig.bank_name.ifBlank { GooglePayDirectUpiManager.MERCHANT_BANK_NAME }
  val authoritativeAmount = currentTxn?.amountInr?.takeIf { it > 0 } ?: booking.amountPaidInr
  val activeRef = currentTxn?.transactionRef?.ifBlank { currentTxn?.referenceNumber.orEmpty() }
    ?.takeIf { it.isNotBlank() }
    ?: booking.referenceNumber.ifBlank { booking.bookingId }

  val dynamicUpiUri = remember(activeVpa, activePayee, activeRef, authoritativeAmount) {
    GooglePayDirectUpiManager.buildUpiUri(
      merchantVpa = activeVpa,
      payeeName = activePayee,
      transactionRef = activeRef,
      transactionNote = "RoamingIQ $activeRef",
      amountInr = authoritativeAmount
    ).toString()
  }

  val verificationStatus = currentTxn?.verificationStatus?.uppercase() ?: "INITIATED"
  val isSettled = verificationStatus == "SUCCESS"
  val hasObserverCandidate = currentTxn?.reconciliationEvidence?.startsWith("OBSERVER_MATCH:") == true
  val lifecycleStatus = when {
    isSettled -> "VERIFIED"
    hasObserverCandidate -> "CANDIDATE_MATCHED"
    verificationStatus == "PENDING_VERIFICATION" && !currentTxn?.upiTxnId.isNullOrBlank() -> "PENDING_ADMIN_VERIFICATION"
    verificationStatus == "PENDING_VERIFICATION" -> "PENDING_BANK_CREDIT"
    verificationStatus == "MANUAL_REVIEW" -> "CUSTOMER_RETURNED"
    verificationStatus == "FAILED" -> "REJECTED"
    verificationStatus == "CANCELLED" -> "CANCELLED"
    verificationStatus == "EXPIRED" -> "EXPIRED"
    currentTxn != null -> "AWAITING_PAYMENT"
    else -> "CREATED"
  }
  val canRetry = verificationStatus in setOf("INITIATED", "CANCELLED", "FAILED", "EXPIRED") && !isSettled

  val badgeColor = when (verificationStatus) {
    "SUCCESS" -> StatusGreen
    "FAILED", "CANCELLED", "EXPIRED" -> StatusRed
    "PENDING_VERIFICATION", "MANUAL_REVIEW" -> RoamingOrange
    else -> PrimaryTeal
  }

  val paymentLiveEnabled = activeUpiConfig.live_payments_enabled
  val upiApps = remember(activeUpiConfig.supported_apps) {
    activeUpiConfig.supported_apps
      .filter { it.enabled }
      .map { app -> Triple(app.code.uppercase(), app.name, true) }
      .filter { it.first in setOf("BHIM", "GPAY", "PHONEPE", "PAYTM", "QR_UPI") }
  }
  var selectedUpiApp by remember { mutableStateOf("BHIM") }
  if (upiApps.isNotEmpty() && upiApps.none { it.first == selectedUpiApp }) {
    LaunchedEffect(upiApps) {
      selectedUpiApp = upiApps.first().first
    }
  }

  AlertDialog(
    onDismissRequest = {
      if (!isBusy && !isRefreshing && !isSubmittingUtr) {
        GooglePayDirectUpiManager.releaseLaunchGuard(booking.bookingId)
        GooglePayDirectUpiManager.clearStateForBooking(booking.bookingId)
        onDismiss()
      }
    },
    containerColor = DarkNavyCard,
    title = {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
      ) {
        Column(modifier = Modifier.weight(1f)) {
          Text("Unified Multi-UPI Checkout", fontWeight = FontWeight.Bold, fontSize = 17.sp, color = TextPrimary)
          Text(
            "$activePayee • $activeBank",
            fontSize = 11.sp,
            color = TextSecondary
          )
        }
        Column(horizontalAlignment = Alignment.End) {
          Surface(color = badgeColor.copy(alpha = 0.16f), shape = RoundedCornerShape(6.dp)) {
            Text(
              verificationStatus,
              fontSize = 10.sp,
              fontWeight = FontWeight.Bold,
              color = badgeColor,
              modifier = Modifier
                .padding(horizontal = 6.dp, vertical = 3.dp)
                .testTag("direct_upi_status_badge")
            )
          }
          Text(
            lifecycleStatus,
            fontSize = 9.sp,
            color = TextMuted,
            modifier = Modifier.testTag("direct_upi_lifecycle_status")
          )
        }
      }
    },
    text = {
      Column(
        verticalArrangement = Arrangement.spacedBy(10.dp),
        modifier = Modifier
          .fillMaxWidth()
          .verticalScroll(rememberScrollState())
      ) {
        HorizontalDivider(color = CardBorder)

        if (isDemoBlocked) {
          Surface(
            color = StatusRed.copy(alpha = 0.14f),
            shape = RoundedCornerShape(10.dp),
            border = BorderStroke(1.dp, StatusRed.copy(alpha = 0.55f)),
            modifier = Modifier
              .fillMaxWidth()
              .testTag("demo_payment_blocked_banner")
          ) {
            Row(
              modifier = Modifier.padding(10.dp),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
              Icon(Icons.Default.Block, contentDescription = "Demo mode payment blocked", tint = StatusRed, modifier = Modifier.size(18.dp))
              Text(
                "Demo Mode: Real Direct UPI payments are disabled.",
                fontSize = 11.sp,
                color = TextPrimary,
                fontWeight = FontWeight.SemiBold
              )
            }
          }
        }

        // 1. Booking, Active UPI ID & Copyable Controls Card
        Card(
          shape = RoundedCornerShape(10.dp),
          colors = CardDefaults.cardColors(containerColor = DarkNavyBg),
          border = BorderStroke(1.dp, PrimaryTeal.copy(alpha = 0.4f)),
          modifier = Modifier.fillMaxWidth().testTag("google_pay_only_option")
        ) {
          Column(
            modifier = Modifier
              .padding(12.dp)
              .fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(8.dp)
          ) {
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically
            ) {
              Column(modifier = Modifier.weight(1f)) {
                Text(
                  itemTitleOverride ?: booking.itemTitle.ifBlank { "RoamingIQ eSIM / Package" },
                  fontWeight = FontWeight.Bold,
                  fontSize = 13.sp,
                  color = TextPrimary
                )
                Text("Order Ref: $activeRef", fontSize = 11.sp, color = TextSecondary)
                Text("Payee: $activePayee ($activeBank)", fontSize = 11.sp, color = TextMuted)
              }
              Column(horizontalAlignment = Alignment.End) {
                Text("₹$authoritativeAmount", fontWeight = FontWeight.Bold, fontSize = 22.sp, color = PrimaryTeal)
                Text(GooglePayDirectUpiManager.CURRENCY, fontSize = 10.sp, color = TextMuted)
              }
            }
            HorizontalDivider(color = CardBorder)

            // Copyable rows: Receiving UPI ID, Amount, Order Reference
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically
            ) {
              Column(modifier = Modifier.weight(1f)) {
                Text("Receiving UPI ID", fontSize = 10.sp, color = TextSecondary)
                Text(activeVpa, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = PrimaryTeal)
              }
              OutlinedButton(
                onClick = { copyToClipboard("UPI ID", activeVpa) },
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                border = BorderStroke(1.dp, PrimaryTeal),
                modifier = Modifier.heightIn(min = 36.dp).testTag("copy_upi_id_button")
              ) {
                Icon(Icons.Default.ContentCopy, contentDescription = "Copy UPI ID", tint = PrimaryTeal, modifier = Modifier.size(14.dp))
                Spacer(modifier = Modifier.width(4.dp))
                Text("Copy UPI ID", fontSize = 11.sp, color = PrimaryTeal)
              }
            }

            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
              OutlinedButton(
                onClick = { copyToClipboard("Amount", authoritativeAmount.toString()) },
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                border = BorderStroke(1.dp, CardBorder),
                modifier = Modifier.weight(1f).heightIn(min = 36.dp).testTag("copy_amount_button")
              ) {
                Icon(Icons.Default.ContentCopy, contentDescription = "Copy Amount", tint = TextSecondary, modifier = Modifier.size(13.dp))
                Spacer(modifier = Modifier.width(4.dp))
                Text("Copy ₹$authoritativeAmount", fontSize = 11.sp, color = TextPrimary)
              }
              OutlinedButton(
                onClick = { copyToClipboard("Order Ref", activeRef) },
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                border = BorderStroke(1.dp, CardBorder),
                modifier = Modifier.weight(1f).heightIn(min = 36.dp).testTag("copy_reference_button")
              ) {
                Icon(Icons.Default.ContentCopy, contentDescription = "Copy Reference", tint = TextSecondary, modifier = Modifier.size(13.dp))
                Spacer(modifier = Modifier.width(4.dp))
                Text("Copy Ref", fontSize = 11.sp, color = TextPrimary)
              }
            }
          }
        }

        // 2. Multi-UPI Application Selector
        if (!paymentLiveEnabled) {
          Surface(
            color = StatusRed.copy(alpha = 0.15f),
            shape = RoundedCornerShape(10.dp),
            border = BorderStroke(1.dp, StatusRed)
          ) {
            Text(
              "Live payments are currently disabled by RoamingIQ. Please try again later or contact support.",
              fontSize = 12.sp,
              color = StatusRed,
              modifier = Modifier.padding(12.dp)
            )
          }
        } else if (upiApps.isEmpty()) {
          Surface(
            color = StatusRed.copy(alpha = 0.15f),
            shape = RoundedCornerShape(10.dp),
            border = BorderStroke(1.dp, StatusRed)
          ) {
            Text(
              "All payment providers are currently disabled by administrator settings.",
              fontSize = 12.sp,
              color = StatusRed,
              modifier = Modifier.padding(12.dp)
            )
          }
        } else {
          Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(6.dp)
          ) {
            Text("1. Choose UPI App or Scan Dynamic QR", fontWeight = FontWeight.Bold, fontSize = 12.sp, color = TextSecondary)
            upiApps.forEach { (appKey, appName, _) ->
              val isSelected = selectedUpiApp == appKey
              Surface(
                shape = RoundedCornerShape(10.dp),
                color = if (isSelected) PrimaryTeal.copy(alpha = 0.15f) else DarkNavyBg,
                border = BorderStroke(1.dp, if (isSelected) PrimaryTeal else CardBorder),
                modifier = Modifier
                  .fillMaxWidth()
                  .clickable { selectedUpiApp = appKey }
                  .testTag("upi_method_$appKey")
              ) {
                Row(
                  modifier = Modifier
                    .padding(horizontal = 10.dp, vertical = 8.dp)
                    .fillMaxWidth(),
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                  Icon(
                    imageVector = when (appKey) {
                      "QR_UPI" -> Icons.Default.QrCode2
                      else -> Icons.Default.PhoneAndroid
                    },
                    contentDescription = appName,
                    tint = if (isSelected) PrimaryTeal else TextSecondary,
                    modifier = Modifier.size(20.dp)
                  )
                  Column(modifier = Modifier.weight(1f)) {
                    Text(appName, fontWeight = FontWeight.Bold, fontSize = 12.sp, color = TextPrimary)
                    Text(
                      when (appKey) {
                        "BHIM" -> "Opens Android UPI chooser (GPay, PhonePe, Paytm, BHIM, Bank apps)"
                        "GPAY" -> "Launches Google Pay with ₹$authoritativeAmount → $activeVpa"
                        "PHONEPE" -> "Launches PhonePe with ₹$authoritativeAmount → $activeVpa"
                        "PAYTM" -> "Launches Paytm with ₹$authoritativeAmount → $activeVpa"
                        else -> "Scan scannable UPI QR from another phone"
                      },
                      fontSize = 10.sp,
                      color = TextSecondary
                    )
                  }
                  RadioButton(
                    selected = isSelected,
                    onClick = { selectedUpiApp = appKey },
                    colors = RadioButtonDefaults.colors(selectedColor = PrimaryTeal)
                  )
                }
              }
            }
          }
        }

        // Launch UPI App Button
        if ((paymentLiveEnabled && canRetry && upiApps.isNotEmpty()) || isDemoBlocked) {
          Button(
            onClick = {
              launchUpiAppCheckout(selectedUpiApp, forceNewAttempt = currentTxn != null && currentTxn?.verificationStatus != "INITIATED")
            },
            enabled = paymentLiveEnabled && !isDemoBlocked && !isBusy && !isRefreshing,
            colors = ButtonDefaults.buttonColors(containerColor = PrimaryTeal),
            shape = RoundedCornerShape(10.dp),
            modifier = Modifier
              .fillMaxWidth()
              .heightIn(min = 48.dp)
              .testTag("pay_with_google_pay_button")
          ) {
            if (isBusy) {
              CircularProgressIndicator(modifier = Modifier.size(18.dp), color = DarkNavyBg, strokeWidth = 2.dp)
              Spacer(modifier = Modifier.width(8.dp))
              Text("Opening UPI App…", color = DarkNavyBg, fontWeight = FontWeight.Bold, fontSize = 13.sp)
            } else {
              Icon(Icons.Default.OpenInNew, contentDescription = null, tint = DarkNavyBg, modifier = Modifier.size(18.dp))
              Spacer(modifier = Modifier.width(8.dp))
              Text(
                text = when {
                  isDemoBlocked -> "Disabled in Demo Mode"
                  selectedUpiApp == "QR_UPI" -> "Generate / Refresh Dynamic UPI QR"
                  selectedUpiApp == "BHIM" -> "Open UPI App Chooser (₹$authoritativeAmount)"
                  else -> "Pay ₹$authoritativeAmount with $selectedUpiApp"
                },
                color = DarkNavyBg,
                fontWeight = FontWeight.Bold,
                fontSize = 13.sp
              )
            }
          }
        }

        // 3. Dynamic Scannable UPI QR Code Card (Always visible so customer can scan from any device)
        if (paymentLiveEnabled) Card(
          shape = RoundedCornerShape(10.dp),
          colors = CardDefaults.cardColors(containerColor = DarkNavyBg),
          border = BorderStroke(1.dp, CardBorder),
          modifier = Modifier.fillMaxWidth().testTag("dynamic_upi_qr_card")
        ) {
          Column(
            modifier = Modifier.padding(12.dp).fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(6.dp)
          ) {
            Text(
              "2. Scan Dynamic UPI QR Code",
              fontWeight = FontWeight.Bold,
              fontSize = 12.sp,
              color = TextPrimary
            )
            Text(
              "Encodes ₹$authoritativeAmount to $activeVpa ($activePayee) • Ref: $activeRef",
              fontSize = 10.sp,
              color = TextSecondary
            )
            val qrMatrix = remember(dynamicUpiUri) {
              GooglePayDirectUpiManager.generateUpiQrMatrix(dynamicUpiUri)
            }
            Box(
              modifier = Modifier
                .size(164.dp)
                .background(Color.White, RoundedCornerShape(8.dp))
                .padding(10.dp)
                .testTag("dynamic_upi_qr_canvas"),
              contentAlignment = Alignment.Center
            ) {
              Canvas(modifier = Modifier.fillMaxSize()) {
                val n = qrMatrix.size.coerceAtLeast(1)
                val cell = size.width / n.toFloat()
                for (r in 0 until n) {
                  for (c in 0 until n) {
                    if (qrMatrix[r][c]) {
                      drawRect(
                        color = Color.Black,
                        topLeft = Offset(c * cell, r * cell),
                        size = Size(cell + 0.4f, cell + 0.4f)
                      )
                    }
                  }
                }
              }
            }
            Text(
              "Scan with Google Pay, PhonePe, Paytm, BHIM or any bank UPI scanner",
              fontSize = 10.sp,
              color = TextMuted
            )
          }
        }

        // 4. Customer UTR / Bank Reference Submission Box
        if (!isSettled && !isDemoBlocked) {
          Card(
            shape = RoundedCornerShape(10.dp),
            colors = CardDefaults.cardColors(containerColor = DarkNavyBg),
            border = BorderStroke(1.dp, AccentOrange.copy(alpha = 0.45f)),
            modifier = Modifier.fillMaxWidth().testTag("submit_utr_card")
          ) {
            Column(
              modifier = Modifier.padding(12.dp).fillMaxWidth(),
              verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
              Text(
                "3. Paid via QR or UPI App? Submit 12-Digit UTR / UPI Ref No",
                fontWeight = FontWeight.Bold,
                fontSize = 12.sp,
                color = TextPrimary
              )
              Text(
                "Submitting your UTR places your order in PENDING_ADMIN_VERIFICATION. Orders are activated once bank credit is verified.",
                fontSize = 10.sp,
                color = TextSecondary
              )
              OutlinedTextField(
                value = utrInput,
                onValueChange = { utrInput = it.trim() },
                label = { Text("12-Digit UTR / UPI Transaction ID") },
                placeholder = { Text("e.g. 632011223344") },
                singleLine = true,
                colors = OutlinedTextFieldDefaults.colors(
                  focusedBorderColor = PrimaryTeal,
                  unfocusedBorderColor = CardBorder,
                  focusedTextColor = TextPrimary,
                  unfocusedTextColor = TextPrimary
                ),
                modifier = Modifier.fillMaxWidth().testTag("customer_utr_input")
              )
              Button(
                onClick = {
                  val cleanUtr = utrInput.trim()
                  if (cleanUtr.length < 6) {
                    errorMessage = "Please enter a valid UTR / UPI reference number (6–24 characters)."
                    return@Button
                  }
                  isSubmittingUtr = true
                  errorMessage = null
                  infoMessage = null
                  coroutineScope.launch {
                    val active = currentTxn ?: RoamingRepository.initiateGooglePayUpiWithBackend(
                      booking = booking,
                      itemTitleOverride = itemTitleOverride,
                      categoryOverride = categoryOverride,
                      planId = planId,
                      forceNewAttempt = false
                    ).getOrNull()

                    if (active == null) {
                      isSubmittingUtr = false
                      errorMessage = "Unable to initialize payment attempt before UTR submission."
                      return@launch
                    }

                    val resp = RoamingRepository.submitGooglePayUpiResponseWithBackend(
                      paymentId = active.transactionId,
                      transactionRef = active.transactionRef.ifBlank { active.referenceNumber },
                      parsed = ParsedGooglePayResponse(
                        status = "SUBMITTED",
                        txnId = cleanUtr,
                        txnRef = active.transactionRef,
                        amount = active.amountInr.toString(),
                        sanitizedSummary = "status=SUBMITTED&txnId=$cleanUtr&manual_utr=true"
                      )
                    )
                    isSubmittingUtr = false
                    resp.onSuccess { updated ->
                      currentTxn = updated
                      GooglePayDirectUpiManager.setFlowState(
                        GooglePayFlowState.PaymentPendingVerification(
                          paymentId = updated.transactionId,
                          bookingId = booking.bookingId,
                          transactionRef = updated.transactionRef,
                          upiTxnId = cleanUtr,
                          message = "UTR $cleanUtr submitted — Pending Admin/Bank Verification."
                        )
                      )
                      infoMessage = "UTR $cleanUtr submitted! Status: PENDING_VERIFICATION (awaiting bank credit verification)."
                    }.onFailure { err ->
                      errorMessage = err.message ?: "Failed to submit UTR."
                    }
                  }
                },
                enabled = !isSubmittingUtr && utrInput.trim().length >= 6,
                colors = ButtonDefaults.buttonColors(containerColor = AccentOrange),
                shape = RoundedCornerShape(8.dp),
                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("submit_utr_button")
              ) {
                if (isSubmittingUtr) {
                  CircularProgressIndicator(modifier = Modifier.size(16.dp), color = DarkNavyBg, strokeWidth = 2.dp)
                  Spacer(modifier = Modifier.width(6.dp))
                }
                Text("Submit UTR for Verification", color = DarkNavyBg, fontWeight = FontWeight.Bold, fontSize = 12.sp)
              }
            }
          }
        }

        // 5. Flow Status Feedback Card
        val statusCard = when {
          isSettled -> Triple(
            StatusGreen,
            "Payment Verified & Order Activated (VERIFIED)",
            "Bank credit verified and order activated.${currentTxn?.invoiceNumber?.let { " Invoice: $it." } ?: ""}"
          )
          hasObserverCandidate -> Triple(
            PrimaryTeal,
            "Bank Credit Observed (CANDIDATE_MATCHED)",
            "Merchant observer matched incoming bank credit. Final order activation awaits admin confirmation."
          )
          verificationStatus == "PENDING_VERIFICATION" || flowState is GooglePayFlowState.PaymentPendingVerification -> Triple(
            RoamingOrange,
            "Payment Pending Verification ($lifecycleStatus)",
            "Your payment attempt / UTR is recorded. Order remains pending until bank credit is verified."
          )
          verificationStatus == "MANUAL_REVIEW" -> Triple(
            RoamingOrange,
            "Returned from UPI App ($lifecycleStatus)",
            "Returning from a UPI app never automatically marks an order paid. Enter your 12-digit UTR above or tap Refresh Status."
          )
          verificationStatus == "CANCELLED" || flowState is GooglePayFlowState.PaymentCancelled -> Triple(
            RoamingOrange,
            "Payment Cancelled (CANCELLED)",
            "UPI payment was cancelled before completion. You can retry with any UPI app or scan the QR code."
          )
          verificationStatus == "FAILED" || flowState is GooglePayFlowState.PaymentFailed -> Triple(
            StatusRed,
            "Payment Failed / Rejected (REJECTED)",
            currentTxn?.failureReason?.ifBlank { "UPI transfer was not completed." } ?: "UPI transfer was not completed."
          )
          else -> null
        }

        statusCard?.let { (cardColor, title, body) ->
          Surface(
            color = cardColor.copy(alpha = 0.12f),
            shape = RoundedCornerShape(10.dp),
            border = BorderStroke(1.dp, cardColor.copy(alpha = 0.55f)),
            modifier = Modifier
              .fillMaxWidth()
              .testTag("upi_status_card")
          ) {
            Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
              Text(title, fontWeight = FontWeight.Bold, fontSize = 12.sp, color = cardColor)
              Text(body, fontSize = 11.sp, color = TextPrimary)
            }
          }
        }

        if (currentTxn != null) {
          OutlinedButton(
            onClick = {
              val active = currentTxn ?: return@OutlinedButton
              isRefreshing = true
              errorMessage = null
              infoMessage = null
              coroutineScope.launch {
                val res = RoamingRepository.fetchGooglePayPaymentStatusWithBackend(active.transactionId)
                isRefreshing = false
                res.onSuccess { updated ->
                  currentTxn = updated
                  infoMessage = if (updated.verificationStatus == "SUCCESS") {
                    "Verified! Booking status: ${updated.bookingStatus}."
                  } else {
                    "Current server status: ${updated.verificationStatus} (${updated.bookingStatus.ifBlank { "PAYMENT_PENDING" }})."
                  }
                }.onFailure { err ->
                  errorMessage = err.message ?: "Unable to refresh payment status."
                }
              }
            },
            enabled = !isRefreshing && !isBusy,
            border = BorderStroke(1.dp, PrimaryTeal),
            shape = RoundedCornerShape(10.dp),
            modifier = Modifier
              .fillMaxWidth()
              .heightIn(min = 48.dp)
              .testTag("refresh_upi_payment_status_button")
          ) {
            if (isRefreshing) {
              CircularProgressIndicator(modifier = Modifier.size(16.dp), color = PrimaryTeal, strokeWidth = 2.dp)
            } else {
              Icon(Icons.Default.Refresh, contentDescription = "Refresh payment status", tint = PrimaryTeal, modifier = Modifier.size(16.dp))
              Spacer(modifier = Modifier.width(6.dp))
              Text("Refresh Payment Status", color = PrimaryTeal, fontWeight = FontWeight.Bold, fontSize = 12.sp)
            }
          }
        }

        infoMessage?.let { msg ->
          Surface(
            color = PrimaryTeal.copy(alpha = 0.12f),
            shape = RoundedCornerShape(8.dp),
            border = BorderStroke(1.dp, PrimaryTeal.copy(alpha = 0.5f))
          ) {
            Text(msg, fontSize = 11.sp, color = PrimaryTeal, modifier = Modifier.padding(8.dp))
          }
        }

        errorMessage?.let { err ->
          Surface(
            color = StatusRed.copy(alpha = 0.15f),
            shape = RoundedCornerShape(8.dp),
            border = BorderStroke(1.dp, StatusRed),
            modifier = Modifier.fillMaxWidth().testTag("google_pay_unavailable_banner")
          ) {
            Text(err, fontSize = 11.sp, color = StatusRed, modifier = Modifier.padding(8.dp))
          }
        }
      }
    },
    confirmButton = {
      val txn = currentTxn
      if (txn != null && verificationStatus in setOf("SUCCESS", "PENDING_VERIFICATION", "MANUAL_REVIEW")) {
        Button(
          onClick = { onPaymentSubmitted(txn) },
          colors = ButtonDefaults.buttonColors(containerColor = if (isSettled) StatusGreen else PrimaryTeal),
          shape = RoundedCornerShape(8.dp),
          modifier = Modifier
            .heightIn(min = 48.dp)
            .testTag("direct_upi_done_button")
        ) {
          Text(
            if (isSettled) "Done (Confirmed)" else "Done & Track Status",
            color = DarkNavyBg,
            fontWeight = FontWeight.Bold,
            fontSize = 12.sp
          )
        }
      }
    },
    dismissButton = {
      OutlinedButton(
        onClick = {
          GooglePayDirectUpiManager.releaseLaunchGuard(booking.bookingId)
          GooglePayDirectUpiManager.clearStateForBooking(booking.bookingId)
          onDismiss()
        },
        enabled = !isBusy && !isRefreshing && !isSubmittingUtr,
        border = BorderStroke(1.dp, TextMuted),
        shape = RoundedCornerShape(8.dp),
        modifier = Modifier.heightIn(min = 48.dp)
      ) {
        Text("Close", color = TextSecondary, fontSize = 12.sp)
      }
    }
  )
}
