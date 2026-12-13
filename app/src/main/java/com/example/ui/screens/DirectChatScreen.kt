package com.example.ui.screens

import android.content.Intent
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.material3.TabRowDefaults.tabIndicatorOffset
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.data.*
import com.example.ui.theme.*
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DirectChatScreen(
  onBack: () -> Unit,
  onNavigateToTravellerProfile: (String) -> Unit = {}
) {
  val context = LocalContext.current
  val coroutineScope = rememberCoroutineScope()

  // Selected sub-tab in Main Chat Hub: 0 = Messages, 1 = Requests, 2 = Find Travelers
  var selectedTab by remember { mutableIntStateOf(0) }
  var activeConversationId by remember { mutableStateOf<String?>(null) }
  var searchQuery by remember { mutableStateOf("") }
  var messageInput by remember { mutableStateOf("") }
  var isSendingMessage by remember { mutableStateOf(false) }

  // State flows
  val repositoryConversations by RoamingRepository.directConversationsFlow.collectAsState()
  val connectionRequests by RoamingRepository.chatConnectionRequestsFlow.collectAsState()
  val discoverableTravelers by RoamingRepository.discoverableTravelersFlow.collectAsState()

  var conversations by remember { mutableStateOf<List<DirectConversationItem>>(emptyList()) }
  var isLoadingConversations by remember { mutableStateOf(false) }
  var conversationsError by remember { mutableStateOf<String?>(null) }

  var messagesMap by remember { mutableStateOf<Map<String, List<DirectChatMessage>>>(emptyMap()) }
  var isLoadingMessages by remember { mutableStateOf(false) }
  var messagesError by remember { mutableStateOf<String?>(null) }

  // Profile modal state
  var previewTraveler by remember { mutableStateOf<DiscoverableTraveler?>(null) }
  var connectTargetTraveler by remember { mutableStateOf<DiscoverableTraveler?>(null) }
  var connectNoteInput by remember { mutableStateOf("") }

  val currentUserId = RoamingRepository.currentSessionUser?.userId.orEmpty()
  val incomingRequests = remember(connectionRequests, currentUserId) {
    if (currentUserId.isBlank()) emptyList() else connectionRequests.filter { it.status == "PENDING" && it.receiverId == currentUserId }
  }
  val outgoingRequests = remember(connectionRequests, currentUserId) {
    if (currentUserId.isBlank()) emptyList() else connectionRequests.filter { it.senderId == currentUserId }
  }

  suspend fun refreshConversations(showSpinner: Boolean = true) {
    if (showSpinner) isLoadingConversations = true
    conversationsError = null
    RoamingRepository.fetchConversationsFromBackend()
      .onSuccess { list ->
        conversations = list
      }
      .onFailure { err ->
        conversationsError = err.message ?: "Unable to load direct conversations."
      }
    if (showSpinner) isLoadingConversations = false
  }

  suspend fun refreshMessages(convId: String, showSpinner: Boolean = true) {
    if (showSpinner) isLoadingMessages = true
    messagesError = null
    RoamingRepository.fetchConversationMessagesFromBackend(convId)
      .onSuccess { msgs ->
        messagesMap = messagesMap + (convId to msgs)
        conversations = conversations.map { c ->
          if (c.id == convId) {
            c.copy(
              unreadCount = 0,
              lastMessageText = msgs.lastOrNull()?.messageText?.ifBlank { c.lastMessageText } ?: c.lastMessageText
            )
          } else c
        }
      }
      .onFailure { err ->
        messagesError = err.message ?: "Unable to load conversation messages."
      }
    if (showSpinner) isLoadingMessages = false
  }

  BackHandler(enabled = activeConversationId != null || selectedTab != 0) {
    if (activeConversationId != null) {
      activeConversationId = null
      coroutineScope.launch { refreshConversations(showSpinner = false) }
    } else {
      selectedTab = 0
    }
  }

  LaunchedEffect(Unit) {
    refreshConversations(showSpinner = true)
  }

  LaunchedEffect(activeConversationId) {
    val convId = activeConversationId ?: return@LaunchedEffect
    refreshMessages(convId, showSpinner = true)
  }

  val activeConv = conversations.find { it.id == activeConversationId }

  // ===========================================================================
  // 1. ACTIVE CONVERSATION THREAD VIEW
  // ===========================================================================
  if (activeConv != null) {
    val currentMessages = messagesMap[activeConv.id] ?: emptyList()
    val listState = rememberLazyListState()

    LaunchedEffect(currentMessages.size) {
      if (currentMessages.isNotEmpty()) {
        listState.animateScrollToItem(currentMessages.size - 1)
      }
    }

    Scaffold(
      topBar = {
        TopAppBar(
          title = {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
              if (activeConv.otherUserAvatar.isNotBlank()) {
                AsyncImage(
                  model = activeConv.otherUserAvatar,
                  contentDescription = activeConv.otherUserName,
                  contentScale = ContentScale.Crop,
                  modifier = Modifier.size(38.dp).clip(CircleShape).border(1.5.dp, TealAccent, CircleShape)
                )
              } else {
                Box(
                  modifier = Modifier.size(38.dp).clip(CircleShape).background(PrimaryTeal.copy(alpha = 0.25f)).border(1.5.dp, TealAccent, CircleShape),
                  contentAlignment = Alignment.Center
                ) {
                  Text(
                    activeConv.otherUserName.take(1).uppercase().ifBlank { "T" },
                    fontWeight = FontWeight.Bold,
                    color = TealAccent,
                    fontSize = 16.sp
                  )
                }
              }

              Column {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                  Text(
                    activeConv.otherUserName,
                    fontWeight = FontWeight.Bold,
                    fontSize = 15.sp,
                    color = TextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                  )
                  Icon(Icons.Default.Verified, contentDescription = "Verified", tint = VerifiedTeal, modifier = Modifier.size(14.dp))
                }
                Text("Online • Active Explorer", fontSize = 11.sp, color = StatusGreen)
              }
            }
          },
          navigationIcon = {
            IconButton(
              onClick = {
                activeConversationId = null
                coroutineScope.launch { refreshConversations(showSpinner = false) }
              },
              modifier = Modifier.testTag("direct_chat_thread_back")
            ) {
              Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = TextPrimary)
            }
          },
          actions = {
            IconButton(
              onClick = {
                // Find traveler or create preview
                val traveler = discoverableTravelers.find { it.userId == activeConv.otherUserId }
                  ?: DiscoverableTraveler(
                    userId = activeConv.otherUserId,
                    name = activeConv.otherUserName,
                    username = "@${activeConv.otherUserName.lowercase().replace(" ", "_")}",
                    avatar = activeConv.otherUserAvatar,
                    bio = "Active traveler connected on RoamingIQ",
                    travelStyle = "Solo & Explorer",
                    homeCity = "Maharashtra",
                    recentDestination = "Western Ghats",
                    isVerified = true,
                    tripsCount = 4,
                    followersCount = 180
                  )
                previewTraveler = traveler
              },
              modifier = Modifier.testTag("direct_chat_view_user_profile")
            ) {
              Icon(Icons.Default.AccountCircle, contentDescription = "View Profile", tint = TealAccent)
            }
            IconButton(
              onClick = { coroutineScope.launch { refreshMessages(activeConv.id, showSpinner = true) } },
              modifier = Modifier.testTag("direct_chat_thread_refresh")
            ) {
              Icon(Icons.Default.Refresh, contentDescription = "Refresh", tint = TextSecondary)
            }
          },
          colors = TopAppBarDefaults.topAppBarColors(containerColor = DarkNavyBg)
        )
      },
      bottomBar = {
        Surface(color = DarkNavyBg, tonalElevation = 6.dp) {
          Column(
            modifier = Modifier
              .fillMaxWidth()
              .navigationBarsPadding()
              .imePadding()
              .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
          ) {
            // Quick Travel Reply Suggestions
            val quickTravelReplies = listOf(
              "Heading to Goa? 🌊",
              "Split a cab? 🚕",
              "Stay recommendations? 🏡",
              "Best time to visit? ⏰",
              "Let's plan a trek! ⛰️"
            )
            Row(
              modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
              horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
              quickTravelReplies.forEach { reply ->
                Surface(
                  color = DarkNavyCard,
                  shape = RoundedCornerShape(16.dp),
                  border = BorderStroke(1.dp, CardBorder),
                  modifier = Modifier.clickable {
                    messageInput = reply
                  }
                ) {
                  Text(
                    reply,
                    fontSize = 11.5.sp,
                    color = TealAccent,
                    fontWeight = FontWeight.Medium,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                  )
                }
              }
            }

            // Quick Emoji Reaction Bar
            val reactionEmojis = listOf("❤️", "👍", "🎒", "🏔️", "🌊", "🔥", "📸")
            Row(
              modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
              horizontalArrangement = Arrangement.spacedBy(8.dp),
              verticalAlignment = Alignment.CenterVertically
            ) {
              Text("React:", fontSize = 11.sp, color = TextMuted)
              reactionEmojis.forEach { emoji ->
                Surface(
                  color = DarkNavyCard,
                  shape = CircleShape,
                  border = BorderStroke(1.dp, CardBorder),
                  modifier = Modifier.clickable {
                    val textToSend = emoji
                    coroutineScope.launch {
                      val sendRes = RoamingRepository.sendDirectChatMessageWithBackend(
                        activeConv.otherUserId,
                        textToSend
                      )
                      sendRes.onSuccess { (_, newMsg) ->
                        val updated = (messagesMap[activeConv.id] ?: emptyList()) + newMsg
                        messagesMap = messagesMap + (activeConv.id to updated)
                      }
                    }
                  }
                ) {
                  Text(emoji, fontSize = 15.sp, modifier = Modifier.padding(6.dp))
                }
              }
            }

            // Text Input & Send Row
            Row(
              modifier = Modifier.fillMaxWidth(),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
              IconButton(
                onClick = {
                  messageInput = "Checked out the RoamingIQ verified itinerary!"
                  Toast.makeText(context, "Itinerary reference attached", Toast.LENGTH_SHORT).show()
                },
                modifier = Modifier.size(38.dp)
              ) {
                Icon(Icons.Default.AttachFile, contentDescription = "Attach", tint = TextSecondary)
              }

              OutlinedTextField(
                value = messageInput,
                onValueChange = { messageInput = it },
                placeholder = { Text("Message ${activeConv.otherUserName}...", color = TextMuted, fontSize = 13.5.sp) },
                modifier = Modifier.weight(1f).testTag("direct_chat_message_input"),
                shape = RoundedCornerShape(24.dp),
                maxLines = 3,
                colors = OutlinedTextFieldDefaults.colors(
                  focusedContainerColor = DarkNavyCard,
                  unfocusedContainerColor = DarkNavyCard,
                  focusedBorderColor = TealAccent,
                  unfocusedBorderColor = CardBorder,
                  focusedTextColor = Color.White,
                  unfocusedTextColor = Color.White
                )
              )

              IconButton(
                onClick = {
                  val text = messageInput.trim()
                  if (text.isNotBlank() && !isSendingMessage) {
                    isSendingMessage = true
                    coroutineScope.launch {
                      val sendRes = RoamingRepository.sendDirectChatMessageWithBackend(
                        activeConv.otherUserId,
                        text
                      )
                      isSendingMessage = false
                      sendRes.onSuccess { (resolvedConvId, newMsg) ->
                        val updated = (messagesMap[activeConv.id] ?: emptyList()) + newMsg
                        messagesMap = messagesMap + (activeConv.id to updated)
                        conversations = conversations.map { c ->
                          if (c.id == activeConv.id) c.copy(lastMessageText = newMsg.messageText, lastMessageTime = "Just now") else c
                        }
                        messageInput = ""
                      }.onFailure { err ->
                        Toast.makeText(context, err.message ?: "Unable to send message.", Toast.LENGTH_SHORT).show()
                      }
                    }
                  }
                },
                modifier = Modifier.background(ElectricOrange, CircleShape).size(42.dp).testTag("direct_chat_send_button")
              ) {
                if (isSendingMessage) {
                  CircularProgressIndicator(modifier = Modifier.size(16.dp), color = Color.White, strokeWidth = 2.dp)
                } else {
                  Icon(Icons.AutoMirrored.Filled.Send, contentDescription = "Send", tint = Color.White, modifier = Modifier.size(18.dp))
                }
              }
            }
          }
        }
      }
    ) { padding ->
      Box(
        modifier = Modifier
          .fillMaxSize()
          .padding(padding)
          .background(DarkNavyBg)
      ) {
        if (isLoadingMessages && currentMessages.isEmpty()) {
          Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            CircularProgressIndicator(color = ElectricOrange)
          }
        } else {
          LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
          ) {
            item {
              Surface(
                color = DarkNavyCard,
                shape = RoundedCornerShape(12.dp),
                border = BorderStroke(1.dp, CardBorder),
                modifier = Modifier.fillMaxWidth().padding(bottom = 6.dp)
              ) {
                Column(
                  modifier = Modifier.padding(12.dp),
                  horizontalAlignment = Alignment.CenterHorizontally,
                  verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                  Icon(Icons.Default.Lock, contentDescription = null, tint = VerifiedTeal, modifier = Modifier.size(16.dp))
                  Text(
                    "End-to-End Traveler Conversation",
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color.White
                  )
                  Text(
                    "You and ${activeConv.otherUserName} are verified members. Keep conversations respectful and follow safety guidelines.",
                    fontSize = 10.5.sp,
                    color = TextSecondary,
                    textAlign = TextAlign.Center
                  )
                }
              }
            }

            items(currentMessages, key = { it.id }) { msg ->
              val isMe = msg.isOutgoing || (currentUserId.isNotBlank() && msg.senderId == currentUserId)
              Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = if (isMe) Arrangement.End else Arrangement.Start
              ) {
                Surface(
                  shape = RoundedCornerShape(
                    topStart = 16.dp,
                    topEnd = 16.dp,
                    bottomStart = if (isMe) 16.dp else 4.dp,
                    bottomEnd = if (isMe) 4.dp else 16.dp
                  ),
                  color = if (isMe) ElectricOrange else DarkNavyCard,
                  border = if (isMe) null else BorderStroke(1.dp, TealAccent.copy(alpha = 0.4f)),
                  modifier = Modifier.widthIn(max = 280.dp)
                ) {
                  Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
                    if (!isMe) {
                      Text(msg.senderName, fontSize = 10.5.sp, fontWeight = FontWeight.Bold, color = TealAccent)
                      Spacer(modifier = Modifier.height(2.dp))
                    }
                    Text(
                      msg.messageText,
                      fontSize = 13.5.sp,
                      color = if (isMe) Color.White else TextPrimary,
                      lineHeight = 18.sp
                    )
                    Spacer(modifier = Modifier.height(3.dp))
                    Row(
                      modifier = Modifier.align(Alignment.End),
                      verticalAlignment = Alignment.CenterVertically,
                      horizontalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                      Text(
                        msg.timestamp,
                        fontSize = 9.5.sp,
                        color = if (isMe) Color.White.copy(alpha = 0.8f) else TextMuted
                      )
                      if (isMe) {
                        Icon(
                          Icons.Default.DoneAll,
                          contentDescription = "Delivered",
                          tint = Color.White.copy(alpha = 0.9f),
                          modifier = Modifier.size(12.dp)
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
  } else {
    // ===========================================================================
    // 2. MAIN HUB VIEW (TABS: MESSAGES, REQUESTS, FIND TRAVELERS)
    // ===========================================================================
    val filteredConversations = remember(conversations, searchQuery) {
      val q = searchQuery.trim()
      if (q.isBlank()) conversations
      else conversations.filter {
        it.otherUserName.contains(q, ignoreCase = true) ||
          it.lastMessageText.contains(q, ignoreCase = true)
      }
    }

    val filteredTravelers = remember(discoverableTravelers, searchQuery) {
      val q = searchQuery.trim()
      if (q.isBlank()) discoverableTravelers
      else discoverableTravelers.filter {
        it.name.contains(q, ignoreCase = true) ||
          it.travelStyle.contains(q, ignoreCase = true) ||
          it.homeCity.contains(q, ignoreCase = true) ||
          it.recentDestination.contains(q, ignoreCase = true)
      }
    }

    Scaffold(
      topBar = {
        TopAppBar(
          title = {
            Column {
              Text("Traveler Chat & Community", fontWeight = FontWeight.Bold, fontSize = 17.sp, color = TextPrimary)
              Text("Private 1-to-1 chats & buddy requests", fontSize = 11.sp, color = TextSecondary)
            }
          },
          navigationIcon = {
            IconButton(onClick = onBack, modifier = Modifier.testTag("chat_list_back")) {
              Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = TextPrimary)
            }
          },
          actions = {
            IconButton(
              onClick = { coroutineScope.launch { refreshConversations(showSpinner = true) } },
              modifier = Modifier.testTag("chat_list_refresh_button")
            ) {
              Icon(Icons.Default.Refresh, contentDescription = "Refresh", tint = TealAccent)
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
        // Tab Row
        TabRow(
          selectedTabIndex = selectedTab,
          containerColor = DarkNavyBg,
          contentColor = ElectricOrange,
          indicator = { tabPositions ->
            TabRowDefaults.SecondaryIndicator(
              Modifier.tabIndicatorOffset(tabPositions[selectedTab]),
              color = ElectricOrange,
              height = 3.dp
            )
          }
        ) {
          Tab(
            selected = selectedTab == 0,
            onClick = { selectedTab = 0 },
            text = {
              Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                Text("Messages", fontWeight = if (selectedTab == 0) FontWeight.Bold else FontWeight.Normal)
                if (conversations.isNotEmpty()) {
                  Surface(color = DarkNavyCard, shape = CircleShape) {
                    Text("${conversations.size}", fontSize = 10.sp, color = TextSecondary, modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp))
                  }
                }
              }
            }
          )

          Tab(
            selected = selectedTab == 1,
            onClick = { selectedTab = 1 },
            text = {
              Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                Text("Requests", fontWeight = if (selectedTab == 1) FontWeight.Bold else FontWeight.Normal)
                if (incomingRequests.isNotEmpty()) {
                  Badge(containerColor = ElectricOrange) {
                    Text("${incomingRequests.size}", color = Color.White, fontSize = 10.sp)
                  }
                }
              }
            }
          )

          Tab(
            selected = selectedTab == 2,
            onClick = { selectedTab = 2 },
            text = {
              Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                Icon(Icons.Default.PersonSearch, contentDescription = null, modifier = Modifier.size(15.dp))
                Text("Find Travelers", fontWeight = if (selectedTab == 2) FontWeight.Bold else FontWeight.Normal)
              }
            }
          )
        }

        // Search bar
        OutlinedTextField(
          value = searchQuery,
          onValueChange = { searchQuery = it },
          placeholder = {
            Text(
              if (selectedTab == 2) "Search travelers by name, city, style..." else "Search conversations...",
              color = TextMuted,
              fontSize = 12.5.sp
            )
          },
          leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, tint = TealAccent, modifier = Modifier.size(18.dp)) },
          modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp).testTag("search_travelers_input"),
          shape = RoundedCornerShape(12.dp),
          colors = OutlinedTextFieldDefaults.colors(
            focusedContainerColor = DarkNavyCard,
            unfocusedContainerColor = DarkNavyCard,
            focusedBorderColor = TealAccent,
            unfocusedBorderColor = CardBorder,
            focusedTextColor = Color.White,
            unfocusedTextColor = Color.White
          )
        )

        // ---------------------------------------------------------------------
        // TAB 0: MESSAGES
        // ---------------------------------------------------------------------
        if (selectedTab == 0) {
          LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 14.dp, end = 14.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
          ) {
            if (isLoadingConversations) {
              item {
                Box(modifier = Modifier.fillMaxWidth().padding(vertical = 32.dp), contentAlignment = Alignment.Center) {
                  CircularProgressIndicator(color = ElectricOrange)
                }
              }
            } else if (filteredConversations.isEmpty()) {
              item {
                Card(
                  shape = RoundedCornerShape(14.dp),
                  colors = CardDefaults.cardColors(containerColor = DarkNavyCard),
                  border = BorderStroke(1.dp, CardBorder),
                  modifier = Modifier.fillMaxWidth()
                ) {
                  Column(
                    modifier = Modifier.padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                  ) {
                    Icon(Icons.Default.Forum, contentDescription = null, tint = TealAccent, modifier = Modifier.size(32.dp))
                    Text("No direct messages yet", fontWeight = FontWeight.Bold, color = TextPrimary, fontSize = 15.sp)
                    Text(
                      "Switch to the 'Find Travelers' tab to discover verified roamers and send connection requests.",
                      color = TextSecondary,
                      fontSize = 12.sp,
                      textAlign = TextAlign.Center
                    )
                    Button(
                      onClick = { selectedTab = 2 },
                      shape = RoundedCornerShape(10.dp),
                      colors = ButtonDefaults.buttonColors(containerColor = ElectricOrange)
                    ) {
                      Text("Find Travelers", fontWeight = FontWeight.Bold)
                    }
                  }
                }
              }
            } else {
              items(filteredConversations, key = { it.id }) { conv ->
                Card(
                  shape = RoundedCornerShape(14.dp),
                  colors = CardDefaults.cardColors(containerColor = DarkNavyCard),
                  border = BorderStroke(1.dp, CardBorder),
                  modifier = Modifier
                    .fillMaxWidth()
                    .clickable { activeConversationId = conv.id }
                    .testTag("conv_card_${conv.id}")
                ) {
                  Row(
                    modifier = Modifier.fillMaxWidth().padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                  ) {
                    if (conv.otherUserAvatar.isNotBlank()) {
                      AsyncImage(
                        model = conv.otherUserAvatar,
                        contentDescription = conv.otherUserName,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.size(46.dp).clip(CircleShape).border(1.5.dp, TealAccent, CircleShape)
                      )
                    } else {
                      Box(
                        modifier = Modifier.size(46.dp).clip(CircleShape).background(PrimaryTeal.copy(alpha = 0.25f)).border(1.5.dp, TealAccent, CircleShape),
                        contentAlignment = Alignment.Center
                      ) {
                        Text(
                          conv.otherUserName.take(1).uppercase().ifBlank { "T" },
                          fontWeight = FontWeight.Bold,
                          color = TealAccent,
                          fontSize = 18.sp
                        )
                      }
                    }

                    Column(modifier = Modifier.weight(1f)) {
                      Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(conv.otherUserName, fontWeight = FontWeight.Bold, fontSize = 14.5.sp, color = TextPrimary)
                        Text(conv.lastMessageTime, fontSize = 11.sp, color = TextSecondary)
                      }
                      Spacer(modifier = Modifier.height(3.dp))
                      Text(conv.lastMessageText, fontSize = 12.sp, color = TextSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }

                    if (conv.unreadCount > 0) {
                      Badge(containerColor = ElectricOrange) {
                        Text("${conv.unreadCount}", color = Color.White)
                      }
                    }
                  }
                }
              }
            }
          }
        }

        // ---------------------------------------------------------------------
        // TAB 1: CONNECTION REQUESTS (INCOMING & SENT)
        // ---------------------------------------------------------------------
        if (selectedTab == 1) {
          LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 14.dp, end = 14.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
          ) {
            // Incoming Requests Section
            item {
              Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Icon(Icons.Default.Inbox, contentDescription = null, tint = ElectricOrange, modifier = Modifier.size(18.dp))
                Text("Incoming Connection Requests (${incomingRequests.size})", fontWeight = FontWeight.Bold, fontSize = 14.sp, color = Color.White)
              }
            }

            if (incomingRequests.isEmpty()) {
              item {
                Card(
                  shape = RoundedCornerShape(12.dp),
                  colors = CardDefaults.cardColors(containerColor = DarkNavyCard),
                  border = BorderStroke(1.dp, CardBorder),
                  modifier = Modifier.fillMaxWidth()
                ) {
                  Text(
                    "No pending incoming connection requests.",
                    color = TextMuted,
                    fontSize = 12.sp,
                    modifier = Modifier.padding(16.dp),
                    textAlign = TextAlign.Center
                  )
                }
              }
            } else {
              items(incomingRequests, key = { it.requestId }) { req ->
                Card(
                  shape = RoundedCornerShape(14.dp),
                  colors = CardDefaults.cardColors(containerColor = DarkNavyCard),
                  border = BorderStroke(1.dp, TealAccent.copy(alpha = 0.5f)),
                  modifier = Modifier.fillMaxWidth().testTag("incoming_request_${req.requestId}")
                ) {
                  Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                      modifier = Modifier.fillMaxWidth(),
                      verticalAlignment = Alignment.CenterVertically,
                      horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                      if (req.senderAvatar.isNotBlank()) {
                        AsyncImage(
                          model = req.senderAvatar,
                          contentDescription = req.senderName,
                          contentScale = ContentScale.Crop,
                          modifier = Modifier.size(42.dp).clip(CircleShape).border(1.5.dp, TealAccent, CircleShape)
                        )
                      } else {
                        Box(
                          modifier = Modifier.size(42.dp).clip(CircleShape).background(PrimaryTeal.copy(alpha = 0.25f)),
                          contentAlignment = Alignment.Center
                        ) {
                          Text(req.senderName.take(1).uppercase(), fontWeight = FontWeight.Bold, color = TealAccent)
                        }
                      }

                      Column(modifier = Modifier.weight(1f)) {
                        Text(req.senderName, fontWeight = FontWeight.Bold, fontSize = 14.5.sp, color = Color.White)
                        Text(req.timestamp, fontSize = 11.sp, color = TextSecondary)
                      }

                      OutlinedButton(
                        onClick = {
                          val tr = discoverableTravelers.find { it.userId == req.senderId }
                            ?: DiscoverableTraveler(
                              userId = req.senderId,
                              name = req.senderName,
                              username = "@${req.senderName.lowercase().replace(" ", "_")}",
                              avatar = req.senderAvatar,
                              bio = "Fellow traveler on RoamingIQ",
                              travelStyle = "Solo & Explorer",
                              homeCity = "Maharashtra",
                              recentDestination = "Western Ghats",
                              isVerified = true,
                              tripsCount = 4,
                              followersCount = 190
                            )
                          previewTraveler = tr
                        },
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                        shape = RoundedCornerShape(8.dp),
                        border = BorderStroke(1.dp, CardBorder)
                      ) {
                        Text("View Profile", fontSize = 11.sp, color = TealAccent)
                      }
                    }

                    // Message note
                    Surface(
                      color = DarkNavyBg,
                      shape = RoundedCornerShape(8.dp),
                      modifier = Modifier.fillMaxWidth()
                    ) {
                      Text(
                        "\"${req.message}\"",
                        fontSize = 12.sp,
                        color = TextSecondary,
                        modifier = Modifier.padding(10.dp),
                        lineHeight = 16.sp
                      )
                    }

                    // Accept / Decline Action Buttons
                    Row(
                      modifier = Modifier.fillMaxWidth(),
                      horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                      Button(
                        onClick = {
                          val res = RoamingRepository.acceptChatConnectionRequest(req.requestId)
                          res.onSuccess { convItem ->
                            Toast.makeText(context, "Connected with ${req.senderName}! You can now chat.", Toast.LENGTH_SHORT).show()
                            activeConversationId = convItem.id
                          }
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = StatusGreen),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.weight(1f).testTag("accept_request_${req.requestId}")
                      ) {
                        Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Accept & Chat", fontWeight = FontWeight.Bold, fontSize = 12.sp)
                      }

                      OutlinedButton(
                        onClick = {
                          RoamingRepository.declineChatConnectionRequest(req.requestId)
                          Toast.makeText(context, "Request declined", Toast.LENGTH_SHORT).show()
                        },
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, BorderMidnight),
                        modifier = Modifier.weight(1f).testTag("decline_request_${req.requestId}")
                      ) {
                        Text("Decline", fontSize = 12.sp, color = TextSecondary)
                      }
                    }
                  }
                }
              }
            }

            item {
              Spacer(modifier = Modifier.height(10.dp))
            }

            // Sent Requests Section
            item {
              Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Icon(Icons.Default.Outbox, contentDescription = null, tint = TealAccent, modifier = Modifier.size(18.dp))
                Text("Sent Connection Requests (${outgoingRequests.size})", fontWeight = FontWeight.Bold, fontSize = 14.sp, color = Color.White)
              }
            }

            if (outgoingRequests.isEmpty()) {
              item {
                Card(
                  shape = RoundedCornerShape(12.dp),
                  colors = CardDefaults.cardColors(containerColor = DarkNavyCard),
                  border = BorderStroke(1.dp, CardBorder),
                  modifier = Modifier.fillMaxWidth()
                ) {
                  Text(
                    "No sent connection requests.",
                    color = TextMuted,
                    fontSize = 12.sp,
                    modifier = Modifier.padding(16.dp),
                    textAlign = TextAlign.Center
                  )
                }
              }
            } else {
              items(outgoingRequests, key = { it.requestId }) { sReq ->
                Card(
                  shape = RoundedCornerShape(12.dp),
                  colors = CardDefaults.cardColors(containerColor = DarkNavyCard),
                  border = BorderStroke(1.dp, CardBorder),
                  modifier = Modifier.fillMaxWidth()
                ) {
                  Row(
                    modifier = Modifier.fillMaxWidth().padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                  ) {
                    Column(modifier = Modifier.weight(1f)) {
                      Text("To: ${sReq.receiverName}", fontWeight = FontWeight.Bold, fontSize = 13.5.sp, color = Color.White)
                      Text(sReq.message, fontSize = 11.5.sp, color = TextSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                      Text(sReq.timestamp, fontSize = 10.sp, color = TextMuted)
                    }
                    Surface(
                      color = AccentOrange.copy(alpha = 0.15f),
                      shape = RoundedCornerShape(6.dp),
                      border = BorderStroke(1.dp, AccentOrange.copy(alpha = 0.5f))
                    ) {
                      Text(
                        sReq.status,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        color = AccentOrange,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                      )
                    }
                  }
                }
              }
            }
          }
        }

        // ---------------------------------------------------------------------
        // TAB 2: FIND TRAVELERS
        // ---------------------------------------------------------------------
        if (selectedTab == 2) {
          LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 14.dp, end = 14.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
          ) {
            item {
              Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Icon(Icons.Default.GroupAdd, contentDescription = null, tint = TealAccent, modifier = Modifier.size(18.dp))
                Text("Verified Explorers & Trip Buddies", fontWeight = FontWeight.Bold, fontSize = 14.sp, color = Color.White)
              }
            }

            items(filteredTravelers, key = { it.userId }) { traveler ->
              val isConnected = conversations.any { it.otherUserId == traveler.userId }
              val isPendingOutgoing = outgoingRequests.any { it.receiverId == traveler.userId && it.status == "PENDING" }

              Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = DarkNavyCard),
                border = BorderStroke(1.dp, CardBorder),
                modifier = Modifier.fillMaxWidth().testTag("traveler_card_${traveler.userId}")
              ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                  Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                  ) {
                    if (traveler.avatar.isNotBlank()) {
                      AsyncImage(
                        model = traveler.avatar,
                        contentDescription = traveler.name,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.size(52.dp).clip(CircleShape).border(1.5.dp, TealAccent, CircleShape)
                      )
                    } else {
                      Box(
                        modifier = Modifier.size(52.dp).clip(CircleShape).background(PrimaryTeal.copy(alpha = 0.25f)),
                        contentAlignment = Alignment.Center
                      ) {
                        Text(traveler.name.take(1).uppercase(), fontSize = 20.sp, fontWeight = FontWeight.Bold, color = TealAccent)
                      }
                    }

                    Column(modifier = Modifier.weight(1f)) {
                      Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(traveler.name, fontWeight = FontWeight.Bold, fontSize = 15.sp, color = Color.White)
                        if (traveler.isVerified) {
                          Icon(Icons.Default.Verified, contentDescription = "Verified", tint = VerifiedTeal, modifier = Modifier.size(15.dp))
                        }
                      }
                      Text(traveler.username, fontSize = 11.5.sp, color = VerifiedTeal)
                      Text("${traveler.homeCity} • Recent: ${traveler.recentDestination}", fontSize = 11.sp, color = TextSecondary)
                    }
                  }

                  Text(traveler.bio, fontSize = 12.sp, color = TextMuted, maxLines = 2, lineHeight = 16.sp)

                  // Tags Row
                  Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                    Surface(color = RoamingNavy, shape = RoundedCornerShape(12.dp)) {
                      Text(traveler.travelStyle, fontSize = 10.5.sp, color = ElectricOrange, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp))
                    }
                    Surface(color = RoamingNavy, shape = RoundedCornerShape(12.dp)) {
                      Text("${traveler.tripsCount} Verified Trips", fontSize = 10.5.sp, color = TealAccent, modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp))
                    }
                    Surface(color = RoamingNavy, shape = RoundedCornerShape(12.dp)) {
                      Text("${traveler.followersCount} Followers", fontSize = 10.5.sp, color = AccentGold, modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp))
                    }
                  }

                  // Action Buttons: View Profile & Connect
                  Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                  ) {
                    OutlinedButton(
                      onClick = { previewTraveler = traveler },
                      shape = RoundedCornerShape(10.dp),
                      border = BorderStroke(1.dp, BorderMidnight),
                      modifier = Modifier.weight(1f).testTag("preview_traveler_${traveler.userId}")
                    ) {
                      Icon(Icons.Default.Person, contentDescription = null, modifier = Modifier.size(14.dp), tint = TextSecondary)
                      Spacer(modifier = Modifier.width(4.dp))
                      Text("View Profile", fontSize = 12.sp, color = TextPrimary)
                    }

                    if (isConnected) {
                      Button(
                        onClick = {
                          val conv = conversations.find { it.otherUserId == traveler.userId }
                          if (conv != null) {
                            activeConversationId = conv.id
                          } else {
                            // Open thread
                            val newConvId = "conv_${traveler.userId}"
                            activeConversationId = newConvId
                          }
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = PrimaryTeal),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.weight(1f).testTag("chat_traveler_${traveler.userId}")
                      ) {
                        Icon(Icons.Default.Chat, contentDescription = null, modifier = Modifier.size(14.dp), tint = Color.White)
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Chat Now", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                      }
                    } else if (isPendingOutgoing) {
                      Surface(
                        color = DarkNavyBg,
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, CardBorder),
                        modifier = Modifier.weight(1f).height(40.dp)
                      ) {
                        Box(contentAlignment = Alignment.Center) {
                          Text("Request Sent", fontSize = 11.5.sp, color = AccentOrange, fontWeight = FontWeight.SemiBold)
                        }
                      }
                    } else {
                      Button(
                        onClick = {
                          connectTargetTraveler = traveler
                          connectNoteInput = "Hey ${traveler.name.substringBefore(" ")}, saw you enjoy ${traveler.recentDestination}! Let's connect and share travel itineraries."
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = ElectricOrange),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.weight(1f).testTag("connect_traveler_${traveler.userId}")
                      ) {
                        Icon(Icons.Default.PersonAdd, contentDescription = null, modifier = Modifier.size(14.dp), tint = Color.White)
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Connect", fontSize = 12.sp, fontWeight = FontWeight.Bold)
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

  // ===========================================================================
  // DIALOGS
  // ===========================================================================

  // 1. Send Connection Request Dialog
  if (connectTargetTraveler != null) {
    val target = connectTargetTraveler!!
    AlertDialog(
      onDismissRequest = { connectTargetTraveler = null },
      title = {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          Icon(Icons.Default.PersonAdd, contentDescription = null, tint = ElectricOrange)
          Text("Connect with ${target.name}", fontWeight = FontWeight.Bold, fontSize = 16.sp, color = Color.White)
        }
      },
      text = {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
          Text(
            "Send a travel connection request to ${target.name}. Once accepted, you can chat in 1-to-1 threads and plan trips together.",
            fontSize = 12.sp,
            color = TextSecondary
          )
          OutlinedTextField(
            value = connectNoteInput,
            onValueChange = { connectNoteInput = it },
            label = { Text("Introductory Note") },
            modifier = Modifier.fillMaxWidth().testTag("connection_note_input"),
            maxLines = 3
          )
        }
      },
      confirmButton = {
        Button(
          onClick = {
            val res = RoamingRepository.sendChatConnectionRequest(
              receiverId = target.userId,
              receiverName = target.name,
              receiverAvatar = target.avatar,
              message = connectNoteInput
            )
            res.onSuccess {
              Toast.makeText(context, "Connection request sent to ${target.name}!", Toast.LENGTH_SHORT).show()
              connectTargetTraveler = null
            }
          },
          colors = ButtonDefaults.buttonColors(containerColor = ElectricOrange),
          modifier = Modifier.testTag("submit_connection_request_button")
        ) {
          Text("Send Request", fontWeight = FontWeight.Bold)
        }
      },
      dismissButton = {
        TextButton(onClick = { connectTargetTraveler = null }) { Text("Cancel", color = TextSecondary) }
      },
      containerColor = MidnightCardElevated
    )
  }

  // 2. Traveler Profile Preview Dialog
  if (previewTraveler != null) {
    val tr = previewTraveler!!
    AlertDialog(
      onDismissRequest = { previewTraveler = null },
      title = {
        Row(
          modifier = Modifier.fillMaxWidth(),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.SpaceBetween
        ) {
          Text("Traveler Profile", fontWeight = FontWeight.Bold, fontSize = 17.sp, color = Color.White)
          Surface(color = VerifiedTeal.copy(alpha = 0.15f), shape = RoundedCornerShape(8.dp)) {
            Text("Verified Roamer", fontSize = 10.sp, color = VerifiedTeal, fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp))
          }
        }
      },
      text = {
        Column(
          modifier = Modifier.fillMaxWidth(),
          horizontalAlignment = Alignment.CenterHorizontally,
          verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
          if (tr.avatar.isNotBlank()) {
            AsyncImage(
              model = tr.avatar,
              contentDescription = tr.name,
              contentScale = ContentScale.Crop,
              modifier = Modifier.size(68.dp).clip(CircleShape).border(2.dp, TealAccent, CircleShape)
            )
          } else {
            Box(
              modifier = Modifier.size(68.dp).clip(CircleShape).background(PrimaryTeal.copy(alpha = 0.25f)),
              contentAlignment = Alignment.Center
            ) {
              Text(tr.name.take(1).uppercase(), fontSize = 26.sp, fontWeight = FontWeight.Bold, color = TealAccent)
            }
          }

          Text(tr.name, fontWeight = FontWeight.Bold, fontSize = 17.sp, color = Color.White)
          Text("${tr.username} • ${tr.homeCity}", fontSize = 12.sp, color = TextSecondary)
          Text("\"${tr.bio}\"", fontSize = 12.5.sp, color = TextMuted, textAlign = TextAlign.Center)

          HorizontalDivider(color = BorderMidnight, thickness = 1.dp)

          Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceAround) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
              Text("${tr.tripsCount}", fontWeight = FontWeight.Bold, fontSize = 16.sp, color = ElectricOrange)
              Text("Trips Taken", fontSize = 10.5.sp, color = TextMuted)
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
              Text(tr.travelStyle, fontWeight = FontWeight.Bold, fontSize = 13.sp, color = TealAccent)
              Text("Travel Style", fontSize = 10.5.sp, color = TextMuted)
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
              Text("${tr.followersCount}", fontWeight = FontWeight.Bold, fontSize = 16.sp, color = AccentGold)
              Text("Followers", fontSize = 10.5.sp, color = TextMuted)
            }
          }

          Surface(color = DarkNavyBg, shape = RoundedCornerShape(8.dp), modifier = Modifier.fillMaxWidth()) {
            Row(
              modifier = Modifier.padding(10.dp),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
              Icon(Icons.Default.Place, contentDescription = null, tint = ElectricOrange, modifier = Modifier.size(16.dp))
              Text("Recent Destination: ${tr.recentDestination}", fontSize = 11.5.sp, color = TextPrimary)
            }
          }
        }
      },
      confirmButton = {
        Button(
          onClick = {
            val traveler = previewTraveler!!
            previewTraveler = null
            val existing = conversations.find { it.otherUserId == traveler.userId }
            if (existing != null) {
              activeConversationId = existing.id
            } else {
              connectTargetTraveler = traveler
              connectNoteInput = "Hey ${traveler.name.substringBefore(" ")}, saw your profile! Let's connect and explore together."
            }
          },
          colors = ButtonDefaults.buttonColors(containerColor = ElectricOrange)
        ) {
          Text("Connect & Chat", fontWeight = FontWeight.Bold)
        }
      },
      dismissButton = {
        TextButton(onClick = { previewTraveler = null }) { Text("Close", color = TextSecondary) }
      },
      containerColor = MidnightCardElevated
    )
  }
}
