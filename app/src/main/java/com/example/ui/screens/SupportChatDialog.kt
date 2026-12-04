package com.example.ui.screens

import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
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
import com.example.util.CsvExportHelper
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun SupportChatDialog(
  conversation: SupportConversation,
  actorRole: String = "ADMIN", // "ADMIN", "CUSTOMER", or "OPERATOR"
  onDismiss: () -> Unit
) {
  val context = LocalContext.current
  val coroutineScope = rememberCoroutineScope()
  val isAdminActor = actorRole.uppercase() in listOf("ADMIN", "SUPERADMIN")

  var activeConversation by remember(conversation.conversationId) { mutableStateOf(conversation) }
  var messageText by remember { mutableStateOf("") }
  var isPrivateNoteToggle by remember { mutableStateOf(false) }
  var conversationStatus by remember { mutableStateOf(conversation.status) }
  var isLoadingThread by remember { mutableStateOf(false) }
  var loadError by remember { mutableStateOf<String?>(null) }
  var isSending by remember { mutableStateOf(false) }
  var isUpdatingStatus by remember { mutableStateOf(false) }
  val listState = rememberLazyListState()

  suspend fun reloadThreadDetail(showSpinner: Boolean = false) {
    if (showSpinner) isLoadingThread = true
    loadError = null
    RoamingRepository.fetchSupportThreadDetailFromBackend(conversation.conversationId)
      .onSuccess { detail ->
        activeConversation = detail
        conversationStatus = detail.status
        conversation.status = detail.status
        conversation.messageCount = detail.messages.size
      }
      .onFailure { err ->
        loadError = err.message ?: "Unable to load support conversation from server."
      }
    if (showSpinner) isLoadingThread = false
  }

  LaunchedEffect(conversation.conversationId) {
    reloadThreadDetail(showSpinner = true)
    if (!BackendClient.isUsingTestOverride()) {
      while (isActive) {
        delay(8000L)
        reloadThreadDetail(showSpinner = false)
      }
    }
  }

  // Filter messages: Customers and Operators must NEVER see private admin notes!
  val visibleMessages = remember(activeConversation, activeConversation.messages.size, isPrivateNoteToggle, isAdminActor) {
    if (!isAdminActor) {
      activeConversation.messages.filter { !it.isPrivateNote }
    } else {
      activeConversation.messages.toList()
    }
  }

  LaunchedEffect(visibleMessages.size) {
    if (visibleMessages.isNotEmpty()) {
      listState.scrollToItem(visibleMessages.lastIndex)
    }
  }

  val statusOptions = listOf("OPEN", "WAITING_FOR_CUSTOMER", "IN_PROGRESS", "RESOLVED", "CLOSED")

  AlertDialog(
    onDismissRequest = onDismiss,
    title = {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
      ) {
        Column(modifier = Modifier.weight(1f)) {
          Text(activeConversation.subject, fontWeight = FontWeight.Bold, fontSize = 16.sp, color = TextPrimary)
          val identityLabel = activeConversation.customerName.ifBlank { activeConversation.userId }
          Text("$identityLabel • Ref: ${activeConversation.conversationId}", fontSize = 11.sp, color = TextSecondary)
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
          IconButton(
            onClick = { coroutineScope.launch { reloadThreadDetail(showSpinner = true) } },
            modifier = Modifier.testTag("support_dialog_refresh_button")
          ) {
            Icon(Icons.Default.Refresh, contentDescription = "Refresh", tint = PrimaryTeal)
          }
          IconButton(onClick = onDismiss) {
            Icon(Icons.Default.Close, contentDescription = "Close", tint = TextSecondary)
          }
        }
      }
    },
    text = {
      Column(
        modifier = Modifier
          .fillMaxWidth()
          .heightIn(max = 500.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
      ) {
        // Status & CSV Export Header Bar
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically
        ) {
          Surface(
            color = when (conversationStatus) {
              "RESOLVED" -> StatusGreen.copy(alpha = 0.2f)
              "CLOSED" -> StatusRed.copy(alpha = 0.2f)
              else -> PrimaryTeal.copy(alpha = 0.2f)
            },
            shape = RoundedCornerShape(6.dp)
          ) {
            Text(conversationStatus, color = PrimaryTeal, fontSize = 11.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp))
          }

          if (isAdminActor) {
            OutlinedButton(
              onClick = { CsvExportHelper.exportSupportThreadsCsv(context, listOf(activeConversation)) },
              border = BorderStroke(1.dp, PrimaryTeal),
              contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
            ) {
              Icon(Icons.Default.Download, contentDescription = "Export CSV", tint = PrimaryTeal, modifier = Modifier.size(14.dp))
              Spacer(modifier = Modifier.width(4.dp))
              Text("Export Chat CSV", fontSize = 10.sp, color = PrimaryTeal)
            }
          }
        }

        if (isAdminActor) {
          Text("Update Thread Status:", fontSize = 11.sp, color = TextSecondary)
          FlowRow(
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
            modifier = Modifier.fillMaxWidth()
          ) {
            statusOptions.forEach { st ->
              val isSelected = conversationStatus.equals(st, ignoreCase = true)
              FilterChip(
                selected = isSelected,
                enabled = !isUpdatingStatus,
                onClick = {
                  if (!isUpdatingStatus && !isSelected) {
                    isUpdatingStatus = true
                    coroutineScope.launch {
                      val res = RoamingRepository.updateSupportThreadStatusWithBackend(activeConversation.conversationId, st)
                      isUpdatingStatus = false
                      res.onSuccess {
                        conversationStatus = st
                        conversation.status = st
                        activeConversation = activeConversation.copy(status = st)
                        android.os.Handler(android.os.Looper.getMainLooper()).post {
                          Toast.makeText(context, "Thread status set to $st", Toast.LENGTH_SHORT).show()
                        }
                      }.onFailure { err ->
                        android.os.Handler(android.os.Looper.getMainLooper()).post {
                          Toast.makeText(context, err.message ?: "Failed to update status", Toast.LENGTH_LONG).show()
                        }
                      }
                    }
                  }
                },
                label = { Text(st, fontSize = 9.sp) }
              )
            }
          }
        }

        if (loadError != null) {
          Surface(
            color = StatusRed.copy(alpha = 0.14f),
            shape = RoundedCornerShape(8.dp),
            border = BorderStroke(1.dp, StatusRed.copy(alpha = 0.5f)),
            modifier = Modifier.fillMaxWidth().testTag("support_dialog_error_banner")
          ) {
            Row(
              modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically
            ) {
              Text(loadError ?: "Unable to sync thread.", color = StatusRed, fontSize = 11.sp, modifier = Modifier.weight(1f))
              TextButton(onClick = { coroutineScope.launch { reloadThreadDetail(showSpinner = true) } }) {
                Text("Retry", color = ElectricOrange, fontSize = 11.sp, fontWeight = FontWeight.Bold)
              }
            }
          }
        }

        HorizontalDivider(color = CardBorder)

        // Chronological Message History Stream
        if (isLoadingThread && visibleMessages.isEmpty()) {
          Box(
            modifier = Modifier
              .fillMaxWidth()
              .weight(1f)
              .background(DarkNavyBg, RoundedCornerShape(10.dp)),
            contentAlignment = Alignment.Center
          ) {
            CircularProgressIndicator(color = ElectricOrange)
          }
        } else {
          LazyColumn(
            state = listState,
            modifier = Modifier
              .fillMaxWidth()
              .weight(1f, fill = false)
              .heightIn(min = 180.dp, max = 320.dp)
              .background(DarkNavyBg, RoundedCornerShape(10.dp))
              .padding(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
          ) {
            if (visibleMessages.isEmpty()) {
              item {
                Box(modifier = Modifier.fillMaxWidth().padding(vertical = 24.dp), contentAlignment = Alignment.Center) {
                  Text("No messages in this support thread yet.", fontSize = 12.sp, color = TextSecondary)
                }
              }
            }
            items(visibleMessages, key = { it.messageId }) { msg ->
              val isFromAdmin = msg.isAdmin
              val isPrivate = msg.isPrivateNote

              val cardBg = when {
                isPrivate -> Color(0xFF451A03) // Dark Amber for Private Note
                isFromAdmin -> DarkNavyCard
                else -> DarkNavySecondary
              }

              val cardBorderColor = when {
                isPrivate -> Color(0xFFF59E0B)
                isFromAdmin -> PrimaryTeal
                else -> CardBorder
              }

              Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = if (isFromAdmin && !isPrivate) Arrangement.End else Arrangement.Start
              ) {
                Card(
                  shape = RoundedCornerShape(12.dp),
                  colors = CardDefaults.cardColors(containerColor = cardBg),
                  border = BorderStroke(1.dp, cardBorderColor),
                  modifier = Modifier.widthIn(max = 280.dp)
                ) {
                  Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(
                      modifier = Modifier.fillMaxWidth(),
                      horizontalArrangement = Arrangement.SpaceBetween,
                      verticalAlignment = Alignment.CenterVertically
                    ) {
                      Text(
                        if (isPrivate) "PRIVATE ADMIN NOTE" else msg.senderName,
                        fontWeight = FontWeight.Bold,
                        fontSize = 11.sp,
                        color = if (isPrivate) Color(0xFFF59E0B) else if (isFromAdmin) PrimaryTeal else TextPrimary
                      )
                      Text(msg.timestamp, fontSize = 9.sp, color = TextMuted)
                    }

                    Text(msg.text, fontSize = 12.sp, color = TextPrimary)

                    if (msg.proposalAttachment != null) {
                      val prop = msg.proposalAttachment
                      var isCreatingProposalBooking by remember { mutableStateOf(false) }
                      var pendingProposalUpiBooking by remember { mutableStateOf<BookingRecord?>(null) }

                      Card(
                        shape = RoundedCornerShape(8.dp),
                        colors = CardDefaults.cardColors(containerColor = DarkNavyBg),
                        modifier = Modifier.fillMaxWidth().padding(top = 6.dp).border(1.dp, ElectricOrange, RoundedCornerShape(8.dp))
                      ) {
                        Column(modifier = Modifier.padding(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                          Surface(shape = RoundedCornerShape(4.dp), color = ElectricOrange) {
                            Text("OFFICIAL PROPOSAL", fontSize = 9.sp, fontWeight = FontWeight.Bold, color = Color.White, modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp))
                          }
                          Text(prop.title, fontWeight = FontWeight.Bold, fontSize = 13.sp, color = TextPrimary)
                          Text("${prop.durationDays} Days • ₹${prop.totalPriceInr} Total", fontWeight = FontWeight.Bold, fontSize = 13.sp, color = ElectricOrange)
                          Text("Stay: ${prop.accommodationSummary}", fontSize = 11.sp, color = TextSecondary)
                          Text("Transport: ${prop.transportSummary}", fontSize = 11.sp, color = TextSecondary)

                          if (actorRole.equals("CUSTOMER", ignoreCase = true) && prop.status != "ACCEPTED") {
                            Button(
                              onClick = {
                                isCreatingProposalBooking = true
                                coroutineScope.launch {
                                  val guest = RoamingRepository.currentSessionUser?.displayName ?: "Traveler"
                                  val res = RoamingRepository.createBookingWithBackend(
                                    itemId = prop.requestId,
                                    itemTitle = "${prop.destination} - ${prop.title}",
                                    category = "PACKAGE",
                                    operatorId = "op_packages",
                                    travelDate = "2026-11-28",
                                    quantity = prop.travellersCount.coerceAtLeast(1),
                                    guestName = guest,
                                    amountInr = prop.totalPriceInr,
                                    paymentMode = "GOOGLE_PAY_DIRECT_UPI",
                                    notes = "Accepted proposal ${prop.proposalId}",
                                    datesSubtitleOverride = "${prop.durationDays} Days • ${prop.travellersCount} Travelers"
                                  )
                                  isCreatingProposalBooking = false
                                  res.onSuccess { backendBooking ->
                                    pendingProposalUpiBooking = backendBooking
                                  }.onFailure { err ->
                                    Toast.makeText(context, err.message ?: "Unable to accept proposal.", Toast.LENGTH_LONG).show()
                                  }
                                }
                              },
                              enabled = !isCreatingProposalBooking,
                              colors = ButtonDefaults.buttonColors(containerColor = ElectricOrange),
                              shape = RoundedCornerShape(6.dp),
                              modifier = Modifier.fillMaxWidth().padding(top = 4.dp)
                            ) {
                              if (isCreatingProposalBooking) {
                                CircularProgressIndicator(modifier = Modifier.size(14.dp), color = Color.White, strokeWidth = 2.dp)
                              } else {
                                Text("Accept Proposal & Pay", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                              }
                            }
                          } else if (prop.status == "ACCEPTED") {
                            Text("✔ Proposal Submitted (Awaiting Reconciliation)", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = VibrantTeal)
                          }
                        }
                      }

                      pendingProposalUpiBooking?.let { upiBooking ->
                        DirectUpiPaymentDialog(
                          booking = upiBooking,
                          onPaymentSubmitted = { txn ->
                            prop.status = "ACCEPTED"
                            pendingProposalUpiBooking = null
                            Toast.makeText(context, "Google Pay payment ${txn.verificationStatus} (${txn.transactionId}).", Toast.LENGTH_LONG).show()
                          },
                          onDismiss = { pendingProposalUpiBooking = null }
                        )
                      }
                    }
                  }
                }
              }
            }
          }
        }

        HorizontalDivider(color = CardBorder)

        // Messaging Input Bar
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
          if (isAdminActor) {
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically
            ) {
              Text(
                if (isPrivateNoteToggle) "Mode: Private Admin Note (Hidden from User)" else "Mode: Public Reply",
                fontSize = 11.sp,
                color = if (isPrivateNoteToggle) Color(0xFFF59E0B) else PrimaryTeal
              )
              Switch(
                checked = isPrivateNoteToggle,
                onCheckedChange = { isPrivateNoteToggle = it },
                modifier = Modifier.testTag("support_private_note_switch")
              )
            }
          }

          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
          ) {
            OutlinedTextField(
              value = messageText,
              onValueChange = { messageText = it },
              placeholder = { Text(if (isPrivateNoteToggle) "Write private note..." else "Type reply...", fontSize = 12.sp) },
              modifier = Modifier.weight(1f).testTag("support_reply_input"),
              singleLine = true
            )

            Button(
              onClick = {
                val trimmed = messageText.trim()
                if (trimmed.isNotBlank() && !isSending) {
                  isSending = true
                  coroutineScope.launch {
                    val requestedStatus = when {
                      isAdminActor && !isPrivateNoteToggle -> "WAITING_FOR_CUSTOMER"
                      !isAdminActor -> "OPEN"
                      else -> null
                    }
                    val res = RoamingRepository.replySupportThreadWithBackend(
                      threadId = activeConversation.conversationId,
                      messageText = trimmed,
                      isInternalNote = isPrivateNoteToggle && isAdminActor,
                      newStatus = requestedStatus
                    )
                    isSending = false
                    res.onSuccess { newMsg ->
                      val nextMsgs = (activeConversation.messages.filterNot { it.messageId == newMsg.messageId } + newMsg).toMutableList()
                      val syncedStatus = RoamingRepository.supportConversations
                        .find { it.conversationId == activeConversation.conversationId }
                        ?.status
                        ?.takeIf { it.isNotBlank() }
                        ?: requestedStatus
                        ?: conversationStatus
                      conversationStatus = syncedStatus
                      conversation.status = syncedStatus
                      activeConversation = activeConversation.copy(
                        status = syncedStatus,
                        messages = nextMsgs,
                        messageCount = nextMsgs.size
                      )
                      messageText = ""
                      android.os.Handler(android.os.Looper.getMainLooper()).post {
                        Toast.makeText(context, "Message sent!", Toast.LENGTH_SHORT).show()
                      }
                    }.onFailure { err ->
                      android.os.Handler(android.os.Looper.getMainLooper()).post {
                        Toast.makeText(context, err.message ?: "Unable to send reply.", Toast.LENGTH_LONG).show()
                      }
                    }
                  }
                }
              },
              enabled = !isSending,
              colors = ButtonDefaults.buttonColors(
                containerColor = if (isPrivateNoteToggle) Color(0xFFF59E0B) else PrimaryTeal
              ),
              modifier = Modifier.testTag("support_reply_send_button")
            ) {
              if (isSending) {
                CircularProgressIndicator(modifier = Modifier.size(16.dp), color = DarkNavyBg, strokeWidth = 2.dp)
              } else {
                Icon(Icons.Default.Send, contentDescription = "Send", tint = DarkNavyBg, modifier = Modifier.size(16.dp))
              }
            }
          }
        }
      }
    },
    confirmButton = {
      TextButton(onClick = onDismiss) { Text("Done", fontWeight = FontWeight.Bold) }
    }
  )
}
