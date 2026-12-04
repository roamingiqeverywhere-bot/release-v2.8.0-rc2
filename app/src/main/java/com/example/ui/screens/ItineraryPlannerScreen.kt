package com.example.ui.screens

import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.*
import com.example.ui.theme.*
import kotlinx.coroutines.launch

private const val MODE_BUILDER = 0
private const val MODE_CHAT = 1
private const val MODE_PLAN = 2
private const val MODE_SAVED = 3

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ItineraryPlannerScreen(
  onBack: () -> Unit,
  initialDestination: String? = null,
  onNavigateToStays: (() -> Unit)? = null,
  onNavigateToBuses: ((BusItem?) -> Unit)? = null,
  onNavigateToStayDetail: ((StayItem?) -> Unit)? = null,
  onNavigateToActivities: (() -> Unit)? = null,
  onNavigateToPackages: (() -> Unit)? = null,
  onNavigateToCustomTrip: (() -> Unit)? = null,
  onNavigateToBookings: (() -> Unit)? = null,
  onNavigateToHome: (() -> Unit)? = null,
  onNavigateToExplore: (() -> Unit)? = null,
  onNavigateToProfile: (() -> Unit)? = null
) {
  val context = LocalContext.current
  val coroutineScope = rememberCoroutineScope()

  var confirmedBookingRecord by remember { mutableStateOf<BookingRecord?>(null) }
  var confirmedAssistedRequestRef by remember { mutableStateOf<String?>(null) }

  // Default to Concept Board #6 Structured Plan Builder
  var currentViewMode by remember { mutableIntStateOf(MODE_BUILDER) }
  var selectedMood by remember { mutableStateOf("Relax") }
  var isGeneratingPlan by remember { mutableStateOf(false) }

  var travelPreferences by remember(initialDestination) {
    mutableStateOf(
      if (!initialDestination.isNullOrBlank()) {
        TravelPreferences(destination = initialDestination.trim())
      } else {
        TravelPreferences()
      }
    )
  }
  var currentPlan by remember { mutableStateOf<TravelPlan?>(null) }
  var selectedDayIndex by remember { mutableIntStateOf(0) }

  val chatMessages = remember {
    mutableStateListOf(
      AiChatMessage(
        messageId = "init_1",
        sender = "ASSISTANT",
        text = "Hello! I'm your RoamingIQ Travel Assistant. Tell me your destination, budget, dates, or travel vibe and I'll craft a verified day-wise itinerary!",
        suggestedPrompts = listOf(
          "3 Days in Goa with beach & nightlife under ₹8,000",
          "Weekend heritage trip to Hampi for 2",
          "Peaceful cliff trek & hostels in Gokarna",
          "Snow peaks & adventure in Manali"
        )
      )
    )
  }
  var chatInputText by remember { mutableStateOf("") }
  var isAiThinking by remember { mutableStateOf(false) }
  var showPreferencesModal by remember { mutableStateOf(false) }

  BackHandler(enabled = showPreferencesModal || currentViewMode != MODE_BUILDER) {
    if (showPreferencesModal) {
      showPreferencesModal = false
    } else {
      currentViewMode = MODE_BUILDER
    }
  }

  val savedPlans by RoamingRepository.savedItinerariesFlow.collectAsState()
  val aiSettings by RoamingRepository.aiSettingsFlow.collectAsState()
  var backendAiMode by remember {
    mutableStateOf(if (aiSettings.isGeminiKeyConfigured) "GEMINI_LIVE" else "OFFLINE_FALLBACK")
  }

  LaunchedEffect(Unit) {
    RoamingRepository.fetchSavedTripsFromBackend()
    val savedRes = RoamingRepository.fetchSavedItinerariesFromBackend()
    savedRes.onSuccess { dtos ->
      dtos.forEach { dto ->
        if (RoamingRepository.savedItineraries.none { it.id == dto.id }) {
          val prefs = TravelPreferences(
            origin = dto.origin,
            destination = dto.destination,
            durationDays = dto.duration_days,
            travellersCount = dto.travellers_count,
            budgetInr = dto.budget_inr
          )
          val plan = AiTravelPlannerEngine.generateItinerary(prefs).copy(
            id = dto.id,
            title = dto.title.ifBlank { "${dto.duration_days}-Day ${dto.destination} Escape" }
          )
          RoamingRepository.saveItinerary(plan)
        }
      }
    }
  }

  Scaffold(
    containerColor = RoamingNavy,
    topBar = {
      AppHeader(
        title = when (currentViewMode) {
          MODE_PLAN -> currentPlan?.title ?: "Your Trip Itinerary"
          MODE_SAVED -> "Saved Travel Plans"
          MODE_CHAT -> "AI Travel Concierge"
          else -> "AI Trip Planner"
        },
        subtitle = when (currentViewMode) {
          MODE_PLAN -> "${currentPlan?.durationDays ?: 3} Days • Est. ₹${currentPlan?.budgetBreakdown?.totalEstimatedCostInr ?: 6500}"
          MODE_SAVED -> "${savedPlans.size} saved itineraries"
          MODE_CHAT -> "Ask about destinations, budgets & day plans"
          else -> "Personalized day-by-day route builder"
        },
        onBack = {
          if (currentViewMode != MODE_BUILDER) currentViewMode = MODE_BUILDER else onBack()
        },
        backTestTag = "itinerary_back_button",
        actions = {
          if (currentViewMode == MODE_CHAT) {
            IconButton(
              onClick = {
                chatMessages.clear()
                chatMessages.add(
                  AiChatMessage(
                    messageId = "init_${System.currentTimeMillis()}",
                    sender = "ASSISTANT",
                    text = "Hello! I'm your RoamingIQ Travel Assistant. Tell me your destination, budget, dates, or travel vibe!",
                    suggestedPrompts = listOf(
                      "3 Days in Goa with beach & nightlife under ₹8,000",
                      "Weekend heritage trip to Hampi for 2",
                      "Peaceful cliff trek & hostels in Gokarna",
                      "Snow peaks & adventure in Manali"
                    )
                  )
                )
                travelPreferences = TravelPreferences()
                currentPlan = null
                chatInputText = ""
                Toast.makeText(context, "Started fresh chat session", Toast.LENGTH_SHORT).show()
              },
              modifier = Modifier
                .size(48.dp)
                .clip(CircleShape)
                .background(RoamingCardSurface)
                .testTag("new_chat_button")
            ) {
              Icon(Icons.Default.Refresh, contentDescription = "New Chat", tint = VerifiedTeal)
            }
          }
          if (currentViewMode == MODE_PLAN) {
            IconButton(
              onClick = {
                val plan = currentPlan
                if (plan != null) {
                  val shareText = buildString {
                    appendLine("✈️ ${plan.title}")
                    appendLine("📍 ${plan.destination} (From ${plan.origin})")
                    appendLine("⏳ ${plan.durationDays} Days | ${plan.travellersCount} Travellers | Est. ₹${plan.budgetBreakdown.totalEstimatedCostInr}")
                    plan.dayPlans.forEach { day ->
                      appendLine("📅 ${day.dateLabel}: ${day.title}")
                      day.activities.forEach { act ->
                        appendLine("  • [${act.timeSlot}] ${act.title} - Est. ₹${act.estimatedCostInr}")
                      }
                    }
                  }
                  val sendIntent = Intent().apply {
                    action = Intent.ACTION_SEND
                    putExtra(Intent.EXTRA_TEXT, shareText)
                    type = "text/plain"
                  }
                  context.startActivity(Intent.createChooser(sendIntent, "Share RoamingIQ Itinerary"))
                }
              },
              modifier = Modifier
                .size(48.dp)
                .clip(CircleShape)
                .background(RoamingCardSurface)
                .testTag("share_itinerary_button")
            ) {
              Icon(Icons.Default.Share, contentDescription = "Share Plan", tint = TextLight)
            }
            IconButton(
              onClick = { showPreferencesModal = true },
              modifier = Modifier
                .size(48.dp)
                .clip(CircleShape)
                .background(RoamingCardSurface)
                .testTag("edit_preferences_button")
            ) {
              Icon(Icons.Default.Tune, contentDescription = "Edit Preferences", tint = RoamingOrange)
            }
          } else {
            IconButton(
              onClick = { currentViewMode = MODE_SAVED },
              modifier = Modifier
                .size(48.dp)
                .clip(CircleShape)
                .background(RoamingCardSurface)
                .testTag("view_saved_plans_button")
            ) {
              Icon(Icons.Default.Bookmark, contentDescription = "Saved Trips", tint = VerifiedTeal)
            }
          }
        }
      )
    },
    bottomBar = {
      RoamingBottomNavigationBar(
        currentTab = RoamingNavTab.PLAN,
        onNavigateToHome = onNavigateToHome ?: onBack,
        onNavigateToExplore = onNavigateToExplore ?: onBack,
        onNavigateToPlan = {},
        onNavigateToTrips = onNavigateToBookings ?: onBack,
        onNavigateToProfile = onNavigateToProfile ?: onBack
      )
    }
  ) { padding ->
    Column(
      modifier = Modifier
        .fillMaxSize()
        .padding(padding)
        .background(RoamingNavy)
    ) {
      if (currentViewMode != MODE_PLAN) {
        val tabIndex = when (currentViewMode) {
          MODE_CHAT -> 1
          MODE_SAVED -> 2
          else -> 0
        }
        Box(modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp)) {
          RoamingSegmentedTabs(
            options = listOf("Plan Builder", "AI Concierge", "Saved"),
            selectedIndex = tabIndex,
            onSelect = { idx ->
              currentViewMode = when (idx) {
                1 -> MODE_CHAT
                2 -> MODE_SAVED
                else -> MODE_BUILDER
              }
            }
          )
        }
      }

      Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
        when (currentViewMode) {
          // --- 0. STRUCTURED PLAN BUILDER FORM (CONCEPT BOARD SCREEN #6) ---
          MODE_BUILDER -> {
            PlanBuilderFormView(
              preferences = travelPreferences,
              selectedMood = selectedMood,
              isGenerating = isGeneratingPlan,
              onPreferencesChange = { travelPreferences = it },
              onMoodSelected = { mood ->
                selectedMood = mood
                travelPreferences = travelPreferences.copy(
                  groupType = when (mood) {
                    "Party" -> "Friends"
                    "Adventure" -> "Solo"
                    else -> "Couple"
                  }
                )
              },
              onGenerate = {
                if (!isGeneratingPlan) {
                  isGeneratingPlan = true
                  coroutineScope.launch {
                    val cleanPrefs = travelPreferences.copy(
                      destination = travelPreferences.destination.trim().ifBlank { "Goa" },
                      origin = travelPreferences.origin.trim().ifBlank { "Pune" },
                      groupType = selectedMood.ifBlank { travelPreferences.groupType }
                    )
                    travelPreferences = cleanPrefs
                    val serverResult = RoamingRepository.generateAiItineraryFromBackend(cleanPrefs)
                    val finalPlan = serverResult.fold(
                      onSuccess = { (aiPlan, _) ->
                        backendAiMode = "GEMINI_LIVE"
                        aiPlan
                      },
                      onFailure = {
                        AiTravelPlannerEngine.generateItinerary(cleanPrefs)
                      }
                    )
                    currentPlan = finalPlan
                    selectedDayIndex = 0
                    isGeneratingPlan = false
                    currentViewMode = MODE_PLAN
                  }
                }
              },
              onOpenConciergeChat = { currentViewMode = MODE_CHAT }
            )
          }

          // --- 1. AI CONCIERGE CHAT ---
          MODE_CHAT -> {
            TravelAssistantChatView(
              chatMessages = chatMessages,
              currentPrefs = travelPreferences,
              isAiThinking = isAiThinking,
              inputText = chatInputText,
              onInputChange = { chatInputText = it },
              aiModeStatus = backendAiMode,
              onSendMessage = { textToSend ->
                if (textToSend.isNotBlank()) {
                  val userMsg = textToSend.trim()
                  chatInputText = ""
                  chatMessages.add(
                    AiChatMessage(
                      messageId = "user_${System.currentTimeMillis()}",
                      sender = "USER",
                      text = userMsg
                    )
                  )
                  isAiThinking = true
                  coroutineScope.launch {
                    val extractedPrefs = AiTravelPlannerEngine.extractPreferences(userMsg, travelPreferences)
                    travelPreferences = extractedPrefs

                    val recentHistory = chatMessages.takeLast(8).map { msg ->
                      (if (msg.sender == "USER") "user" else "assistant") to msg.text
                    }
                    val aiChatRes = RoamingRepository.sendAiChatMessageFromBackend(
                      message = userMsg,
                      destination = extractedPrefs.destination,
                      history = recentHistory
                    )
                    val localReply = AiTravelPlannerEngine.processChatMessage(
                      userMessage = userMsg,
                      currentPrefs = extractedPrefs,
                      history = chatMessages
                    )

                    val finalReply = aiChatRes.getOrNull()?.let { resp ->
                      backendAiMode = if (resp.source == "ai") "GEMINI_LIVE" else "SMART_PLANNER"
                      val replyBody = resp.reply.ifBlank { localReply.text }
                      localReply.copy(
                        text = replyBody,
                        suggestedPrompts = resp.suggested_prompts.ifEmpty { localReply.suggestedPrompts }
                      )
                    } ?: localReply

                    isAiThinking = false
                    chatMessages.add(finalReply)
                    if (finalReply.generatedPlan != null) {
                      currentPlan = finalReply.generatedPlan
                    }
                  }
                }
              },
              onSelectPrompt = { prompt -> chatInputText = prompt },
              onInspectPlan = { plan ->
                currentPlan = plan
                selectedDayIndex = 0
                currentViewMode = MODE_PLAN
              },
              onOpenPreferences = { showPreferencesModal = true },
              onOpenUrl = { url ->
                try {
                  context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
                } catch (e: Exception) {
                  Toast.makeText(context, "Unable to open link", Toast.LENGTH_SHORT).show()
                }
              }
            )
          }

          // --- 2. INTERACTIVE TRAVEL PLAN VIEW (CONCEPT BOARD SCREEN #5) ---
          MODE_PLAN -> {
            currentPlan?.let { plan ->
              InteractivePlanView(
                plan = plan,
                selectedDayIndex = selectedDayIndex,
                onSelectDayIndex = { selectedDayIndex = it },
                onSavePlan = {
                  val saved = RoamingRepository.saveItinerary(plan)
                  currentPlan = saved
                  coroutineScope.launch {
                    RoamingRepository.saveTripToBackend(saved)
                  }
                  Toast.makeText(context, "Saved '${saved.title}' to Saved Trips!", Toast.LENGTH_SHORT).show()
                },
                onBookBus = { bus ->
                  onNavigateToBuses?.invoke(bus)
                    ?: Toast.makeText(context, "Opening Transport for ${bus?.operatorName}...", Toast.LENGTH_SHORT).show()
                },
                onBookStay = { stay ->
                  if (onNavigateToStayDetail != null && stay != null) {
                    onNavigateToStayDetail(stay)
                  } else {
                    onNavigateToStays?.invoke()
                      ?: Toast.makeText(context, "Opening Stay Details for ${stay?.name}...", Toast.LENGTH_SHORT).show()
                  }
                },
                onBookActivity = {
                  onNavigateToActivities?.invoke()
                    ?: Toast.makeText(context, "Opening Activities Portal...", Toast.LENGTH_SHORT).show()
                },
                onRequestCustomTrip = {
                  onNavigateToCustomTrip?.invoke()
                    ?: Toast.makeText(context, "Opening Custom Trip Request...", Toast.LENGTH_SHORT).show()
                },
                onRegenerate = {
                  val regenerated = AiTravelPlannerEngine.generateItinerary(plan.preferences)
                  currentPlan = regenerated
                  selectedDayIndex = 0
                  coroutineScope.launch {
                    RoamingRepository.generateTripPlanWithBackend(
                      origin = plan.origin,
                      destination = plan.destination,
                      durationDays = plan.durationDays,
                      travellers = plan.travellersCount,
                      budgetInr = plan.preferences.budgetInr.toDouble()
                    ).onSuccess { resp ->
                      backendAiMode = if (resp.gemini_configured || resp.ai_mode == "GEMINI_LIVE") "GEMINI_LIVE" else "OFFLINE_FALLBACK"
                    }
                  }
                  Toast.makeText(context, "Itinerary regenerated!", Toast.LENGTH_SHORT).show()
                },
                onBookPackage = { pkg ->
                  val currentName = RoamingRepository.currentSessionUser?.displayName ?: "Traveler"
                  coroutineScope.launch {
                    val res = RoamingRepository.createBookingWithBackend(
                      itemId = pkg.id,
                      itemTitle = pkg.title,
                      category = "PACKAGE",
                      operatorId = "op_packages",
                      travelDate = plan.preferences.startDate,
                      quantity = plan.travellersCount,
                      guestName = currentName,
                      amountInr = pkg.totalPriceInr,
                      paymentMode = "ASSISTED_BOOKING",
                      datesSubtitleOverride = "${plan.durationDays} Days / ${maxOf(1, plan.durationDays - 1)} Nights • ${plan.destination}"
                    )
                    res.onSuccess { booking -> confirmedBookingRecord = booking }
                      .onFailure { err ->
                        Toast.makeText(context, err.message ?: "Unable to submit package booking.", Toast.LENGTH_LONG).show()
                      }
                  }
                },
                onRequestAssistedBooking = { p ->
                  val reqId = "REQ_${System.currentTimeMillis()}"
                  val reqNum = "CTR-${(1000..9999).random()}"
                  val request = CustomTripRequest(
                    id = reqId,
                    requestNumber = reqNum,
                    destination = p.destination,
                    startDate = p.preferences.startDate,
                    durationDays = p.durationDays,
                    travellersCount = p.travellersCount,
                    budgetInr = p.budgetBreakdown.totalEstimatedCostInr,
                    notes = "Assisted package booking for ${p.title} (${p.travellersCount} pax).",
                    status = "SUBMITTED"
                  )
                  coroutineScope.launch {
                    RoamingRepository.submitCustomTripRequestWithBackend(request)
                      .onSuccess { saved -> confirmedAssistedRequestRef = saved.requestNumber }
                      .onFailure { err ->
                        Toast.makeText(context, err.message ?: "Failed to submit custom trip request.", Toast.LENGTH_LONG).show()
                      }
                  }
                }
              )
            } ?: run {
              Box(modifier = Modifier.fillMaxSize().padding(20.dp), contentAlignment = Alignment.Center) {
                RoamingEmptyStateCard(
                  icon = Icons.Default.AutoAwesome,
                  title = "No itinerary generated yet",
                  message = "Fill in your trip preferences in Plan Builder or chat with our AI Concierge.",
                  actionLabel = "Open Plan Builder",
                  onAction = { currentViewMode = MODE_BUILDER }
                )
              }
            }
          }

          // --- 3. SAVED ITINERARIES VIEW ---
          MODE_SAVED -> {
            SavedTripsView(
              savedPlans = savedPlans,
              onSelectPlan = { plan ->
                currentPlan = plan
                selectedDayIndex = 0
                currentViewMode = MODE_PLAN
              },
              onDeletePlan = { planId ->
                RoamingRepository.deleteItinerary(planId)
                coroutineScope.launch { RoamingRepository.deleteSavedItineraryWithBackend(planId) }
                Toast.makeText(context, "Itinerary removed", Toast.LENGTH_SHORT).show()
              },
              onBackToChat = { currentViewMode = MODE_BUILDER }
            )
          }
        }
      }
    }

    if (showPreferencesModal) {
      EditPreferencesDialog(
        initialPrefs = travelPreferences,
        onDismiss = { showPreferencesModal = false },
        onApply = { updated ->
          travelPreferences = updated
          showPreferencesModal = false
          val newPlan = AiTravelPlannerEngine.generateItinerary(updated)
          currentPlan = newPlan
          selectedDayIndex = 0
          currentViewMode = MODE_PLAN
          chatMessages.add(
            AiChatMessage(
              messageId = "system_pref_${System.currentTimeMillis()}",
              sender = "ASSISTANT",
              text = "Updated plan for ${updated.destination} (${updated.durationDays} Days, ₹${updated.budgetInr}/person, ${updated.groupType}).",
              generatedPlan = newPlan
            )
          )
          Toast.makeText(context, "Plan recalculated for ${updated.destination}!", Toast.LENGTH_SHORT).show()
        }
      )
    }

    confirmedBookingRecord?.let { record ->
      AlertDialog(
        onDismissRequest = { confirmedBookingRecord = null },
        containerColor = RoamingCard,
        title = {
          Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Default.CheckCircle, contentDescription = null, tint = VerifiedTeal, modifier = Modifier.size(24.dp))
            Spacer(modifier = Modifier.width(8.dp))
            Text("Package Booked!", style = MaterialTheme.typography.titleMedium, color = TextLight)
          }
        },
        text = {
          Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Your custom travel package has been recorded.", style = MaterialTheme.typography.bodySmall, color = TextSecondaryLight)
            HorizontalDivider(color = RoamingBorder)
            Text("Package: ${record.itemTitle}", style = MaterialTheme.typography.titleSmall, color = TextLight)
            Text("Ref: ${record.referenceNumber}", style = MaterialTheme.typography.labelLarge, color = VerifiedTeal)
            Text("Amount: ${record.amount}", style = MaterialTheme.typography.titleSmall, color = RoamingOrange)
            Text("Schedule: ${record.datesSubtitle}", style = MaterialTheme.typography.bodySmall, color = TextMuted)
          }
        },
        confirmButton = {
          Button(
            onClick = {
              confirmedBookingRecord = null
              onNavigateToBookings?.invoke()
            },
            colors = ButtonDefaults.buttonColors(containerColor = VerifiedTeal),
            modifier = Modifier.heightIn(min = 48.dp).testTag("view_confirmed_booking_button")
          ) {
            Text("View in My Trips", color = RoamingNavy, fontWeight = FontWeight.Bold)
          }
        },
        dismissButton = {
          TextButton(onClick = { confirmedBookingRecord = null }, modifier = Modifier.heightIn(min = 48.dp)) {
            Text("Close", color = TextMuted)
          }
        }
      )
    }

    confirmedAssistedRequestRef?.let { ref ->
      AlertDialog(
        onDismissRequest = { confirmedAssistedRequestRef = null },
        containerColor = RoamingCard,
        title = {
          Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Default.SupportAgent, contentDescription = null, tint = VerifiedTeal, modifier = Modifier.size(24.dp))
            Spacer(modifier = Modifier.width(8.dp))
            Text("Assisted Booking Requested", style = MaterialTheme.typography.titleMedium, color = TextLight)
          }
        },
        text = {
          Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Our travel desk has received your custom package request.", style = MaterialTheme.typography.bodySmall, color = TextSecondaryLight)
            Surface(color = RoamingCardSurface, shape = RoundedCornerShape(10.dp), modifier = Modifier.fillMaxWidth()) {
              Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text("Ticket Reference: $ref", style = MaterialTheme.typography.titleSmall, color = VerifiedTeal)
                Text("A travel consultant will coordinate verified stays & transfers.", style = MaterialTheme.typography.bodySmall, color = TextMuted)
              }
            }
          }
        },
        confirmButton = {
          Button(
            onClick = { confirmedAssistedRequestRef = null },
            colors = ButtonDefaults.buttonColors(containerColor = RoamingOrange),
            modifier = Modifier.heightIn(min = 48.dp).testTag("dismiss_assisted_dialog_button")
          ) {
            Text("Done", color = Color.White, fontWeight = FontWeight.Bold)
          }
        }
      )
    }
  }
}

