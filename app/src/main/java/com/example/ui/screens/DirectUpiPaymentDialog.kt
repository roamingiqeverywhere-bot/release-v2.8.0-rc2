package com.example.ui.screens

import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.HourglassTop
import androidx.compose.material.icons.filled.OpenInNew
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.example.data.AppEnvironment
import com.example.data.BackendPayPurInitiateResponse
import com.example.data.BackendPayPurStatusResponse
import com.example.data.BookingRecord
import com.example.data.DirectUpiTransaction
import com.example.data.RoamingRepository
import com.example.ui.theme.*
import kotlinx.coroutines.launch

/**
 * Authoritative PayPur Checkout Dialog.
 *
 * Initiates all new payments exclusively through the backend PayPur gateway
 * (`POST /api/v1/payments/paypur/initiate`) and reflects only server-verified
 * payment status (`GET /api/v1/payments/paypur/status/{order_id}`).
 * Never marks a booking PAID client-side without authoritative backend confirmation.
 */
@Composable
fun PayPurPaymentDialog(
  booking: BookingRecord,
  onPaymentStatusUpdated: (String) -> Unit,
  onDismiss: () -> Unit,
  itemTitleOverride: String? = null,
  categoryOverride: String? = null,
  planId: String? = null
) {
  val context = LocalContext.current
  val coroutineScope = rememberCoroutineScope()
  val activeEnv by RoamingRepository.activeEnvironmentFlow.collectAsState()
  val isDemoBlocked = activeEnv == AppEnvironment.DEMO

  var initResponse by remember(booking.bookingId) { mutableStateOf<BackendPayPurInitiateResponse?>(null) }
  var statusResponse by remember(booking.bookingId) { mutableStateOf<BackendPayPurStatusResponse?>(null) }
  var isInitiating by remember(booking.bookingId) { mutableStateOf(false) }
  var isRefreshing by remember(booking.bookingId) { mutableStateOf(false) }
  var errorMessage by remember(booking.bookingId) { mutableStateOf<String?>(null) }

  val effectiveStatus = (statusResponse?.status ?: booking.status).uppercase()
  val isAuthoritativelyPaid = effectiveStatus in setOf("SUCCESS", "PAID", "CONFIRMED")
  val isFailed = effectiveStatus in setOf("FAILED", "CANCELLED", "REJECTED", "PAYMENT_FAILED")
  val authoritativeAmount = initResponse?.amount_inr?.takeIf { it > 0 }
    ?: statusResponse?.amount_inr?.toInt()?.takeIf { it > 0 }
    ?: booking.amountPaidInr

  fun openPayPurUrl(payUrl: String) {
    try {
      val intent = Intent(Intent.ACTION_VIEW, Uri.parse(payUrl)).apply {
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
      }
      context.startActivity(intent)
    } catch (_: Exception) {
      errorMessage = "Unable to open PayPur checkout browser. Please verify a browser is installed."
      Toast.makeText(context, errorMessage, Toast.LENGTH_LONG).show()
    }
  }

  fun initiatePayPurCheckout() {
    if (isDemoBlocked || isInitiating || isAuthoritativelyPaid) return
    val activePayUrl = initResponse?.pay_url?.takeIf { it.isNotBlank() }
    if (activePayUrl != null && !isFailed) {
      // Prevent duplicate PayPur order creation while an unsettled session is still open
      openPayPurUrl(activePayUrl)
      return
    }
    isInitiating = true
    errorMessage = null
    coroutineScope.launch {
      RoamingRepository.initiatePayPurPaymentWithBackend(
        booking = booking,
        itemTitleOverride = itemTitleOverride,
        categoryOverride = categoryOverride,
        planId = planId
      ).onSuccess { resp ->
        initResponse = resp
        statusResponse = null
        isInitiating = false
        if (resp.pay_url.isNotBlank()) {
          openPayPurUrl(resp.pay_url)
        } else {
          errorMessage = "PayPur checkout URL was not returned by the server."
        }
      }.onFailure { err ->
        isInitiating = false
        errorMessage = err.message ?: "PayPur checkout could not be initiated."
      }
    }
  }

  fun refreshAuthoritativeStatus() {
    val orderId = initResponse?.order_id?.takeIf { it.isNotBlank() }
    if (orderId == null || isRefreshing) return
    isRefreshing = true
    errorMessage = null
    coroutineScope.launch {
      RoamingRepository.fetchPayPurStatusWithBackend(orderId)
        .onSuccess { resp ->
          statusResponse = resp
          isRefreshing = false
          val norm = resp.status.uppercase()
          if (norm in setOf("SUCCESS", "PAID", "CONFIRMED")) {
            try { RoamingRepository.fetchBookingsFromBackend() } catch (_: Exception) {}
            onPaymentStatusUpdated(norm)
          }
        }
        .onFailure { err ->
          isRefreshing = false
          errorMessage = err.message ?: "Unable to verify payment status from server."
        }
    }
  }

  // Automatically check authoritative backend payment status when returning from PayPur browser/UPI app
  val lifecycleOwner = LocalLifecycleOwner.current
  DisposableEffect(lifecycleOwner, initResponse?.order_id, isAuthoritativelyPaid) {
    val observer = LifecycleEventObserver { _, event ->
      if (event == Lifecycle.Event.ON_RESUME && initResponse != null && !isAuthoritativelyPaid) {
        refreshAuthoritativeStatus()
      }
    }
    lifecycleOwner.lifecycle.addObserver(observer)
    onDispose {
      lifecycleOwner.lifecycle.removeObserver(observer)
    }
  }

  AlertDialog(
    onDismissRequest = onDismiss,
    containerColor = DarkNavyCard,
    title = {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
      ) {
        Icon(
          imageVector = when {
            isAuthoritativelyPaid -> Icons.Default.CheckCircle
            isFailed -> Icons.Default.ErrorOutline
            else -> Icons.Default.AccountBalanceWallet
          },
          contentDescription = "PayPur Checkout",
          tint = when {
            isAuthoritativelyPaid -> StatusGreen
            isFailed -> StatusRed
            else -> PrimaryTeal
          },
          modifier = Modifier.size(24.dp)
        )
        Column {
          Text(
            text = if (isAuthoritativelyPaid) "Payment Verified" else "PayPur Secure Checkout",
            fontWeight = FontWeight.Bold,
            fontSize = 17.sp,
            color = TextPrimary
          )
          Text(
            text = "Authoritative Server-Verified Gateway",
            fontSize = 11.sp,
            color = TextSecondary
          )
        }
      }
    },
    text = {
      Column(
        modifier = Modifier
          .fillMaxWidth()
          .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(12.dp)
      ) {
        if (isDemoBlocked) {
          Surface(
            color = StatusRed.copy(alpha = 0.14f),
            shape = RoundedCornerShape(10.dp),
            border = BorderStroke(1.dp, StatusRed.copy(alpha = 0.5f)),
            modifier = Modifier.fillMaxWidth().testTag("paypur_demo_blocked_banner")
          ) {
            Text(
              text = "Demo Mode: Live PayPur payments are disabled. Switch to a live account to complete checkout.",
              fontSize = 12.sp,
              color = TextPrimary,
              modifier = Modifier.padding(10.dp)
            )
          }
        }

        Surface(
          color = DarkNavySecondary,
          shape = RoundedCornerShape(10.dp),
          border = BorderStroke(1.dp, CardBorder),
          modifier = Modifier.fillMaxWidth()
        ) {
          Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
          ) {
            Text(
              text = itemTitleOverride ?: booking.itemTitle,
              fontWeight = FontWeight.Bold,
              fontSize = 14.sp,
              color = TextPrimary
            )
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.SpaceBetween
            ) {
              Text("Booking Reference", fontSize = 12.sp, color = TextSecondary)
              Text(booking.referenceNumber.ifBlank { booking.bookingId }, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = PrimaryTeal)
            }
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.SpaceBetween
            ) {
              Text("Payable Amount", fontSize = 12.sp, color = TextSecondary)
              Text("₹$authoritativeAmount INR", fontSize = 14.sp, fontWeight = FontWeight.Bold, color = ElectricOrange)
            }
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.SpaceBetween
            ) {
              Text("Payment Gateway", fontSize = 12.sp, color = TextSecondary)
              Text("PayPur", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = PrimaryTeal)
            }
            initResponse?.order_id?.takeIf { it.isNotBlank() }?.let { oid ->
              Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
              ) {
                Text("PayPur Order ID", fontSize = 12.sp, color = TextSecondary)
                Text(oid, fontSize = 11.sp, fontWeight = FontWeight.Medium, color = TextPrimary)
              }
            }
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.SpaceBetween
            ) {
              Text("Backend Status", fontSize = 12.sp, color = TextSecondary)
              Text(
                text = statusResponse?.verification_status?.ifBlank { effectiveStatus } ?: effectiveStatus,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                color = when {
                  isAuthoritativelyPaid -> StatusGreen
                  isFailed -> StatusRed
                  else -> AccentOrange
                },
                modifier = Modifier.testTag("paypur_backend_status_text")
              )
            }
          }
        }

        Surface(
          color = DarkNavyBg,
          shape = RoundedCornerShape(10.dp),
          border = BorderStroke(
            1.dp,
            when {
              isAuthoritativelyPaid -> StatusGreen.copy(alpha = 0.5f)
              isFailed -> StatusRed.copy(alpha = 0.5f)
              else -> PrimaryTeal.copy(alpha = 0.4f)
            }
          ),
          modifier = Modifier.fillMaxWidth()
        ) {
          Row(
            modifier = Modifier.padding(10.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
          ) {
            Icon(
              imageVector = when {
                isAuthoritativelyPaid -> Icons.Default.CheckCircle
                isFailed -> Icons.Default.ErrorOutline
                else -> Icons.Default.HourglassTop
              },
              contentDescription = null,
              tint = when {
                isAuthoritativelyPaid -> StatusGreen
                isFailed -> StatusRed
                else -> AccentOrange
              },
              modifier = Modifier.size(18.dp)
            )
            Text(
              text = when {
                isAuthoritativelyPaid -> "Payment has been verified by the PayPur backend. Your booking and voucher are confirmed."
                isFailed -> "Payment was not completed or failed verification. You may retry PayPur checkout."
                initResponse != null -> "Complete your payment in PayPur, then tap Check Payment Status to confirm server verification."
                else -> "You will be redirected to the PayPur hosted checkout page. Bookings confirm only after authoritative server verification."
              },
              fontSize = 11.5.sp,
              color = TextSecondary,
              lineHeight = 16.sp
            )
          }
        }

        errorMessage?.let { err ->
          Surface(
            color = StatusRed.copy(alpha = 0.14f),
            shape = RoundedCornerShape(8.dp),
            border = BorderStroke(1.dp, StatusRed.copy(alpha = 0.55f)),
            modifier = Modifier.fillMaxWidth().testTag("paypur_error_banner")
          ) {
            Text(
              text = err,
              fontSize = 12.sp,
              color = StatusRed,
              modifier = Modifier.padding(10.dp)
            )
          }
        }

        if (!isAuthoritativelyPaid) {
          Button(
            onClick = { initiatePayPurCheckout() },
            enabled = !isDemoBlocked && !isInitiating,
            colors = ButtonDefaults.buttonColors(containerColor = PrimaryTeal),
            shape = RoundedCornerShape(10.dp),
            modifier = Modifier
              .fillMaxWidth()
              .heightIn(min = 48.dp)
              .testTag("paypur_initiate_button")
          ) {
            if (isInitiating) {
              CircularProgressIndicator(modifier = Modifier.size(18.dp), color = DarkNavyBg, strokeWidth = 2.dp)
            } else {
              Icon(Icons.Default.OpenInNew, contentDescription = null, tint = DarkNavyBg, modifier = Modifier.size(18.dp))
              Spacer(modifier = Modifier.width(8.dp))
              Text(
                text = when {
                  initResponse == null -> "Pay ₹$authoritativeAmount with PayPur"
                  isFailed -> "Retry ₹$authoritativeAmount with PayPur"
                  else -> "Re-open PayPur Checkout"
                },
                color = DarkNavyBg,
                fontWeight = FontWeight.Bold
              )
            }
          }
        }

        if (initResponse != null && !isAuthoritativelyPaid) {
          OutlinedButton(
            onClick = { refreshAuthoritativeStatus() },
            enabled = !isRefreshing,
            border = BorderStroke(1.dp, PrimaryTeal),
            shape = RoundedCornerShape(10.dp),
            modifier = Modifier
              .fillMaxWidth()
              .heightIn(min = 48.dp)
              .testTag("paypur_check_status_button")
          ) {
            if (isRefreshing) {
              CircularProgressIndicator(modifier = Modifier.size(18.dp), color = PrimaryTeal, strokeWidth = 2.dp)
            } else {
              Icon(Icons.Default.Refresh, contentDescription = null, tint = PrimaryTeal, modifier = Modifier.size(18.dp))
              Spacer(modifier = Modifier.width(8.dp))
              Text("Check Payment Status", color = PrimaryTeal, fontWeight = FontWeight.Bold)
            }
          }
        }
      }
    },
    confirmButton = {
      if (isAuthoritativelyPaid) {
        Button(
          onClick = onDismiss,
          colors = ButtonDefaults.buttonColors(containerColor = PrimaryTeal),
          modifier = Modifier.heightIn(min = 48.dp).testTag("paypur_done_button")
        ) {
          Text("Done", color = DarkNavyBg, fontWeight = FontWeight.Bold)
        }
      }
    },
    dismissButton = {
      TextButton(
        onClick = onDismiss,
        modifier = Modifier.heightIn(min = 48.dp).testTag("paypur_close_button")
      ) {
        Text(if (isAuthoritativelyPaid) "Close" else "Cancel", color = TextSecondary)
      }
    }
  )
}

