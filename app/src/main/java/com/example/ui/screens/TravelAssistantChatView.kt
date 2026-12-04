package com.example.ui.screens

import android.widget.Toast
import androidx.compose.animation.core.*
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.AiChatMessage
import com.example.data.ResearchCitation
import com.example.data.TravelPlan
import com.example.data.TravelPreferences
import com.example.ui.theme.*

/**
 * Core Travel Assistant Chat Interface styled with Midnight Travel tokens.
 */
@Composable
fun TravelAssistantChatView(
  chatMessages: List<AiChatMessage>,
  currentPrefs: TravelPreferences,
  isAiThinking: Boolean,
  thinkingStageText: String = "Analyzing destination & matching verified inventory...",
  inputText: String,
  onInputChange: (String) -> Unit,
  onSendMessage: (String) -> Unit,
  onSelectPrompt: (String) -> Unit,
  onInspectPlan: (TravelPlan) -> Unit,
  onOpenPreferences: () -> Unit,
  onOpenUrl: ((String) -> Unit)? = null,
  onRetryMessage: ((AiChatMessage) -> Unit)? = null,
  onTalkToSupport: (() -> Unit)? = null,
  aiModeStatus: String = "OFFLINE_FALLBACK",
  modifier: Modifier = Modifier
) {
  val listState = rememberLazyListState()

  LaunchedEffect(chatMessages.size, isAiThinking) {
    if (chatMessages.isNotEmpty()) {
      listState.animateScrollToItem(chatMessages.size - 1)
    }
  }

  Column(
    modifier = modifier
      .fillMaxSize()
      .background(RoamingNavy)
      .testTag("travel_assistant_chat_container")
  ) {
    ChatPreferencesQuickBar(
      preferences = currentPrefs,
      onClick = onOpenPreferences
    )

    LazyColumn(
      state = listState,
      modifier = Modifier
        .weight(1f)
        .fillMaxWidth()
        .padding(horizontal = 14.dp),
      contentPadding = PaddingValues(top = 12.dp, bottom = 12.dp),
      verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
      items(chatMessages, key = { it.messageId }) { message ->
        ChatMessageItem(
          message = message,
          onInspectPlan = onInspectPlan,
          onSelectPrompt = onSendMessage,
          onOpenUrl = onOpenUrl,
          onRetry = onRetryMessage
        )
      }

      if (isAiThinking) {
        item(key = "ai_thinking_state") {
          AiThinkingMessageBubble(statusText = thinkingStageText)
        }
      }
    }

    LazyRow(
      modifier = Modifier
        .fillMaxWidth()
        .padding(horizontal = 14.dp, vertical = 6.dp),
      horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
      item {
        AssistChip(
          onClick = { onSendMessage("Show me recommended travel packages across India") },
          label = { Text("Find a Package", fontSize = 11.5.sp, color = TextLight) },
          leadingIcon = { Icon(Icons.Default.Luggage, contentDescription = null, tint = VerifiedTeal, modifier = Modifier.size(14.dp)) }
        )
      }
      item {
        AssistChip(
          onClick = { onSendMessage("Plan a 3-day weekend itinerary for Maharashtra") },
          label = { Text("Plan My Trip", fontSize = 11.5.sp, color = TextLight) },
          leadingIcon = { Icon(Icons.Default.Map, contentDescription = null, tint = VerifiedTeal, modifier = Modifier.size(14.dp)) }
        )
      }
      item {
        AssistChip(
          onClick = { onSendMessage("What are the best scuba diving and water activities?") },
          label = { Text("Find Activities", fontSize = 11.5.sp, color = TextLight) },
          leadingIcon = { Icon(Icons.Default.Surfing, contentDescription = null, tint = VerifiedTeal, modifier = Modifier.size(14.dp)) }
        )
      }
      item {
        AssistChip(
          onClick = { onSendMessage("I'd like to create a customized trip request") },
          label = { Text("Custom Trip", fontSize = 11.5.sp, color = TextLight) },
          leadingIcon = { Icon(Icons.Default.Tune, contentDescription = null, tint = VerifiedTeal, modifier = Modifier.size(14.dp)) }
        )
      }
      item {
        AssistChip(
          onClick = {
            onTalkToSupport?.invoke()
              ?: onSendMessage("I want to speak with a human support agent regarding my booking")
          },
          label = { Text("Talk to Support", fontSize = 11.5.sp, fontWeight = FontWeight.Bold, color = RoamingOrange) },
          leadingIcon = { Icon(Icons.Default.SupportAgent, contentDescription = null, tint = RoamingOrange, modifier = Modifier.size(15.dp)) }
        )
      }
    }

    val activePrompts = chatMessages.lastOrNull()?.suggestedPrompts ?: emptyList()
    if (activePrompts.isNotEmpty() && !isAiThinking) {
      SuggestedPromptsRow(
        prompts = activePrompts,
        onSelectPrompt = onSendMessage
      )
    }

    ChatInputBar(
      inputText = inputText,
      onInputChange = onInputChange,
      onSend = { onSendMessage(inputText) },
      isThinking = isAiThinking
    )
  }
}