// -------------------------------------------------------------
// STRUCTURED PLAN BUILDER VIEW (CONCEPT BOARD SCREEN #6)
// -------------------------------------------------------------
@Composable
private fun PlanBuilderFormView(
  preferences: TravelPreferences,
  selectedMood: String,
  isGenerating: Boolean,
  onPreferencesChange: (TravelPreferences) -> Unit,
  onMoodSelected: (String) -> Unit,
  onGenerate: () -> Unit,
  onOpenConciergeChat: () -> Unit
) {
  val moods = listOf(
    Triple("Relax", Icons.Default.Spa, VerifiedTeal),
    Triple("Adventure", Icons.Default.Terrain, RoamingOrange),
    Triple("Party", Icons.Default.Celebration, RoamingPurpleAi)
  )

  LazyColumn(
    modifier = Modifier
      .fillMaxSize()
      .testTag("ai_plan_builder_form"),
    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
    verticalArrangement = Arrangement.spacedBy(16.dp)
  ) {
    // Glowing Purple/Teal Emblem + Intro Heading
    item {
      Column(
        modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(10.dp)
      ) {
        Box(
          modifier = Modifier
            .size(64.dp)
            .clip(CircleShape)
            .background(
              Brush.linearGradient(
                colors = listOf(RoamingPurpleAi, VerifiedTeal)
              )
            )
            .border(2.dp, TextLight.copy(alpha = 0.25f), CircleShape),
          contentAlignment = Alignment.Center
        ) {
          Icon(
            imageVector = Icons.Default.AutoAwesome,
            contentDescription = "AI Trip Planner",
            tint = Color.White,
            modifier = Modifier.size(30.dp)
          )
        }
        Text(
          text = "Tell us your travel plan",
          style = MaterialTheme.typography.headlineMedium,
          color = TextLight,
          textAlign = TextAlign.Center
        )
        Text(
          text = "We'll craft a personalized day-wise itinerary matched to your budget & mood",
          style = MaterialTheme.typography.bodyMedium,
          color = TextMuted,
          textAlign = TextAlign.Center
        )
      }
    }

    // Stacked Raised-Navy Input Rows (Destination & Origin)
    item {
      RoamingCardContainer(
        containerColor = RoamingCard,
        borderColor = RoamingBorder,
        cornerRadius = 18.dp,
        modifier = Modifier.fillMaxWidth()
      ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
          OutlinedTextField(
            value = preferences.destination,
            onValueChange = { onPreferencesChange(preferences.copy(destination = it)) },
            label = { Text("Where to? (Destination)") },
            leadingIcon = { Icon(Icons.Default.Place, contentDescription = null, tint = RoamingOrange) },
            singleLine = true,
            shape = RoundedCornerShape(12.dp),
            colors = OutlinedTextFieldDefaults.colors(
              focusedContainerColor = RoamingCardSurface,
              unfocusedContainerColor = RoamingCardSurface,
              focusedBorderColor = RoamingOrange,
              unfocusedBorderColor = RoamingBorder,
              focusedTextColor = TextLight,
              unfocusedTextColor = TextLight
            ),
            modifier = Modifier.fillMaxWidth().testTag("builder_destination_input")
          )

          OutlinedTextField(
            value = preferences.origin,
            onValueChange = { onPreferencesChange(preferences.copy(origin = it)) },
            label = { Text("Starting City (Origin)") },
            leadingIcon = { Icon(Icons.Default.FlightTakeoff, contentDescription = null, tint = VerifiedTeal) },
            singleLine = true,
            shape = RoundedCornerShape(12.dp),
            colors = OutlinedTextFieldDefaults.colors(
              focusedContainerColor = RoamingCardSurface,
              unfocusedContainerColor = RoamingCardSurface,
              focusedBorderColor = VerifiedTeal,
              unfocusedBorderColor = RoamingBorder,
              focusedTextColor = TextLight,
              unfocusedTextColor = TextLight
            ),
            modifier = Modifier.fillMaxWidth()
          )

          // Duration & Travelers steppers
          Row(
            modifier = Modifier
              .fillMaxWidth()
              .clip(RoundedCornerShape(12.dp))
              .background(RoamingCardSurface)
              .border(1.dp, RoamingBorder, RoundedCornerShape(12.dp))
              .padding(horizontal = 12.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
          ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
              Icon(Icons.Default.CalendarToday, contentDescription = null, tint = VerifiedTeal, modifier = Modifier.size(18.dp))
              Column {
                Text("Duration", style = MaterialTheme.typography.labelSmall, color = TextMuted)
                Text("${preferences.durationDays} Days", style = MaterialTheme.typography.titleSmall, color = TextLight)
              }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
              IconButton(
                onClick = {
                  if (preferences.durationDays > 1) onPreferencesChange(preferences.copy(durationDays = preferences.durationDays - 1))
                },
                modifier = Modifier.size(48.dp)
              ) {
                Icon(Icons.Default.Remove, contentDescription = "Fewer days", tint = TextLight)
              }
              IconButton(
                onClick = {
                  if (preferences.durationDays < 14) onPreferencesChange(preferences.copy(durationDays = preferences.durationDays + 1))
                },
                modifier = Modifier.size(48.dp)
              ) {
                Icon(Icons.Default.Add, contentDescription = "More days", tint = VerifiedTeal)
              }
            }
          }

          Row(
            modifier = Modifier
              .fillMaxWidth()
              .clip(RoundedCornerShape(12.dp))
              .background(RoamingCardSurface)
              .border(1.dp, RoamingBorder, RoundedCornerShape(12.dp))
              .padding(horizontal = 12.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
          ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
              Icon(Icons.Default.Group, contentDescription = null, tint = RoamingOrange, modifier = Modifier.size(18.dp))
              Column {
                Text("Travelers", style = MaterialTheme.typography.labelSmall, color = TextMuted)
                Text("${preferences.travellersCount} Person${if (preferences.travellersCount > 1) "s" else ""}", style = MaterialTheme.typography.titleSmall, color = TextLight)
              }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
              IconButton(
                onClick = {
                  if (preferences.travellersCount > 1) onPreferencesChange(preferences.copy(travellersCount = preferences.travellersCount - 1))
                },
                modifier = Modifier.size(48.dp)
              ) {
                Icon(Icons.Default.Remove, contentDescription = "Fewer travelers", tint = TextLight)
              }
              IconButton(
                onClick = {
                  if (preferences.travellersCount < 12) onPreferencesChange(preferences.copy(travellersCount = preferences.travellersCount + 1))
                },
                modifier = Modifier.size(48.dp)
              ) {
                Icon(Icons.Default.Add, contentDescription = "More travelers", tint = RoamingOrange)
              }
            }
          }

          OutlinedTextField(
            value = preferences.budgetInr.toString(),
            onValueChange = { raw ->
              val v = raw.filter { it.isDigit() }.toIntOrNull()
              if (v != null) onPreferencesChange(preferences.copy(budgetInr = v.coerceIn(500, 500000)))
            },
            label = { Text("Budget per Person (₹)") },
            leadingIcon = { Icon(Icons.Default.AccountBalanceWallet, contentDescription = null, tint = AccentGold) },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            singleLine = true,
            shape = RoundedCornerShape(12.dp),
            colors = OutlinedTextFieldDefaults.colors(
              focusedContainerColor = RoamingCardSurface,
              unfocusedContainerColor = RoamingCardSurface,
              focusedBorderColor = AccentGold,
              unfocusedBorderColor = RoamingBorder,
              focusedTextColor = TextLight,
              unfocusedTextColor = TextLight
            ),
            modifier = Modifier.fillMaxWidth().testTag("builder_budget_input")
          )
        }
      }
    }

    // Travel Mood 3-Column Selector (Concept Board Screen #6)
    item {
      Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text("Travel Mood", style = MaterialTheme.typography.titleSmall, color = TextLight)
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
          moods.forEach { (mood, icon, accent) ->
            val isSelected = selectedMood == mood
            Surface(
              onClick = { onMoodSelected(mood) },
              shape = RoundedCornerShape(16.dp),
              color = if (isSelected) accent.copy(alpha = 0.18f) else RoamingCard,
              border = BorderStroke(if (isSelected) 1.5.dp else 1.dp, if (isSelected) accent else RoamingBorder),
              modifier = Modifier
                .weight(1f)
                .heightIn(min = 76.dp)
                .testTag("planner_mood_${mood.lowercase()}")
            ) {
              Column(
                modifier = Modifier.padding(10.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
              ) {
                Icon(icon, contentDescription = mood, tint = if (isSelected) accent else TextMuted, modifier = Modifier.size(22.dp))
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                  text = mood,
                  style = MaterialTheme.typography.labelLarge.copy(fontSize = 12.5.sp),
                  color = if (isSelected) TextLight else TextMuted
                )
              }
            }
          }
        }
      }
    }

    // Generate CTA + Chat Alternative
    item {
      Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        RoamingPrimaryButton(
          text = "+ Generate Itinerary",
          onClick = onGenerate,
          isLoading = isGenerating,
          icon = Icons.Default.AutoAwesome,
          modifier = Modifier.testTag("plan_builder_generate_button")
        )
        TextButton(
          onClick = onOpenConciergeChat,
          modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
        ) {
          Icon(Icons.Default.Chat, contentDescription = null, tint = VerifiedTeal, modifier = Modifier.size(16.dp))
          Spacer(modifier = Modifier.width(6.dp))
          Text("Prefer free-form chat? Ask AI Concierge", color = VerifiedTeal, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
        }
      }
    }
  }
}