/**
 * Legacy compatibility shim forwarding to [PayPurPaymentDialog].
 * Direct UPI, Google Pay Direct UPI, QR codes, and manual UTR submissions have been retired.
 */
@Deprecated("Direct UPI has been retired; use PayPurPaymentDialog instead.")
@Composable
fun DirectUpiPaymentDialog(
  booking: BookingRecord,
  onPaymentSubmitted: (DirectUpiTransaction) -> Unit,
  onDismiss: () -> Unit,
  itemTitleOverride: String? = null,
  categoryOverride: String? = null,
  planId: String? = null
) {
  PayPurPaymentDialog(
    booking = booking,
    onPaymentStatusUpdated = { verifiedStatus ->
      onPaymentSubmitted(
        DirectUpiTransaction(
          transactionId = booking.bookingId,
          bookingId = booking.bookingId,
          customerId = booking.userId,
          customerName = booking.guestName,
          upiAccountId = "paypur",
          upiIdUsed = "PAYPUR",
          payeeName = "RoamingIQ (PayPur)",
          amountInr = booking.amountPaidInr,
          referenceNumber = booking.referenceNumber,
          status = if (verifiedStatus in setOf("SUCCESS", "PAID", "CONFIRMED")) "VERIFIED" else "AWAITING_VERIFICATION",
          verificationStatus = verifiedStatus,
          bookingStatus = verifiedStatus
        )
      )
    },
    onDismiss = onDismiss,
    itemTitleOverride = itemTitleOverride,
    categoryOverride = categoryOverride,
    planId = planId
  )
}
