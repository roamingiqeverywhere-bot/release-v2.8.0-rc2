package com.example.ui.screens

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.*
import com.example.ui.theme.*
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AdminMembershipMonetizationSection(
  actorRole: String = "ADMIN"
) {
  val context = LocalContext.current
  val scope = rememberCoroutineScope()
  var subTab by remember { mutableIntStateOf(0) }
  val subTabs = listOf("Free Itineraries (50)", "Plans", "Subscribers", "Credit Adjustments", "Audit Trail")

  LaunchedEffect(Unit) {
    RoamingRepository.fetchAdminMembershipStatsFromBackend()
    RoamingRepository.fetchDestinationsFromBackend()
  }

  val plans by RoamingRepository.membershipPlansFlow.collectAsState()
  val memberships by RoamingRepository.customerMembershipsFlow.collectAsState()
  val auditLogs by RoamingRepository.membershipAuditLogsFlow.collectAsState()
  var freeIdsTick by remember { mutableIntStateOf(0) }
  var walletTick by remember { mutableIntStateOf(0) }
  var isSubmittingAction by remember { mutableStateOf(false) }
  val freeIds = remember(freeIdsTick, memberships.size, RoamingRepository.freeItineraryDestinationIds.size) {
    RoamingRepository.freeItineraryDestinationIds.toSet()
  }

  // States for Plan Editor Dialog
  var editingPlan by remember { mutableStateOf<MembershipPlan?>(null) }
  var editPrice by remember { mutableStateOf("") }
  var editCredits by remember { mutableStateOf("") }
  var editDuration by remember { mutableStateOf("") }
  var editFullLib by remember { mutableStateOf(false) }
  var editLifetime by remember { mutableStateOf(false) }
  var editPrioritySupport by remember { mutableStateOf(false) }

  // States for Promotional Membership Dialog
  var showPromoDialog by remember { mutableStateOf(false) }
  var promoUserId by remember { mutableStateOf("user_akash") }
  var promoPlanId by remember { mutableStateOf(plans.firstOrNull()?.id ?: "plan_monthly") }
  var promoReason by remember { mutableStateOf("VIP Customer Loyalty Promotion") }

  // States for Trip Credit Adjustment
  var creditUserId by remember { mutableStateOf("user_akash") }
  var creditDeltaStr by remember { mutableStateOf("1") }
  var isDeductMode by remember { mutableStateOf(false) }
  var creditReason by remember { mutableStateOf("") }

  // Search for itineraries
  var itinSearchQuery by remember { mutableStateOf("") }

  Card(
    shape = RoundedCornerShape(14.dp),
    colors = CardDefaults.cardColors(containerColor = DarkNavyCard),
    border = androidx.compose.foundation.BorderStroke(1.dp, CardBorder),
    modifier = Modifier.fillMaxWidth().testTag("admin_monetization_card")
  ) {
    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
      ) {
        Column {
          Text("Membership & Itinerary Monetization CMS", fontWeight = FontWeight.Bold, fontSize = 16.sp, color = TextPrimary)
          Text("Manage 50 free itineraries, plan pricing, subscribers & trip-credit wallet", fontSize = 11.sp, color = TextSecondary)
        }
        Surface(
          shape = RoundedCornerShape(6.dp),
          color = PrimaryTeal.copy(alpha = 0.2f)
        ) {
          Text(
            "ACTIVE",
            color = PrimaryTeal,
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
          )
        }
      }

      // Sub-Tabs
      ScrollableTabRow(
        selectedTabIndex = subTab,
        containerColor = DarkNavySecondary,
        contentColor = PrimaryTeal,
        edgePadding = 0.dp,
        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp))
      ) {
        subTabs.forEachIndexed { idx, title ->
          Tab(
            selected = subTab == idx,
            onClick = { subTab = idx },
            text = {
              Text(
                title,
                fontSize = 11.sp,
                fontWeight = if (subTab == idx) FontWeight.Bold else FontWeight.Normal,
                color = if (subTab == idx) PrimaryTeal else TextSecondary
              )
            },
            modifier = Modifier.testTag("monetization_subtab_$idx").defaultMinSize(minHeight = 40.dp)
          )
        }
      }

      when (subTab) {
        // --- 0. 50 FREE ITINERARIES SELECTOR ---
        0 -> {
          Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Card(
              shape = RoundedCornerShape(10.dp),
              colors = CardDefaults.cardColors(containerColor = PrimaryTeal.copy(alpha = 0.1f)),
              border = androidx.compose.foundation.BorderStroke(1.dp, PrimaryTeal.copy(alpha = 0.4f)),
              modifier = Modifier.fillMaxWidth()
            ) {
              Row(
                modifier = Modifier.padding(12.dp).fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
              ) {
                Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                  Text("Selected Free Itineraries", fontWeight = FontWeight.Bold, fontSize = 14.sp, color = PrimaryTeal)
                  Text("Permanently accessible to all travelers at no cost", fontSize = 11.sp, color = TextSecondary, maxLines = 2, overflow = TextOverflow.Ellipsis)
                }
                Surface(
                  shape = RoundedCornerShape(8.dp),
                  color = if (freeIds.size <= 50) PrimaryTeal.copy(alpha = 0.15f) else Color(0xFFFF5252).copy(alpha = 0.15f),
                  border = androidx.compose.foundation.BorderStroke(1.dp, if (freeIds.size <= 50) PrimaryTeal else Color(0xFFFF5252))
                ) {
                  Text(
                    "${freeIds.size}/50",
                    fontWeight = FontWeight.Bold,
                    fontSize = 13.sp,
                    color = if (freeIds.size <= 50) PrimaryTeal else Color(0xFFFF5252),
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                  )
                }
              }
            }

            OutlinedTextField(
              value = itinSearchQuery,
              onValueChange = { itinSearchQuery = it },
              label = { Text("Search Destination") },
              placeholder = { Text("e.g. Dapoli, Goa, Leh...") },
              leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, tint = PrimaryTeal) },
              modifier = Modifier.fillMaxWidth().testTag("itin_search_input"),
              singleLine = true
            )

            val filteredDests = RoamingRepository.destinations.filter {
              it.name.contains(itinSearchQuery, ignoreCase = true) || it.state.contains(itinSearchQuery, ignoreCase = true)
            }

            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
              filteredDests.take(15).forEach { dest ->
                val isFree = freeIds.contains(dest.id)
                Card(
                  shape = RoundedCornerShape(8.dp),
                  colors = CardDefaults.cardColors(containerColor = DarkNavySecondary),
                  border = androidx.compose.foundation.BorderStroke(1.dp, if (isFree) PrimaryTeal.copy(alpha = 0.5f) else CardBorder),
                  modifier = Modifier.fillMaxWidth().testTag("dest_monetize_row_${dest.id}")
                ) {
                  Row(
                    modifier = Modifier.padding(10.dp).fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                  ) {
                    Column(modifier = Modifier.weight(1f)) {
                      Text(dest.name, fontWeight = FontWeight.Bold, fontSize = 13.sp, color = TextPrimary)
                      Text("${dest.state} • ${dest.duration} • ID: ${dest.id}", fontSize = 11.sp, color = TextMuted)
                    }

                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                      Surface(
                        color = if (isFree) PrimaryTeal.copy(alpha = 0.2f) else ElectricOrange.copy(alpha = 0.2f),
                        shape = RoundedCornerShape(4.dp)
                      ) {
                        Text(
                          if (isFree) "FREE" else "PAID (₹${dest.individualPriceInr})",
                          fontSize = 10.sp,
                          fontWeight = FontWeight.Bold,
                          color = if (isFree) PrimaryTeal else ElectricOrange,
                          modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                      }

                      Button(
                        onClick = {
                          if (isSubmittingAction) return@Button
                          val nextIds = if (isFree) {
                            (freeIds - dest.id).toList()
                          } else {
                            if (freeIds.size >= 50) {
                              Toast.makeText(context, "Maximum 50 free itineraries limit reached.", Toast.LENGTH_SHORT).show()
                              return@Button
                            }
                            (freeIds + dest.id).toList()
                          }
                          isSubmittingAction = true
                          scope.launch {
                            val res = RoamingRepository.updateFreeItinerariesWithBackend(nextIds)
                            isSubmittingAction = false
                            res.onSuccess {
                              freeIdsTick++
                              val msg = if (isFree) "${dest.name} changed to Paid (₹${dest.individualPriceInr})" else "${dest.name} marked as FREE"
                              Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                            }.onFailure { err ->
                              Toast.makeText(context, err.message ?: "Unable to update free itineraries.", Toast.LENGTH_LONG).show()
                            }
                          }
                        },
                        enabled = !isSubmittingAction,
                        colors = ButtonDefaults.buttonColors(
                          containerColor = if (isFree) Color.White.copy(alpha = 0.1f) else PrimaryTeal
                        ),
                        modifier = Modifier.height(32.dp).testTag("toggle_free_btn_${dest.id}")
                      ) {
                        Text(
                          if (isFree) "Make Paid" else "Make Free",
                          color = if (isFree) TextPrimary else DarkNavyBg,
                          fontSize = 11.sp,
                          fontWeight = FontWeight.Bold
                        )
                      }
                    }
                  }
                }
              }
            }
          }
        }

        // --- 1. MEMBERSHIP PLANS CONFIGURATOR ---
        1 -> {
          Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("Configurable Membership Tiers", fontWeight = FontWeight.Bold, fontSize = 14.sp, color = PrimaryTeal)
            Text("Modify prices, durations, trip credits, and entitlements without changing application code.", fontSize = 11.sp, color = TextSecondary)

            plans.forEach { plan ->
              Card(
                shape = RoundedCornerShape(10.dp),
                colors = CardDefaults.cardColors(containerColor = DarkNavySecondary),
                border = androidx.compose.foundation.BorderStroke(1.dp, CardBorder),
                modifier = Modifier.fillMaxWidth().testTag("admin_plan_card_${plan.id}")
              ) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                  Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                  ) {
                    Column {
                      Text(plan.name, fontWeight = FontWeight.Bold, fontSize = 14.sp, color = TextPrimary)
                      Text(plan.billingCycle, fontSize = 11.sp, color = PrimaryTeal)
                    }
                    Text("₹${plan.priceInr}", fontWeight = FontWeight.Bold, fontSize = 16.sp, color = ElectricOrange)
                  }

                  Text("• Duration: ${if (plan.isLifetime) "Permanent (Never Expires)" else "${plan.durationMonths} month(s)"}", fontSize = 11.sp, color = TextSecondary)
                  Text("• Trip Credits: ${plan.tripCredits} credits${if (plan.isLifetime) " (Refreshed every year)" else " (Allocated once)"}", fontSize = 11.sp, color = TextSecondary)
                  Text("• Full Library Access: ${if (plan.hasFullLibraryAccess) "YES (All)" else "NO"}", fontSize = 11.sp, color = TextSecondary)
                  Text("• Lifetime Itinerary Entitlement: ${if (plan.hasLifetimeLibraryEntitlement) "YES (Permanent)" else "NO"}", fontSize = 11.sp, color = TextSecondary)
                  Text("• Priority Support: ${if (plan.prioritySupport) "YES" else "NO"}", fontSize = 11.sp, color = TextSecondary)

                  Spacer(modifier = Modifier.height(4.dp))
                  Button(
                    onClick = {
                      editingPlan = plan
                      editPrice = plan.priceInr.toString()
                      editCredits = plan.tripCredits.toString()
                      editDuration = plan.durationMonths.toString()
                      editFullLib = plan.hasFullLibraryAccess
                      editLifetime = plan.hasLifetimeLibraryEntitlement
                      editPrioritySupport = plan.prioritySupport
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = PrimaryTeal),
                    modifier = Modifier.fillMaxWidth().height(34.dp).testTag("edit_plan_btn_${plan.id}")
                  ) {
                    Icon(Icons.Default.Edit, contentDescription = null, tint = DarkNavyBg, modifier = Modifier.size(14.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Edit Plan Specifications", color = DarkNavyBg, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                  }
                }
              }
            }
          }
        }

        // --- 2. SUBSCRIBERS & MEMBERSHIPS ---
        2 -> {
          Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically
            ) {
              Text("Subscribers (${memberships.size})", fontWeight = FontWeight.Bold, fontSize = 14.sp, color = PrimaryTeal)
              Button(
                onClick = { showPromoDialog = true },
                colors = ButtonDefaults.buttonColors(containerColor = PrimaryTeal),
                modifier = Modifier.height(34.dp).testTag("grant_promo_btn")
              ) {
                Icon(Icons.Default.Add, contentDescription = null, tint = DarkNavyBg, modifier = Modifier.size(14.dp))
                Spacer(modifier = Modifier.width(4.dp))
                Text("Grant Promotional Plan", color = DarkNavyBg, fontSize = 11.sp, fontWeight = FontWeight.Bold)
              }
            }

            if (memberships.isEmpty()) {
              Text("No customer memberships found.", fontSize = 12.sp, color = TextSecondary)
            } else {
              memberships.forEach { mem ->
                Card(
                  shape = RoundedCornerShape(10.dp),
                  colors = CardDefaults.cardColors(containerColor = DarkNavySecondary),
                  border = androidx.compose.foundation.BorderStroke(1.dp, CardBorder),
                  modifier = Modifier.fillMaxWidth().testTag("subscriber_row_${mem.id}")
                ) {
                  Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(
                      modifier = Modifier.fillMaxWidth(),
                      horizontalArrangement = Arrangement.SpaceBetween,
                      verticalAlignment = Alignment.CenterVertically
                    ) {
                      Text(mem.planName, fontWeight = FontWeight.Bold, fontSize = 13.sp, color = TextPrimary)
                      Surface(
                        color = if (mem.status == "ACTIVE") PrimaryTeal.copy(alpha = 0.2f) else Color.White.copy(alpha = 0.1f),
                        shape = RoundedCornerShape(4.dp)
                      ) {
                        Text(
                          mem.status,
                          fontSize = 10.sp,
                          fontWeight = FontWeight.Bold,
                          color = if (mem.status == "ACTIVE") PrimaryTeal else TextMuted,
                          modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                      }
                    }

                    Text("User ID: ${mem.userId} • Ref: ${mem.id}", fontSize = 11.sp, color = TextSecondary)
                    Text("Valid: ${mem.startDate} to ${mem.expiryDate}", fontSize = 11.sp, color = TextSecondary)
                    Text("Payment: ₹${mem.amountPaidInr} via ${mem.paymentMethod}", fontSize = 11.sp, color = TextSecondary)
                    Text("Credits: ${mem.tripCreditsAllocated} • Lifetime Access: ${if (mem.hasLifetimeLibraryEntitlement) "YES" else "NO"}", fontSize = 11.sp, color = PrimaryTeal)

                    if (mem.status == "ACTIVE") {
                      Spacer(modifier = Modifier.height(4.dp))
                      OutlinedButton(
                        onClick = {
                          if (!isSubmittingAction) {
                            isSubmittingAction = true
                            scope.launch {
                              val res = RoamingRepository.cancelMembershipWithBackend(mem.userId, "Admin manual cancellation")
                              if (res.isSuccess) {
                                RoamingRepository.fetchAdminMembershipStatsFromBackend()
                              }
                              isSubmittingAction = false
                              res.onSuccess {
                                Toast.makeText(context, "Membership for ${mem.userId} cancelled", Toast.LENGTH_SHORT).show()
                              }.onFailure { err ->
                                Toast.makeText(context, err.message ?: "Unable to cancel membership.", Toast.LENGTH_LONG).show()
                              }
                            }
                          }
                        },
                        enabled = !isSubmittingAction,
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = Color(0xFFFF5252)),
                        border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFFFF5252).copy(alpha = 0.5f)),
                        modifier = Modifier.height(30.dp)
                      ) {
                        Text("Cancel Membership", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                      }
                    }
                  }
                }
              }
            }
          }
        }

        // --- 3. TRIP CREDIT ADJUSTMENTS ---
        3 -> {
          Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("Trip Credit Wallet Adjustments", fontWeight = FontWeight.Bold, fontSize = 14.sp, color = PrimaryTeal)
            Text("Manually grant or deduct planning credits with mandatory audit trail.", fontSize = 11.sp, color = TextSecondary)

            OutlinedTextField(
              value = creditUserId,
              onValueChange = { creditUserId = it },
              label = { Text("Customer User ID") },
              singleLine = true,
              modifier = Modifier.fillMaxWidth().testTag("credit_user_input")
            )

            val currentWallet = remember(creditUserId, walletTick) {
              RoamingRepository.getTripCreditWallet(creditUserId)
            }
            Card(
              shape = RoundedCornerShape(8.dp),
              colors = CardDefaults.cardColors(containerColor = DarkNavySecondary),
              border = androidx.compose.foundation.BorderStroke(1.dp, PrimaryTeal.copy(alpha = 0.3f)),
              modifier = Modifier.fillMaxWidth()
            ) {
              Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text("Wallet Balance for $creditUserId", fontWeight = FontWeight.Bold, fontSize = 12.sp, color = TextPrimary)
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                  Text("Total Granted: ${currentWallet.totalCreditsGranted}", fontSize = 11.sp, color = TextSecondary)
                  Text("Total Used: ${currentWallet.usedCredits}", fontSize = 11.sp, color = TextSecondary)
                  Text("Available: ${currentWallet.availableCredits}", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = PrimaryTeal)
                }
              }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
              Button(
                onClick = { isDeductMode = false },
                colors = ButtonDefaults.buttonColors(containerColor = if (!isDeductMode) PrimaryTeal else Color.White.copy(alpha = 0.1f)),
                modifier = Modifier.weight(1f).height(36.dp)
              ) {
                Text("Grant (+)", color = if (!isDeductMode) DarkNavyBg else TextPrimary, fontWeight = FontWeight.Bold, fontSize = 12.sp)
              }
              Button(
                onClick = { isDeductMode = true },
                colors = ButtonDefaults.buttonColors(containerColor = if (isDeductMode) Color(0xFFFF5252) else Color.White.copy(alpha = 0.1f)),
                modifier = Modifier.weight(1f).height(36.dp)
              ) {
                Text("Deduct (-)", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 12.sp)
              }
            }

            OutlinedTextField(
              value = creditDeltaStr,
              onValueChange = { creditDeltaStr = it },
              label = { Text("Credits Count") },
              singleLine = true,
              modifier = Modifier.fillMaxWidth().testTag("credit_count_input")
            )

            OutlinedTextField(
              value = creditReason,
              onValueChange = { creditReason = it },
              label = { Text("Mandatory Audit Reason") },
              placeholder = { Text("e.g. Compensation for flight delay, promo campaign") },
              singleLine = true,
              modifier = Modifier.fillMaxWidth().testTag("credit_reason_input")
            )

            Button(
              onClick = {
                if (isSubmittingAction) return@Button
                val count = creditDeltaStr.toIntOrNull() ?: 0
                if (count <= 0) {
                  Toast.makeText(context, "Enter a valid positive number of credits", Toast.LENGTH_SHORT).show()
                  return@Button
                }
                if (creditReason.isBlank()) {
                  Toast.makeText(context, "Audit reason is required for credit adjustments", Toast.LENGTH_SHORT).show()
                  return@Button
                }

                val delta = if (isDeductMode) -count else count
                isSubmittingAction = true
                scope.launch {
                  val res = RoamingRepository.adjustTripCreditsWithBackend(
                    userId = creditUserId.trim(),
                    adjustment = delta,
                    reason = creditReason.trim()
                  )
                  isSubmittingAction = false
                  res.onSuccess {
                    walletTick++
                    Toast.makeText(context, "Successfully adjusted credits ($delta) for ${creditUserId.trim()}", Toast.LENGTH_SHORT).show()
                    creditReason = ""
                  }.onFailure { err ->
                    Toast.makeText(context, err.message ?: "Unable to adjust trip credits.", Toast.LENGTH_LONG).show()
                  }
                }
              },
              enabled = !isSubmittingAction,
              colors = ButtonDefaults.buttonColors(containerColor = if (isDeductMode) Color(0xFFFF5252) else PrimaryTeal),
              modifier = Modifier.fillMaxWidth().height(44.dp).testTag("execute_credit_adjustment_btn")
            ) {
              Text(
                if (isDeductMode) "Deduct $creditDeltaStr Credits" else "Grant $creditDeltaStr Credits",
                color = if (isDeductMode) Color.White else DarkNavyBg,
                fontWeight = FontWeight.Bold,
                fontSize = 13.sp
              )
            }
          }
        }

        // --- 4. MEMBERSHIP AUDIT TRAIL ---
        4 -> {
          Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Governance & Security Audit Logs (${auditLogs.size})", fontWeight = FontWeight.Bold, fontSize = 14.sp, color = PrimaryTeal)
            Text("Immutable audit trail of all plan updates, credit adjustments, and cancellations.", fontSize = 11.sp, color = TextSecondary)

            if (auditLogs.isEmpty()) {
              Text("No audit log records yet.", fontSize = 12.sp, color = TextMuted)
            } else {
              auditLogs.forEach { log ->
                Card(
                  shape = RoundedCornerShape(8.dp),
                  colors = CardDefaults.cardColors(containerColor = DarkNavySecondary),
                  border = androidx.compose.foundation.BorderStroke(1.dp, CardBorder),
                  modifier = Modifier.fillMaxWidth().testTag("monetize_audit_${log.logId}")
                ) {
                  Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                      Text(log.action, fontWeight = FontWeight.Bold, fontSize = 12.sp, color = PrimaryTeal)
                      Text(log.timestamp, fontSize = 10.sp, color = TextMuted)
                    }
                    Text(log.details, fontSize = 11.sp, color = TextSecondary)
                    Text("Actor: ${log.actorId} (${log.actorRole})", fontSize = 10.sp, color = TextMuted)
                  }
                }
              }
            }
          }
        }
      }
    }
  }

  // --- EDIT PLAN DIALOG ---
  if (editingPlan != null) {
    val plan = editingPlan!!
    AlertDialog(
      onDismissRequest = { editingPlan = null },
      title = { Text("Edit ${plan.name}", fontWeight = FontWeight.Bold, color = TextPrimary) },
      text = {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
          OutlinedTextField(
            value = editPrice,
            onValueChange = { editPrice = it },
            label = { Text("Price (INR)") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth().testTag("edit_plan_price_input")
          )
          OutlinedTextField(
            value = editDuration,
            onValueChange = { editDuration = it },
            label = { Text("Duration (Months)") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
          )
          OutlinedTextField(
            value = editCredits,
            onValueChange = { editCredits = it },
            label = { Text("Complimentary Trip Credits") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth().testTag("edit_plan_credits_input")
          )

          Row(verticalAlignment = Alignment.CenterVertically) {
            Checkbox(checked = editFullLib, onCheckedChange = { editFullLib = it })
            Text("Full Itinerary Library Access", fontSize = 12.sp, color = TextPrimary)
          }

          Row(verticalAlignment = Alignment.CenterVertically) {
            Checkbox(checked = editLifetime, onCheckedChange = { editLifetime = it })
            Text("Permanent Lifetime Library Entitlement", fontSize = 12.sp, color = TextPrimary)
          }

          Row(verticalAlignment = Alignment.CenterVertically) {
            Checkbox(checked = editPrioritySupport, onCheckedChange = { editPrioritySupport = it })
            Text("Priority Consultant Support", fontSize = 12.sp, color = TextPrimary)
          }
        }
      },
      confirmButton = {
        Button(
          onClick = {
            val price = editPrice.toIntOrNull() ?: plan.priceInr
            val duration = editDuration.toIntOrNull() ?: plan.durationMonths
            val credits = editCredits.toIntOrNull() ?: plan.tripCredits

            if (RoamingRepository.activeEnvironment == AppEnvironment.DEMO) {
              RoamingRepository.updateMembershipPlan(
                planId = plan.id,
                priceInr = price,
                durationMonths = duration,
                tripCredits = credits,
                hasFullLibrary = editFullLib,
                hasLifetime = editLifetime,
                prioritySupport = editPrioritySupport,
                actorRole = actorRole
              )
              Toast.makeText(context, "Demo simulation: ${plan.name} updated in session.", Toast.LENGTH_SHORT).show()
              editingPlan = null
            } else {
              scope.launch {
                RoamingRepository.updateMembershipPlanWithBackend(
                  planId = plan.id,
                  title = plan.name,
                  priceInr = price,
                  durationDays = (duration * 30).coerceAtLeast(30),
                  credits = credits,
                  description = plan.description
                ).onSuccess {
                  RoamingRepository.updateMembershipPlan(
                    planId = plan.id,
                    priceInr = price,
                    durationMonths = duration,
                    tripCredits = credits,
                    hasFullLibrary = editFullLib,
                    hasLifetime = editLifetime,
                    prioritySupport = editPrioritySupport,
                    actorRole = actorRole
                  )
                  Toast.makeText(context, "${plan.name} updated on backend", Toast.LENGTH_SHORT).show()
                  editingPlan = null
                }.onFailure { err ->
                  Toast.makeText(context, err.message ?: "Failed to update ${plan.name} on backend.", Toast.LENGTH_LONG).show()
                }
              }
            }
          },
          colors = ButtonDefaults.buttonColors(containerColor = PrimaryTeal),
          modifier = Modifier.testTag("save_plan_edit_btn")
        ) {
          Text("Save Changes", color = DarkNavyBg, fontWeight = FontWeight.Bold)
        }
      },
      dismissButton = {
        TextButton(onClick = { editingPlan = null }) {
          Text("Cancel", color = TextSecondary)
        }
      },
      containerColor = DarkNavyCard
    )
  }

  // --- GRANT PROMOTIONAL MEMBERSHIP DIALOG ---
  if (showPromoDialog) {
    AlertDialog(
      onDismissRequest = { showPromoDialog = false },
      title = { Text("Grant Promotional Membership", fontWeight = FontWeight.Bold, color = TextPrimary) },
      text = {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
          OutlinedTextField(
            value = promoUserId,
            onValueChange = { promoUserId = it },
            label = { Text("Customer User ID") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth().testTag("promo_user_input")
          )

          Text("Select Plan:", fontSize = 12.sp, color = TextSecondary)
          plans.forEach { p ->
            Row(
              verticalAlignment = Alignment.CenterVertically,
              modifier = Modifier.fillMaxWidth().clickable { promoPlanId = p.id }
            ) {
              RadioButton(selected = promoPlanId == p.id, onClick = { promoPlanId = p.id })
              Text("${p.name} (₹${p.priceInr})", fontSize = 12.sp, color = TextPrimary)
            }
          }

          OutlinedTextField(
            value = promoReason,
            onValueChange = { promoReason = it },
            label = { Text("Audit Reason") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth().testTag("promo_reason_input")
          )
        }
      },
      confirmButton = {
        Button(
          onClick = {
            if (isSubmittingAction) return@Button
            isSubmittingAction = true
            scope.launch {
              val res = RoamingRepository.grantPromotionalMembershipWithBackend(
                userId = promoUserId.trim(),
                planId = promoPlanId,
                reason = promoReason.trim().ifBlank { "Promotional grant" }
              )
              if (res.isSuccess) {
                RoamingRepository.fetchAdminMembershipStatsFromBackend()
              }
              isSubmittingAction = false
              res.onSuccess {
                Toast.makeText(context, "Granted promotional membership to ${promoUserId.trim()}", Toast.LENGTH_SHORT).show()
                showPromoDialog = false
              }.onFailure { err ->
                Toast.makeText(context, err.message ?: "Unable to grant promotional membership.", Toast.LENGTH_LONG).show()
              }
            }
          },
          enabled = !isSubmittingAction,
          colors = ButtonDefaults.buttonColors(containerColor = PrimaryTeal),
          modifier = Modifier.testTag("confirm_promo_btn")
        ) {
          Text(if (isSubmittingAction) "Granting..." else "Grant Membership", color = DarkNavyBg, fontWeight = FontWeight.Bold)
        }
      },
      dismissButton = {
        TextButton(onClick = { showPromoDialog = false }) {
          Text("Cancel", color = TextSecondary)
        }
      },
      containerColor = DarkNavyCard
    )
  }
}