// -------------------------------------------------------------
// INTERACTIVE TRAVEL PLAN VIEW (CONCEPT BOARD SCREEN #5)
// -------------------------------------------------------------
@Composable
fun InteractivePlanView(
  plan: TravelPlan,
  selectedDayIndex: Int,
  onSelectDayIndex: (Int) -> Unit,
  onSavePlan: () -> Unit,
  onBookBus: (BusItem?) -> Unit,
  onBookStay: (StayItem?) -> Unit,
  onBookActivity: () -> Unit,
  onRequestCustomTrip: () -> Unit,
  onRegenerate: () -> Unit,
  onBookPackage: ((TravelPackage) -> Unit)? = null,
  onRequestAssistedBooking: ((TravelPlan) -> Unit)? = null
) {
  val context = LocalContext.current
  var showProvenanceDialog by remember { mutableStateOf(false) }
  var selectedSection by remember { mutableIntStateOf(0) } // 0 = Itinerary, 1 = Overview, 2 = Budget & Stays

  if (showProvenanceDialog) {
    AlertDialog(
      onDismissRequest = { showProvenanceDialog = false },
      containerColor = RoamingCard,
      title = { Text("Verified Itinerary Grounding", style = MaterialTheme.typography.titleMedium, color = TextLight) },
      text = {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
          Text("Destination: ${plan.destination}", style = MaterialTheme.typography.titleSmall, color = TextLight)
          Text("Route Summary: ${plan.mapRouteSummary}", style = MaterialTheme.typography.bodySmall, color = TextSecondaryLight)
          Text("Source Attribution:\n${plan.sourceAttribution}", style = MaterialTheme.typography.bodySmall, color = TextMuted)
        }
      },
      confirmButton = {
        TextButton(onClick = { showProvenanceDialog = false }, modifier = Modifier.heightIn(min = 48.dp)) {
          Text("Close", color = VerifiedTeal)
        }
      }
    )
  }

  LazyColumn(
    modifier = Modifier.fillMaxSize(),
    contentPadding = PaddingValues(16.dp),
    verticalArrangement = Arrangement.spacedBy(16.dp)
  ) {
    // Concept Board #5 Segmented Tabs
    item {
      RoamingSegmentedTabs(
        options = listOf("Itinerary", "Overview", "Budget & Stays"),
        selectedIndex = selectedSection,
        onSelect = { selectedSection = it }
      )
    }

    when (selectedSection) {
      0 -> {
        // Day Tabs Selector
        item {
          LazyRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
          ) {
            items(plan.dayPlans.size) { index ->
              RoamingFilterPill(
                label = "Day ${index + 1}",
                selected = selectedDayIndex == index,
                onClick = { onSelectDayIndex(index) }
              )
            }
          }
        }

        // Day Timeline Activities
        val activeDay = plan.dayPlans.getOrNull(selectedDayIndex) ?: plan.dayPlans.first()
        item {
          RoamingCardContainer(
            containerColor = RoamingCard,
            borderColor = RoamingBorder,
            cornerRadius = 18.dp,
            modifier = Modifier.fillMaxWidth()
          ) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
              Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
              ) {
                Column(modifier = Modifier.weight(1f)) {
                  Text("${activeDay.dateLabel}: ${activeDay.title}", style = MaterialTheme.typography.titleMedium, color = TextLight)
                  Text("Focus Area: ${activeDay.areaCluster}", style = MaterialTheme.typography.bodySmall, color = VerifiedTeal)
                }
                Surface(color = RoamingOrangeSoft, shape = RoundedCornerShape(8.dp)) {
                  Text(
                    text = "Est. ₹${activeDay.estimatedDayCostInr}",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = RoamingOrange,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                  )
                }
              }

              HorizontalDivider(color = RoamingBorder)

              activeDay.activities.forEachIndexed { idx, act ->
                Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top) {
                  Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.width(34.dp)) {
                    Box(
                      modifier = Modifier
                        .size(32.dp)
                        .clip(CircleShape)
                        .background(RoamingTeal)
                        .border(1.dp, VerifiedTeal.copy(alpha = 0.6f), CircleShape),
                      contentAlignment = Alignment.Center
                    ) {
                      Icon(
                        when (act.category.lowercase()) {
                          "transit" -> Icons.Default.DirectionsBus
                          "adventure" -> Icons.Default.Explore
                          "heritage" -> Icons.Default.AccountBalance
                          "rest" -> Icons.Default.Hotel
                          "food" -> Icons.Default.Restaurant
                          else -> Icons.Default.Place
                        },
                        contentDescription = null,
                        tint = VerifiedTeal,
                        modifier = Modifier.size(16.dp)
                      )
                    }
                    if (idx < activeDay.activities.lastIndex) {
                      Box(modifier = Modifier.width(2.dp).height(46.dp).background(RoamingBorder))
                    }
                  }
                  Spacer(modifier = Modifier.width(10.dp))
                  Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Text(act.timeSlot, style = MaterialTheme.typography.labelSmall, color = RoamingOrange, fontWeight = FontWeight.Bold)
                    Text(act.title, style = MaterialTheme.typography.titleSmall, color = TextLight)
                    Text(act.description, style = MaterialTheme.typography.bodySmall, color = TextSecondaryLight)
                    Row(
                      verticalAlignment = Alignment.CenterVertically,
                      horizontalArrangement = Arrangement.spacedBy(10.dp),
                      modifier = Modifier.padding(top = 2.dp)
                    ) {
                      Text(act.location, style = MaterialTheme.typography.labelSmall, color = TextMuted)
                      Text("• ${act.duration}", style = MaterialTheme.typography.labelSmall, color = TextMuted)
                      Text("• ₹${act.estimatedCostInr}", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, color = VerifiedTeal)
                    }
                  }
                }
              }

              if (activeDay.suggestedMeals.isNotEmpty()) {
                Surface(color = RoamingCardSurface, shape = RoundedCornerShape(12.dp), modifier = Modifier.fillMaxWidth()) {
                  Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("Suggested Meals", style = MaterialTheme.typography.labelLarge, color = RoamingOrange)
                    activeDay.suggestedMeals.forEach { meal ->
                      Text("• $meal", style = MaterialTheme.typography.bodySmall, color = TextSecondaryLight)
                    }
                  }
                }
              }
            }
          }
        }
      }

      1 -> {
        // Overview & Provenance
        item {
          RoamingCardContainer(
            containerColor = RoamingCard,
            borderColor = RoamingBorder,
            cornerRadius = 18.dp,
            modifier = Modifier.fillMaxWidth()
          ) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
              Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
              ) {
                Column(modifier = Modifier.weight(1f)) {
                  Text("Destination Overview: ${plan.destination}", style = MaterialTheme.typography.titleMedium, color = TextLight)
                  Text(plan.mapRouteSummary, style = MaterialTheme.typography.bodySmall, color = VerifiedTeal)
                }
                AssistChip(
                  onClick = { showProvenanceDialog = true },
                  label = { Text("Verified", fontSize = 11.sp, color = VerifiedTeal) },
                  leadingIcon = { Icon(Icons.Default.Verified, contentDescription = null, tint = VerifiedTeal, modifier = Modifier.size(14.dp)) }
                )
              }
              Text(plan.overview, style = MaterialTheme.typography.bodyMedium, color = TextSecondaryLight)
              Surface(color = RoamingCardSurface, shape = RoundedCornerShape(10.dp), modifier = Modifier.fillMaxWidth()) {
                Row(modifier = Modifier.padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
                  Icon(Icons.Default.Info, contentDescription = null, modifier = Modifier.size(15.dp), tint = VerifiedTeal)
                  Spacer(modifier = Modifier.width(8.dp))
                  Text(plan.sourceAttribution, style = MaterialTheme.typography.labelSmall, color = TextMuted, maxLines = 2, overflow = TextOverflow.Ellipsis)
                }
              }
            }
          }
        }
      }

      2 -> {
        // Budget & Matched Inventory
        item {
          RoamingCardContainer(
            containerColor = RoamingCard,
            borderColor = RoamingBorder,
            cornerRadius = 18.dp,
            modifier = Modifier.fillMaxWidth().testTag("budget_summary_card")
          ) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
              Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top
              ) {
                Column(modifier = Modifier.weight(1f)) {
                  Text(
                    plan.derivedPackage?.title ?: "${plan.durationDays}-Day Custom ${plan.preferences.groupType} Package",
                    style = MaterialTheme.typography.titleMedium,
                    color = TextLight
                  )
                  Text(
                    "${plan.durationDays}D / ${maxOf(1, plan.durationDays - 1)}N • ${plan.travellersCount} Pax • From ${plan.origin}",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextMuted
                  )
                }
                Surface(
                  color = if (plan.budgetBreakdown.isOverBudget) StatusRed.copy(alpha = 0.16f) else RoamingTeal,
                  shape = RoundedCornerShape(8.dp),
                  modifier = Modifier.testTag("feasibility_badge")
                ) {
                  Text(
                    text = if (plan.budgetBreakdown.isOverBudget) "Over Budget (₹${plan.budgetBreakdown.deficitInr})" else "Within Budget",
                    color = if (plan.budgetBreakdown.isOverBudget) ChartCoral else VerifiedTeal,
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                  )
                }
              }

              if (plan.mandatoryAttractionsIncluded.isNotEmpty()) {
                Surface(color = RoamingCardSurface, shape = RoundedCornerShape(10.dp), modifier = Modifier.fillMaxWidth().testTag("mandatory_attractions_badge")) {
                  Row(modifier = Modifier.padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.Place, contentDescription = null, tint = VerifiedTeal, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Includes: " + plan.mandatoryAttractionsIncluded.joinToString(", "), style = MaterialTheme.typography.bodySmall, color = TextLight)
                  }
                }
              }

              HorizontalDivider(color = RoamingBorder)

              Column(modifier = Modifier.fillMaxWidth().testTag("itemized_pricing_table"), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                plan.budgetBreakdown.lineItems.forEach { item ->
                  SettlementRow(item.title, "₹${item.totalPriceInr}", TextLight)
                }
              }

              HorizontalDivider(color = RoamingBorder)

              SettlementRow("Total Estimated Cost", "₹${plan.budgetBreakdown.totalEstimatedCostInr}", RoamingOrange, isBold = true)
              Text(
                plan.budgetBreakdown.budgetStatusMessage,
                style = MaterialTheme.typography.bodySmall,
                color = if (plan.budgetBreakdown.isOverBudget) ChartCoral else VerifiedTeal
              )

              Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Button(
                  onClick = {
                    plan.derivedPackage?.let { pkg -> onBookPackage?.invoke(pkg) }
                      ?: Toast.makeText(context, "Requesting assisted package booking...", Toast.LENGTH_SHORT).show()
                  },
                  modifier = Modifier.weight(1.2f).heightIn(min = 48.dp).testTag("book_custom_package_button"),
                  colors = ButtonDefaults.buttonColors(containerColor = RoamingOrange),
                  shape = RoundedCornerShape(12.dp)
                ) {
                  Text("Book (₹${plan.budgetBreakdown.totalEstimatedCostInr})", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                }
                OutlinedButton(
                  onClick = { onRequestAssistedBooking?.invoke(plan) ?: onRequestCustomTrip() },
                  modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("request_assisted_booking_button"),
                  border = BorderStroke(1.dp, VerifiedTeal),
                  shape = RoundedCornerShape(12.dp)
                ) {
                  Text("Assisted Quote", color = VerifiedTeal, fontWeight = FontWeight.SemiBold, fontSize = 12.sp)
                }
              }
            }
          }
        }

        if (plan.matchedBuses.isNotEmpty()) {
          item {
            val bus = plan.matchedBuses.first()
            RoamingCardContainer(containerColor = RoamingCard, borderColor = RoamingBorder, cornerRadius = 16.dp, modifier = Modifier.fillMaxWidth()) {
              Row(modifier = Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                Column(modifier = Modifier.weight(1f)) {
                  Text(bus.operatorName, style = MaterialTheme.typography.titleSmall, color = TextLight)
                  Text("${bus.origin} -> ${bus.destination} • ${bus.departureTime}", style = MaterialTheme.typography.bodySmall, color = TextMuted)
                  Text("₹${bus.fareInr}/seat", style = MaterialTheme.typography.labelMedium, color = VerifiedTeal, fontWeight = FontWeight.Bold)
                }
                Button(
                  onClick = { onBookBus(bus) },
                  modifier = Modifier.heightIn(min = 48.dp).testTag("plan_select_bus_button"),
                  colors = ButtonDefaults.buttonColors(containerColor = RoamingOrange),
                  shape = RoundedCornerShape(10.dp)
                ) {
                  Text("Select Bus", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                }
              }
            }
          }
        }

        if (plan.matchedStays.isNotEmpty()) {
          item {
            val stay = plan.matchedStays.first()
            RoamingCardContainer(containerColor = RoamingCard, borderColor = RoamingBorder, cornerRadius = 16.dp, modifier = Modifier.fillMaxWidth()) {
              Row(modifier = Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                Column(modifier = Modifier.weight(1f)) {
                  Text(stay.name, style = MaterialTheme.typography.titleSmall, color = TextLight)
                  Text("${stay.location} • ★ ${stay.rating}", style = MaterialTheme.typography.bodySmall, color = TextMuted)
                  Text("₹${stay.pricePerNightInr}/night", style = MaterialTheme.typography.labelMedium, color = VerifiedTeal, fontWeight = FontWeight.Bold)
                }
                Button(
                  onClick = { onBookStay(stay) },
                  modifier = Modifier.heightIn(min = 48.dp).testTag("plan_book_stay_button"),
                  colors = ButtonDefaults.buttonColors(containerColor = RoamingOrange),
                  shape = RoundedCornerShape(10.dp)
                ) {
                  Text("View Stay", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                }
              }
            }
          }
        }

        item {
          OutlinedButton(
            onClick = onRequestCustomTrip,
            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("request_custom_trip_plan_button"),
            border = BorderStroke(1.dp, RoamingBorder),
            shape = RoundedCornerShape(12.dp)
          ) {
            Icon(Icons.Default.Tune, contentDescription = null, tint = VerifiedTeal, modifier = Modifier.size(16.dp))
            Spacer(modifier = Modifier.width(8.dp))
            Text("Request Custom Trip Quote", color = TextLight, fontSize = 13.sp)
          }
        }
      }
    }

    // Bottom Actions: Save & Regenerate
    item {
      Row(
        modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp)
      ) {
        OutlinedButton(
          onClick = onSavePlan,
          modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("save_itinerary_button"),
          border = BorderStroke(1.dp, VerifiedTeal),
          shape = RoundedCornerShape(14.dp)
        ) {
          Icon(Icons.Default.BookmarkBorder, contentDescription = null, tint = VerifiedTeal)
          Spacer(modifier = Modifier.width(6.dp))
          Text(if (plan.isSaved) "Saved ✓" else "Save Trip", color = VerifiedTeal, fontWeight = FontWeight.SemiBold)
        }
        Button(
          onClick = onRegenerate,
          modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("regenerate_itinerary_button"),
          colors = ButtonDefaults.buttonColors(containerColor = RoamingOrange),
          shape = RoundedCornerShape(14.dp)
        ) {
          Icon(Icons.Default.Refresh, contentDescription = null, tint = Color.White)
          Spacer(modifier = Modifier.width(6.dp))
          Text("Regenerate", color = Color.White, fontWeight = FontWeight.Bold)
        }
      }
    }
  }
}