@Composable
fun ChatPreferencesQuickBar(
  preferences: TravelPreferences,
  onClick: () -> Unit
) {
  Surface(
    color = RoamingCard,
    border = BorderStroke(1.dp, RoamingBorder),
    modifier = Modifier
      .fillMaxWidth()
      .clickable(onClick = onClick)
      .testTag("chat_preferences_quick_bar")
  ) {
    Row(
      modifier = Modifier
        .padding(horizontal = 16.dp, vertical = 10.dp)
        .fillMaxWidth(),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.SpaceBetween
    ) {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.weight(1f),
        horizontalArrangement = Arrangement.spacedBy(6.dp)
      ) {
        Icon(Icons.Default.Place, contentDescription = null, tint = VerifiedTeal, modifier = Modifier.size(16.dp))
        Text(preferences.destination, style = MaterialTheme.typography.labelLarge, color = TextLight, maxLines = 1)
        Text("•", color = TextMuted)
        Text("${preferences.durationDays}D/${maxOf(1, preferences.durationDays - 1)}N", style = MaterialTheme.typography.bodySmall, color = TextSecondaryLight)
        Text("•", color = TextMuted)
        Text("₹${preferences.budgetInr}", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold, color = RoamingOrange)
        Text("•", color = TextMuted)
        Text("${preferences.travellersCount} Pax", style = MaterialTheme.typography.bodySmall, color = TextSecondaryLight)
      }

      Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(start = 6.dp)) {
        Text("Edit", style = MaterialTheme.typography.labelMedium, color = VerifiedTeal)
        Spacer(modifier = Modifier.width(3.dp))
        Icon(Icons.Default.Tune, contentDescription = "Customize", tint = VerifiedTeal, modifier = Modifier.size(15.dp))
      }
    }
  }
}

