package com.example.ui.screens

import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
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
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Connect — Combines Traveler Stories (Community Feed) and Direct Messages in one unified hub.
 * Supports creating posts (text + up to 4 photos via zero-permission Android Photo Picker),
 * likes, comments, sharing, and moderation (report/block).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SocialCommunityScreen(
  onBack: () -> Unit,
  onNavigateToGroupTrip: (String) -> Unit = {},
  onNavigateToTravellerProfile: (String) -> Unit = {},
  onNavigateToChat: () -> Unit = {},
  onNavigateToHome: () -> Unit = {},
  onNavigateToExplore: () -> Unit = {},
  onNavigateToPlan: () -> Unit = {},
  onNavigateToTrips: () -> Unit = {},
  onNavigateToProfile: () -> Unit = {}
) {
  val posts by RoamingRepository.postsFlow.collectAsState()
  val directConversations by RoamingRepository.directConversationsFlow.collectAsState()
  val followingUsers by RoamingRepository.followingUsersFlow.collectAsState()

  var selectedTab by remember { mutableIntStateOf(0) } // 0: Stories, 1: Messages
  var showCreateDialog by remember { mutableStateOf(false) }
  var newCaption by remember { mutableStateOf("") }
  var newDestination by remember { mutableStateOf("Goa") }
  var newPackageTag by remember { mutableStateOf("") }
  var selectedPhotoUris by remember { mutableStateOf<List<Uri>>(emptyList()) }

  var activeCommentsPost by remember { mutableStateOf<SocialPost?>(null) }
  var commentInputText by remember { mutableStateOf("") }
  var isPostingComment by remember { mutableStateOf(false) }

  var reportPostTarget by remember { mutableStateOf<SocialPost?>(null) }
  var reportReason by remember { mutableStateOf("Spam or misleading") }
  var blockUserTarget by remember { mutableStateOf<SocialPost?>(null) }
  var isSubmittingModeration by remember { mutableStateOf(false) }

  var activeDirectConv by remember { mutableStateOf<DirectConversationItem?>(null) }
  var directMessages by remember { mutableStateOf<List<DirectChatMessage>>(emptyList()) }
  var chatInputText by remember { mutableStateOf("") }
  var isLoadingMessagesTab by remember { mutableStateOf(false) }
  var messagesTabError by remember { mutableStateOf<String?>(null) }
  var isLoadingDirectMsgs by remember { mutableStateOf(false) }
  var isSendingMessage by remember { mutableStateOf(false) }

  var isLoadingFeed by remember { mutableStateOf(true) }
  var feedError by remember { mutableStateOf<String?>(null) }
  var isPublishingPost by remember { mutableStateOf(false) }
  var postUploadError by remember { mutableStateOf<String?>(null) }

  val context = LocalContext.current
  val coroutineScope = rememberCoroutineScope()

  fun refreshFeed() {
    coroutineScope.launch {
      isLoadingFeed = true
      feedError = null
      RoamingRepository.fetchCommunityPostsFromBackend()
        .onFailure { err ->
          if (RoamingRepository.postsFlow.value.isEmpty()) {
            feedError = err.message ?: "Unable to load traveler stories right now."
          }
        }
      isLoadingFeed = false
    }
  }

  fun refreshMessages() {
    coroutineScope.launch {
      isLoadingMessagesTab = true
      messagesTabError = null
      RoamingRepository.fetchConversationsFromBackend()
        .onFailure { err -> messagesTabError = err.message ?: "Unable to load messages." }
      isLoadingMessagesTab = false
    }
  }

  LaunchedEffect(Unit) { refreshFeed() }

  LaunchedEffect(selectedTab) {
    if (selectedTab == 1) refreshMessages()
  }

  LaunchedEffect(activeDirectConv?.id) {
    val conv = activeDirectConv ?: return@LaunchedEffect
    isLoadingDirectMsgs = true
    RoamingRepository.fetchConversationMessagesFromBackend(conv.id)
      .onSuccess { directMessages = it }
      .onFailure { err ->
        Toast.makeText(context, err.message ?: "Unable to load chat history.", Toast.LENGTH_SHORT).show()
      }
    isLoadingDirectMsgs = false
  }

  LaunchedEffect(activeCommentsPost?.id) {
    val target = activeCommentsPost ?: return@LaunchedEffect
    RoamingRepository.fetchPostCommentsFromBackend(target.id)
      .onSuccess {
        activeCommentsPost = RoamingRepository.postsFlow.value.find { it.id == target.id } ?: target
      }
  }

  // Zero-permission Android Photo Picker (up to 4 photos per post)
  val multiPhotoPickerLauncher = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.PickMultipleVisualMedia(maxItems = 4)
  ) { uris: List<Uri> ->
    if (uris.isNotEmpty()) {
      selectedPhotoUris = uris.take(4)
    }
  }

  BackHandler(
    enabled = activeDirectConv != null || activeCommentsPost != null || showCreateDialog || reportPostTarget != null || blockUserTarget != null
  ) {
    when {
      reportPostTarget != null -> reportPostTarget = null
      blockUserTarget != null -> blockUserTarget = null
      activeCommentsPost != null -> activeCommentsPost = null
      showCreateDialog -> showCreateDialog = false
      activeDirectConv != null -> activeDirectConv = null
    }
  }

  Scaffold(
    modifier = Modifier.testTag("social_community_screen"),
    topBar = {
      AppHeader(
        title = "Connect",
        subtitle = "Traveler Stories & Direct Messages",
        onBack = onBack,
        backTestTag = "community_back_button",
        actions = {
          if (selectedTab == 0) {
            IconButton(
              onClick = { showCreateDialog = true },
              modifier = Modifier.size(48.dp).testTag("create_post_button")
            ) {
              Icon(Icons.Default.Edit, contentDescription = "Create Post", tint = RoamingOrange)
            }
          } else {
            IconButton(
              onClick = onNavigateToChat,
              modifier = Modifier.size(48.dp).testTag("open_full_messages_button")
            ) {
              Icon(Icons.Default.MarkChatUnread, contentDescription = "All Messages", tint = VerifiedTeal)
            }
          }
        }
      )
    },
    bottomBar = {
      RoamingBottomNavigationBar(
        currentTab = RoamingNavTab.HOME,
        onNavigateToHome = onNavigateToHome,
        onNavigateToExplore = onNavigateToExplore,
        onNavigateToPlan = onNavigateToPlan,
        onNavigateToCommunity = {},
        onNavigateToTrips = onNavigateToTrips,
        onNavigateToProfile = onNavigateToProfile
      )
    }
  ) { padding ->
    Column(
      modifier = Modifier
        .fillMaxSize()
        .padding(padding)
        .background(RoamingNavy)
    ) {
      // Unified 2-tab Connect switcher: Stories & Messages
      val tabs = listOf(
        Triple(0, "Traveler Stories", "tab_feed"),
        Triple(1, "Messages", "tab_messages")
      )
      TabRow(
        selectedTabIndex = selectedTab,
        containerColor = DarkNavyCard,
        contentColor = RoamingOrange
      ) {
        tabs.forEach { (idx, title, tag) ->
          Tab(
            selected = selectedTab == idx,
            onClick = {
              selectedTab = idx
              if (idx != 1) activeDirectConv = null
            },
            text = {
              Text(
                title,
                fontSize = 13.sp,
                fontWeight = if (selectedTab == idx) FontWeight.Bold else FontWeight.Medium,
                color = if (selectedTab == idx) RoamingOrange else TextSecondary
              )
            },
            modifier = Modifier.testTag(tag).defaultMinSize(minHeight = 48.dp)
          )
        }
      }

      Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
        when (selectedTab) {
          0 -> {
            if (isLoadingFeed && posts.isEmpty()) {
              LoadingSkeleton(cardCount = 3, cardHeight = 160.dp, modifier = Modifier.padding(16.dp))
            } else if (feedError != null && posts.isEmpty()) {
              ErrorState(
                title = "Couldn't load stories",
                message = feedError ?: "Please check your connection and try again.",
                onRetry = { refreshFeed() },
                modifier = Modifier.padding(16.dp)
              )
            } else {
              LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
              ) {
                // Share Story Composer Bar
                item {
                  AppCard(
                    modifier = Modifier.clickable { showCreateDialog = true }.testTag("share_story_composer_card")
                  ) {
                    Row(
                      modifier = Modifier.fillMaxWidth().padding(14.dp),
                      verticalAlignment = Alignment.CenterVertically,
                      horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                      Box(
                        modifier = Modifier
                          .size(40.dp)
                          .clip(CircleShape)
                          .background(RoamingOrange.copy(alpha = 0.18f)),
                        contentAlignment = Alignment.Center
                      ) {
                        Icon(Icons.Default.Edit, contentDescription = null, tint = RoamingOrange, modifier = Modifier.size(18.dp))
                      }
                      Column(modifier = Modifier.weight(1f)) {
                        Text("Share your travel story...", fontWeight = FontWeight.Bold, fontSize = 14.sp, color = TextPrimary)
                        Text("Tips, photos (up to 4) & destination tags", fontSize = 11.5.sp, color = TextSecondary)
                      }
                      Icon(Icons.Default.AddPhotoAlternate, contentDescription = null, tint = RoamingOrange)
                    }
                  }
                }

                if (posts.isEmpty()) {
                  item {
                    EmptyState(
                      icon = Icons.Default.Groups,
                      title = "No traveler stories yet",
                      message = "Be the first to share your favorite India destination tips, budget finds, or road trip moments.",
                      actionLabel = "Share First Story",
                      onAction = { showCreateDialog = true },
                      modifier = Modifier.testTag("empty_community_create_button")
                    )
                  }
                } else {
                  items(posts, key = { it.id }) { post ->
                    val isFollowing = followingUsers.contains(post.authorHandle)
                    CommunityStoryCard(
                      post = post,
                      isFollowing = isFollowing,
                      onOpenAuthor = { onNavigateToTravellerProfile(post.authorHandle.removePrefix("@")) },
                      onToggleFollow = {
                        coroutineScope.launch {
                          val targetUid = post.authorId.ifBlank { post.authorHandle.removePrefix("@") }
                          RoamingRepository.toggleFollowUserWithBackend(targetUid, post.authorHandle)
                            .onSuccess { nowFollowing ->
                              Toast.makeText(
                                context,
                                if (nowFollowing) "Following ${post.authorName}" else "Unfollowed ${post.authorName}",
                                Toast.LENGTH_SHORT
                              ).show()
                            }
                            .onFailure { err ->
                              Toast.makeText(context, err.message ?: "Unable to update follow status.", Toast.LENGTH_SHORT).show()
                            }
                        }
                      },
                      onLike = {
                        coroutineScope.launch {
                          RoamingRepository.togglePostLikeWithBackend(post.id)
                            .onFailure { err ->
                              Toast.makeText(context, err.message ?: "Unable to update like.", Toast.LENGTH_SHORT).show()
                            }
                        }
                      },
                      onOpenComments = { activeCommentsPost = post },
                      onShare = {
                        val shareText = buildString {
                          append("${post.authorName} on RoamingIQ:\n${post.caption}")
                          if (post.destinationTag.isNotBlank()) append("\n#${post.destinationTag}")
                        }
                        try {
                          val sendIntent = Intent(Intent.ACTION_SEND).apply {
                            type = "text/plain"
                            putExtra(Intent.EXTRA_SUBJECT, "RoamingIQ Story: ${post.destinationTag}")
                            putExtra(Intent.EXTRA_TEXT, shareText)
                          }
                          context.startActivity(Intent.createChooser(sendIntent, "Share Story"))
                        } catch (_: Exception) {
                          Toast.makeText(context, "Unable to open share sheet.", Toast.LENGTH_SHORT).show()
                        }
                      },
                      onReport = { reportPostTarget = post },
                      onBlock = { blockUserTarget = post }
                    )
                  }
                }
              }
            }
          }

          1 -> {
            val currentDirect = activeDirectConv
            if (currentDirect != null) {
              Column(modifier = Modifier.fillMaxSize()) {
                Surface(color = DarkNavyCard, modifier = Modifier.fillMaxWidth()) {
                  Row(
                    modifier = Modifier.fillMaxWidth().padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                  ) {
                    IconButton(onClick = { activeDirectConv = null }) {
                      Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = TextPrimary)
                    }
                    Column(modifier = Modifier.weight(1f)) {
                      Text(currentDirect.otherUserName, fontWeight = FontWeight.Bold, fontSize = 15.sp, color = TextPrimary)
                      Text("Direct Message", fontSize = 11.sp, color = VerifiedTeal)
                    }
                  }
                }

                if (isLoadingDirectMsgs) {
                  LinearProgressIndicator(modifier = Modifier.fillMaxWidth(), color = RoamingOrange)
                }

                LazyColumn(
                  modifier = Modifier.weight(1f).fillMaxWidth().padding(16.dp),
                  verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                  if (directMessages.isEmpty() && !isLoadingDirectMsgs) {
                    item {
                      Text("No messages yet. Say hello to ${currentDirect.otherUserName}!", fontSize = 12.sp, color = TextSecondary)
                    }
                  }
                  items(directMessages, key = { it.id }) { msg ->
                    Column(
                      modifier = Modifier.fillMaxWidth(),
                      horizontalAlignment = if (msg.isOutgoing) Alignment.End else Alignment.Start
                    ) {
                      if (!msg.isOutgoing) {
                        Text(msg.senderName, fontSize = 10.sp, color = TextSecondary, modifier = Modifier.padding(bottom = 2.dp, start = 4.dp))
                      }
                      Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = if (msg.isOutgoing) RoamingOrange else DarkNavySecondary
                      ) {
                        Column(modifier = Modifier.padding(10.dp)) {
                          Text(msg.messageText, fontSize = 13.sp, color = if (msg.isOutgoing) Color.White else TextPrimary)
                          Spacer(modifier = Modifier.height(2.dp))
                          Text(
                            msg.timestamp,
                            fontSize = 9.sp,
                            color = if (msg.isOutgoing) Color.White.copy(alpha = 0.75f) else TextSecondary,
                            modifier = Modifier.align(Alignment.End)
                          )
                        }
                      }
                    }
                  }
                }

                Surface(color = DarkNavyCard, modifier = Modifier.fillMaxWidth()) {
                  Row(
                    modifier = Modifier.fillMaxWidth().padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                  ) {
                    OutlinedTextField(
                      value = chatInputText,
                      onValueChange = { chatInputText = it },
                      placeholder = { Text("Type a message...", color = TextSecondary, fontSize = 13.sp) },
                      modifier = Modifier.weight(1f).testTag("chat_input_field"),
                      shape = RoundedCornerShape(20.dp),
                      colors = OutlinedTextFieldDefaults.colors(
                        focusedContainerColor = DarkNavySecondary,
                        unfocusedContainerColor = DarkNavySecondary,
                        focusedBorderColor = VerifiedTeal,
                        unfocusedBorderColor = CardBorder,
                        focusedTextColor = TextPrimary,
                        unfocusedTextColor = TextPrimary
                      ),
                      singleLine = true
                    )
                    IconButton(
                      onClick = {
                        val text = chatInputText.trim()
                        if (text.isNotBlank() && !isSendingMessage) {
                          isSendingMessage = true
                          coroutineScope.launch {
                            val res = RoamingRepository.sendDirectChatMessageWithBackend(currentDirect.otherUserId, text)
                            isSendingMessage = false
                            res.onSuccess { (_, sentMsg) ->
                              directMessages = directMessages + sentMsg
                              chatInputText = ""
                              RoamingRepository.fetchConversationsFromBackend()
                            }.onFailure { err ->
                              Toast.makeText(context, err.message ?: "Unable to send message.", Toast.LENGTH_LONG).show()
                            }
                          }
                        }
                      },
                      enabled = !isSendingMessage,
                      modifier = Modifier.size(48.dp).clip(CircleShape).background(RoamingOrange).testTag("send_chat_button")
                    ) {
                      if (isSendingMessage) {
                        CircularProgressIndicator(modifier = Modifier.size(18.dp), color = Color.White, strokeWidth = 2.dp)
                      } else {
                        Icon(Icons.AutoMirrored.Filled.Send, contentDescription = "Send", tint = Color.White)
                      }
                    }
                  }
                }
              }
            } else if (isLoadingMessagesTab && directConversations.isEmpty()) {
              LoadingSkeleton(cardCount = 3, cardHeight = 84.dp, modifier = Modifier.padding(16.dp))
            } else if (messagesTabError != null && directConversations.isEmpty()) {
              ErrorState(
                title = "Couldn't load messages",
                message = messagesTabError ?: "Please try again.",
                onRetry = { refreshMessages() },
                modifier = Modifier.padding(16.dp)
              )
            } else if (directConversations.isEmpty()) {
              EmptyState(
                icon = Icons.Default.Forum,
                title = "No messages yet",
                message = "Start a conversation with fellow travelers or open your Direct Chat inbox.",
                actionLabel = "Open Direct Messages",
                onAction = onNavigateToChat,
                modifier = Modifier.padding(16.dp).testTag("empty_messages_open_chat_button")
              )
            } else {
              LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
              ) {
                items(directConversations, key = { "direct_${it.id}" }) { dConv ->
                  AppCard(
                    modifier = Modifier.clickable { activeDirectConv = dConv }.testTag("direct_chat_item_${dConv.id}")
                  ) {
                    Row(
                      modifier = Modifier.fillMaxWidth().padding(14.dp),
                      verticalAlignment = Alignment.CenterVertically,
                      horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                      Box(
                        modifier = Modifier.size(44.dp).clip(CircleShape).background(VerifiedTeal.copy(alpha = 0.2f)),
                        contentAlignment = Alignment.Center
                      ) {
                        Text(
                          dConv.otherUserName.take(1).uppercase(),
                          color = VerifiedTeal,
                          fontWeight = FontWeight.Bold,
                          fontSize = 16.sp
                        )
                      }
                      Column(modifier = Modifier.weight(1f)) {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                          Text(dConv.otherUserName, fontWeight = FontWeight.Bold, fontSize = 14.sp, color = TextPrimary)
                          Text(dConv.lastMessageTime, fontSize = 11.sp, color = TextSecondary)
                        }
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(dConv.lastMessageText, fontSize = 12.sp, color = TextSecondary, maxLines = 1)
                      }
                      if (dConv.unreadCount > 0) {
                        Badge(containerColor = RoamingOrange) {
                          Text("${dConv.unreadCount}", color = Color.White)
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
  }

  // Comments Dialog
  if (activeCommentsPost != null) {
    val currentPost = activeCommentsPost!!
    AlertDialog(
      onDismissRequest = { activeCommentsPost = null },
      title = { Text("Comments (${currentPost.commentsList.size})", fontWeight = FontWeight.Bold, fontSize = 16.sp, color = TextPrimary) },
      text = {
        Column(modifier = Modifier.fillMaxWidth().heightIn(max = 380.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
          LazyColumn(modifier = Modifier.weight(1f).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (currentPost.commentsList.isEmpty()) {
              item { Text("No comments yet. Start the conversation!", fontSize = 12.sp, color = TextSecondary) }
            } else {
              items(currentPost.commentsList, key = { it.id }) { cItem ->
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                  Box(
                    modifier = Modifier.size(30.dp).clip(CircleShape).background(VerifiedTeal.copy(alpha = 0.2f)),
                    contentAlignment = Alignment.Center
                  ) {
                    Text(cItem.authorName.take(1).uppercase(), color = VerifiedTeal, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                  }
                  Column(modifier = Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                      Text(cItem.authorName, fontWeight = FontWeight.Bold, fontSize = 12.sp, color = TextPrimary)
                      Text("• ${cItem.timestamp}", fontSize = 10.sp, color = TextSecondary)
                    }
                    Text(cItem.commentText, fontSize = 12.sp, color = TextSecondary)
                  }
                }
              }
            }
          }
          Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(
              value = commentInputText,
              onValueChange = { commentInputText = it },
              placeholder = { Text("Write a comment...", fontSize = 12.sp, color = TextSecondary) },
              modifier = Modifier.weight(1f),
              shape = RoundedCornerShape(12.dp),
              singleLine = true
            )
            IconButton(
              onClick = {
                val trimmed = commentInputText.trim()
                if (trimmed.isNotBlank() && !isPostingComment) {
                  isPostingComment = true
                  coroutineScope.launch {
                    val res = RoamingRepository.addPostCommentWithBackend(currentPost.id, trimmed)
                    isPostingComment = false
                    res.onSuccess {
                      commentInputText = ""
                      activeCommentsPost = RoamingRepository.postsFlow.value.find { it.id == currentPost.id } ?: currentPost
                    }.onFailure { err ->
                      Toast.makeText(context, err.message ?: "Unable to post comment.", Toast.LENGTH_LONG).show()
                    }
                  }
                }
              },
              enabled = !isPostingComment,
              modifier = Modifier.background(VerifiedTeal, CircleShape).size(42.dp)
            ) {
              if (isPostingComment) {
                CircularProgressIndicator(modifier = Modifier.size(16.dp), color = Color.White, strokeWidth = 2.dp)
              } else {
                Icon(Icons.AutoMirrored.Filled.Send, contentDescription = "Post Comment", tint = Color.White, modifier = Modifier.size(18.dp))
              }
            }
          }
        }
      },
      confirmButton = {
        TextButton(onClick = { activeCommentsPost = null }) { Text("Close", color = VerifiedTeal) }
      },
      containerColor = DarkNavyCard
    )
  }

  // Create Post Dialog (Text + up to 4 Photos via Android Photo Picker)
  if (showCreateDialog) {
    AlertDialog(
      onDismissRequest = { if (!isPublishingPost) showCreateDialog = false },
      title = { Text("Share Travel Story", fontWeight = FontWeight.Bold, fontSize = 18.sp, color = TextPrimary) },
      text = {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
          OutlinedButton(
            onClick = {
              multiPhotoPickerLauncher.launch(
                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
              )
            },
            modifier = Modifier.fillMaxWidth().testTag("community_pick_photo_button")
          ) {
            Icon(Icons.Default.AddPhotoAlternate, contentDescription = null, tint = RoamingOrange)
            Spacer(modifier = Modifier.width(8.dp))
            Text(
              if (selectedPhotoUris.isEmpty()) "Add Photos (Optional, up to 4)"
              else "${selectedPhotoUris.size}/4 Photos Selected",
              color = TextPrimary,
              fontSize = 13.sp
            )
          }

          if (selectedPhotoUris.isNotEmpty()) {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
              items(selectedPhotoUris) { uri ->
                AsyncImage(
                  model = uri,
                  contentDescription = "Selected photo",
                  contentScale = ContentScale.Crop,
                  modifier = Modifier.size(72.dp).clip(RoundedCornerShape(8.dp))
                )
              }
            }
          }

          val pUploadErr = postUploadError
          if (pUploadErr != null) {
            Surface(
              color = StatusRed.copy(alpha = 0.14f),
              shape = RoundedCornerShape(8.dp),
              border = BorderStroke(1.dp, StatusRed.copy(alpha = 0.5f))
            ) {
              Text(pUploadErr, color = StatusRed, fontSize = 11.5.sp, modifier = Modifier.padding(8.dp))
            }
          }

          OutlinedTextField(
            value = newCaption,
            onValueChange = { newCaption = it },
            label = { Text("Your Story") },
            placeholder = { Text("Share budget tips, routes, food spots, or highlights...") },
            modifier = Modifier.fillMaxWidth().testTag("community_caption_input"),
            maxLines = 4
          )

          OutlinedTextField(
            value = newDestination,
            onValueChange = { newDestination = it },
            label = { Text("Destination Tag") },
            placeholder = { Text("e.g. Goa, Manali, Jaipur") },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true
          )

          OutlinedTextField(
            value = newPackageTag,
            onValueChange = { newPackageTag = it },
            label = { Text("Trip / Package Tag (Optional)") },
            placeholder = { Text("e.g. Weekend Beach Getaway") },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true
          )
        }
      },
      confirmButton = {
        Button(
          onClick = {
            val captionClean = newCaption.trim()
            if (captionClean.isBlank() || isPublishingPost) return@Button
            isPublishingPost = true
            postUploadError = null
            coroutineScope.launch {
              val uploadedUrls = mutableListOf<String>()
              for (uri in selectedPhotoUris.take(4)) {
                val bytes = withContext(Dispatchers.IO) {
                  context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
                }
                if (bytes != null && bytes.isNotEmpty()) {
                  val mimeType = context.contentResolver.getType(uri) ?: "image/jpeg"
                  val uploadRes = RoamingRepository.uploadMediaViaBackend(
                    fileName = "community_${System.currentTimeMillis()}.jpg",
                    bytes = bytes,
                    mimeType = mimeType,
                    folder = "cms"
                  )
                  val url = uploadRes.getOrNull()
                  if (uploadRes.isSuccess && url != null && url.startsWith("https://")) {
                    uploadedUrls.add(url)
                  }
                }
              }

              val res = RoamingRepository.createCommunityPostWithBackend(
                caption = captionClean,
                mediaUrls = uploadedUrls,
                postType = if (uploadedUrls.isNotEmpty()) "PHOTO" else "TEXT",
                destinationTag = newDestination.ifBlank { "ExploreIndia" },
                packageTagTitle = newPackageTag.takeIf { it.isNotBlank() }
              )
              isPublishingPost = false
              res.onSuccess {
                showCreateDialog = false
                newCaption = ""
                newPackageTag = ""
                selectedPhotoUris = emptyList()
                val note = if (selectedPhotoUris.isNotEmpty() && uploadedUrls.isEmpty()) {
                  "Story published as text!"
                } else {
                  "Travel story published!"
                }
                Toast.makeText(context, note, Toast.LENGTH_SHORT).show()
              }.onFailure { err ->
                postUploadError = err.message ?: "Unable to publish story right now."
              }
            }
          },
          enabled = !isPublishingPost && newCaption.isNotBlank(),
          colors = ButtonDefaults.buttonColors(containerColor = RoamingOrange),
          modifier = Modifier.testTag("submit_community_post")
        ) {
          if (isPublishingPost) {
            CircularProgressIndicator(modifier = Modifier.size(16.dp), color = Color.White, strokeWidth = 2.dp)
          } else {
            Text("Publish", color = Color.White, fontWeight = FontWeight.Bold)
          }
        }
      },
      dismissButton = {
        TextButton(onClick = { showCreateDialog = false; postUploadError = null }, enabled = !isPublishingPost) {
          Text("Cancel", color = TextSecondary)
        }
      },
      containerColor = DarkNavyCard
    )
  }

  // Report Post Dialog
  if (reportPostTarget != null) {
    val postToReport = reportPostTarget!!
    AlertDialog(
      onDismissRequest = { if (!isSubmittingModeration) reportPostTarget = null },
      title = { Text("Report Story", fontWeight = FontWeight.Bold, color = TextPrimary) },
      text = {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
          listOf("Spam or misleading", "Harassment or hate speech", "Inappropriate content", "False safety advice").forEach { r ->
            Row(modifier = Modifier.fillMaxWidth().clickable { reportReason = r }, verticalAlignment = Alignment.CenterVertically) {
              RadioButton(selected = reportReason == r, onClick = { reportReason = r })
              Spacer(modifier = Modifier.width(6.dp))
              Text(r, fontSize = 13.sp, color = TextPrimary)
            }
          }
        }
      },
      confirmButton = {
        Button(
          onClick = {
            if (!isSubmittingModeration) {
              isSubmittingModeration = true
              coroutineScope.launch {
                val res = RoamingRepository.reportPostWithBackend(postToReport.id, reportReason)
                isSubmittingModeration = false
                res.onSuccess {
                  reportPostTarget = null
                  Toast.makeText(context, "Report submitted for review.", Toast.LENGTH_SHORT).show()
                }.onFailure { err ->
                  Toast.makeText(context, err.message ?: "Unable to submit report.", Toast.LENGTH_LONG).show()
                }
              }
            }
          },
          enabled = !isSubmittingModeration,
          colors = ButtonDefaults.buttonColors(containerColor = StatusRed)
        ) { Text("Report", color = Color.White) }
      },
      dismissButton = {
        TextButton(onClick = { reportPostTarget = null }, enabled = !isSubmittingModeration) { Text("Cancel", color = TextSecondary) }
      },
      containerColor = DarkNavyCard
    )
  }

  // Block User Dialog
  if (blockUserTarget != null) {
    val targetPost = blockUserTarget!!
    val handle = targetPost.authorHandle
    AlertDialog(
      onDismissRequest = { if (!isSubmittingModeration) blockUserTarget = null },
      title = { Text("Block $handle?", fontWeight = FontWeight.Bold, color = TextPrimary) },
      text = { Text("You will no longer see stories or messages from this traveler.", color = TextSecondary, fontSize = 13.sp) },
      confirmButton = {
        Button(
          onClick = {
            if (!isSubmittingModeration) {
              isSubmittingModeration = true
              coroutineScope.launch {
                val blockedUid = targetPost.authorId.ifBlank { handle.removePrefix("@") }
                val res = RoamingRepository.blockUserWithBackend(blockedUid, handle)
                isSubmittingModeration = false
                res.onSuccess {
                  blockUserTarget = null
                  Toast.makeText(context, "Blocked $handle", Toast.LENGTH_SHORT).show()
                }.onFailure { err ->
                  Toast.makeText(context, err.message ?: "Unable to block user.", Toast.LENGTH_LONG).show()
                }
              }
            }
          },
          enabled = !isSubmittingModeration,
          colors = ButtonDefaults.buttonColors(containerColor = StatusRed)
        ) { Text("Block", color = Color.White) }
      },
      dismissButton = {
        TextButton(onClick = { blockUserTarget = null }, enabled = !isSubmittingModeration) { Text("Cancel", color = TextSecondary) }
      },
      containerColor = DarkNavyCard
    )
  }
}