// -------------------------------------------------------------
// SAVED TRIPS LIST COMPOSABLE
// -------------------------------------------------------------
@Composable
fun SavedTripsView(
  savedPlans: List<TravelPlan>,
  onSelectPlan: (TravelPlan) -> Unit,
  onDeletePlan: (String) -> Unit,
  onBackToChat: () -> Unit
) {
  if (savedPlans.isEmpty()) {
    Box(modifier = Modifier.fillMaxSize().padding(20.dp), contentAlignment = Alignment.Center) {
      RoamingEmptyStateCard(
        icon = Icons.Default.BookmarkBorder,
        title = "No Saved Plans Yet",
        message = "Generate a personalized day-wise itinerary in Plan Builder or AI Concierge and save it here.",
        actionLabel = "Open Plan Builder",
        onAction = onBackToChat
      )
    }
  } else {
    LazyColumn(
      modifier = Modifier.fillMaxSize(),
      contentPadding = PaddingValues(16.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
      items(savedPlans, key = { it.id }) { plan ->
        RoamingCardContainer(
          containerColor = RoamingCard,
          borderColor = RoamingBorder,
          cornerRadius = 16.dp,
          onClick = { onSelectPlan(plan) },
          modifier = Modifier.fillMaxWidth()
        ) {
          Row(
            modifier = Modifier.padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
          ) {
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
              Text(plan.title, style = MaterialTheme.typography.titleSmall, color = TextLight)
              Text(
                "${plan.destination} • ${plan.durationDays} Days • Est. ₹${plan.budgetBreakdown.totalEstimatedCostInr}",
                style = MaterialTheme.typography.bodySmall,
                color = VerifiedTeal
              )
              Text("Saved on ${plan.generatedAt}", style = MaterialTheme.typography.labelSmall, color = TextMuted)
            }
            IconButton(onClick = { onDeletePlan(plan.id) }, modifier = Modifier.size(48.dp)) {
              Icon(Icons.Default.DeleteOutline, contentDescription = "Delete", tint = StatusRed)
            }
          }
        }
      }
    }
  }
}