@Composable
fun ChatMessageItem(
  message: AiChatMessage,
  onInspectPlan: (TravelPlan) -> Unit,
  onSelectPrompt: (String) -> Unit,
  onOpenUrl: ((String) -> Unit)? = null,
  onRetry: ((AiChatMessage) -> Unit)? = null
) {
  val isUser = message.sender == "USER"
  val clipboardManager = LocalClipboardManager.current
  val context = LocalContext.current

  Column(
    modifier = Modifier
      .fillMaxWidth()
      .testTag("chat_message_${message.messageId}"),
    horizontalAlignment = if (isUser) Alignment.End else Alignment.Start
  ) {
    Row(
      verticalAlignment = Alignment.Top,
      horizontalArrangement = if (isUser) Arrangement.End else Arrangement.Start,
      modifier = Modifier.fillMaxWidth(if (isUser) 0.88f else 0.94f)
    ) {
      if (!isUser) {
        Box(
          modifier = Modifier
            .size(34.dp)
            .clip(CircleShape)
            .background(Brush.linearGradient(colors = listOf(RoamingPurpleAi, VerifiedTeal))),
          contentAlignment = Alignment.Center
        ) {
          Icon(Icons.Default.AutoAwesome, contentDescription = "AI Assistant", tint = Color.White, modifier = Modifier.size(18.dp))
        }
        Spacer(modifier = Modifier.width(10.dp))
      }

      Column(modifier = Modifier.weight(1f, fill = false)) {
        Card(
          shape = RoundedCornerShape(
            topStart = 18.dp,
            topEnd = 18.dp,
            bottomStart = if (isUser) 18.dp else 6.dp,
            bottomEnd = if (isUser) 6.dp else 18.dp
          ),
          colors = CardDefaults.cardColors(
            containerColor = when {
              isUser -> RoamingTeal
              message.isError -> StatusRed.copy(alpha = 0.16f)
              else -> RoamingCard
            }
          ),
          border = BorderStroke(
            1.dp,
            when {
              isUser -> VerifiedTeal.copy(alpha = 0.45f)
              message.isError -> StatusRed.copy(alpha = 0.5f)
              else -> RoamingBorder
            }
          ),
          modifier = Modifier.testTag("chat_bubble_${message.messageId}")
        ) {
          Column(modifier = Modifier.padding(start = 14.dp, top = 12.dp, end = 14.dp, bottom = 8.dp)) {
            Text(
              text = message.text,
              color = TextLight,
              style = MaterialTheme.typography.bodyMedium,
              modifier = Modifier.testTag("chat_message_text_${message.messageId}")
            )

            if (message.isError && onRetry != null) {
              Spacer(modifier = Modifier.height(8.dp))
              TextButton(
                onClick = { onRetry(message) },
                modifier = Modifier.heightIn(min = 48.dp).testTag("chat_retry_button_${message.messageId}")
              ) {
                Icon(Icons.Default.Refresh, contentDescription = null, tint = ChartCoral, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(4.dp))
                Text("Retry Request", fontWeight = FontWeight.Bold, fontSize = 12.sp, color = ChartCoral)
              }
            }

            if (message.citations.isNotEmpty()) {
              Spacer(modifier = Modifier.height(8.dp))
              CitationsSection(citations = message.citations, onOpenUrl = onOpenUrl)
            }

            message.generatedPlan?.let { plan ->
              Spacer(modifier = Modifier.height(12.dp))
              AttachedPlanCard(plan = plan, onInspectPlan = onInspectPlan)
            }

            Spacer(modifier = Modifier.height(6.dp))

            Row(
              modifier = Modifier.fillMaxWidth().padding(top = 2.dp),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically
            ) {
              if (!isUser) {
                IconButton(
                  onClick = {
                    clipboardManager.setText(AnnotatedString(message.text))
                    Toast.makeText(context, "Copied response to clipboard", Toast.LENGTH_SHORT).show()
                  },
                  modifier = Modifier.size(36.dp).testTag("chat_copy_button_${message.messageId}")
                ) {
                  Icon(Icons.Default.ContentCopy, contentDescription = "Copy message", tint = TextMuted, modifier = Modifier.size(14.dp))
                }
              } else {
                Spacer(modifier = Modifier.width(1.dp))
              }

              Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.testTag("chat_bubble_timestamp_${message.messageId}")) {
                Icon(Icons.Default.Schedule, contentDescription = if (isUser) "Sent time" else "Received time", tint = TextMuted, modifier = Modifier.size(11.dp))
                Spacer(modifier = Modifier.width(3.dp))
                Text(
                  text = message.timestamp,
                  style = MaterialTheme.typography.labelSmall,
                  color = TextMuted,
                  modifier = Modifier.testTag("chat_timestamp_text_${message.messageId}")
                )
                if (isUser) {
                  Spacer(modifier = Modifier.width(4.dp))
                  Icon(Icons.Default.Check, contentDescription = "Delivered", tint = VerifiedTeal, modifier = Modifier.size(12.dp))
                }
              }
            }
          }
        }
      }
    }
  }
}

