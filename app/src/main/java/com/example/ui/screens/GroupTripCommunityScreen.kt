package com.example.ui.screens

import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.data.*
import com.example.ui.theme.*
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GroupTripCommunityScreen(
  groupTripId: String = "gt_goa_dec",
  tripTitle: String = "Group Trip Community",
  departureDate: String = "",
  destination: String = "",
  onBack: () -> Unit
) {
  val context = LocalContext.current
  val coroutineScope = rememberCoroutineScope()
  var activeTab by remember { mutableIntStateOf(0) } // 0: Discussion & Notices, 1: Participants
  var messageInput by remember { mutableStateOf("") }
  var isLoading by remember { mutableStateOf(true) }
  var isSending by remember { mutableStateOf(false) }
  var loadError by remember { mutableStateOf<String?>(null) }
  var community by remember { mutableStateOf<GroupTripCommunity?>(null) }

  suspend fun refreshGroupTrip() {
    isLoading = true
    loadError = null
    RoamingRepository.fetchGroupTripCommunityFromBackend(groupTripId)
      .onSuccess { fetched ->
        community = fetched
      }
      .onFailure { err ->
        loadError = err.message ?: "Unable to load group trip community."
      }
    isLoading = false
  }

  LaunchedEffect(groupTripId) {
    refreshGroupTrip()
  }

  val members = community?.members ?: emptyList()
  val announcements = community?.announcements ?: emptyList()
  val groupMessages = community?.messages ?: emptyList()
  val displayTitle = community?.tripTitle?.ifBlank { tripTitle } ?: tripTitle
  val displayDestination = community?.destination?.ifBlank { destination } ?: destination
  val displayDeparture = community?.departureDate?.ifBlank { departureDate } ?: departureDate
  val confirmedCount = community?.confirmedCount ?: members.size
  val isAuthorizedMember = community?.isAuthorizedMember == true

  Scaffold(
    topBar = {
      TopAppBar(
        title = {
          Column {
            Text(displayTitle, fontWeight = FontWeight.Bold, fontSize = 16.sp, color = TextPrimary, maxLines = 1)
            val subtitleParts = buildList {
              if (displayDestination.isNotBlank()) add(displayDestination)
              if (displayDeparture.isNotBlank()) add("Departs $displayDeparture")
              add("$confirmedCount Confirmed")
            }
            Text(subtitleParts.joinToString(" • "), fontSize = 11.sp, color = TealAccent)
          }
        },
        navigationIcon = {
          IconButton(onClick = onBack, modifier = Modifier.testTag("group_trip_back")) {
            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = TextPrimary)
          }
        },
        colors = TopAppBarDefaults.topAppBarColors(containerColor = DarkNavyBg)
      )
    }
  ) { padding ->
    Column(
      modifier = Modifier
        .fillMaxSize()
        .padding(padding)
        .background(DarkNavyBg)
    ) {
      Surface(
        color = DarkNavyCard,
        border = BorderStroke(1.dp, CardBorder),
        modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 8.dp),
        shape = RoundedCornerShape(12.dp)
      ) {
        Row(
          modifier = Modifier.padding(12.dp),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically
        ) {
          Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Icon(Icons.Default.AccessTime, contentDescription = null, tint = AccentGold, modifier = Modifier.size(18.dp))
            Column {
              Text("Departure Schedule", fontSize = 10.5.sp, color = TextSecondary)
              Text(
                if (displayDeparture.isNotBlank()) "Departs $displayDeparture" else "Confirmed Departure Group",
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold,
                color = AccentGold
              )
            }
          }
          Surface(
            shape = RoundedCornerShape(8.dp),
            color = PrimaryTeal.copy(alpha = 0.2f)
          ) {
            Text(
              "$confirmedCount Confirmed",
              color = PrimaryTeal,
              fontSize = 11.sp,
              fontWeight = FontWeight.Bold,
              modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
            )
          }
        }
      }

      if (isLoading) {
        Box(modifier = Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
          CircularProgressIndicator(color = ElectricOrange)
        }
      } else if (loadError != null || community == null || !isAuthorizedMember) {
        Box(modifier = Modifier.weight(1f).fillMaxWidth().padding(18.dp), contentAlignment = Alignment.Center) {
          Card(
            shape = RoundedCornerShape(14.dp),
            colors = CardDefaults.cardColors(containerColor = DarkNavyCard),
            border = BorderStroke(1.dp, if (loadError != null) StatusRed.copy(alpha = 0.5f) else AccentGold.copy(alpha = 0.4f)),
            modifier = Modifier.fillMaxWidth()
          ) {
            Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
              Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Default.Lock, contentDescription = null, tint = if (loadError != null) StatusRed else AccentGold)
                Text(
                  if (loadError != null) "Unable to Load Group Community" else "Confirmed Booking Required",
                  fontWeight = FontWeight.Bold,
                  fontSize = 15.sp,
                  color = TextPrimary
                )
              }
              Text(
                loadError ?: "Only travelers with a confirmed RoamingIQ booking for this departure can view discussions and participant lists.",
                fontSize = 12.5.sp,
                color = TextSecondary
              )
              if (loadError != null) {
                TextButton(onClick = { coroutineScope.launch { refreshGroupTrip() } }) {
                  Text("Retry", color = ElectricOrange)
                }
              }
            }
          }
        }
      } else {
        TabRow(
          selectedTabIndex = activeTab,
          containerColor = DarkNavySecondary,
          contentColor = PrimaryTeal
        ) {
          Tab(
            selected = activeTab == 0,
            onClick = { activeTab = 0 },
            text = { Text("Discussion & Notices", fontSize = 12.sp, fontWeight = FontWeight.SemiBold) }
          )
          Tab(
            selected = activeTab == 1,
            onClick = { activeTab = 1 },
            text = { Text("Participants (${members.size})", fontSize = 12.sp, fontWeight = FontWeight.SemiBold) }
          )
        }

        when (activeTab) {
          0 -> {
            Column(modifier = Modifier.weight(1f).fillMaxWidth()) {
              LazyColumn(
                modifier = Modifier
                  .weight(1f)
                  .fillMaxWidth()
                  .padding(horizontal = 14.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
              ) {
                items(announcements, key = { it.id }) { ann ->
                  Card(
                    shape = RoundedCornerShape(12.dp),
                    colors = CardDefaults.cardColors(containerColor = AccentGold.copy(alpha = 0.15f)),
                    border = BorderStroke(1.dp, AccentGold.copy(alpha = 0.4f))
                  ) {
                    Row(
                      modifier = Modifier.padding(12.dp),
                      horizontalArrangement = Arrangement.spacedBy(10.dp),
                      verticalAlignment = Alignment.Top
                    ) {
                      Icon(Icons.Default.PushPin, contentDescription = null, tint = AccentGold, modifier = Modifier.size(18.dp))
                      Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(ann.title, fontWeight = FontWeight.Bold, fontSize = 13.sp, color = TextPrimary)
                        Text(ann.content, fontSize = 12.sp, color = TextSecondary, lineHeight = 16.sp)
                        Text("Posted by ${ann.authorName} • ${ann.timestamp}", fontSize = 10.sp, color = AccentGold)
                      }
                    }
                  }
                }

                if (groupMessages.isEmpty()) {
                  item {
                    Box(modifier = Modifier.fillMaxWidth().padding(vertical = 24.dp), contentAlignment = Alignment.Center) {
                      Text("No group messages yet. Start the discussion!", fontSize = 12.5.sp, color = TextSecondary)
                    }
                  }
                }

                items(groupMessages, key = { it.id }) { msg ->
                  Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = if (msg.isMe) Alignment.End else Alignment.Start
                  ) {
                    if (!msg.isMe) {
                      Text(
                        msg.senderName,
                        fontSize = 11.sp,
                        color = TealAccent,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(bottom = 2.dp, start = 4.dp)
                      )
                    }
                    Surface(
                      shape = RoundedCornerShape(12.dp),
                      color = if (msg.isMe) ElectricOrange else DarkNavySecondary
                    ) {
                      Column(modifier = Modifier.padding(10.dp)) {
                        Text(msg.messageText, fontSize = 13.sp, color = if (msg.isMe) Color.White else TextPrimary)
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                          msg.timestamp,
                          fontSize = 9.sp,
                          color = if (msg.isMe) Color.White.copy(alpha = 0.7f) else TextSecondary,
                          modifier = Modifier.align(Alignment.End)
                        )
                      }
                    }
                  }
                }
              }

              Surface(
                color = DarkNavyCard,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 6.dp)
              ) {
                Row(
                  modifier = Modifier.fillMaxWidth(),
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                  OutlinedTextField(
                    value = messageInput,
                    onValueChange = { messageInput = it },
                    placeholder = { Text("Message group trip travelers...", fontSize = 13.sp, color = TextSecondary) },
                    modifier = Modifier.weight(1f).testTag("group_chat_input"),
                    shape = RoundedCornerShape(20.dp),
                    singleLine = true
                  )
                  IconButton(
                    onClick = {
                      val pendingText = messageInput.trim()
                      if (pendingText.isNotBlank() && !isSending) {
                        isSending = true
                        coroutineScope.launch {
                          val packageKey = community?.packageId?.ifBlank { groupTripId } ?: groupTripId
                          val res = RoamingRepository.postGroupTripMessageWithBackend(
                            packageId = packageKey,
                            messageText = pendingText
                          )
                          isSending = false
                          res.onSuccess { posted ->
                            community = community?.let { it.copy(messages = it.messages + posted) }
                            messageInput = ""
                          }.onFailure { err ->
                            Toast.makeText(
                              context,
                              err.message ?: "Unable to post message.",
                              Toast.LENGTH_LONG
                            ).show()
                          }
                        }
                      }
                    },
                    modifier = Modifier.background(ElectricOrange, CircleShape).size(42.dp).testTag("group_chat_send_button")
                  ) {
                    if (isSending) {
                      CircularProgressIndicator(modifier = Modifier.size(16.dp), color = Color.White, strokeWidth = 2.dp)
                    } else {
                      Icon(Icons.AutoMirrored.Filled.Send, contentDescription = "Send", tint = Color.White, modifier = Modifier.size(18.dp))
                    }
                  }
                }
              }
            }
          }

          1 -> {
            LazyColumn(
              modifier = Modifier.fillMaxSize().padding(14.dp),
              verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
              item {
                Text("Confirmed Travelers for this Departure", fontWeight = FontWeight.Bold, fontSize = 14.sp, color = TextPrimary)
                Text("Only verified travelers with confirmed RoamingIQ bookings are admitted.", fontSize = 11.sp, color = TextSecondary)
                Spacer(modifier = Modifier.height(6.dp))
              }
              items(members, key = { it.userId }) { member ->
                Card(
                  shape = RoundedCornerShape(12.dp),
                  colors = CardDefaults.cardColors(containerColor = DarkNavyCard),
                  border = BorderStroke(1.dp, CardBorder),
                  modifier = Modifier.fillMaxWidth()
                ) {
                  Row(
                    modifier = Modifier.padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                  ) {
                    if (member.avatarUrl.isNotBlank()) {
                      AsyncImage(
                        model = member.avatarUrl,
                        contentDescription = member.name,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.size(40.dp).clip(CircleShape).border(1.dp, TealAccent, CircleShape)
                      )
                    } else {
                      Box(
                        modifier = Modifier.size(40.dp).clip(CircleShape).background(PrimaryTeal.copy(alpha = 0.25f)).border(1.dp, TealAccent, CircleShape),
                        contentAlignment = Alignment.Center
                      ) {
                        Text(
                          member.name.take(1).uppercase().ifBlank { "T" },
                          fontWeight = FontWeight.Bold,
                          color = TealAccent
                        )
                      }
                    }
                    Column(modifier = Modifier.weight(1f)) {
                      Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(member.name, fontWeight = FontWeight.Bold, fontSize = 13.5.sp, color = TextPrimary)
                        if (member.isVerifiedTraveller) {
                          Icon(Icons.Default.Verified, contentDescription = "Verified", tint = TealAccent, modifier = Modifier.size(12.dp))
                        }
                      }
                      Text(member.role, fontSize = 11.sp, color = TextSecondary)
                    }
                    Surface(
                      shape = RoundedCornerShape(6.dp),
                      color = TealAccent.copy(alpha = 0.15f)
                    ) {
                      Text(
                        "Confirmed",
                        color = TealAccent,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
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
}