// -------------------------------------------------------------
// EDIT PREFERENCES MODAL DIALOG
// -------------------------------------------------------------
@Composable
fun EditPreferencesDialog(
  initialPrefs: TravelPreferences,
  onDismiss: () -> Unit,
  onApply: (TravelPreferences) -> Unit
) {
  var dest by remember { mutableStateOf(initialPrefs.destination) }
  var orig by remember { mutableStateOf(initialPrefs.origin) }
  var days by remember { mutableIntStateOf(initialPrefs.durationDays) }
  var budget by remember { mutableIntStateOf(initialPrefs.budgetInr) }
  var pax by remember { mutableIntStateOf(initialPrefs.travellersCount) }
  var groupType by remember { mutableStateOf(initialPrefs.groupType) }

  AlertDialog(
    onDismissRequest = onDismiss,
    containerColor = RoamingCard,
    title = { Text("Customize Trip Preferences", style = MaterialTheme.typography.titleMedium, color = TextLight) },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        OutlinedTextField(
          value = dest,
          onValueChange = { dest = it },
          label = { Text("Destination") },
          modifier = Modifier.fillMaxWidth().testTag("itinerary_destination_input"),
          singleLine = true
        )
        OutlinedTextField(
          value = orig,
          onValueChange = { orig = it },
          label = { Text("Origin City") },
          modifier = Modifier.fillMaxWidth(),
          singleLine = true
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          OutlinedTextField(
            value = days.toString(),
            onValueChange = { days = it.toIntOrNull()?.coerceIn(1, 14) ?: days },
            label = { Text("Days") },
            modifier = Modifier.weight(1f).testTag("itinerary_duration_input"),
            singleLine = true
          )
          OutlinedTextField(
            value = pax.toString(),
            onValueChange = { pax = it.toIntOrNull()?.coerceIn(1, 12) ?: pax },
            label = { Text("Pax") },
            modifier = Modifier.weight(1f),
            singleLine = true
          )
        }
        OutlinedTextField(
          value = budget.toString(),
          onValueChange = { budget = it.toIntOrNull()?.coerceIn(1000, 200000) ?: budget },
          label = { Text("Budget per Person (₹)") },
          modifier = Modifier.fillMaxWidth().testTag("itinerary_budget_input"),
          singleLine = true
        )
        OutlinedTextField(
          value = groupType,
          onValueChange = { groupType = it },
          label = { Text("Group Type (Solo, Couple, Friends, Family)") },
          modifier = Modifier.fillMaxWidth().testTag("itinerary_travel_style_input"),
          singleLine = true
        )
      }
    },
    confirmButton = {
      Button(
        onClick = {
          onApply(
            initialPrefs.copy(
              destination = dest.trim().ifEmpty { "Goa" },
              origin = orig.trim().ifEmpty { "Pune" },
              durationDays = days,
              budgetInr = budget,
              travellersCount = pax,
              groupType = groupType
            )
          )
        },
        colors = ButtonDefaults.buttonColors(containerColor = RoamingOrange),
        modifier = Modifier.heightIn(min = 48.dp).testTag("generate_itinerary_button")
      ) {
        Text("Apply & Plan", color = Color.White, fontWeight = FontWeight.Bold)
      }
    },
    dismissButton = {
      TextButton(onClick = onDismiss, modifier = Modifier.heightIn(min = 48.dp)) {
        Text("Cancel", color = TextMuted)
      }
    }
  )
}

@Preview(name = "Itinerary Planner Screen Preview", showBackground = true)
@Composable
fun ItineraryPlannerScreenPreview() {
  MyApplicationTheme {
    ItineraryPlannerScreen(onBack = {})
  }
}
