package com.example.ui.screens

import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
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
fun CustomTripRequestScreen(
  onBack: () -> Unit,
  initialDestination: String = ""
) {
  var destination by remember { mutableStateOf(initialDestination) }
  var durationDays by remember { mutableIntStateOf(3) }
  var adultsCount by remember { mutableIntStateOf(2) }
  var childrenCount by remember { mutableIntStateOf(0) }
  var startingCity by remember { mutableStateOf("Pune") }
  var budgetInr by remember { mutableStateOf("6000") }
  var accommodationType by remember { mutableStateOf("Resort") }
  var transportRequired by remember { mutableStateOf("Private AC Cab") }
  var notes by remember { mutableStateOf("") }
  var contactPhone by remember { mutableStateOf("") }
  var isSubmitted by remember { mutableStateOf(false) }
  var generatedRef by remember { mutableStateOf("") }
  var activeConversation by remember { mutableStateOf<SupportConversation?>(null) }
  var showChatModal by remember { mutableStateOf(false) }
  var isSubmittingRequest by remember { mutableStateOf(false) }
  val coroutineScope = rememberCoroutineScope()
  val context = LocalContext.current

  val currentUserId = RoamingRepository.currentSessionUser?.userId ?: "user_akash"
  val creditTxns by RoamingRepository.tripCreditTransactionsFlow.collectAsState()
  val wallet = remember(creditTxns.size, currentUserId) { RoamingRepository.getTripCreditWallet(currentUserId) }

  var applyCredit by remember(wallet.availableCredits) { mutableStateOf(wallet.availableCredits > 0) }
  var creditDeducted by remember { mutableStateOf(false) }
  var showCreditConfirmDialog by remember { mutableStateOf(false) }

  BackHandler(enabled = showChatModal || showCreditConfirmDialog) {
    if (showChatModal) showChatModal = false else showCreditConfirmDialog = false
  }

  val primaryTeal = VibrantTeal
  val cardBg = DarkNavyCard
  val borderCol = CardBorder

  Scaffold(
    topBar = {
      TopAppBar(
        title = {
          Column {
            Text("Customize My Trip", fontWeight = FontWeight.Bold, fontSize = 18.sp, color = TextPrimary)
            Text(
              "Tell us your preferences & budget for a tailored proposal",
              fontSize = 12.sp,
              color = TextSecondary
            )
          }
        },
        navigationIcon = {
          IconButton(onClick = onBack, modifier = Modifier.testTag("custom_trip_back_button")) {
            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = TextPrimary)
          }
        },
        colors = TopAppBarDefaults.topAppBarColors(containerColor = DarkNavyBg)
      )
    }
  ) { padding ->
    if (isSubmitted) {
      Box(
        modifier = Modifier
          .fillMaxSize()
          .padding(padding)
          .background(DarkNavyBg)
          .padding(24.dp),
        contentAlignment = Alignment.Center
      ) {
        Card(
          shape = RoundedCornerShape(20.dp),
          colors = CardDefaults.cardColors(containerColor = cardBg),
          modifier = Modifier.fillMaxWidth().border(1.dp, borderCol, RoundedCornerShape(20.dp))
        ) {
          Column(
            modifier = Modifier.padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp)
          ) {
            Icon(
              Icons.Default.CheckCircle,
              contentDescription = "Success",
              tint = if (creditDeducted) PrimaryTeal else ElectricOrange,
              modifier = Modifier.size(64.dp)
            )
            Text(
              "Custom Package Request Sent!",
              fontWeight = FontWeight.Bold,
              fontSize = 18.sp,
              color = TextPrimary
            )
            Text(
              "Request Reference: $generatedRef\n\n${if (creditDeducted) "✨ 1 Trip Credit Redeemed: A Dedicated Senior Travel Specialist has been assigned to personally design and price your custom package.\n\n" else ""}Our RoamingIQ Travel Specialists are reviewing your requirements and will generate an itemized package proposal for you inside your chat.",
              fontSize = 14.sp,
              color = TextSecondary,
              lineHeight = 20.sp
            )

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
              Button(
                onClick = { showChatModal = true },
                colors = ButtonDefaults.buttonColors(containerColor = ElectricOrange),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.weight(1f).height(48.dp)
              ) {
                Icon(Icons.Default.Chat, contentDescription = null, tint = Color.White, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(4.dp))
                Text("Open Proposal Chat", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 12.sp)
              }

              OutlinedButton(
                onClick = onBack,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.weight(1f).height(48.dp)
              ) {
                Text("Back to Home", fontWeight = FontWeight.Bold, fontSize = 12.sp, color = TextPrimary)
              }
            }
          }
        }
      }
    } else {
      LazyColumn(
        modifier = Modifier
          .fillMaxSize()
          .padding(padding)
          .background(DarkNavyBg),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
      ) {
        item {
          Card(
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = cardBg),
            modifier = Modifier.fillMaxWidth().border(1.dp, borderCol, RoundedCornerShape(16.dp))
          ) {
            Column(
              modifier = Modifier.padding(16.dp),
              verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
              Text(
                "Custom Package Preferences",
                fontWeight = FontWeight.Bold,
                fontSize = 16.sp,
                color = TextPrimary
              )

              OutlinedTextField(
                value = destination,
                onValueChange = { destination = it },
                label = { Text("Destination") },
                placeholder = { Text("(e.g. Dapoli, Goa, Gokarna)") },
                leadingIcon = { Icon(Icons.Default.Place, contentDescription = null, tint = ElectricOrange) },
                modifier = Modifier.fillMaxWidth().testTag("custom_trip_dest_input"),
                singleLine = true
              )

              Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(
                  value = startingCity,
                  onValueChange = { startingCity = it },
                  label = { Text("Starting City") },
                  modifier = Modifier.weight(1f),
                  singleLine = true
                )
                OutlinedTextField(
                  value = "$durationDays Days",
                  onValueChange = { },
                  label = { Text("Duration") },
                  readOnly = true,
                  modifier = Modifier.weight(1f),
                  trailingIcon = {
                    Row {
                      IconButton(onClick = { if (durationDays > 1) durationDays-- }) { Text("-", fontWeight = FontWeight.Bold) }
                      IconButton(onClick = { durationDays++ }) { Text("+", fontWeight = FontWeight.Bold) }
                    }
                  }
                )
              }

              Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Column(modifier = Modifier.weight(1f)) {
                  Text("Adults", color = TextSecondary, fontSize = 12.sp)
                  Row(
                    modifier = Modifier.fillMaxWidth().border(1.dp, CardBorder, RoundedCornerShape(12.dp)).padding(horizontal = 4.dp, vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceEvenly
                  ) {
                    IconButton(onClick = { if (adultsCount > 1) adultsCount-- }, enabled = adultsCount > 1, modifier = Modifier.testTag("custom_trip_adults_minus")) {
                      Icon(Icons.Default.Remove, contentDescription = "Remove adult", tint = if (adultsCount > 1) ElectricOrange else TextMuted)
                    }
                    Text("$adultsCount", color = TextPrimary, fontWeight = FontWeight.Bold, fontSize = 18.sp, modifier = Modifier.testTag("custom_trip_adults_count"))
                    IconButton(onClick = { if (adultsCount < 30) adultsCount++ }, enabled = adultsCount < 30, modifier = Modifier.testTag("custom_trip_adults_plus")) {
                      Icon(Icons.Default.Add, contentDescription = "Add adult", tint = ElectricOrange)
                    }
                  }
                }
                Column(modifier = Modifier.weight(1f)) {
                  Text("Children", color = TextSecondary, fontSize = 12.sp)
                  Row(
                    modifier = Modifier.fillMaxWidth().border(1.dp, CardBorder, RoundedCornerShape(12.dp)).padding(horizontal = 4.dp, vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceEvenly
                  ) {
                    IconButton(onClick = { if (childrenCount > 0) childrenCount-- }, enabled = childrenCount > 0, modifier = Modifier.testTag("custom_trip_children_minus")) {
                      Icon(Icons.Default.Remove, contentDescription = "Remove child", tint = if (childrenCount > 0) ElectricOrange else TextMuted)
                    }
                    Text("$childrenCount", color = TextPrimary, fontWeight = FontWeight.Bold, fontSize = 18.sp, modifier = Modifier.testTag("custom_trip_children_count"))
                    IconButton(onClick = { if (childrenCount < 20) childrenCount++ }, enabled = childrenCount < 20, modifier = Modifier.testTag("custom_trip_children_plus")) {
                      Icon(Icons.Default.Add, contentDescription = "Add child", tint = ElectricOrange)
                    }
                  }
                }
              }
              Text("Total travellers: ${adultsCount + childrenCount}", color = TextSecondary, fontSize = 12.sp)

              Text("Total travellers: ${adultsCount + childrenCount}", color = TextSecondary, fontSize = 12.sp)

              OutlinedTextField(
                value = budgetInr,
                onValueChange = { budgetInr = it },
                label = { Text("Budget (Per Person in ₹)") },
                placeholder = { Text("6000") },
                leadingIcon = { Icon(Icons.Default.CurrencyRupee, contentDescription = null, tint = ElectricOrange) },
                modifier = Modifier.fillMaxWidth().testTag("custom_trip_budget_input"),
                singleLine = true
              )

              OutlinedTextField(
                value = accommodationType,
                onValueChange = { accommodationType = it },
                label = { Text("Preferred Accommodation Type") },
                placeholder = { Text("Resort, Villa, Homestay, Hotel, Hostel") },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true
              )

              OutlinedTextField(
                value = transportRequired,
                onValueChange = { transportRequired = it },
                label = { Text("Transport Requirement") },
                placeholder = { Text("Private AC Cab, Volvo Bus, Self Arranged") },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true
              )

              OutlinedTextField(
                value = notes,
                onValueChange = { notes = it },
                label = { Text("Additional Preferences & Activities") },
                placeholder = { Text("(e.g. Water sports, beach bonfire, authentic thali)") },
                modifier = Modifier.fillMaxWidth().testTag("custom_trip_preferences_input"),
                minLines = 3
              )

              OutlinedTextField(
                value = contactPhone,
                onValueChange = { contactPhone = it },
                label = { Text("Contact Phone / WhatsApp") },
                placeholder = { Text("+91 9876543210") },
                modifier = Modifier.fillMaxWidth().testTag("custom_trip_phone_input"),
                singleLine = true
              )

              // Trip Credit Wallet Integration Card
              Card(
                shape = RoundedCornerShape(12.dp),
                colors = CardDefaults.cardColors(
                  containerColor = if (wallet.availableCredits > 0) PrimaryTeal.copy(alpha = 0.12f) else DarkNavySecondary
                ),
                border = androidx.compose.foundation.BorderStroke(
                  1.dp,
                  if (wallet.availableCredits > 0) PrimaryTeal.copy(alpha = 0.5f) else CardBorder
                ),
                modifier = Modifier.fillMaxWidth().testTag("custom_trip_credit_card")
              ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                  Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                  ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                      Icon(Icons.Default.Stars, contentDescription = null, tint = if (wallet.availableCredits > 0) PrimaryTeal else TextMuted, modifier = Modifier.size(20.dp))
                      Text(
                        "Trip-Planning Credits",
                        fontWeight = FontWeight.Bold,
                        fontSize = 14.sp,
                        color = if (wallet.availableCredits > 0) PrimaryTeal else TextPrimary
                      )
                    }
                    Surface(
                      color = if (wallet.availableCredits > 0) PrimaryTeal.copy(alpha = 0.25f) else Color.White.copy(alpha = 0.08f),
                      shape = RoundedCornerShape(8.dp)
                    ) {
                      Text(
                        "${wallet.availableCredits} Available",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        color = if (wallet.availableCredits > 0) PrimaryTeal else TextSecondary,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                      )
                    }
                  }

                  if (wallet.availableCredits > 0) {
                    Row(
                      verticalAlignment = Alignment.CenterVertically,
                      modifier = Modifier.fillMaxWidth()
                    ) {
                      Checkbox(
                        checked = applyCredit,
                        onCheckedChange = { applyCredit = it },
                        colors = CheckboxDefaults.colors(checkedColor = PrimaryTeal)
                      )
                      Spacer(modifier = Modifier.width(6.dp))
                      Column {
                        Text(
                          "Redeem 1 Credit for this Custom Request",
                          fontSize = 13.sp,
                          fontWeight = FontWeight.SemiBold,
                          color = TextPrimary
                        )
                        Text(
                          "Assigns a Dedicated Senior Specialist for full itinerary & pricing curation",
                          fontSize = 11.sp,
                          color = TextSecondary
                        )
                      }
                    }
                  } else {
                    Text(
                      "No trip credits available. Request will be submitted as standard inquiry, or subscribe to Starter/Annual membership to receive complimentary credits.",
                      fontSize = 12.sp,
                      color = TextSecondary
                    )
                  }
                }
              }

              Spacer(modifier = Modifier.height(4.dp))

              Button(
                onClick = {
                  if (destination.isBlank()) {
                    Toast.makeText(context, "Please specify a destination", Toast.LENGTH_SHORT).show()
                    return@Button
                  }
                  if (applyCredit && wallet.availableCredits > 0) {
                    showCreditConfirmDialog = true
                  } else {
                    // Submit directly without credit
                    val reqNum = "CPR-" + (1000..9999).random()
                    creditDeducted = false
                    val req = CustomTripRequest(
                      id = reqNum,
                      requestNumber = reqNum,
                      destination = destination,
                      startDate = "2026-11-28",
                      durationDays = durationDays,
                      travellersCount = adultsCount + childrenCount,
                      adultsCount = adultsCount,
                      childrenCount = childrenCount,
                      startingCity = startingCity,
                      budgetInr = budgetInr.toIntOrNull() ?: 6000,
                      preferredAccommodationType = accommodationType,
                      transportRequired = transportRequired,
                      notes = notes,
                      status = "REQUESTED"
                    )
                    isSubmittingRequest = true
                    coroutineScope.launch {
                      val res = RoamingRepository.submitCustomTripRequestWithBackend(req)
                      isSubmittingRequest = false
                      res.onSuccess { saved ->
                        generatedRef = saved.requestNumber
                        activeConversation = RoamingRepository.supportConversations.find { it.bookingId == saved.requestNumber }
                        isSubmitted = true
                      }.onFailure { err ->
                        Toast.makeText(context, err.message ?: "Failed to submit custom trip request.", Toast.LENGTH_LONG).show()
                      }
                    }
                  }
                },
                enabled = !isSubmittingRequest,
                modifier = Modifier
                  .fillMaxWidth()
                  .height(50.dp)
                  .testTag("submit_custom_trip_button"),
                colors = ButtonDefaults.buttonColors(containerColor = ElectricOrange),
                shape = RoundedCornerShape(12.dp)
              ) {
                if (isSubmittingRequest) {
                  CircularProgressIndicator(modifier = Modifier.size(20.dp), color = Color.White, strokeWidth = 2.dp)
                } else {
                  Text(
                    if (applyCredit && wallet.availableCredits > 0) "Redeem 1 Credit & Submit Request" else "Submit Request & Start Chat",
                    color = Color.White,
                    fontWeight = FontWeight.Bold,
                    fontSize = 15.sp
                  )
                }
              }
            }
          }
        }
      }
    }
  }

  // Credit Deduction Confirmation Dialog
  if (showCreditConfirmDialog) {
    AlertDialog(
      onDismissRequest = { showCreditConfirmDialog = false },
      title = { Text("Confirm Trip Credit Deduction", fontWeight = FontWeight.Bold, color = TextPrimary) },
      text = {
        Text(
          "Do you want to deduct 1 complimentary Trip-Planning Credit for your custom trip to $destination?\n\nAvailable Credits: ${wallet.availableCredits}\nCredits After Deduction: ${wallet.availableCredits - 1}\n\nNote: If this request is cancelled under eligible conditions, your credit will be restored.",
          fontSize = 13.sp,
          color = TextSecondary,
          lineHeight = 18.sp
        )
      },
      confirmButton = {
        Button(
          onClick = {
            showCreditConfirmDialog = false
            val refNum = "CPR-" + (1000..9999).random()
            val deducted = RoamingRepository.useTripCreditForCustomRequest(currentUserId, refNum)
            creditDeducted = deducted

            val req = CustomTripRequest(
              id = refNum,
              requestNumber = refNum,
              destination = destination,
              startDate = "2026-11-28",
              durationDays = durationDays,
              travellersCount = adultsCount + childrenCount,
              adultsCount = adultsCount,
              childrenCount = childrenCount,
              startingCity = startingCity,
              budgetInr = budgetInr.toIntOrNull() ?: 6000,
              preferredAccommodationType = accommodationType,
              transportRequired = transportRequired,
              notes = "$notes (Trip Credit Applied: $deducted)",
              status = "REQUESTED"
            )

            isSubmittingRequest = true
            coroutineScope.launch {
              val res = RoamingRepository.submitCustomTripRequestWithBackend(req)
              isSubmittingRequest = false
              res.onSuccess { saved ->
                generatedRef = saved.requestNumber
                activeConversation = RoamingRepository.supportConversations.find { it.bookingId == saved.requestNumber }
                isSubmitted = true
              }.onFailure { err ->
                if (deducted) {
                  RoamingRepository.refundTripCredit(currentUserId, refNum, "Rollback: server submission failed")
                }
                Toast.makeText(context, err.message ?: "Failed to submit custom trip request.", Toast.LENGTH_LONG).show()
              }
            }
          },
          colors = ButtonDefaults.buttonColors(containerColor = PrimaryTeal)
        ) {
          Text("Confirm Deduction", color = DarkNavyBg, fontWeight = FontWeight.Bold)
        }
      },
      dismissButton = {
        TextButton(onClick = { showCreditConfirmDialog = false }) {
          Text("Cancel", color = TextSecondary)
        }
      },
      containerColor = DarkNavyCard
    )
  }

  if (showChatModal && activeConversation != null) {
    SupportChatDialog(
      conversation = activeConversation!!,
      actorRole = "CUSTOMER",
      onDismiss = { showChatModal = false }
    )
  }
}