@Composable
fun CitationsSection(
  citations: List<ResearchCitation>,
  onOpenUrl: ((String) -> Unit)? = null
) {
  Surface(
    color = RoamingCardSurface,
    shape = RoundedCornerShape(10.dp),
    border = BorderStroke(1.dp, RoamingBorder),
    modifier = Modifier.fillMaxWidth().testTag("citations_section")
  ) {
    Column(modifier = Modifier.padding(10.dp)) {
      Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(Icons.Default.Verified, contentDescription = "Verified Sources", tint = VerifiedTeal, modifier = Modifier.size(13.dp))
        Spacer(modifier = Modifier.width(5.dp))
        Text("Verified Sources & Attribution", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, color = TextLight)
      }
      Spacer(modifier = Modifier.height(4.dp))
      citations.forEach { citation ->
        Row(
          modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 3.dp)
            .then(if (onOpenUrl != null) Modifier.clickable { onOpenUrl(citation.url) } else Modifier),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.SpaceBetween
        ) {
          Column(modifier = Modifier.weight(1f)) {
            Text(
              text = citation.title,
              style = MaterialTheme.typography.labelSmall,
              color = if (onOpenUrl != null) VerifiedTeal else TextLight,
              fontWeight = FontWeight.Medium,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis
            )
            citation.verifiedAt?.let { date ->
              Text(
                text = "Verified: $date • ${citation.sourceType.replace('_', ' ').uppercase()}",
                fontSize = 9.5.sp,
                color = TextMuted
              )
            }
          }
          if (onOpenUrl != null) {
            Spacer(modifier = Modifier.width(6.dp))
            Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = "Open Source Link", tint = VerifiedTeal, modifier = Modifier.size(13.dp))
          }
        }
      }
    }
  }
}

@Composable
fun AttachedPlanCard(
  plan: TravelPlan,
  onInspectPlan: (TravelPlan) -> Unit
) {
  Surface(
    shape = RoundedCornerShape(14.dp),
    color = RoamingCardSurface,
    border = BorderStroke(1.dp, RoamingBorder),
    modifier = Modifier.fillMaxWidth().testTag("attached_plan_card_${plan.id}")
  ) {
    Column(modifier = Modifier.padding(12.dp)) {
      Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
        Text(plan.title, style = MaterialTheme.typography.titleSmall, color = TextLight, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
        Spacer(modifier = Modifier.width(8.dp))
        Surface(
          color = if (plan.budgetBreakdown.isOverBudget) StatusRed.copy(alpha = 0.2f) else RoamingTeal,
          shape = RoundedCornerShape(6.dp)
        ) {
          Text(
            if (plan.budgetBreakdown.isOverBudget) "Over Budget" else "Within Budget",
            color = if (plan.budgetBreakdown.isOverBudget) ChartCoral else VerifiedTeal,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
          )
        }
      }
      Spacer(modifier = Modifier.height(4.dp))
      Text(
        "${plan.durationDays} Days • Est. ₹${plan.budgetBreakdown.totalEstimatedCostInr}",
        style = MaterialTheme.typography.bodySmall,
        color = TextMuted
      )
      if (plan.mandatoryAttractionsIncluded.isNotEmpty()) {
        Spacer(modifier = Modifier.height(3.dp))
        Text("Includes: " + plan.mandatoryAttractionsIncluded.take(3).joinToString(", "), style = MaterialTheme.typography.labelSmall, color = VerifiedTeal)
      }
      Spacer(modifier = Modifier.height(10.dp))
      Button(
        onClick = { onInspectPlan(plan) },
        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("open_itinerary_plan_button"),
        colors = ButtonDefaults.buttonColors(containerColor = RoamingOrange),
        shape = RoundedCornerShape(10.dp)
      ) {
        Icon(Icons.Default.Map, contentDescription = null, tint = Color.White, modifier = Modifier.size(16.dp))
        Spacer(modifier = Modifier.width(6.dp))
        Text("View Day-by-Day Itinerary", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 13.sp)
      }
    }
  }
}