@Composable
private fun CommunityStoryCard(
  post: SocialPost,
  isFollowing: Boolean,
  onOpenAuthor: () -> Unit,
  onToggleFollow: () -> Unit,
  onLike: () -> Unit,
  onOpenComments: () -> Unit,
  onShare: () -> Unit,
  onReport: () -> Unit,
  onBlock: () -> Unit
) {
  var showMenu by remember { mutableStateOf(false) }

  AppCard(modifier = Modifier.testTag("community_post_${post.id}")) {
    Column {
      // Author row
      Row(
        modifier = Modifier.fillMaxWidth().padding(14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
      ) {
        if (post.authorAvatar.isNotBlank()) {
          AsyncImage(
            model = post.authorAvatar,
            contentDescription = post.authorName,
            modifier = Modifier
              .size(40.dp)
              .clip(CircleShape)
              .border(1.5.dp, if (post.isVerifiedTraveller) VerifiedTeal else CardBorder, CircleShape)
              .clickable(onClick = onOpenAuthor),
            contentScale = ContentScale.Crop
          )
        } else {
          Box(
            modifier = Modifier
              .size(40.dp)
              .clip(CircleShape)
              .background(RoamingOrange.copy(alpha = 0.2f))
              .clickable(onClick = onOpenAuthor),
            contentAlignment = Alignment.Center
          ) {
            Text(post.authorName.take(1).uppercase(), color = RoamingOrange, fontWeight = FontWeight.Bold, fontSize = 15.sp)
          }
        }

        Column(modifier = Modifier.weight(1f).clickable(onClick = onOpenAuthor)) {
          Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(post.authorName, fontWeight = FontWeight.Bold, fontSize = 14.sp, color = TextPrimary)
            if (post.isVerifiedTraveller) {
              Icon(Icons.Default.Verified, contentDescription = "Verified Traveler", tint = VerifiedTeal, modifier = Modifier.size(14.dp))
            }
          }
          Text("${post.authorHandle} • ${post.timestamp}", fontSize = 11.sp, color = TextSecondary)
        }

        TextButton(onClick = onToggleFollow, contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)) {
          Text(
            if (isFollowing) "Following" else "+ Follow",
            fontSize = 11.5.sp,
            color = if (isFollowing) TextSecondary else VerifiedTeal,
            fontWeight = FontWeight.Bold
          )
        }

        Box {
          IconButton(onClick = { showMenu = true }) {
            Icon(Icons.Default.MoreVert, contentDescription = "More options", tint = TextSecondary)
          }
          DropdownMenu(expanded = showMenu, onDismissRequest = { showMenu = false }, modifier = Modifier.background(DarkNavySecondary)) {
            DropdownMenuItem(
              text = { Text("Report Story", color = TextPrimary, fontSize = 12.sp) },
              onClick = { showMenu = false; onReport() },
              leadingIcon = { Icon(Icons.Default.Flag, contentDescription = null, tint = StatusRed, modifier = Modifier.size(16.dp)) }
            )
            DropdownMenuItem(
              text = { Text("Block ${post.authorName}", color = TextPrimary, fontSize = 12.sp) },
              onClick = { showMenu = false; onBlock() },
              leadingIcon = { Icon(Icons.Default.Block, contentDescription = null, tint = StatusRed, modifier = Modifier.size(16.dp)) }
            )
          }
        }
      }

      // Optional media (1 to 4 photos; text-only posts render cleanly with no placeholder box)
      val mediaList = (if (post.mediaUrls.isNotEmpty()) post.mediaUrls else listOf(post.imageUrl)).filter { it.isNotBlank() }.take(4)
      if (mediaList.size > 1) {
        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth().height(230.dp)) {
          items(mediaList) { mUrl ->
            AsyncImage(
              model = mUrl,
              contentDescription = post.caption,
              contentScale = ContentScale.Crop,
              modifier = Modifier.width(280.dp).fillMaxHeight()
            )
          }
        }
      } else if (mediaList.size == 1) {
        AsyncImage(
          model = mediaList.first(),
          contentDescription = post.caption,
          contentScale = ContentScale.Crop,
          modifier = Modifier.fillMaxWidth().height(230.dp)
        )
      }

      Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
          if (post.destinationTag.isNotBlank()) {
            Surface(shape = RoundedCornerShape(6.dp), color = VerifiedTeal.copy(alpha = 0.15f)) {
              Text(
                "#${post.destinationTag}",
                color = VerifiedTeal,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
              )
            }
          }
          if (post.packageTagTitle.isNotBlank()) {
            Surface(shape = RoundedCornerShape(6.dp), color = RoamingOrange.copy(alpha = 0.15f)) {
              Text(
                post.packageTagTitle,
                color = RoamingOrange,
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
              )
            }
          }
        }

        Text(post.caption, fontSize = 13.5.sp, color = TextPrimary, lineHeight = 19.sp)

        HorizontalDivider(color = CardBorder)

        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically
        ) {
          Row(horizontalArrangement = Arrangement.spacedBy(18.dp), verticalAlignment = Alignment.CenterVertically) {
            Row(
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(4.dp),
              modifier = Modifier.clickable(onClick = onLike).defaultMinSize(minHeight = 36.dp)
            ) {
              Icon(
                if (post.isLiked) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
                contentDescription = "Like",
                tint = if (post.isLiked) StatusRed else TextSecondary,
                modifier = Modifier.size(20.dp)
              )
              Text("${post.likesCount}", fontSize = 12.sp, color = TextPrimary, fontWeight = FontWeight.SemiBold)
            }
            Row(
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(4.dp),
              modifier = Modifier.clickable(onClick = onOpenComments).defaultMinSize(minHeight = 36.dp)
            ) {
              Icon(Icons.Default.ModeComment, contentDescription = "Comments", tint = VerifiedTeal, modifier = Modifier.size(19.dp))
              Text("${post.commentsCount}", fontSize = 12.sp, color = TextPrimary, fontWeight = FontWeight.SemiBold)
            }
            IconButton(onClick = onShare, modifier = Modifier.size(36.dp).testTag("share_post_${post.id}")) {
              Icon(Icons.Default.Share, contentDescription = "Share", tint = TextSecondary, modifier = Modifier.size(18.dp))
            }
          }
          TextButton(onClick = onOpenComments) {
            Text("Comments (${post.commentsCount})", fontSize = 11.5.sp, color = TextSecondary)
          }
        }
      }
    }
  }
}
