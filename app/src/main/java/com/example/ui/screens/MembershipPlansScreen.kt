package com.example.ui.screens

import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.*
import com.example.ui.theme.*
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MembershipPlansScreen(
  onBack: () -> Unit,
  onMembershipActivated: () -> Unit = {}
) {
  val context = LocalContext.current
  val coroutineScope = rememberCoroutineScope()
  val activeEnv by RoamingRepository.activeEnvironmentFlow.collectAsState()
  val isDemoBlocked = activeEnv == AppEnvironment.DEMO
  val plans by RoamingRepository.membershipPlansFlow.collectAsState()
  val activeMemberships by RoamingRepository.customerMembershipsFlow.collectAsState()
  val currentUserId = RoamingRepository.currentSessionUser?.userId ?: "user_akash"
  val currentActive = activeMemberships.find { it.userId == currentUserId && it.status == "ACTIVE" }

  var selectedPlanForCheckout by remember { mutableStateOf<MembershipPlan?>(null) }
  var isProcessing by remember { mutableStateOf(false) }
  var confirmedMembership by remember { mutableStateOf<CustomerMembership?>(null) }

  LaunchedEffect(Unit) {
    RoamingRepository.fetchMembershipPlansFromBackend()
    RoamingRepository.fetchMyMembershipsFromBackend()
  }

  Scaffold(
    topBar = {
      TopAppBar(
        title = {
          Column {
            Text("RoamingIQ Memberships", fontWeight = FontWeight.Bold, fontSize = 18.sp, color = TextPrimary)
            Text("Itinerary Library Access & Trip Planning Credits", fontSize = 12.sp, color = TextSecondary)
          }
        },
        navigationIcon = {
          IconButton(onClick = onBack, modifier = Modifier.testTag("membership_plans_back_button")) {
            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = TextPrimary)
          }
        },
        colors = TopAppBarDefaults.topAppBarColors(containerColor = DarkNavyBg)
      )
    }
  ) { padding ->
    LazyColumn(
      modifier = Modifier
        .fillMaxSize()
        .padding(padding)
        .background(DarkNavyBg)
        .testTag("membership_plans_screen"),
      contentPadding = PaddingValues(16.dp),
      verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
      // Active Status Banner (if user already has active membership)
      if (currentActive != null) {
        item {
          Card(
            shape = RoundedCornerShape(14.dp),
            colors = CardDefaults.cardColors(containerColor = DarkTeal.copy(alpha = 0.3f)),
            border = BorderStroke(1.dp, PrimaryTeal),
            modifier = Modifier.fillMaxWidth().testTag("active_membership_banner")
          ) {
            Row(modifier = Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
              Icon(Icons.Default.Verified, contentDescription = null, tint = PrimaryTeal, modifier = Modifier.size(28.dp))
              Spacer(modifier = Modifier.width(12.dp))
              Column {
                Text("Current Active Plan: ${currentActive.planName}", fontWeight = FontWeight.Bold, fontSize = 14.sp, color = TextPrimary)
                Text("Valid until ${currentActive.expiryDate} • ${currentActive.status}", fontSize = 12.sp, color = TextSecondary)
                if (currentActive.hasLifetimeLibraryEntitlement) {
                  Text("★ Permanent Lifetime Itinerary Library Entitlement Included", fontSize = 11.sp, color = AccentGold, fontWeight = FontWeight.SemiBold)
                }
              }
            }
          }
        }
      }

      // Value Header
      item {
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
          Text("Select Your Membership", fontSize = 18.sp, fontWeight = FontWeight.Bold, color = TextPrimary)
          Text("Unlock verified itineraries, dedicated consultant assistance, and custom trip-planning credits.", fontSize = 12.sp, color = TextSecondary)
        }
      }

      // Plans List
      items(plans) { plan ->
        val isCurrentPlan = currentActive?.planId == plan.id
        val cardBorderColor = when {
          isCurrentPlan -> StatusGreen
          plan.badge.isNotBlank() -> ElectricOrange
          else -> CardBorder
        }

        Card(
          shape = RoundedCornerShape(16.dp),
          colors = CardDefaults.cardColors(containerColor = DarkNavyCard),
          border = BorderStroke(if (plan.badge.isNotBlank() || isCurrentPlan) 1.5.dp else 1.dp, cardBorderColor),
          modifier = Modifier.fillMaxWidth().testTag("plan_card_${plan.id}")
        ) {
          Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically
            ) {
              Column(modifier = Modifier.weight(1f)) {
                if (plan.badge.isNotBlank()) {
                  Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = if (plan.isLifetime || plan.id == "plan_lifetime") AccentGold else ElectricOrange,
                    modifier = Modifier.padding(bottom = 4.dp)
                  ) {
                    Text(
                      plan.badge,
                      fontSize = 10.sp,
                      fontWeight = FontWeight.Bold,
                      color = DarkNavyBg,
                      modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                    )
                  }
                }
                Text(plan.name, fontWeight = FontWeight.Bold, fontSize = 16.sp, color = TextPrimary)
                Text(
                  if (plan.isLifetime) "Permanent Lifetime Validity" else "${plan.durationMonths} Month${if (plan.durationMonths > 1) "s" else ""} Validity",
                  fontSize = 12.sp,
                  color = TextSecondary
                )
              }

              Column(horizontalAlignment = Alignment.End) {
                Text("₹${plan.priceInr}", fontWeight = FontWeight.Bold, fontSize = 20.sp, color = ElectricOrange)
                Text(
                  if (plan.isLifetime) "one-time payment" else if (plan.durationMonths == 1) "/ month" else "/ ${plan.durationMonths} months",
                  fontSize = 11.sp,
                  color = TextMuted
                )
              }
            }

            Text(plan.description, fontSize = 12.sp, color = TextSecondary)

            HorizontalDivider(color = CardBorder)

            // Features Checklist
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
              plan.features.forEach { feat ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                  Icon(Icons.Default.Check, contentDescription = null, tint = PrimaryTeal, modifier = Modifier.size(16.dp))
                  Spacer(modifier = Modifier.width(8.dp))
                  Text(feat, fontSize = 12.sp, color = TextPrimary)
                }
              }
            }

            // Specific plan callout notices
            if (plan.id == "plan_monthly") {
              Surface(shape = RoundedCornerShape(8.dp), color = DarkNavySecondary) {
                Text(
                  "Full Access: 1 Month access to all curated itineraries, interactive day-wise maps, and offline travel guides.",
                  fontSize = 11.sp,
                  color = TextSecondary,
                  modifier = Modifier.padding(8.dp)
                )
              }
            } else if (plan.id == "plan_six_month") {
              Surface(shape = RoundedCornerShape(8.dp), color = PrimaryTeal.copy(alpha = 0.15f)) {
                Text(
                  "3 Planning Credits: 6 months of full itinerary library access + 3 complimentary customized trip-planning credits allocated for your custom requests.",
                  fontSize = 11.sp,
                  color = PrimaryTeal,
                  fontWeight = FontWeight.Medium,
                  modifier = Modifier.padding(8.dp)
                )
              }
            } else if (plan.id == "plan_lifetime" || plan.isLifetime) {
              Surface(shape = RoundedCornerShape(8.dp), color = AccentGold.copy(alpha = 0.15f)) {
                Text(
                  "★ Lifetime Membership: One-time payment for permanent lifetime access to all published itineraries, VIP consultant benefits, and 5 complimentary customized trip-planning credits refreshed every year.",
                  fontSize = 11.sp,
                  color = AccentGold,
                  fontWeight = FontWeight.SemiBold,
                  modifier = Modifier.padding(8.dp)
                )
              }
            }

            Button(
              onClick = {
                selectedPlanForCheckout = plan
              },
              enabled = !isCurrentPlan,
              shape = RoundedCornerShape(10.dp),
              colors = ButtonDefaults.buttonColors(
                containerColor = if (plan.isLifetime || plan.id == "plan_lifetime") AccentGold else ElectricOrange,
                contentColor = if (plan.isLifetime || plan.id == "plan_lifetime") DarkNavyBg else Color.White
              ),
              modifier = Modifier.fillMaxWidth().testTag("subscribe_button_${plan.id}")
            ) {
              Text(
                if (isCurrentPlan) "Current Active Plan" else "Subscribe for ₹${plan.priceInr}",
                fontWeight = FontWeight.Bold,
                fontSize = 13.sp
              )
            }
          }
        }
      }
    }
  }

  var pendingMembershipForGpay by remember { mutableStateOf<Pair<CustomerMembership, BookingRecord>?>(null) }

  // Checkout Dialog
  if (selectedPlanForCheckout != null) {
    val plan = selectedPlanForCheckout!!
    AlertDialog(
      onDismissRequest = { if (!isProcessing) selectedPlanForCheckout = null },
      title = {
        Text("Checkout: ${plan.name}", fontWeight = FontWeight.Bold, fontSize = 16.sp, color = TextPrimary)
      },
      text = {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
          Card(colors = CardDefaults.cardColors(containerColor = DarkNavyCard)) {
            Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
              Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("Plan Price:", fontSize = 13.sp, color = TextSecondary)
                Text("₹${plan.priceInr}", fontWeight = FontWeight.Bold, fontSize = 14.sp, color = ElectricOrange)
              }
              Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("Trip Credits Allocated:", fontSize = 13.sp, color = TextSecondary)
                Text("${plan.tripCredits} Credits", fontWeight = FontWeight.Bold, fontSize = 13.sp, color = PrimaryTeal)
              }
              if (plan.hasLifetimeLibraryEntitlement) {
                Text("✔ Lifetime Itinerary Library Entitlement included", fontSize = 11.sp, color = AccentGold, fontWeight = FontWeight.SemiBold)
              }
            }
          }

          if (isDemoBlocked) {
            Surface(
              color = StatusRed.copy(alpha = 0.14f),
              shape = RoundedCornerShape(8.dp),
              border = BorderStroke(1.dp, StatusRed.copy(alpha = 0.5f)),
              modifier = Modifier.fillMaxWidth().testTag("demo_payment_blocked_banner")
            ) {
              Text(
                "Demo Mode: Membership payment & Google Pay checkout are disabled.",
                fontSize = 11.sp,
                color = TextPrimary,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.padding(8.dp)
              )
            }
          }

          Text("Payment Method", fontWeight = FontWeight.Bold, fontSize = 13.sp, color = TextPrimary)
          Card(
            colors = CardDefaults.cardColors(containerColor = DarkNavySecondary),
            border = BorderStroke(1.dp, PrimaryTeal.copy(alpha = 0.55f))
          ) {
            Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
              Text("Google Pay (Direct UPI)", fontWeight = FontWeight.Bold, fontSize = 13.sp, color = PrimaryTeal)
              Text("Payee: RoamingIQ (roamingiq@ptyes)", fontSize = 11.sp, color = TextSecondary)
              Text("Amount: ₹${plan.priceInr} INR", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = ElectricOrange)
              Text("Membership stays pending until Google Pay payment is verified on the server.", fontSize = 10.sp, color = TextMuted)
            }
          }
        }
      },
      confirmButton = {
        Button(
          onClick = {
            if (isDemoBlocked || isProcessing) return@Button
            isProcessing = true
            coroutineScope.launch {
              try {
                val mem = RoamingRepository.purchaseMembership(
                  planId = plan.id,
                  paymentMethod = "GOOGLE_PAY_DIRECT_UPI",
                  userId = currentUserId,
                  userUtr = ""
                )
                val bookingRecord = BookingRecord(
                  bookingId = mem.id,
                  userId = currentUserId,
                  itemTitle = plan.name,
                  category = "MEMBERSHIP",
                  amountPaidInr = plan.priceInr,
                  status = "PAYMENT_PENDING",
                  date = mem.startDate,
                  referenceNumber = mem.id,
                  operatorId = "op_roamingiq",
                  guestName = RoamingRepository.currentSessionUser?.displayName ?: "Traveler",
                  itemId = plan.id,
                  paymentMode = "GOOGLE_PAY_DIRECT_UPI"
                )
                pendingMembershipForGpay = mem to bookingRecord
                selectedPlanForCheckout = null
              } catch (e: Exception) {
                Toast.makeText(context, e.message ?: "Purchase failed", Toast.LENGTH_SHORT).show()
              } finally {
                isProcessing = false
              }
            }
          },
          enabled = !isDemoBlocked && !isProcessing,
          colors = ButtonDefaults.buttonColors(containerColor = ElectricOrange),
          modifier = Modifier.heightIn(min = 48.dp).testTag("confirm_membership_purchase_button")
        ) {
          if (isProcessing) {
            CircularProgressIndicator(modifier = Modifier.size(18.dp), color = Color.White, strokeWidth = 2.dp)
          } else {
            Text(if (isDemoBlocked) "Disabled in Demo" else "Pay via UPI (All Apps & QR)")
          }
        }
      },
      dismissButton = {
        TextButton(
          onClick = { selectedPlanForCheckout = null },
          modifier = Modifier.heightIn(min = 48.dp)
        ) {
          Text("Cancel", color = TextSecondary)
        }
      }
    )
  }

  pendingMembershipForGpay?.let { (mem, bookingRecord) ->
    DirectUpiPaymentDialog(
      booking = bookingRecord,
      itemTitleOverride = mem.planName,
      categoryOverride = "MEMBERSHIP",
      planId = mem.planId,
      onPaymentSubmitted = { txn ->
        pendingMembershipForGpay = null
        confirmedMembership = mem.copy(
          status = if (txn.verificationStatus == "SUCCESS") "ACTIVE" else "PAYMENT_PENDING"
        )
        onMembershipActivated()
      },
      onDismiss = { pendingMembershipForGpay = null }
    )
  }

  // Confirmation Success Dialog
  if (confirmedMembership != null) {
    val mem = confirmedMembership!!
    AlertDialog(
      onDismissRequest = { confirmedMembership = null },
      title = {
        Row(verticalAlignment = Alignment.CenterVertically) {
          Icon(Icons.Default.CheckCircle, contentDescription = null, tint = StatusGreen)
          Spacer(modifier = Modifier.width(8.dp))
          Text(
            if (mem.status == "ACTIVE") "Membership Activated!" else "Google Pay Payment Pending Verification",
            fontWeight = FontWeight.Bold,
            fontSize = 16.sp
          )
        }
      },
      text = {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
          Text("Membership ID: ${mem.id}", fontWeight = FontWeight.Bold, fontSize = 13.sp, color = TextPrimary)
          Text("Plan: ${mem.planName}", fontSize = 13.sp, color = TextSecondary)
          Text("Validity: ${mem.startDate} to ${mem.expiryDate}", fontSize = 13.sp, color = TextSecondary)
          Text("Status: ${mem.status}", fontWeight = FontWeight.Bold, color = if (mem.status == "ACTIVE") StatusGreen else PrimaryTeal)

          if (mem.status == "ACTIVE") {
            if (mem.tripCreditsAllocated > 0) {
              Text("✔ ${mem.tripCreditsAllocated} Trip Planning Credits added to your wallet!", fontWeight = FontWeight.SemiBold, fontSize = 12.sp, color = PrimaryTeal)
            }
            if (mem.hasLifetimeLibraryEntitlement) {
              Text("✔ Lifetime Itinerary Library Entitlement activated permanently!", fontWeight = FontWeight.SemiBold, fontSize = 12.sp, color = AccentGold)
            }
          } else {
            Text("Your Google Pay payment has been submitted and is pending verification. Your membership activates automatically once verified.", fontSize = 12.sp, color = TextSecondary)
          }
        }
      },
      confirmButton = {
        Button(
          onClick = { confirmedMembership = null },
          colors = ButtonDefaults.buttonColors(containerColor = PrimaryTeal),
          modifier = Modifier.heightIn(min = 48.dp)
        ) {
          Text("View in Profile", color = DarkNavyBg, fontWeight = FontWeight.Bold)
        }
      }
    )
  }
}