@Composable
fun AiThinkingMessageBubble(statusText: String) {
  Row(verticalAlignment = Alignment.Top, modifier = Modifier.fillMaxWidth(0.92f).testTag("ai_thinking_bubble")) {
    Box(
      modifier = Modifier
        .size(34.dp)
        .clip(CircleShape)
        .background(Brush.linearGradient(colors = listOf(RoamingPurpleAi, VerifiedTeal))),
      contentAlignment = Alignment.Center
    ) {
      Icon(Icons.Default.AutoAwesome, contentDescription = "Thinking", tint = Color.White, modifier = Modifier.size(18.dp))
    }
    Spacer(modifier = Modifier.width(10.dp))
    Card(
      shape = RoundedCornerShape(topStart = 16.dp, topEnd = 16.dp, bottomStart = 4.dp, bottomEnd = 16.dp),
      colors = CardDefaults.cardColors(containerColor = RoamingCard),
      border = BorderStroke(1.dp, RoamingBorder)
    ) {
      Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp)) {
        BouncingDotsIndicator(dotColor = VerifiedTeal)
        Spacer(modifier = Modifier.height(6.dp))
        Text(statusText, style = MaterialTheme.typography.labelSmall, color = TextMuted)
      }
    }
  }
}

@Composable
fun BouncingDotsIndicator(dotColor: Color, modifier: Modifier = Modifier) {
  val dotSize = 8.dp
  val infiniteTransition = rememberInfiniteTransition(label = "dots_bounce")
  val dot1Offset by infiniteTransition.animateFloat(
    initialValue = 0f,
    targetValue = -8f,
    animationSpec = infiniteRepeatable(animation = tween(400, easing = FastOutSlowInEasing), repeatMode = RepeatMode.Reverse),
    label = "dot1"
  )
  val dot2Offset by infiniteTransition.animateFloat(
    initialValue = 0f,
    targetValue = -8f,
    animationSpec = infiniteRepeatable(animation = tween(400, delayMillis = 130, easing = FastOutSlowInEasing), repeatMode = RepeatMode.Reverse),
    label = "dot2"
  )
  val dot3Offset by infiniteTransition.animateFloat(
    initialValue = 0f,
    targetValue = -8f,
    animationSpec = infiniteRepeatable(animation = tween(400, delayMillis = 260, easing = FastOutSlowInEasing), repeatMode = RepeatMode.Reverse),
    label = "dot3"
  )

  Row(modifier = modifier.height(16.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
    Box(modifier = Modifier.size(dotSize).graphicsLayer { translationY = dot1Offset }.clip(CircleShape).background(dotColor))
    Box(modifier = Modifier.size(dotSize).graphicsLayer { translationY = dot2Offset }.clip(CircleShape).background(dotColor))
    Box(modifier = Modifier.size(dotSize).graphicsLayer { translationY = dot3Offset }.clip(CircleShape).background(dotColor))
  }
}

@Composable
fun SuggestedPromptsRow(
  prompts: List<String>,
  onSelectPrompt: (String) -> Unit
) {
  LazyRow(
    modifier = Modifier
      .fillMaxWidth()
      .padding(horizontal = 10.dp, vertical = 6.dp)
      .testTag("suggested_prompts_row"),
    horizontalArrangement = Arrangement.spacedBy(8.dp)
  ) {
    items(prompts) { prompt ->
      SuggestionChip(
        onClick = { onSelectPrompt(prompt) },
        label = { Text(prompt, fontSize = 11.5.sp, maxLines = 1, color = TextLight) },
        icon = { Icon(Icons.Default.AutoAwesome, contentDescription = null, tint = RoamingOrange, modifier = Modifier.size(13.dp)) },
        shape = RoundedCornerShape(18.dp),
        colors = SuggestionChipDefaults.suggestionChipColors(containerColor = RoamingCard),
        border = SuggestionChipDefaults.suggestionChipBorder(enabled = true, borderColor = RoamingBorder)
      )
    }
  }
}

@Composable
fun ChatInputBar(
  inputText: String,
  onInputChange: (String) -> Unit,
  onSend: () -> Unit,
  isThinking: Boolean
) {
  val canSend = inputText.isNotBlank() && !isThinking
  Surface(
    color = RoamingNavyMid,
    tonalElevation = 0.dp,
    modifier = Modifier
      .fillMaxWidth()
      .testTag("chat_bottom_input_bar")
  ) {
    Row(
      modifier = Modifier
        .fillMaxWidth()
        .padding(horizontal = 12.dp, vertical = 8.dp)
        .navigationBarsPadding()
        .imePadding(),
      verticalAlignment = Alignment.CenterVertically
    ) {
      OutlinedTextField(
        value = inputText,
        onValueChange = onInputChange,
        placeholder = { Text("Describe destination or budget...", fontSize = 13.sp, color = TextMuted) },
        modifier = Modifier.weight(1f).testTag("chat_input_field"),
        shape = RoundedCornerShape(24.dp),
        maxLines = 4,
        trailingIcon = {
          if (inputText.isNotEmpty()) {
            IconButton(onClick = { onInputChange("") }, modifier = Modifier.size(48.dp)) {
              Icon(Icons.Default.Clear, contentDescription = "Clear", tint = TextMuted, modifier = Modifier.size(18.dp))
            }
          }
        },
        colors = OutlinedTextFieldDefaults.colors(
          focusedContainerColor = RoamingCardSurface,
          unfocusedContainerColor = RoamingCardSurface,
          focusedBorderColor = VerifiedTeal,
          unfocusedBorderColor = RoamingBorder,
          focusedTextColor = TextLight,
          unfocusedTextColor = TextLight
        )
      )
      Spacer(modifier = Modifier.width(8.dp))
      IconButton(
        onClick = onSend,
        enabled = canSend,
        modifier = Modifier
          .size(48.dp)
          .clip(CircleShape)
          .background(if (canSend) RoamingOrange else RoamingCard)
          .testTag("chat_send_button")
      ) {
        Icon(
          Icons.AutoMirrored.Filled.Send,
          contentDescription = "Send message",
          tint = if (canSend) Color.White else TextMuted,
          modifier = Modifier.size(20.dp)
        )
      }
    }
  }
}

@Preview(name = "Travel Assistant Chat Preview", showBackground = true)
@Composable
fun TravelAssistantChatViewPreview() {
  MyApplicationTheme {
    TravelAssistantChatView(
      chatMessages = listOf(
        AiChatMessage(
          messageId = "prev_1",
          sender = "ASSISTANT",
          text = "Hello! I'm your RoamingIQ Travel Assistant. Where would you like to travel?",
          suggestedPrompts = listOf("3 Days in Goa under ₹8,000", "Weekend in Gokarna")
        ),
        AiChatMessage(
          messageId = "prev_2",
          sender = "USER",
          text = "Plan a 4-day Gokarna trip for 4 under ₹20,000"
        )
      ),
      currentPrefs = TravelPreferences(destination = "Gokarna", durationDays = 4, travellersCount = 4, budgetInr = 20000),
      isAiThinking = false,
      inputText = "",
      onInputChange = {},
      onSendMessage = {},
      onSelectPrompt = {},
      onInspectPlan = {},
      onOpenPreferences = {}
    )
  }
}
