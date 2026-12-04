package com.example.ui.screens

import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.RadioButtonUnchecked
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.*
import com.example.ui.theme.*
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/**
 * Blueprint Screen #10 — Trip Expense Tracker & Split Calculator.
 * Persists all expenses and per-traveller settlement splits to `/api/v1/expenses`.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TripExpensesScreen(
  onBack: () -> Unit,
  initialTripId: String = "general"
) {
  BackHandler { onBack() }
  val context = LocalContext.current
  val scope = rememberCoroutineScope()

  val categories = listOf("All", "Transport", "Stay", "Food", "Activities", "Shopping", "Other")
  var selectedCategory by remember { mutableStateOf("All") }
  var expenses by remember { mutableStateOf<List<BackendTripExpenseDto>>(emptyList()) }
  var summary by remember { mutableStateOf(BackendExpenseSummaryDto()) }
  var isLoading by remember { mutableStateOf(true) }
  var errorMsg by remember { mutableStateOf<String?>(null) }
  var showAddDialog by remember { mutableStateOf(false) }

  suspend fun reloadExpenses() {
    isLoading = true
    errorMsg = null
    val res = RoamingRepository.fetchTripExpensesFromBackend(
      tripId = if (initialTripId == "general") null else initialTripId,
      category = if (selectedCategory == "All") null else selectedCategory
    )
    res.onSuccess { resp ->
      expenses = resp.expenses
      summary = resp.summary
    }.onFailure { err ->
      errorMsg = err.message ?: "Unable to load trip expenses."
    }
    isLoading = false
  }

  LaunchedEffect(selectedCategory) {
    reloadExpenses()
  }

  Scaffold(
    containerColor = RoamingNavy,
    topBar = {
      TopAppBar(
        title = {
          Column {
            Text("Trip Expenses & Splits", color = TextLight, fontWeight = FontWeight.Bold, fontSize = 18.sp)
            Text("Track spend & settle shares", color = TextMuted, fontSize = 11.sp)
          }
        },
        navigationIcon = {
          IconButton(onClick = onBack, modifier = Modifier.testTag("expenses_back_button")) {
            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = TextLight)
          }
        },
        actions = {
          IconButton(
            onClick = { scope.launch { reloadExpenses() } },
            modifier = Modifier.testTag("expenses_refresh_button")
          ) {
            Icon(Icons.Default.Refresh, contentDescription = "Refresh Expenses", tint = VerifiedTeal)
          }
        },
        colors = TopAppBarDefaults.topAppBarColors(containerColor = RoamingCardSurface)
      )
    },
    floatingActionButton = {
      ExtendedFloatingActionButton(
        onClick = { showAddDialog = true },
        containerColor = RoamingOrange,
        contentColor = Color.White,
        icon = { Icon(Icons.Default.Add, contentDescription = "Add Expense") },
        text = { Text("Add Expense", fontWeight = FontWeight.Bold) },
        modifier = Modifier.testTag("add_trip_expense_fab")
      )
    }
  ) { padding ->
    LazyColumn(
      modifier = Modifier
        .fillMaxSize()
        .padding(padding)
        .padding(horizontal = 16.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp),
      contentPadding = PaddingValues(top = 12.dp, bottom = 92.dp)
    ) {
      // KPI Summary Card
      item {
        Card(
          shape = RoundedCornerShape(16.dp),
          colors = CardDefaults.cardColors(containerColor = RoamingCard),
          border = BorderStroke(1.dp, RoamingBorder),
          modifier = Modifier.fillMaxWidth().testTag("expenses_summary_card")
        ) {
          Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
              Icon(Icons.Default.AccountBalanceWallet, contentDescription = null, tint = RoamingOrange)
              Text("Trip Spend Summary", color = TextLight, fontWeight = FontWeight.Bold, fontSize = 15.sp)
            }
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
              ExpenseStatPill("Total Spend", "₹${summary.total_spend_inr.roundToInt()}", RoamingOrange, Modifier.weight(1f))
              ExpenseStatPill("Settled", "₹${summary.settled_amount_inr.roundToInt()}", StatusGreen, Modifier.weight(1f))
              ExpenseStatPill("Pending", "₹${summary.pending_amount_inr.roundToInt()}", AccentGold, Modifier.weight(1f))
            }
          }
        }
      }

      // Category filter chips
      item {
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          items(categories) { cat ->
            FilterChip(
              selected = selectedCategory == cat,
              onClick = { selectedCategory = cat },
              label = { Text(cat, fontSize = 12.sp) },
              colors = FilterChipDefaults.filterChipColors(
                selectedContainerColor = RoamingOrange,
                selectedLabelColor = Color.White,
                containerColor = RoamingCard,
                labelColor = TextMuted
              ),
              modifier = Modifier.testTag("expense_cat_${cat.lowercase()}")
            )
          }
        }
      }

      if (errorMsg != null) {
        item {
          Card(
            colors = CardDefaults.cardColors(containerColor = StatusRed.copy(alpha = 0.14f)),
            border = BorderStroke(1.dp, StatusRed.copy(alpha = 0.4f)),
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier.fillMaxWidth()
          ) {
            Text(errorMsg ?: "", color = TextLight, fontSize = 12.sp, modifier = Modifier.padding(12.dp))
          }
        }
      }

      if (isLoading) {
        item {
          Box(modifier = Modifier.fillMaxWidth().padding(32.dp), contentAlignment = Alignment.Center) {
            CircularProgressIndicator(color = RoamingOrange)
          }
        }
      } else if (expenses.isEmpty()) {
        item {
          Card(
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = RoamingCard),
            border = BorderStroke(1.dp, RoamingBorder),
            modifier = Modifier.fillMaxWidth().testTag("expenses_empty_state")
          ) {
            Column(
              modifier = Modifier.fillMaxWidth().padding(24.dp),
              horizontalAlignment = Alignment.CenterHorizontally,
              verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
              Text("No trip expenses logged yet", color = TextLight, fontWeight = FontWeight.Bold, fontSize = 15.sp)
              Text(
                "Tap 'Add Expense' to record food, transport, stays, or activities and automatically split costs among your travel group.",
                color = TextMuted,
                fontSize = 12.sp
              )
            }
          }
        }
      } else {
        items(expenses, key = { it.id }) { exp ->
          Card(
            shape = RoundedCornerShape(14.dp),
            colors = CardDefaults.cardColors(containerColor = RoamingCard),
            border = BorderStroke(1.dp, RoamingBorder),
            modifier = Modifier.fillMaxWidth().testTag("expense_card_${exp.id}")
          ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
              Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                  Text(exp.title, color = TextLight, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                  Text(
                    "${exp.category} • Paid by ${exp.paid_by} • ${exp.expense_date.ifBlank { "Today" }}",
                    color = TextMuted,
                    fontSize = 11.sp
                  )
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                  Text("₹${exp.amount_inr.roundToInt()}", color = RoamingOrange, fontWeight = FontWeight.ExtraBold, fontSize = 16.sp)
                  IconButton(
                    onClick = {
                      scope.launch {
                        RoamingRepository.deleteTripExpenseWithBackend(exp.id)
                          .onSuccess {
                            Toast.makeText(context, "Expense deleted", Toast.LENGTH_SHORT).show()
                            reloadExpenses()
                          }
                          .onFailure { Toast.makeText(context, it.message ?: "Delete failed", Toast.LENGTH_SHORT).show() }
                      }
                    },
                    modifier = Modifier.testTag("delete_expense_${exp.id}")
                  ) {
                    Icon(Icons.Default.Delete, contentDescription = "Delete Expense", tint = StatusRed)
                  }
                }
              }

              if (exp.splits.isNotEmpty()) {
                HorizontalDivider(color = RoamingBorder)
                Text("Split Breakdown (${exp.split_type}):", color = VerifiedTeal, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                exp.splits.forEach { split ->
                  Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                  ) {
                    Text(
                      "${split.participant_name}: ₹${split.share_amount_inr.roundToInt()}",
                      color = TextLight,
                      fontSize = 12.sp
                    )
                    TextButton(
                      onClick = {
                        scope.launch {
                          RoamingRepository.settleTripExpenseSplitWithBackend(
                            expenseId = exp.id,
                            splitId = split.id,
                            isSettled = !split.is_settled
                          ).onSuccess { reloadExpenses() }
                            .onFailure { Toast.makeText(context, it.message ?: "Update failed", Toast.LENGTH_SHORT).show() }
                        }
                      },
                      modifier = Modifier.testTag("toggle_split_${split.id}")
                    ) {
                      Icon(
                        if (split.is_settled) Icons.Default.CheckCircle else Icons.Default.RadioButtonUnchecked,
                        contentDescription = if (split.is_settled) "Settled" else "Mark Settled",
                        tint = if (split.is_settled) StatusGreen else AccentGold,
                        modifier = Modifier.size(16.dp)
                      )
                      Spacer(Modifier.width(4.dp))
                      Text(
                        if (split.is_settled) "Settled" else "Mark Settled",
                        color = if (split.is_settled) StatusGreen else AccentGold,
                        fontSize = 11.sp
                      )
                    }
                  }
                }
              }
            }
          }
        }
      }
    }
  }

  if (showAddDialog) {
    AddTripExpenseDialog(
      tripId = initialTripId,
      defaultPayer = (RoamingRepository.currentSessionUser?.displayName ?: "Me").ifBlank { "Me" },
      onDismiss = { showAddDialog = false },
      onSubmit = { req ->
        scope.launch {
          RoamingRepository.createTripExpenseWithBackend(req)
            .onSuccess {
              showAddDialog = false
              Toast.makeText(context, "Expense saved", Toast.LENGTH_SHORT).show()
              reloadExpenses()
            }
            .onFailure { Toast.makeText(context, it.message ?: "Failed to save expense", Toast.LENGTH_LONG).show() }
        }
      }
    )
  }
}

@Composable
private fun ExpenseStatPill(label: String, value: String, accent: Color, modifier: Modifier = Modifier) {
  Surface(
    shape = RoundedCornerShape(10.dp),
    color = RoamingCardSurface,
    border = BorderStroke(1.dp, RoamingBorder),
    modifier = modifier
  ) {
    Column(modifier = Modifier.padding(10.dp)) {
      Text(label, color = TextMuted, fontSize = 10.sp)
      Spacer(Modifier.height(2.dp))
      Text(value, color = accent, fontWeight = FontWeight.Bold, fontSize = 14.sp)
    }
  }
}

@Composable
private fun AddTripExpenseDialog(
  tripId: String,
  defaultPayer: String,
  onDismiss: () -> Unit,
  onSubmit: (BackendTripExpenseCreateRequest) -> Unit
) {
  var title by remember { mutableStateOf("") }
  var amountText by remember { mutableStateOf("") }
  var category by remember { mutableStateOf("Food") }
  var paidBy by remember { mutableStateOf(defaultPayer) }
  var participantsCsv by remember { mutableStateOf("$defaultPayer, Friend 1") }
  var notes by remember { mutableStateOf("") }

  val categoryOptions = listOf("Transport", "Stay", "Food", "Activities", "Shopping", "Other")

  AlertDialog(
    onDismissRequest = onDismiss,
    containerColor = RoamingCard,
    title = { Text("Add Trip Expense", color = TextLight, fontWeight = FontWeight.Bold) },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedTextField(
          value = title,
          onValueChange = { title = it },
          label = { Text("Title (e.g., Seafood Dinner)") },
          singleLine = true,
          modifier = Modifier.fillMaxWidth().testTag("expense_title_input")
        )
        OutlinedTextField(
          value = amountText,
          onValueChange = { amountText = it.filter { ch -> ch.isDigit() || ch == '.' } },
          label = { Text("Amount (INR)") },
          keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
          singleLine = true,
          modifier = Modifier.fillMaxWidth().testTag("expense_amount_input")
        )
        OutlinedTextField(
          value = paidBy,
          onValueChange = { paidBy = it },
          label = { Text("Paid By") },
          singleLine = true,
          modifier = Modifier.fillMaxWidth()
        )
        OutlinedTextField(
          value = participantsCsv,
          onValueChange = { participantsCsv = it },
          label = { Text("Split Equally Among (comma-separated)") },
          singleLine = true,
          modifier = Modifier.fillMaxWidth().testTag("expense_participants_input")
        )
        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
          items(categoryOptions) { cat ->
            FilterChip(
              selected = category == cat,
              onClick = { category = cat },
              label = { Text(cat, fontSize = 11.sp) }
            )
          }
        }
        OutlinedTextField(
          value = notes,
          onValueChange = { notes = it },
          label = { Text("Notes (optional)") },
          singleLine = true,
          modifier = Modifier.fillMaxWidth()
        )
      }
    },
    confirmButton = {
      Button(
        onClick = {
          val amt = amountText.toDoubleOrNull() ?: 0.0
          if (title.isNotBlank() && amt > 0.0 && paidBy.isNotBlank()) {
            val names = participantsCsv.split(",").map { it.trim() }.filter { it.isNotBlank() }
              .ifEmpty { listOf(paidBy.trim()) }
            onSubmit(
              BackendTripExpenseCreateRequest(
                trip_id = tripId,
                title = title.trim(),
                category = category,
                amount_inr = amt,
                paid_by = paidBy.trim(),
                split_type = "EQUAL",
                notes = notes.trim(),
                participants = names.map { BackendExpenseSplitInput(participant_name = it) }
              )
            )
          }
        },
        colors = ButtonDefaults.buttonColors(containerColor = RoamingOrange),
        modifier = Modifier.testTag("submit_trip_expense_button")
      ) {
        Text("Save & Split", color = Color.White, fontWeight = FontWeight.Bold)
      }
    },
    dismissButton = {
      TextButton(onClick = onDismiss) { Text("Cancel", color = TextMuted) }
    }
  )
}
