package com.example.ui.screens

import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.data.*
import com.example.ui.theme.*
import com.example.util.CsvExportHelper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun AdminPortalScreen(
  onBack: () -> Unit,
  onNavigateToOperatorsAndBookings: () -> Unit = {}
) {
  var selectedTab by remember { mutableIntStateOf(0) }
  val context = LocalContext.current
  val adminScope = rememberCoroutineScope()
  val isAdmin = RoamingRepository.currentSessionRole in setOf("ADMIN", "SUPERADMIN")

  val directUpiTxns by RoamingRepository.directUpiTransactionsFlow.collectAsState()
  val legacyRazorpayOrders by RoamingRepository.legacyRazorpayOrdersFlow.collectAsState()
  val selectedAuditLogs by RoamingRepository.selectedPaymentAuditLogsFlow.collectAsState()
  val adminOperators by RoamingRepository.operatorsFlow.collectAsState()
  val adminBookings by RoamingRepository.bookingsFlow.collectAsState()
  val adminPackages by RoamingRepository.packagesFlow.collectAsState()
  val adminActivities by RoamingRepository.activitiesFlow.collectAsState()
  val adminSupportThreads by RoamingRepository.supportThreadsFlow.collectAsState()
  val adminUsers by RoamingRepository.adminUsersFlow.collectAsState()

  var isRefreshingUpiQueue by remember { mutableStateOf(false) }
  var reconciliationConfigured by remember { mutableStateOf<Boolean?>(null) }
  var upiQueueError by remember { mutableStateOf<String?>(null) }
  var reconcilingTxnId by remember { mutableStateOf<String?>(null) }
  var selectedUpiFilter by remember { mutableStateOf("ALL") }
  var verificationEvidenceInputs by remember { mutableStateOf<Map<String, String>>(emptyMap()) }
  var utrOverrideInputs by remember { mutableStateOf<Map<String, String>>(emptyMap()) }
  var auditDialogPaymentId by remember { mutableStateOf<String?>(null) }
  var isLoadingAuditHistory by remember { mutableStateOf(false) }
  var updatingOperatorId by remember { mutableStateOf<String?>(null) }
  var mutatingPackageId by remember { mutableStateOf<String?>(null) }
  var platformCommission by remember { mutableIntStateOf(RoamingRepository.platformSettings.defaultCommissionRate) }
  var isSavingAdminSettings by remember { mutableStateOf(false) }
  var dashboardReports by remember { mutableStateOf<BackendAdminReportsResponse?>(null) }
  var moderationReports by remember { mutableStateOf<List<ModerationReport>>(emptyList()) }

  suspend fun refreshModerationQueue() {
    RoamingRepository.fetchAdminCommunityModerationFromBackend().onSuccess { resp ->
      val postsList = resp.posts.ifEmpty { resp.flagged_posts }
      val mappedFromPosts = postsList.map { post ->
        ModerationReport(
          id = post.id,
          authorName = post.author_name.ifBlank { post.user_id },
          authorHandle = post.author_handle.ifBlank { "@${post.user_id}" },
          reason = "Community feed moderation review",
          contentSnippet = post.caption,
          status = "PENDING_REVIEW"
        )
      }
      val mappedFromReports = resp.reports.map { r ->
        ModerationReport(
          id = r.target_id.ifBlank { r.id },
          authorName = "Reporter: ${r.reporter_id}",
          authorHandle = "@${r.reporter_id}",
          reason = r.reason.ifBlank { "Reported content (${r.target_type})" },
          contentSnippet = "Target ${r.target_type}: ${r.target_id}",
          status = if (r.status.equals("PENDING", true)) "PENDING_REVIEW" else r.status
        )
      }
      moderationReports = (mappedFromReports + mappedFromPosts).distinctBy { it.id }
    }
  }

  LaunchedEffect(isAdmin) {
    if (isAdmin) {
      RoamingRepository.fetchAdminDashboardReportsFromBackend().onSuccess { dashboardReports = it }
      RoamingRepository.fetchAdminBookingsFromBackend()
      RoamingRepository.fetchAdminOperatorsFromBackend()
      RoamingRepository.fetchAdminUsersFromBackend()
      RoamingRepository.fetchPackagesFromBackend()
      RoamingRepository.fetchActivitiesFromBackend()
      RoamingRepository.fetchSupportThreadsFromBackend()
      RoamingRepository.fetchAdminMembershipStatsFromBackend()
      refreshModerationQueue()
    }
  }

  LaunchedEffect(selectedTab) {
    if (isAdmin && selectedTab == 0) {
      RoamingRepository.fetchAdminDashboardReportsFromBackend().onSuccess { dashboardReports = it }
    } else if (isAdmin && selectedTab == 108) {
      isRefreshingUpiQueue = true
      upiQueueError = null
      RoamingRepository.fetchAdminGooglePayQueueWithBackend()
        .onSuccess { resp -> reconciliationConfigured = resp.reconciliation_configured }
        .onFailure { upiQueueError = it.message }
      RoamingRepository.fetchFinancialLedgerFromBackend()
      isRefreshingUpiQueue = false
    } else if (isAdmin && selectedTab == 3) {
      RoamingRepository.fetchAdminBookingsFromBackend()
    } else if (isAdmin && selectedTab == 4) {
      RoamingRepository.fetchAdminOperatorsFromBackend()
      RoamingRepository.fetchAdminUsersFromBackend()
    } else if (isAdmin && selectedTab == 5) {
      refreshModerationQueue()
    } else if (isAdmin && selectedTab == 6) {
      RoamingRepository.fetchSupportThreadsFromBackend()
    } else if (isAdmin && selectedTab == 12) {
      RoamingRepository.fetchAdminMembershipStatsFromBackend()
    } else if (isAdmin && selectedTab == 104) {
      RoamingRepository.fetchTripRequestsFromBackend()
      RoamingRepository.fetchSupportThreadsFromBackend()
    } else if (isAdmin && selectedTab == 7) {
      RoamingRepository.fetchAdminStatusAndUsageFromBackend()
    } else if (isAdmin && selectedTab == 9) {
      RoamingRepository.fetchAdminDashboardReportsFromBackend()
      RoamingRepository.fetchAdminSettingsFromBackend().onSuccess { dto ->
        platformCommission = dto.commission_rate
      }
    }
  }

  // Branding & Media CMS State
  val currentBranding = RoamingRepository.branding
  val currentHome = RoamingRepository.homeContent

  if (!isAdmin) {
    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Text("Access Denied: Administrator Only", color = StatusRed, fontWeight = FontWeight.Bold)
    }
    return
  }

  val draftBranding = remember { RoamingRepository.loadBrandingDraft(context) }
  var adminBrandName by remember { mutableStateOf(draftBranding.brandName) }
  var adminTagline by remember { mutableStateOf(draftBranding.tagline) }
  var adminSupportingTagline by remember { mutableStateOf(draftBranding.supportingTagline) }
  var adminMainLogoUrl by remember { mutableStateOf(draftBranding.mainLogoUrl) }
  var adminSplashLogoUrl by remember { mutableStateOf(draftBranding.splashLogoUrl) }
  var adminSplashBgUrl by remember { mutableStateOf(draftBranding.splashBackgroundUrl) }
  var adminLoginLogoUrl by remember { mutableStateOf(draftBranding.loginLogoUrl) }
  var adminLoginBgUrl by remember { mutableStateOf(draftBranding.loginBackgroundUrl) }
  var adminPrimaryColor by remember { mutableStateOf(draftBranding.primaryColorHex) }
  var adminSecondaryColor by remember { mutableStateOf(draftBranding.secondaryColorHex) }
  var adminBgColor by remember { mutableStateOf(draftBranding.backgroundColorHex) }
  var adminCardColor by remember { mutableStateOf(draftBranding.cardColorHex) }
  var adminHeadingText by remember { mutableStateOf(draftBranding.headingText) }
  var adminWelcomeMsg by remember { mutableStateOf(currentBranding.welcomeMessage) }
  var adminLoginButtonText by remember { mutableStateOf(currentBranding.loginButtonText) }
  var adminShowSignup by remember { mutableStateOf(currentBranding.showSignup) }
  var adminEnableSplashBg by remember { mutableStateOf(draftBranding.enableSplashBackground) }
  var adminSplashBgFitMode by remember { mutableStateOf(draftBranding.splashBackgroundFitMode) }
  var adminEnableLoginBg by remember { mutableStateOf(draftBranding.enableLoginBackground) }
  var adminLoginBgFitMode by remember { mutableStateOf(draftBranding.loginBackgroundFitMode) }
  var adminContactEmail by remember { mutableStateOf(currentBranding.contactEmail) }
  var adminContactPhone by remember { mutableStateOf(currentBranding.contactPhone) }
  var brandingSubTab by remember { mutableIntStateOf(0) }
  var expandedPreset by remember { mutableStateOf(false) }

  var adminHeroTitle by remember { mutableStateOf(currentHome.heroTitle) }
  var adminHeroSubtitle by remember { mutableStateOf(currentHome.heroSubtitle) }
  var adminHeroBannerUrl by remember { mutableStateOf(currentHome.heroBannerUrl) }
  var adminPromoTitle by remember { mutableStateOf(currentHome.seasonalOfferTitle) }
  var adminPromoSubtitle by remember { mutableStateOf(currentHome.seasonalOfferSubtitle) }

  // Rich Multi-Section Dialog Editors States
  var showPropertyEditor by remember { mutableStateOf(false) }
  var targetStayForEdit by remember { mutableStateOf<StayItem?>(null) }

  var showPackageEditor by remember { mutableStateOf(false) }
  var targetPackageForEdit by remember { mutableStateOf<TravelPackage?>(null) }

  var showBusEditor by remember { mutableStateOf(false) }
  var targetBusForEdit by remember { mutableStateOf<BusItem?>(null) }

  var showDestinationEditor by remember { mutableStateOf(false) }
  var targetDestinationForEdit by remember { mutableStateOf<Destination?>(null) }

  // Booking Management States
  var bookingSearchQuery by remember { mutableStateOf("") }
  var selectedBookingCategory by remember { mutableStateOf("All") }
  var selectedBookingStatus by remember { mutableStateOf("All") }
  var showBookingEditorModal by remember { mutableStateOf(false) }
  var targetBookingForEdit by remember { mutableStateOf<BookingRecord?>(null) }

  // Support Inbox States
  var supportSearchQuery by remember { mutableStateOf("") }
  var selectedSupportStatus by remember { mutableStateOf("All") }
  var showSupportChatModal by remember { mutableStateOf(false) }
  var targetSupportChatForEdit by remember { mutableStateOf<SupportConversation?>(null) }

  // Activity & Moderation Management States
  var showAddActivityDialog by remember { mutableStateOf(false) }
  var targetActivityForEdit by remember { mutableStateOf<ActivityItem?>(null) }
  var activityFilterCategory by remember { mutableStateOf("All") }

  // AI Knowledge Base Manager States (Phase 7)
  var kbDocuments by remember { mutableStateOf<List<BackendKnowledgeDocumentDto>>(emptyList()) }
  var isKbLoading by remember { mutableStateOf(false) }
  var kbRagQuery by remember { mutableStateOf("") }
  var kbRagPreview by remember { mutableStateOf<BackendRagPreviewResponse?>(null) }

  suspend fun refreshKnowledgeDocs() {
    isKbLoading = true
    RoamingRepository.fetchKnowledgeDocumentsFromBackend().onSuccess { kbDocuments = it }
    isKbLoading = false
  }

  LaunchedEffect(selectedTab) {
    if (selectedTab == 109) {
      refreshKnowledgeDocs()
    }
  }

  // Traveler Community & Wallet Governance States
  val adminDiscoverableTravelers by RoamingRepository.discoverableTravelersFlow.collectAsState()
  val adminWallets by RoamingRepository.walletsFlow.collectAsState()
  var adminSelectedTravelerForWallet by remember { mutableStateOf<DiscoverableTraveler?>(null) }
  var adminWalletGrantAmountText by remember { mutableStateOf("500") }
  var adminWalletGrantReasonText by remember { mutableStateOf("Discretionary promotional credit") }

  var adminSelectedTravelerForCoins by remember { mutableStateOf<DiscoverableTraveler?>(null) }
  var adminCoinsGrantAmountText by remember { mutableStateOf("250") }
  var adminCoinsGrantReasonText by remember { mutableStateOf("Community review contribution reward") }

  // F7: Grouped CMS Modules (4 logical groups replacing 14-tab overflow)
  val moduleGroups = listOf(
    "Operations" to listOf(
      0 to "Dashboard",
      3 to "Bookings",
      108 to "Payment Management",
      104 to "Custom Requests",
      6 to "Support Inbox"
    ),
    "Catalog & Media" to listOf(
      106 to "Destinations",
      1 to "Packages",
      2 to "Activities",
      8 to "Marketing & CMS"
    ),
    "Users & Safety" to listOf(
      4 to "Users & Operators",
      12 to "Memberships",
      5 to "Moderation"
    ),
    "AI & Platform" to listOf(
      109 to "AI Knowledge Base",
      7 to "AI Engine",
      9 to "Reports & Export"
    )
  )
  val activeGroupIndex = moduleGroups.indexOfFirst { grp -> grp.second.any { it.first == selectedTab } }.coerceAtLeast(0)
  val tabItems = moduleGroups[activeGroupIndex].second
  val selectedVisualTabIndex = tabItems.indexOfFirst { it.first == selectedTab }.coerceAtLeast(0)

  BackHandler(
    enabled = showPropertyEditor || showDestinationEditor || showBusEditor || showPackageEditor ||
      showBookingEditorModal || showSupportChatModal || showAddActivityDialog || selectedTab != 0
  ) {
    when {
      showPropertyEditor -> showPropertyEditor = false
      showDestinationEditor -> showDestinationEditor = false
      showBusEditor -> showBusEditor = false
      showPackageEditor -> showPackageEditor = false
      showBookingEditorModal -> showBookingEditorModal = false
      showSupportChatModal -> showSupportChatModal = false
      showAddActivityDialog -> showAddActivityDialog = false
      else -> selectedTab = 0
    }
  }

  Scaffold(
    topBar = {
      TopAppBar(
        title = {
          Column {
            Text("Admin Central CMS", fontWeight = FontWeight.Bold, fontSize = 18.sp, color = TextPrimary)
            Text("RoamingIQ 2.0 Governance, Bookings & Support", fontSize = 11.sp, color = TextSecondary)
          }
        },
        navigationIcon = {
          IconButton(onClick = onBack, modifier = Modifier.testTag("admin_back_button")) {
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
        .background(DarkNavyBg),
      contentPadding = PaddingValues(16.dp),
      verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
      // Metrics Cards
      item {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
          Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            MetricCard("Operators", "${adminOperators.size}", modifier = Modifier.weight(1f))
            MetricCard("Users / Leads", "${adminUsers.size}", modifier = Modifier.weight(1f))
          }
          Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            MetricCard("Bookings", "${adminBookings.size}", modifier = Modifier.weight(1f))
            MetricCard("Commission", "$platformCommission%", valueColor = PrimaryTeal, modifier = Modifier.weight(1f))
          }
        }
      }

      // F7: Grouped CMS Category Selector + Clean Module Tabs
      item {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
          LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
            items(moduleGroups.indices.toList()) { gIdx ->
              val (groupLabel, groupTabs) = moduleGroups[gIdx]
              val isGroupSelected = gIdx == activeGroupIndex
              FilterChip(
                selected = isGroupSelected,
                onClick = { selectedTab = groupTabs.first().first },
                label = { Text(groupLabel, fontSize = 12.sp, fontWeight = FontWeight.SemiBold) },
                colors = FilterChipDefaults.filterChipColors(
                  selectedContainerColor = RoamingOrange,
                  selectedLabelColor = Color.White,
                  containerColor = DarkNavyCard,
                  labelColor = TextSecondary
                ),
                modifier = Modifier.testTag("admin_group_${groupLabel.lowercase().replace(" ", "_")}")
              )
            }
          }

          ScrollableTabRow(
            selectedTabIndex = selectedVisualTabIndex,
            containerColor = DarkNavyCard,
            contentColor = PrimaryTeal,
            edgePadding = 8.dp,
            modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp))
          ) {
            tabItems.forEach { (tabId, title) ->
              Tab(
                selected = selectedTab == tabId,
                onClick = { selectedTab = tabId },
                text = {
                  Text(
                    title,
                    fontSize = 12.sp,
                    fontWeight = if (selectedTab == tabId) FontWeight.Bold else FontWeight.Medium,
                    color = if (selectedTab == tabId) PrimaryTeal else TextSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                  )
                },
                modifier = Modifier.testTag("admin_tab_${title}").defaultMinSize(minHeight = 48.dp)
              )
            }
          }
        }
      }

      // Tab Content Switcher
      when (selectedTab) {
        0 -> { // 1. DASHBOARD
          adminDashboardSection(
            platformCommission = platformCommission,
            dashboardReports = dashboardReports,
            onNavigateToPackages = { selectedTab = 1 },
            onNavigateToActivities = { selectedTab = 2 },
            onNavigateToSupport = { selectedTab = 6 },
            onNavigateToBookings = { selectedTab = 3 },
            onNavigateToOperatorsAndBookings = onNavigateToOperatorsAndBookings
          )
        }

        2 -> { // 3. ACTIVITIES
          adminActivityManagementSection(
            activitiesList = adminActivities,
            selectedCategory = activityFilterCategory,
            onCategorySelected = { activityFilterCategory = it },
            onAddActivity = {
              targetActivityForEdit = null
              showAddActivityDialog = true
            },
            onEditActivity = { act ->
              targetActivityForEdit = act
              showAddActivityDialog = true
            }
          )
        }

        5 -> { // COMMUNITY MODERATION (F3 Fixed: Canonical DISMISS_REPORT / WARN / HIDE)
          adminCommunityModerationSection(
            reports = moderationReports,
            onDismissReport = { id ->
              adminScope.launch {
                RoamingRepository.moderateCommunityPostWithBackend(id, "DISMISS_REPORT", "Report dismissed by admin")
                  .onSuccess {
                    refreshModerationQueue()
                    Toast.makeText(context, "Report dismissed on backend", Toast.LENGTH_SHORT).show()
                  }
                  .onFailure { err ->
                    Toast.makeText(context, err.message ?: "Failed to dismiss report", Toast.LENGTH_SHORT).show()
                  }
              }
            },
            onWarnAuthor = { id ->
              adminScope.launch {
                RoamingRepository.moderateCommunityPostWithBackend(id, "WARN", "Warning issued by admin")
                  .onSuccess {
                    refreshModerationQueue()
                    Toast.makeText(context, "Warning recorded on backend", Toast.LENGTH_SHORT).show()
                  }
                  .onFailure { err ->
                    Toast.makeText(context, err.message ?: "Failed to warn author", Toast.LENGTH_SHORT).show()
                  }
              }
            },
            onRemoveContent = { id ->
              adminScope.launch {
                RoamingRepository.moderateCommunityPostWithBackend(id, "HIDE", "Removed by admin moderation")
                  .onSuccess {
                    refreshModerationQueue()
                    Toast.makeText(context, "Post hidden on backend", Toast.LENGTH_SHORT).show()
                  }
                  .onFailure { err ->
                    Toast.makeText(context, err.message ?: "Failed to hide post", Toast.LENGTH_SHORT).show()
                  }
              }
            }
          )
        }
        109 -> { // AI KNOWLEDGE BASE & POSTGRESQL RAG MANAGER (Phase 7)
          adminKnowledgeManagerSection(
            documents = kbDocuments,
            isLoading = isKbLoading,
            ragPreview = kbRagPreview,
            ragQuery = kbRagQuery,
            onRagQueryChange = { kbRagQuery = it },
            onRunRagPreview = {
              if (kbRagQuery.isNotBlank()) {
                adminScope.launch {
                  RoamingRepository.previewKnowledgeRagFromBackend(kbRagQuery)
                    .onSuccess { kbRagPreview = it }
                    .onFailure { Toast.makeText(context, it.message ?: "RAG preview failed", Toast.LENGTH_SHORT).show() }
                }
              }
            },
            onRefresh = { adminScope.launch { refreshKnowledgeDocs() } },
            onReindexAll = {
              adminScope.launch {
                RoamingRepository.reindexKnowledgeBaseWithBackend()
                  .onSuccess { r ->
                    Toast.makeText(context, "Reindexed ${r.documents_reindexed} docs (${r.chunks_created} chunks)", Toast.LENGTH_SHORT).show()
                    refreshKnowledgeDocs()
                  }
                  .onFailure { Toast.makeText(context, it.message ?: "Reindex failed", Toast.LENGTH_SHORT).show() }
              }
            },
            onAddDocument = { title, region, tagsCsv, content ->
              adminScope.launch {
                val tags = tagsCsv.split(",").map { it.trim() }.filter { it.isNotBlank() }
                RoamingRepository.upsertKnowledgeDocumentWithBackend(title, content, region, tags)
                  .onSuccess {
                    Toast.makeText(context, "Knowledge guide saved & chunked", Toast.LENGTH_SHORT).show()
                    refreshKnowledgeDocs()
                  }
                  .onFailure { Toast.makeText(context, it.message ?: "Save failed", Toast.LENGTH_LONG).show() }
              }
            },
            onUpdateStatus = { docId, status ->
              adminScope.launch {
                RoamingRepository.updateKnowledgeStatusWithBackend(docId, status)
                  .onSuccess {
                    Toast.makeText(context, "Status set to $status", Toast.LENGTH_SHORT).show()
                    refreshKnowledgeDocs()
                  }
                  .onFailure { Toast.makeText(context, it.message ?: "Status update failed", Toast.LENGTH_SHORT).show() }
              }
            },
            onDeleteDocument = { docId ->
              adminScope.launch {
                RoamingRepository.deleteKnowledgeDocumentWithBackend(docId)
                  .onSuccess {
                    Toast.makeText(context, "Knowledge guide deleted", Toast.LENGTH_SHORT).show()
                    refreshKnowledgeDocs()
                  }
                  .onFailure { Toast.makeText(context, it.message ?: "Delete failed", Toast.LENGTH_SHORT).show() }
              }
            },
            onToggleEnabled = { docId, enabled ->
              adminScope.launch {
                RoamingRepository.toggleKnowledgeDocumentWithBackend(docId, enabled)
                  .onSuccess {
                    Toast.makeText(context, if (enabled) "Guide enabled for AI RAG" else "Guide disabled from AI RAG", Toast.LENGTH_SHORT).show()
                    refreshKnowledgeDocs()
                  }
                  .onFailure { Toast.makeText(context, it.message ?: "Toggle failed", Toast.LENGTH_SHORT).show() }
              }
            },
            onReprocessDocument = { docId ->
              adminScope.launch {
                RoamingRepository.reprocessKnowledgeDocumentWithBackend(docId)
                  .onSuccess {
                    Toast.makeText(context, "Guide reprocessed & version incremented", Toast.LENGTH_SHORT).show()
                    refreshKnowledgeDocs()
                  }
                  .onFailure { Toast.makeText(context, it.message ?: "Reprocess failed", Toast.LENGTH_SHORT).show() }
              }
            }
          )
        }

        8 -> { // 9. MARKETING & APPEARANCE CMS
          item {
            Card(
              shape = RoundedCornerShape(14.dp),
              colors = CardDefaults.cardColors(containerColor = DarkNavyCard),
              border = androidx.compose.foundation.BorderStroke(1.dp, CardBorder),
              modifier = Modifier.fillMaxWidth()
            ) {
              Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                  Column {
                    Text("Appearance & Media Management CMS", fontWeight = FontWeight.Bold, fontSize = 16.sp, color = TextPrimary)
                    Text("Version v${currentBranding.brandingVersion} • Published by ${currentBranding.updatedBy}", fontSize = 11.sp, color = TextSecondary)
                  }
                  Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = PrimaryTeal.copy(alpha = 0.2f)
                  ) {
                    Text("LIVE", color = PrimaryTeal, fontSize = 11.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp))
                  }
                }

                // 6 CMS Sub-Tabs
                val brandingTabs = listOf("1. General", "2. Logo", "3. Splash", "4. Login", "5. Colours", "6. Slots & Specs")
                ScrollableTabRow(
                  selectedTabIndex = brandingSubTab,
                  containerColor = DarkNavySecondary,
                  contentColor = PrimaryTeal,
                  edgePadding = 0.dp,
                  modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp))
                ) {
                  brandingTabs.forEachIndexed { sIdx, title ->
                    Tab(
                      selected = brandingSubTab == sIdx,
                      onClick = { brandingSubTab = sIdx },
                      text = { Text(title, fontSize = 11.sp, fontWeight = if (brandingSubTab == sIdx) FontWeight.Bold else FontWeight.Normal, color = if (brandingSubTab == sIdx) PrimaryTeal else TextSecondary) },
                      modifier = Modifier.defaultMinSize(minHeight = 40.dp)
                    )
                  }
                }

                // Helper component for branding images compatible with Android 13-16 photo picker
                @Composable
                fun ImageUploadField(
                    label: String,
                    screenName: String,
                    aspectRatio: String,
                    recommendedPx: String,
                    imageUrl: String,
                    isEnabled: Boolean = true,
                    fitMode: String = "Cover",
                    onEnableChanged: ((Boolean) -> Unit)? = null,
                    onFitModeChanged: ((String) -> Unit)? = null,
                    onImageSelected: (String) -> Unit,
                    brandingKey: String
                ) {
                    val context = LocalContext.current
                    val coroutineScope = rememberCoroutineScope()
                    var isUploading by remember { mutableStateOf(false) }
                    var uploadError by remember { mutableStateOf<String?>(null) }
                    val launcher = rememberLauncherForActivityResult(contract = ActivityResultContracts.PickVisualMedia()) { uri: Uri? ->
                        if (uri != null) {
                            isUploading = true
                            uploadError = null
                            coroutineScope.launch {
                                val bytes = withContext(Dispatchers.IO) {
                                    context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
                                }
                                if (bytes == null || bytes.isEmpty()) {
                                    uploadError = "Unable to read selected image bytes."
                                    Toast.makeText(context, uploadError, Toast.LENGTH_LONG).show()
                                } else {
                                    val mimeType = context.contentResolver.getType(uri) ?: "image/jpeg"
                                    val result = RoamingRepository.uploadMediaViaBackend(
                                        fileName = "${brandingKey}_${System.currentTimeMillis()}.jpg",
                                        bytes = bytes,
                                        mimeType = mimeType,
                                        folder = "branding"
                                    )
                                    val downloadUrl = result.getOrNull()
                                    if (result.isSuccess && !downloadUrl.isNullOrBlank()) {
                                        onImageSelected(downloadUrl)
                                        Toast.makeText(context, "$label uploaded successfully!", Toast.LENGTH_SHORT).show()
                                    } else {
                                        val err = result.exceptionOrNull()?.message ?: "Upload failed"
                                        uploadError = err
                                        Toast.makeText(context, "Upload failed: $err", Toast.LENGTH_LONG).show()
                                    }
                                }
                                isUploading = false
                            }
                        }
                    }
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = DarkNavySecondary,
                        border = androidx.compose.foundation.BorderStroke(1.dp, CardBorder),
                        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp)
                    ) {
                        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                Column {
                                    Text("$screenName • $label", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = TextPrimary)
                                    Text("Ratio: $aspectRatio • Rec: $recommendedPx • Max 10MB JPG/PNG/WebP", fontSize = 10.sp, color = TextMuted)
                                }
                                if (onEnableChanged != null) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Text(if (isEnabled) "Active" else "Disabled", fontSize = 11.sp, color = if (isEnabled) PrimaryTeal else TextMuted, fontWeight = FontWeight.Bold)
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Switch(checked = isEnabled, onCheckedChange = onEnableChanged)
                                    }
                                }
                            }

                            if (onFitModeChanged != null && isEnabled) {
                                Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Text("Fit Mode:", fontSize = 11.sp, color = TextSecondary, fontWeight = FontWeight.SemiBold)
                                    listOf("Cover", "Contain", "Fill").forEach { mode ->
                                        Surface(
                                            shape = RoundedCornerShape(6.dp),
                                            color = if (fitMode.equals(mode, ignoreCase = true)) PrimaryTeal else DarkNavyCard,
                                            modifier = Modifier.clickable { onFitModeChanged(mode) }
                                        ) {
                                            Text(mode, fontSize = 10.sp, color = if (fitMode.equals(mode, ignoreCase = true)) DarkNavyBg else TextSecondary, modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp), fontWeight = FontWeight.Bold)
                                        }
                                    }
                                }
                            }

                            Row(verticalAlignment = Alignment.CenterVertically) {
                                OutlinedTextField(
                                    value = imageUrl,
                                    onValueChange = {
                                        onImageSelected(it)
                                        uploadError = null
                                    },
                                    modifier = Modifier.weight(1f),
                                    singleLine = true,
                                    placeholder = { Text("Image URL or tap Pick", fontSize = 11.sp, color = TextMuted) },
                                    trailingIcon = {
                                        if (imageUrl.isNotBlank()) {
                                            IconButton(onClick = { onImageSelected("") }) {
                                                Icon(Icons.Default.Clear, contentDescription = "Clear URL", tint = TextMuted, modifier = Modifier.size(16.dp))
                                            }
                                        }
                                    }
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Button(
                                    onClick = {
                                        uploadError = null
                                        launcher.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                                    },
                                    enabled = !isUploading,
                                    colors = ButtonDefaults.buttonColors(containerColor = PrimaryTeal),
                                    modifier = Modifier.testTag("admin_image_upload_${brandingKey}")
                                ) {
                                    if (isUploading) {
                                        CircularProgressIndicator(modifier = Modifier.size(16.dp), color = DarkNavyBg, strokeWidth = 2.dp)
                                    } else {
                                        Icon(Icons.Default.AddPhotoAlternate, contentDescription = null, tint = DarkNavyBg, modifier = Modifier.size(16.dp))
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text("Pick", color = DarkNavyBg, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                                    }
                                }
                            }

                            if (uploadError != null) {
                                Surface(
                                    shape = RoundedCornerShape(6.dp),
                                    color = StatusRed.copy(alpha = 0.12f),
                                    border = androidx.compose.foundation.BorderStroke(1.dp, StatusRed.copy(alpha = 0.5f)),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Row(modifier = Modifier.padding(8.dp), verticalAlignment = Alignment.Top) {
                                        Icon(Icons.Default.ErrorOutline, contentDescription = null, tint = StatusRed, modifier = Modifier.size(16.dp))
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(uploadError ?: "", color = StatusRed, fontSize = 11.sp)
                                    }
                                }
                            }

                            if (imageUrl.isNotBlank() && isEnabled) {
                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = DarkNavyCard,
                                    border = androidx.compose.foundation.BorderStroke(1.dp, CardBorder),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Row(
                                        modifier = Modifier.padding(8.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        Surface(
                                            shape = RoundedCornerShape(6.dp),
                                            color = DarkNavySecondary,
                                            modifier = Modifier.size(60.dp)
                                        ) {
                                            AsyncImage(
                                                model = imageUrl,
                                                contentDescription = "$label Preview",
                                                modifier = Modifier.fillMaxSize().padding(2.dp)
                                            )
                                        }
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text("Live Preview ($aspectRatio • $fitMode)", fontWeight = FontWeight.Bold, fontSize = 11.sp, color = TextPrimary)
                                            Text(
                                                if (imageUrl.contains("cloudinary.com")) "Hosted on Cloudinary CDN" else "Configured Asset URL",
                                                fontSize = 10.sp,
                                                color = PrimaryTeal
                                            )
                                        }
                                        IconButton(onClick = { onImageSelected("") }) {
                                            Icon(Icons.Default.DeleteOutline, contentDescription = "Remove Image", tint = StatusRed, modifier = Modifier.size(18.dp))
                                        }
                                    }
                                }
                            } else if (!isEnabled) {
                                Text("Slot Disabled: Defaulting to solid #0A0F1D brand background", fontSize = 11.sp, color = PrimaryTeal, fontWeight = FontWeight.Medium)
                            }
                        }
                    }
                }

                when (brandingSubTab) {
                  0 -> { // 1. General Branding
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                      Text("General Identity & Preset Themes", fontWeight = FontWeight.Bold, fontSize = 14.sp, color = PrimaryTeal)
                      
                      Box(modifier = Modifier.fillMaxWidth()) {
                          OutlinedButton(onClick = { expandedPreset = true }, modifier = Modifier.fillMaxWidth()) { Text("Select Preset Theme") }
                          DropdownMenu(expanded = expandedPreset, onDismissRequest = { expandedPreset = false }, modifier = Modifier.fillMaxWidth()) {
                              BrandingPresets.presets.forEach { (name, preset) ->
                                  DropdownMenuItem(text = { Text(name) }, onClick = {
                                      adminBrandName = preset.brandName
                                      adminPrimaryColor = preset.primaryColorHex
                                      adminSecondaryColor = preset.secondaryColorHex
                                      adminBgColor = preset.backgroundColorHex
                                      adminCardColor = preset.cardColorHex
                                      expandedPreset = false
                                  })
                              }
                          }
                      }
                      OutlinedTextField(value = adminBrandName, onValueChange = { adminBrandName = it }, label = { Text("Brand Name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                      OutlinedTextField(value = adminTagline, onValueChange = { adminTagline = it }, label = { Text("App Main Tagline") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                      OutlinedTextField(value = adminSupportingTagline, onValueChange = { adminSupportingTagline = it }, label = { Text("Supporting Tagline") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                      OutlinedTextField(value = adminContactEmail, onValueChange = { adminContactEmail = it }, label = { Text("Support Contact Email") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                      OutlinedTextField(value = adminContactPhone, onValueChange = { adminContactPhone = it }, label = { Text("Support Contact Phone") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    }
                  }
                  1 -> { // 2. App Logo
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                      Text("App & Header Logos (Location Pin Vector & Mountain Art)", fontWeight = FontWeight.Bold, fontSize = 14.sp, color = PrimaryTeal)
                      ImageUploadField("Main Logo Asset URL", "App Shell", "1:1", "512 x 512 px", adminMainLogoUrl, true, "Cover", null, null, { adminMainLogoUrl = it }, "main_logo")
                      ImageUploadField("Splash Logo Asset URL", "Splash Screen", "1:1", "512 x 512 px", adminSplashLogoUrl, true, "Cover", null, null, { adminSplashLogoUrl = it }, "splash_logo")
                      ImageUploadField("Login Screen Logo URL", "Auth Screen", "1:1", "512 x 512 px", adminLoginLogoUrl, true, "Cover", null, null, { adminLoginLogoUrl = it }, "login_logo")
                      Text("Official RoamingIQ Branding: Orange location pin, white center, teal mountain graphics, deep navy background.", fontSize = 11.sp, color = TextMuted)
                    }
                  }
                  2 -> { // 3. Splash Screen
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                      Text("Splash Screen Background & Media", fontWeight = FontWeight.Bold, fontSize = 14.sp, color = PrimaryTeal)
                      ImageUploadField("Splash Background", "Splash Screen", "9:16", "1080 x 1920 px", adminSplashBgUrl, adminEnableSplashBg, adminSplashBgFitMode, { adminEnableSplashBg = it }, { adminSplashBgFitMode = it }, { adminSplashBgUrl = it }, "splash_bg")
                      OutlinedTextField(value = adminTagline, onValueChange = { adminTagline = it }, label = { Text("Splash Tagline") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                      Text("When Splash Background is disabled, the app opens cleanly with solid #0A0F1D background and official RoamingIQ logo.", fontSize = 11.sp, color = TextMuted)
                    }
                  }
                  3 -> { // 4. Login Screen
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                      Text("Login & Signup Screen Media Settings", fontWeight = FontWeight.Bold, fontSize = 14.sp, color = PrimaryTeal)
                      ImageUploadField("Login Background", "Login & Register", "16:9", "1280 x 720 px", adminLoginBgUrl, adminEnableLoginBg, adminLoginBgFitMode, { adminEnableLoginBg = it }, { adminLoginBgFitMode = it }, { adminLoginBgUrl = it }, "login_bg")
                      OutlinedTextField(value = adminHeadingText, onValueChange = { adminHeadingText = it }, label = { Text("Welcome Heading") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                      OutlinedTextField(value = adminWelcomeMsg, onValueChange = { adminWelcomeMsg = it }, label = { Text("Subtitle / Welcome Message") }, modifier = Modifier.fillMaxWidth())
                      OutlinedTextField(value = adminLoginButtonText, onValueChange = { adminLoginButtonText = it }, label = { Text("Login Button Text") }, singleLine = true, modifier = Modifier.fillMaxWidth())

                      Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text("Show Signup Link", fontSize = 13.sp, color = TextPrimary)
                        Switch(checked = adminShowSignup, onCheckedChange = { adminShowSignup = it })
                      }
                    }
                  }
                  4 -> { // 5. Colours & Theme
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                      Text("Theme & Colour Palette", fontWeight = FontWeight.Bold, fontSize = 14.sp, color = PrimaryTeal)
                      OutlinedTextField(value = adminPrimaryColor, onValueChange = { adminPrimaryColor = it }, label = { Text("Primary Colour Hex (#FF7A00)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                      OutlinedTextField(value = adminSecondaryColor, onValueChange = { adminSecondaryColor = it }, label = { Text("Secondary Colour Hex (#00BFA6)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                      OutlinedTextField(value = adminBgColor, onValueChange = { adminBgColor = it }, label = { Text("Background Colour Hex (#071B2D)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                      OutlinedTextField(value = adminCardColor, onValueChange = { adminCardColor = it }, label = { Text("Card Background Hex (#FAF3E0)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    }
                  }
                  5 -> { // 6. Slots & Specs
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                      Text("Centralized Image Slot Frame Specifications", fontWeight = FontWeight.Bold, fontSize = 14.sp, color = PrimaryTeal)
                      ImageUploadField("Home Promotional Banner", "Home Feed", "16:9", "1280 x 720 px", adminHeroBannerUrl, true, "Cover", null, null, { adminHeroBannerUrl = it }, "home_hero_banner")
                      
                      Surface(
                          shape = RoundedCornerShape(10.dp),
                          color = DarkNavySecondary,
                          border = androidx.compose.foundation.BorderStroke(1.dp, CardBorder),
                          modifier = Modifier.fillMaxWidth()
                      ) {
                          Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                              Text("App Image Frame Specification Reference:", fontWeight = FontWeight.Bold, fontSize = 12.sp, color = TextPrimary)
                              Text("• App Logo: 1:1 Aspect Ratio (512 x 512 px)", fontSize = 11.sp, color = TextSecondary)
                              Text("• Splash Logo: 1:1 Aspect Ratio (512 x 512 px)", fontSize = 11.sp, color = TextSecondary)
                              Text("• Home Hero Banner: 16:9 Aspect Ratio (1280 x 720 px)", fontSize = 11.sp, color = TextSecondary)
                              Text("• Destination Card: 4:5 Aspect Ratio (800 x 1000 px)", fontSize = 11.sp, color = TextSecondary)
                              Text("• Itinerary Cover: 16:9 Aspect Ratio (1280 x 720 px)", fontSize = 11.sp, color = TextSecondary)
                              Text("• Package Card: 4:5 Aspect Ratio (800 x 1000 px)", fontSize = 11.sp, color = TextSecondary)
                              Text("• Profile Photo: 1:1 Aspect Ratio (400 x 400 px)", fontSize = 11.sp, color = TextSecondary)
                              Text("• Profile Cover: 16:5 Aspect Ratio (1600 x 500 px)", fontSize = 11.sp, color = TextSecondary)
                              Text("• Community Post: Original Ratio with Safe Crop", fontSize = 11.sp, color = TextSecondary)
                              Text("• Login Illustration: Disabled by Default (Solid #0A0F1D)", fontSize = 11.sp, color = TextSecondary)
                          }
                      }
                      OutlinedTextField(value = adminHeroTitle, onValueChange = { adminHeroTitle = it }, label = { Text("Hero Title") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                      OutlinedTextField(value = adminHeroSubtitle, onValueChange = { adminHeroSubtitle = it }, label = { Text("Hero Subtitle") }, modifier = Modifier.fillMaxWidth())
                      OutlinedTextField(value = adminPromoTitle, onValueChange = { adminPromoTitle = it }, label = { Text("Seasonal Promo Title") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                      OutlinedTextField(value = adminPromoSubtitle, onValueChange = { adminPromoSubtitle = it }, label = { Text("Seasonal Promo Subtitle") }, modifier = Modifier.fillMaxWidth())
                    }
                  }
                }

                Divider(color = CardBorder, modifier = Modifier.padding(vertical = 4.dp))

                // Action Buttons: Save Draft, Publish, Restore, Reset
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                  Button(
                    onClick = {
                      val draft = AppBranding(
                        brandName = adminBrandName,
                        tagline = adminTagline,
                        supportingTagline = adminSupportingTagline,
                        mainLogoUrl = adminMainLogoUrl,
                        splashLogoUrl = adminSplashLogoUrl,
                        splashBackgroundUrl = adminSplashBgUrl,
                        loginLogoUrl = adminLoginLogoUrl,
                        loginBackgroundUrl = adminLoginBgUrl,
                        primaryColorHex = adminPrimaryColor,
                        secondaryColorHex = adminSecondaryColor,
                        backgroundColorHex = adminBgColor,
                        cardColorHex = adminCardColor,
                        headingText = adminHeadingText,
                        welcomeMessage = adminWelcomeMsg,
                        loginButtonText = adminLoginButtonText,
                        showSignup = adminShowSignup,
                        enableSplashBackground = adminEnableSplashBg,
                        splashBackgroundFitMode = adminSplashBgFitMode,
                        enableLoginBackground = adminEnableLoginBg,
                        loginBackgroundFitMode = adminLoginBgFitMode
                      )
                      RoamingRepository.saveBrandingDraft(draft, context)
                      Toast.makeText(context, "Branding Draft Saved Successfully!", Toast.LENGTH_SHORT).show()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = DarkNavySecondary),
                    modifier = Modifier.weight(1f)
                  ) {
                    Text("Save Draft", color = TextPrimary, fontSize = 12.sp)
                  }
                  Button(
                    onClick = {
                      val published = AppBranding(
                        brandName = adminBrandName,
                        tagline = adminTagline,
                        supportingTagline = adminSupportingTagline,
                        mainLogoUrl = adminMainLogoUrl,
                        splashLogoUrl = adminSplashLogoUrl,
                        splashBackgroundUrl = adminSplashBgUrl,
                        loginLogoUrl = adminLoginLogoUrl,
                        loginBackgroundUrl = adminLoginBgUrl,
                        primaryColorHex = adminPrimaryColor,
                        secondaryColorHex = adminSecondaryColor,
                        backgroundColorHex = adminBgColor,
                        cardColorHex = adminCardColor,
                        headingText = adminHeadingText,
                        welcomeMessage = adminWelcomeMsg,
                        loginButtonText = adminLoginButtonText,
                        showSignup = adminShowSignup,
                        enableSplashBackground = adminEnableSplashBg,
                        splashBackgroundFitMode = adminSplashBgFitMode,
                        enableLoginBackground = adminEnableLoginBg,
                        loginBackgroundFitMode = adminLoginBgFitMode
                      )
                      RoamingRepository.publishBranding(published, context)
                      RoamingRepository.updateHomeContent(
                        HomeContentConfig(
                          heroTitle = adminHeroTitle,
                          heroSubtitle = adminHeroSubtitle,
                          heroBannerUrl = adminHeroBannerUrl,
                          seasonalOfferTitle = adminPromoTitle,
                          seasonalOfferSubtitle = adminPromoSubtitle
                        )
                      )
                      Toast.makeText(context, "Branding & CMS Published Live!", Toast.LENGTH_LONG).show()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = PrimaryTeal),
                    modifier = Modifier.weight(1f)
                  ) {
                    Icon(Icons.Default.Publish, contentDescription = null, tint = DarkNavyBg, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Publish", color = DarkNavyBg, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                  }
                }

                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                  OutlinedButton(
                    onClick = {
                      RoamingRepository.restorePreviousBranding()
                      Toast.makeText(context, "Restored Previous Branding Version", Toast.LENGTH_SHORT).show()
                    },
                    border = androidx.compose.foundation.BorderStroke(1.dp, CardBorder),
                    modifier = Modifier.weight(1f)
                  ) {
                    Text("Restore Previous", fontSize = 11.sp, color = TextSecondary)
                  }
                  OutlinedButton(
                    onClick = {
                      RoamingRepository.resetBrandingToDefault()
                      adminBrandName = "RoamingIQ"
                      adminTagline = "Travel Smarter. Explore More."
                      adminPrimaryColor = "#F28C28"
                      adminSecondaryColor = "#153F3A"
                      adminBgColor = "#172B3A"
                      adminCardColor = "#1E3547"
                      Toast.makeText(context, "Reset to Default RoamingIQ Branding", Toast.LENGTH_SHORT).show()
                    },
                    border = androidx.compose.foundation.BorderStroke(1.dp, StatusRed),
                    modifier = Modifier.weight(1f)
                  ) {
                    Text("Reset Default", fontSize = 11.sp, color = StatusRed)
                  }
                }
              }
            }
          }
        }

        4 -> { // 5. OPERATORS & COMPLIANCE
          item {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
              Text("Operator Onboarding & Verification", fontWeight = FontWeight.Bold, fontSize = 16.sp, color = TextPrimary)
              OutlinedButton(
                onClick = { CsvExportHelper.exportOperatorsCsv(context, adminOperators) },
                border = androidx.compose.foundation.BorderStroke(1.dp, PrimaryTeal)
              ) {
                Icon(Icons.Default.Download, contentDescription = null, tint = PrimaryTeal, modifier = Modifier.size(14.dp))
                Spacer(modifier = Modifier.width(4.dp))
                Text("Export Operators CSV", fontSize = 11.sp, color = PrimaryTeal)
              }
            }
          }

          items(adminOperators, key = { it.operatorId }) { op ->
            val isUpdatingOp = updatingOperatorId == op.operatorId
            Card(
              shape = RoundedCornerShape(14.dp),
              colors = CardDefaults.cardColors(containerColor = DarkNavyCard),
              border = androidx.compose.foundation.BorderStroke(1.dp, CardBorder),
              modifier = Modifier.fillMaxWidth().testTag("admin_operator_${op.operatorId}")
            ) {
              Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                  modifier = Modifier.fillMaxWidth(),
                  horizontalArrangement = Arrangement.SpaceBetween,
                  verticalAlignment = Alignment.CenterVertically
                ) {
                  Text(op.businessName, fontWeight = FontWeight.Bold, fontSize = 15.sp, color = TextPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                  Spacer(modifier = Modifier.width(8.dp))
                  val badgeColor = when (op.status) {
                    "APPROVED" -> StatusGreen
                    "SUSPENDED" -> StatusRed
                    "REJECTED" -> StatusRed
                    else -> AccentOrange
                  }
                  Surface(
                    color = badgeColor.copy(alpha = 0.15f),
                    shape = RoundedCornerShape(6.dp),
                    border = androidx.compose.foundation.BorderStroke(1.dp, badgeColor)
                  ) {
                    Text(op.status, color = badgeColor, fontSize = 10.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp))
                  }
                }

                Text("Category: ${op.category} • Lead: ${op.contactName}", fontSize = 12.sp, color = TextSecondary)
                Text("Email: ${op.contactEmail} • City: ${op.city}", fontSize = 12.sp, color = TextSecondary)

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                  if (op.status != "APPROVED") {
                    Button(
                      onClick = {
                        updatingOperatorId = op.operatorId
                        adminScope.launch {
                          val res = RoamingRepository.updateOperatorStatusWithBackend(op.operatorId, "APPROVED", "Approved by compliance team")
                          updatingOperatorId = null
                          res.onSuccess {
                            Toast.makeText(context, "${op.businessName} Approved!", Toast.LENGTH_SHORT).show()
                          }.onFailure { err ->
                            Toast.makeText(context, err.message ?: "Unable to approve operator.", Toast.LENGTH_LONG).show()
                          }
                        }
                      },
                      enabled = !isUpdatingOp,
                      colors = ButtonDefaults.buttonColors(containerColor = StatusGreen),
                      shape = RoundedCornerShape(8.dp),
                      modifier = Modifier.weight(1f)
                    ) {
                      Text(if (isUpdatingOp) "Saving..." else "Approve", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                    }
                  }

                  if (op.status == "APPROVED") {
                    OutlinedButton(
                      onClick = {
                        updatingOperatorId = op.operatorId
                        adminScope.launch {
                          val res = RoamingRepository.updateOperatorStatusWithBackend(op.operatorId, "SUSPENDED", "Suspended due to policy audit")
                          updatingOperatorId = null
                          res.onSuccess {
                            Toast.makeText(context, "${op.businessName} Suspended!", Toast.LENGTH_SHORT).show()
                          }.onFailure { err ->
                            Toast.makeText(context, err.message ?: "Unable to suspend operator.", Toast.LENGTH_LONG).show()
                          }
                        }
                      },
                      enabled = !isUpdatingOp,
                      border = androidx.compose.foundation.BorderStroke(1.dp, StatusRed),
                      shape = RoundedCornerShape(8.dp),
                      modifier = Modifier.weight(1f)
                    ) {
                      Text(if (isUpdatingOp) "Saving..." else "Suspend", color = StatusRed, fontSize = 12.sp)
                    }
                  } else {
                    OutlinedButton(
                      onClick = {
                        updatingOperatorId = op.operatorId
                        adminScope.launch {
                          val res = RoamingRepository.updateOperatorStatusWithBackend(op.operatorId, "REJECTED", "Rejected incomplete documentation")
                          updatingOperatorId = null
                          res.onSuccess {
                            Toast.makeText(context, "${op.businessName} Rejected.", Toast.LENGTH_SHORT).show()
                          }.onFailure { err ->
                            Toast.makeText(context, err.message ?: "Unable to reject operator.", Toast.LENGTH_LONG).show()
                          }
                        }
                      },
                      enabled = !isUpdatingOp,
                      border = androidx.compose.foundation.BorderStroke(1.dp, StatusRed),
                      shape = RoundedCornerShape(8.dp),
                      modifier = Modifier.weight(1f)
                    ) {
                      Text("Reject", color = StatusRed, fontSize = 12.sp)
                    }
                  }
                }
              }
            }
          }

          // -----------------------------------------------------------------
          // TRAVELER COMMUNITY, WALLETS & REWARDS GOVERNANCE
          // -----------------------------------------------------------------
          item {
            Spacer(modifier = Modifier.height(12.dp))
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically
            ) {
              Column {
                Text("Traveler Community & Wallet Governance", fontWeight = FontWeight.Bold, fontSize = 16.sp, color = TextPrimary)
                Text("Manage roamer balances, reward points & verification status", fontSize = 11.5.sp, color = TextSecondary)
              }
              Surface(
                color = PrimaryTeal.copy(alpha = 0.15f),
                shape = RoundedCornerShape(8.dp)
              ) {
                Text(
                  "${adminDiscoverableTravelers.size} Active Roamers",
                  fontSize = 11.sp,
                  fontWeight = FontWeight.Bold,
                  color = PrimaryTeal,
                  modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                )
              }
            }
          }

          items(adminDiscoverableTravelers, key = { "traveler_${it.userId}" }) { traveler ->
            val w = RoamingRepository.getUserWallet(traveler.userId)
            Card(
              shape = RoundedCornerShape(14.dp),
              colors = CardDefaults.cardColors(containerColor = DarkNavyCard),
              border = androidx.compose.foundation.BorderStroke(1.dp, CardBorder),
              modifier = Modifier.fillMaxWidth().testTag("admin_traveler_governance_${traveler.userId}")
            ) {
              Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                  modifier = Modifier.fillMaxWidth(),
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                  if (traveler.avatar.isNotBlank()) {
                    AsyncImage(
                      model = traveler.avatar,
                      contentDescription = traveler.name,
                      contentScale = ContentScale.Crop,
                      modifier = Modifier.size(44.dp).clip(CircleShape).border(1.5.dp, TealAccent, CircleShape)
                    )
                  } else {
                    Box(
                      modifier = Modifier.size(44.dp).clip(CircleShape).background(PrimaryTeal.copy(alpha = 0.25f)),
                      contentAlignment = Alignment.Center
                    ) {
                      Text(traveler.name.take(1).uppercase(), fontSize = 18.sp, fontWeight = FontWeight.Bold, color = TealAccent)
                    }
                  }

                  Column(modifier = Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                      Text(traveler.name, fontWeight = FontWeight.Bold, fontSize = 14.5.sp, color = TextPrimary)
                      if (traveler.isVerified) {
                        Icon(Icons.Default.Verified, contentDescription = "Verified", tint = VerifiedTeal, modifier = Modifier.size(15.dp))
                      }
                    }
                    Text("${traveler.username} • ${traveler.homeCity}", fontSize = 11.sp, color = TextSecondary)
                  }

                  Surface(
                    color = if (traveler.isVerified) StatusGreen.copy(alpha = 0.15f) else AccentOrange.copy(alpha = 0.15f),
                    shape = RoundedCornerShape(6.dp)
                  ) {
                    Text(
                      if (traveler.isVerified) "VERIFIED" else "STANDARD",
                      fontSize = 10.sp,
                      fontWeight = FontWeight.Bold,
                      color = if (traveler.isVerified) StatusGreen else AccentOrange,
                      modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                    )
                  }
                }

                Surface(
                  color = DarkNavyBg,
                  shape = RoundedCornerShape(8.dp),
                  modifier = Modifier.fillMaxWidth()
                ) {
                  Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween
                  ) {
                    Column {
                      Text("Cash Wallet Balance", fontSize = 10.sp, color = TextMuted)
                      Text("₹${String.format(java.util.Locale.US, "%,.2f", w.balanceInr)}", fontWeight = FontWeight.Bold, fontSize = 13.5.sp, color = Color.White)
                    }
                    Column {
                      Text("RoamingCoins", fontSize = 10.sp, color = TextMuted)
                      Text("${w.rewardCoins} 🪙", fontWeight = FontWeight.Bold, fontSize = 13.5.sp, color = AccentGold)
                    }
                    Column {
                      Text("Trips Taken", fontSize = 10.sp, color = TextMuted)
                      Text("${traveler.tripsCount} trips", fontWeight = FontWeight.Bold, fontSize = 13.5.sp, color = TealAccent)
                    }
                  }
                }

                Row(
                  modifier = Modifier.fillMaxWidth(),
                  horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                  Button(
                    onClick = {
                      adminSelectedTravelerForWallet = traveler
                      adminWalletGrantAmountText = "500"
                      adminWalletGrantReasonText = "Platform promotional credit"
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = PrimaryTeal),
                    shape = RoundedCornerShape(8.dp),
                    modifier = Modifier.weight(1f).testTag("grant_wallet_${traveler.userId}")
                  ) {
                    Text("Grant ₹", fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
                  }

                  Button(
                    onClick = {
                      adminSelectedTravelerForCoins = traveler
                      adminCoinsGrantAmountText = "200"
                      adminCoinsGrantReasonText = "Community contributor reward"
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = AccentGold),
                    shape = RoundedCornerShape(8.dp),
                    modifier = Modifier.weight(1f).testTag("grant_coins_${traveler.userId}")
                  ) {
                    Text("Grant 🪙", fontSize = 11.5.sp, fontWeight = FontWeight.Bold, color = Color.Black)
                  }

                  OutlinedButton(
                    onClick = {
                      val newStatus = RoamingRepository.adminToggleUserVerification(traveler.userId)
                      Toast.makeText(context, "${traveler.name} verification set to $newStatus", Toast.LENGTH_SHORT).show()
                    },
                    shape = RoundedCornerShape(8.dp),
                    border = androidx.compose.foundation.BorderStroke(1.dp, CardBorder),
                    modifier = Modifier.weight(1f).testTag("toggle_verify_${traveler.userId}")
                  ) {
                    Text(if (traveler.isVerified) "Unverify" else "Verify", fontSize = 11.sp, color = TextPrimary)
                  }
                }
              }
            }
          }
        }

        102 -> { // PROPERTIES & ROOMS (DISCONTINUED)
          item {
            Column(modifier = Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
              Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
              ) {
                Text("Properties & Inventory", fontWeight = FontWeight.Bold, fontSize = 16.sp, color = TextPrimary)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                  OutlinedButton(
                    onClick = { CsvExportHelper.exportPropertiesCsv(context, RoamingRepository.stays) },
                    border = androidx.compose.foundation.BorderStroke(1.dp, PrimaryTeal),
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)
                  ) {
                    Icon(Icons.Default.Download, contentDescription = null, tint = PrimaryTeal, modifier = Modifier.size(14.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Export CSV", fontSize = 11.sp, color = PrimaryTeal)
                  }
                  Button(
                    onClick = {
                      targetStayForEdit = null
                      showPropertyEditor = true
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = PrimaryTeal),
                    shape = RoundedCornerShape(10.dp),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                  ) {
                    Icon(Icons.Default.Add, contentDescription = null, tint = DarkNavyBg, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Add Property", color = DarkNavyBg, fontWeight = FontWeight.Bold, fontSize = 12.sp, maxLines = 1)
                  }
                }
              }
            }
          }

          items(RoamingRepository.stays, key = { it.id }) { stay ->
            Card(
              shape = RoundedCornerShape(14.dp),
              colors = CardDefaults.cardColors(containerColor = DarkNavyCard),
              border = androidx.compose.foundation.BorderStroke(1.dp, CardBorder),
              modifier = Modifier.fillMaxWidth().testTag("admin_stay_${stay.id}")
            ) {
              Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                  modifier = Modifier.fillMaxWidth(),
                  horizontalArrangement = Arrangement.SpaceBetween,
                  verticalAlignment = Alignment.CenterVertically
                ) {
                  Column(modifier = Modifier.weight(1f)) {
                    Text(stay.name, fontWeight = FontWeight.Bold, fontSize = 15.sp, color = TextPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text("${stay.location} • Op: ${stay.assignedOperatorId}", fontSize = 11.sp, color = TextSecondary)
                  }
                  Surface(
                    color = if (stay.publicationStatus == "PUBLISHED") StatusGreen.copy(alpha = 0.15f) else AccentOrange.copy(alpha = 0.15f),
                    shape = RoundedCornerShape(6.dp),
                    border = androidx.compose.foundation.BorderStroke(1.dp, if (stay.publicationStatus == "PUBLISHED") StatusGreen else AccentOrange)
                  ) {
                    Text(stay.publicationStatus, color = if (stay.publicationStatus == "PUBLISHED") StatusGreen else AccentOrange, fontSize = 10.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp))
                  }
                }

                Text("Rooms: ${stay.rooms.size} • Base Rate: ₹${stay.pricePerNightInr}/nt", fontSize = 12.sp, color = TextSecondary)

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                  OutlinedButton(
                    onClick = {
                      targetStayForEdit = stay
                      showPropertyEditor = true
                    },
                    border = androidx.compose.foundation.BorderStroke(1.dp, PrimaryTeal),
                    shape = RoundedCornerShape(8.dp),
                    modifier = Modifier.weight(1f)
                  ) {
                    Icon(Icons.Default.Edit, contentDescription = "Edit", tint = PrimaryTeal, modifier = Modifier.size(14.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Edit Property", color = PrimaryTeal, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                  }

                  if (stay.publicationStatus != "PUBLISHED") {
                    Button(
                      onClick = {
                        RoamingRepository.publishListing(stay.id)
                        Toast.makeText(context, "${stay.name} Published!", Toast.LENGTH_SHORT).show()
                      },
                      colors = ButtonDefaults.buttonColors(containerColor = StatusGreen),
                      shape = RoundedCornerShape(8.dp),
                      modifier = Modifier.weight(1f)
                    ) {
                      Text("Publish", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                    }
                  } else {
                    OutlinedButton(
                      onClick = {
                        RoamingRepository.unpublishListing(stay.id)
                        Toast.makeText(context, "${stay.name} Unpublished.", Toast.LENGTH_SHORT).show()
                      },
                      border = androidx.compose.foundation.BorderStroke(1.dp, CardBorder),
                      shape = RoundedCornerShape(8.dp),
                      modifier = Modifier.weight(1f)
                    ) {
                      Text("Unpublish", color = TextSecondary, fontSize = 12.sp)
                    }
                  }
                }
              }
            }
          }
        }

        1 -> { // 2. PACKAGES & EXPERIENCES
          item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
              Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text("Travel Packages & Experiences", fontWeight = FontWeight.Bold, fontSize = 16.sp, color = TextPrimary)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                  OutlinedButton(
                    onClick = { CsvExportHelper.exportPackagesCsv(context, adminPackages) },
                    border = androidx.compose.foundation.BorderStroke(1.dp, PrimaryTeal),
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)
                  ) {
                    Icon(Icons.Default.Download, contentDescription = null, tint = PrimaryTeal, modifier = Modifier.size(14.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Export CSV", fontSize = 11.sp, color = PrimaryTeal)
                  }
                  Button(
                    onClick = {
                      targetPackageForEdit = null
                      showPackageEditor = true
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = PrimaryTeal),
                    shape = RoundedCornerShape(10.dp),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                  ) {
                    Icon(Icons.Default.Add, contentDescription = null, tint = DarkNavyBg, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Add Package", color = DarkNavyBg, fontWeight = FontWeight.Bold, fontSize = 12.sp, maxLines = 1)
                  }
                }
              }
            }
          }

          items(adminPackages, key = { it.id }) { pkg ->
            val isMutatingPkg = mutatingPackageId == pkg.id
            Card(
              shape = RoundedCornerShape(12.dp),
              colors = CardDefaults.cardColors(containerColor = DarkNavyCard),
              border = androidx.compose.foundation.BorderStroke(1.dp, CardBorder),
              modifier = Modifier.fillMaxWidth()
            ) {
              Row(
                modifier = Modifier.padding(14.dp).fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
              ) {
                Column(modifier = Modifier.weight(1f)) {
                  Text(pkg.title, fontWeight = FontWeight.Bold, fontSize = 14.sp, color = TextPrimary)
                  Text("${pkg.destination} • ₹${pkg.priceInr} • ${pkg.durationDays} Days", fontSize = 12.sp, color = TextSecondary)
                  Text("Category: ${pkg.category}", fontSize = 11.sp, color = PrimaryTeal)
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                  OutlinedButton(
                    onClick = {
                      targetPackageForEdit = pkg
                      showPackageEditor = true
                    },
                    enabled = !isMutatingPkg,
                    border = androidx.compose.foundation.BorderStroke(1.dp, PrimaryTeal),
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)
                  ) {
                    Text("Edit", color = PrimaryTeal, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                  }
                  OutlinedButton(
                    onClick = {
                      mutatingPackageId = pkg.id
                      adminScope.launch {
                        val res = RoamingRepository.duplicatePackageWithBackend(pkg.id)
                        mutatingPackageId = null
                        res.onSuccess {
                          Toast.makeText(context, "Package duplicated on backend!", Toast.LENGTH_SHORT).show()
                        }.onFailure { err ->
                          Toast.makeText(context, err.message ?: "Unable to duplicate package.", Toast.LENGTH_LONG).show()
                        }
                      }
                    },
                    enabled = !isMutatingPkg,
                    border = androidx.compose.foundation.BorderStroke(1.dp, AccentGold),
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)
                  ) {
                    Text("Duplicate", color = AccentGold, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                  }
                  Button(
                    onClick = {
                      mutatingPackageId = pkg.id
                      adminScope.launch {
                        val res = RoamingRepository.archivePackageWithBackend(pkg.id)
                        mutatingPackageId = null
                        res.onSuccess {
                          Toast.makeText(context, "Package archived on backend!", Toast.LENGTH_SHORT).show()
                        }.onFailure { err ->
                          Toast.makeText(context, err.message ?: "Unable to archive package.", Toast.LENGTH_LONG).show()
                        }
                      }
                    },
                    enabled = !isMutatingPkg,
                    colors = ButtonDefaults.buttonColors(containerColor = StatusRed.copy(alpha = 0.2f)),
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)
                  ) {
                    Text("Archive", color = StatusRed, fontSize = 11.sp)
                  }
                }
              }
            }
          }
        }

        104 -> { // CUSTOM PACKAGE REQUESTS
          item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
              Text("Custom Package Requests", fontWeight = FontWeight.Bold, fontSize = 16.sp, color = TextPrimary)
              Text("Incoming customer custom trip requests & package proposals", fontSize = 11.sp, color = TextSecondary)
            }
          }

          if (RoamingRepository.customTripRequests.isEmpty()) {
            item {
              Card(
                shape = RoundedCornerShape(12.dp),
                colors = CardDefaults.cardColors(containerColor = DarkNavyCard),
                modifier = Modifier.fillMaxWidth()
              ) {
                Text("No custom trip requests found.", modifier = Modifier.padding(16.dp), color = TextSecondary, fontSize = 13.sp)
              }
            }
          } else {
            items(RoamingRepository.customTripRequests, key = { it.requestNumber }) { req ->
              var showPropModal by remember { mutableStateOf(false) }

              Card(
                shape = RoundedCornerShape(12.dp),
                colors = CardDefaults.cardColors(containerColor = DarkNavyCard),
                border = androidx.compose.foundation.BorderStroke(1.dp, CardBorder),
                modifier = Modifier.fillMaxWidth().testTag("admin_custom_req_${req.requestNumber}")
              ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                  Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text("#${req.requestNumber} • ${req.destination}", fontWeight = FontWeight.Bold, fontSize = 15.sp, color = TextPrimary)
                    Surface(shape = RoundedCornerShape(6.dp), color = PrimaryTeal.copy(alpha = 0.2f)) {
                      Text(req.status, color = PrimaryTeal, fontSize = 10.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp))
                    }
                  }
                  Text("${req.durationDays} Days • ${req.travellersCount} Travelers • Budget: ₹${req.budgetInr} / person", fontSize = 12.sp, color = TextSecondary)
                  Text("Stay: ${req.preferredAccommodationType} • Transport: ${req.transportRequired}", fontSize = 12.sp, color = TextSecondary)
                  if (req.notes.isNotBlank()) {
                    Text("Notes: ${req.notes}", fontSize = 11.sp, color = TextMuted)
                  }

                  Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    Button(
                      onClick = { showPropModal = true },
                      colors = ButtonDefaults.buttonColors(containerColor = PrimaryTeal),
                      shape = RoundedCornerShape(8.dp),
                      modifier = Modifier.weight(1f)
                    ) {
                      Text("Create & Send Proposal", color = DarkNavyBg, fontWeight = FontWeight.Bold, fontSize = 11.sp)
                    }

                    OutlinedButton(
                      onClick = {
                        adminScope.launch {
                          val existing = adminSupportThreads.find {
                            it.bookingId == req.requestNumber || it.subject.contains(req.requestNumber, ignoreCase = true)
                          }
                          if (existing != null) {
                            targetSupportChatForEdit = existing
                            showSupportChatModal = true
                          } else {
                            val createRes = RoamingRepository.createSupportThreadWithBackend(
                              subject = "Custom Package #${req.requestNumber}: ${req.destination}",
                              message = "Concierge follow-up opened for ${req.destination} (${req.durationDays}D / ${req.travellersCount} travelers).",
                              category = "CUSTOM_TRIP",
                              bookingId = req.requestNumber,
                              targetUserId = req.userId.takeIf { it.isNotBlank() }
                            )
                            createRes.onSuccess { created ->
                              targetSupportChatForEdit = created
                              showSupportChatModal = true
                            }.onFailure { err ->
                              Toast.makeText(context, err.message ?: "Unable to open concierge support thread.", Toast.LENGTH_LONG).show()
                            }
                          }
                        }
                      },
                      border = androidx.compose.foundation.BorderStroke(1.dp, CardBorder),
                      shape = RoundedCornerShape(8.dp),
                      modifier = Modifier.weight(1f)
                    ) {
                      Text("Open Chat", color = TextPrimary, fontSize = 11.sp)
                    }
                  }
                }
              }

              if (showPropModal) {
                CustomProposalDialog(
                  request = req,
                  onDismiss = { showPropModal = false },
                  onSent = { showPropModal = false }
                )
              }
            }
          }
        }

        105 -> { // PRIVATE BUS ROUTES (DISCONTINUED)
          item {
            Card(
              shape = RoundedCornerShape(12.dp),
              colors = CardDefaults.cardColors(containerColor = DarkNavyCard),
              modifier = Modifier.fillMaxWidth()
            ) {
              Column(modifier = Modifier.padding(16.dp)) {
                Text("Bus & Transport module discontinued.", color = TextSecondary, fontSize = 13.sp)
              }
            }
          }
        }

        106 -> { // DESTINATIONS & ATTRACTIONS
          item {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
              Text("Destinations & Attractions", fontWeight = FontWeight.Bold, fontSize = 16.sp, color = TextPrimary)
              Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                OutlinedButton(
                  onClick = { CsvExportHelper.exportDestinationsCsv(context, RoamingRepository.destinations) },
                  border = androidx.compose.foundation.BorderStroke(1.dp, PrimaryTeal),
                  contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)
                ) {
                  Icon(Icons.Default.Download, contentDescription = null, tint = PrimaryTeal, modifier = Modifier.size(14.dp))
                  Spacer(modifier = Modifier.width(4.dp))
                  Text("Export CSV", fontSize = 11.sp, color = PrimaryTeal)
                }
                Button(
                  onClick = {
                    targetDestinationForEdit = null
                    showDestinationEditor = true
                  },
                  colors = ButtonDefaults.buttonColors(containerColor = PrimaryTeal),
                  shape = RoundedCornerShape(10.dp),
                  contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                ) {
                  Icon(Icons.Default.Add, contentDescription = null, tint = DarkNavyBg, modifier = Modifier.size(16.dp))
                  Spacer(modifier = Modifier.width(4.dp))
                  Text("Add Dest", color = DarkNavyBg, fontWeight = FontWeight.Bold, fontSize = 12.sp, maxLines = 1)
                }
              }
            }
          }

          items(RoamingRepository.destinations, key = { it.id }) { dest ->
            Card(
              shape = RoundedCornerShape(12.dp),
              colors = CardDefaults.cardColors(containerColor = DarkNavyCard),
              border = androidx.compose.foundation.BorderStroke(1.dp, CardBorder),
              modifier = Modifier.fillMaxWidth()
            ) {
              Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                  Text("${dest.name}, ${dest.state}", fontWeight = FontWeight.Bold, fontSize = 15.sp, color = TextPrimary)
                  OutlinedButton(
                    onClick = {
                      targetDestinationForEdit = dest
                      showDestinationEditor = true
                    },
                    border = androidx.compose.foundation.BorderStroke(1.dp, PrimaryTeal),
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                  ) {
                    Text("Edit Dest", color = PrimaryTeal, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                  }
                }
                Text(dest.tagline, fontSize = 12.sp, color = PrimaryTeal)
                Text("Attractions: ${dest.attractions.joinToString()}", fontSize = 11.sp, color = TextSecondary)
              }
            }
          }
        }

        3 -> { // 4. BOOKINGS & WORKFLOW MANAGEMENT
          item {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
              Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text("Platform Booking Ledger", fontWeight = FontWeight.Bold, fontSize = 16.sp, color = TextPrimary)
                OutlinedButton(
                  onClick = {
                    val filteredList = adminBookings.filter { b ->
                      (selectedBookingCategory == "All" || b.category.equals(selectedBookingCategory, ignoreCase = true)) &&
                      (selectedBookingStatus == "All" || b.status.equals(selectedBookingStatus, ignoreCase = true)) &&
                      (bookingSearchQuery.isBlank() || b.itemTitle.contains(bookingSearchQuery, ignoreCase = true) || b.guestName.contains(bookingSearchQuery, ignoreCase = true) || b.bookingId.contains(bookingSearchQuery, ignoreCase = true))
                    }
                    CsvExportHelper.exportBookingsCsv(context, filteredList)
                  },
                  border = androidx.compose.foundation.BorderStroke(1.dp, PrimaryTeal)
                ) {
                  Icon(Icons.Default.Download, contentDescription = null, tint = PrimaryTeal, modifier = Modifier.size(14.dp))
                  Spacer(modifier = Modifier.width(4.dp))
                  Text("Export Bookings CSV", fontSize = 11.sp, color = PrimaryTeal)
                }
              }

              // Search & Filter Controls
              OutlinedTextField(
                value = bookingSearchQuery,
                onValueChange = { bookingSearchQuery = it },
                placeholder = { Text("Search by Guest, Ref ID, or Title...", fontSize = 12.sp) },
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, tint = PrimaryTeal) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
              )

              Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                listOf("All", "Stay", "Bus", "Package").forEach { cat ->
                  FilterChip(
                    selected = selectedBookingCategory == cat,
                    onClick = { selectedBookingCategory = cat },
                    label = { Text(cat, fontSize = 10.sp) }
                  )
                }
              }
            }
          }

          val filteredBookings = adminBookings.filter { b ->
            (selectedBookingCategory == "All" || b.category.contains(selectedBookingCategory, ignoreCase = true)) &&
            (selectedBookingStatus == "All" || b.status.equals(selectedBookingStatus, ignoreCase = true)) &&
            (bookingSearchQuery.isBlank() || b.itemTitle.contains(bookingSearchQuery, ignoreCase = true) || b.guestName.contains(bookingSearchQuery, ignoreCase = true) || b.bookingId.contains(bookingSearchQuery, ignoreCase = true))
          }

          if (filteredBookings.isEmpty()) {
            item {
              Box(modifier = Modifier.fillMaxWidth().padding(32.dp), contentAlignment = Alignment.Center) {
                Text("No booking records match filter criteria.", color = TextSecondary)
              }
            }
          } else {
            items(filteredBookings, key = { it.bookingId }) { booking ->
              Card(
                shape = RoundedCornerShape(14.dp),
                colors = CardDefaults.cardColors(containerColor = DarkNavyCard),
                border = androidx.compose.foundation.BorderStroke(1.dp, CardBorder),
                modifier = Modifier.fillMaxWidth().testTag("admin_booking_${booking.id}")
              ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                  Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(booking.itemTitle, fontWeight = FontWeight.Bold, fontSize = 15.sp, color = TextPrimary, modifier = Modifier.weight(1f))
                    Surface(
                      color = when (booking.status.uppercase()) {
                        "CONFIRMED" -> StatusGreen.copy(alpha = 0.15f)
                        "CANCELLED" -> StatusRed.copy(alpha = 0.15f)
                        "REJECTED" -> StatusRed.copy(alpha = 0.15f)
                        else -> AccentOrange.copy(alpha = 0.15f)
                      },
                      shape = RoundedCornerShape(6.dp),
                      border = androidx.compose.foundation.BorderStroke(1.dp, if (booking.status.uppercase() == "CONFIRMED") StatusGreen else AccentOrange)
                    ) {
                      Text(booking.status, fontSize = 10.sp, fontWeight = FontWeight.Bold, color = if (booking.status.uppercase() == "CONFIRMED") StatusGreen else AccentOrange, modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp))
                    }
                  }

                  Text("Ref: ${booking.id} • Guest: ${booking.guestName} • Operator: ${booking.operatorId}", fontSize = 12.sp, color = TextSecondary)
                  Text("Total Amount: ${booking.amount} • Payment: ${booking.paymentMode}", fontWeight = FontWeight.Bold, fontSize = 13.sp, color = PrimaryTeal)

                  Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    Button(
                      onClick = {
                        targetBookingForEdit = booking
                        showBookingEditorModal = true
                      },
                      colors = ButtonDefaults.buttonColors(containerColor = PrimaryTeal),
                      shape = RoundedCornerShape(8.dp),
                      modifier = Modifier.weight(1f)
                    ) {
                      Icon(Icons.Default.Edit, contentDescription = null, tint = DarkNavyBg, modifier = Modifier.size(14.dp))
                      Spacer(modifier = Modifier.width(4.dp))
                      Text("Manage Booking", color = DarkNavyBg, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                    }

                    OutlinedButton(
                      onClick = {
                        adminScope.launch {
                          val existing = adminSupportThreads.find {
                            it.bookingId == booking.bookingId ||
                              it.subject.contains(booking.bookingId, ignoreCase = true) ||
                              (booking.userId.isNotBlank() && it.userId == booking.userId)
                          }
                          if (existing != null) {
                            targetSupportChatForEdit = existing
                            showSupportChatModal = true
                          } else {
                            val createRes = RoamingRepository.createSupportThreadWithBackend(
                              subject = "Booking Support #${booking.bookingId}: ${booking.itemTitle}",
                              message = "Support follow-up opened for booking #${booking.bookingId} (${booking.itemTitle}).",
                              category = "BOOKING",
                              bookingId = booking.bookingId,
                              targetUserId = booking.userId.takeIf { it.isNotBlank() }
                            )
                            createRes.onSuccess { created ->
                              targetSupportChatForEdit = created
                              showSupportChatModal = true
                            }.onFailure { err ->
                              Toast.makeText(context, err.message ?: "Unable to open booking support thread.", Toast.LENGTH_LONG).show()
                            }
                          }
                        }
                      },
                      border = androidx.compose.foundation.BorderStroke(1.dp, PrimaryTeal),
                      shape = RoundedCornerShape(8.dp),
                      modifier = Modifier.weight(1f)
                    ) {
                      Icon(Icons.Default.Chat, contentDescription = null, tint = PrimaryTeal, modifier = Modifier.size(14.dp))
                      Spacer(modifier = Modifier.width(4.dp))
                      Text("Open Support Chat", color = PrimaryTeal, fontSize = 12.sp)
                    }
                  }
                }
              }
            }
          }
        }

        108 -> { // PAYMENT MANAGEMENT & UPI SETTINGS
          item {
            val activeUpiCfg by RoamingRepository.activeUpiConfigFlow.collectAsState()
            val observerData by RoamingRepository.adminObserverObservationsFlow.collectAsState()
            var adminUpiIdInput by remember(activeUpiCfg.upi_id) { mutableStateOf(activeUpiCfg.upi_id.ifBlank { GooglePayDirectUpiManager.MERCHANT_VPA }) }
            var adminPayeeInput by remember(activeUpiCfg.payee_name) { mutableStateOf(activeUpiCfg.payee_name.ifBlank { GooglePayDirectUpiManager.MERCHANT_PAYEE_NAME }) }
            var adminBankInput by remember(activeUpiCfg.bank_name) { mutableStateOf(activeUpiCfg.bank_name.ifBlank { "DBS Bank" }) }
            var adminAccountMode by remember(activeUpiCfg.account_mode) { mutableStateOf(activeUpiCfg.account_mode.ifBlank { "MERCHANT" }) }
            var livePaymentsToggle by remember(activeUpiCfg.live_payments_enabled) { mutableStateOf(activeUpiCfg.live_payments_enabled) }
            var observerToggle by remember(activeUpiCfg.observer_enabled) { mutableStateOf(activeUpiCfg.observer_enabled) }
            var isSavingUpi by remember { mutableStateOf(false) }
            var upiSaveMsg by remember { mutableStateOf<String?>(null) }
            var upiSaveErr by remember { mutableStateOf<String?>(null) }

            LaunchedEffect(Unit) {
              RoamingRepository.fetchActiveUpiConfigWithBackend()
              RoamingRepository.fetchAdminObserverObservationsWithBackend()
            }

            Card(
              shape = RoundedCornerShape(14.dp),
              colors = CardDefaults.cardColors(containerColor = DarkNavyCard),
              border = androidx.compose.foundation.BorderStroke(1.dp, CardBorder),
              modifier = Modifier.fillMaxWidth().testTag("admin_upi_settings_card")
            ) {
              Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                  Column(modifier = Modifier.weight(1f)) {
                    Text("Payment Management → UPI Settings", fontWeight = FontWeight.Bold, fontSize = 16.sp, color = TextPrimary)
                    Text("Configure active receiving UPI ID, Payee Name, Bank & Safety Controls", fontSize = 11.sp, color = TextSecondary)
                  }
                  Surface(color = StatusGreen.copy(alpha = 0.15f), shape = RoundedCornerShape(6.dp)) {
                    Text("Active / Verified", color = StatusGreen, fontSize = 11.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp))
                  }
                }
                HorizontalDivider(color = CardBorder)

                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                  Column(modifier = Modifier.weight(1f)) {
                    Text("Bank Name", fontSize = 11.sp, color = TextSecondary)
                    Text(adminBankInput.ifBlank { "DBS Bank" }, fontWeight = FontWeight.Bold, fontSize = 13.sp, color = TextPrimary)
                  }
                  Column(modifier = Modifier.weight(1f)) {
                    Text("Account Mode", fontSize = 11.sp, color = TextSecondary)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                      listOf("MERCHANT", "PERSONAL").forEach { mode ->
                        FilterChip(
                          selected = adminAccountMode.equals(mode, ignoreCase = true),
                          onClick = { adminAccountMode = mode },
                          label = { Text(mode, fontSize = 10.sp) }
                        )
                      }
                    }
                  }
                }

                OutlinedTextField(
                  value = adminUpiIdInput,
                  onValueChange = { adminUpiIdInput = it },
                  label = { Text("Receiving UPI ID (VPA)") },
                  singleLine = true,
                  colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = PrimaryTeal,
                    unfocusedBorderColor = CardBorder,
                    focusedTextColor = TextPrimary,
                    unfocusedTextColor = TextPrimary
                  ),
                  modifier = Modifier.fillMaxWidth().testTag("admin_upi_id_input")
                )

                OutlinedTextField(
                  value = adminPayeeInput,
                  onValueChange = { adminPayeeInput = it },
                  label = { Text("Payee Display Name") },
                  singleLine = true,
                  colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = PrimaryTeal,
                    unfocusedBorderColor = CardBorder,
                    focusedTextColor = TextPrimary,
                    unfocusedTextColor = TextPrimary
                  ),
                  modifier = Modifier.fillMaxWidth().testTag("admin_payee_name_input")
                )

                OutlinedTextField(
                  value = adminBankInput,
                  onValueChange = { adminBankInput = it },
                  label = { Text("Bank Name") },
                  singleLine = true,
                  colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = PrimaryTeal,
                    unfocusedBorderColor = CardBorder,
                    focusedTextColor = TextPrimary,
                    unfocusedTextColor = TextPrimary
                  ),
                  modifier = Modifier.fillMaxWidth().testTag("admin_bank_name_input")
                )

                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                  Column(modifier = Modifier.weight(1f)) {
                    Text("Live Payments Enabled", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = TextPrimary)
                    Text("Default OFF for safety until super-admin enables live production settlement", fontSize = 10.sp, color = TextMuted)
                  }
                  Switch(checked = livePaymentsToggle, onCheckedChange = { livePaymentsToggle = it })
                }

                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                  Column(modifier = Modifier.weight(1f)) {
                    Text("Merchant Bank Notification Observer", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = TextPrimary)
                    Text("Ingest whitelisted bank credit notifications for candidate matching (auto-approval always OFF)", fontSize = 10.sp, color = TextMuted)
                  }
                  Switch(checked = observerToggle, onCheckedChange = { observerToggle = it })
                }

                Button(
                  onClick = {
                    isSavingUpi = true
                    upiSaveMsg = null
                    upiSaveErr = null
                    adminScope.launch {
                      val res = RoamingRepository.updateAdminUpiConfigWithBackend(
                        upiId = adminUpiIdInput,
                        payeeName = adminPayeeInput,
                        bankName = adminBankInput,
                        accountMode = adminAccountMode,
                        livePaymentsEnabled = livePaymentsToggle,
                        observerEnabled = observerToggle
                      )
                      isSavingUpi = false
                      res.onSuccess { saved ->
                        upiSaveMsg = saved.message ?: "UPI Settings saved to Backend & Firestore! Active VPA: ${saved.upi_id} (${saved.payee_name})"
                      }.onFailure { err ->
                        upiSaveErr = err.message ?: "Failed to update UPI configuration."
                      }
                    }
                  },
                  enabled = !isSavingUpi && adminUpiIdInput.isNotBlank() && adminPayeeInput.isNotBlank(),
                  colors = ButtonDefaults.buttonColors(containerColor = PrimaryTeal),
                  shape = RoundedCornerShape(10.dp),
                  modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("save_upi_settings_btn")
                ) {
                  if (isSavingUpi) {
                    CircularProgressIndicator(modifier = Modifier.size(18.dp), color = DarkNavyBg, strokeWidth = 2.dp)
                  } else {
                    Icon(Icons.Default.Save, contentDescription = null, tint = DarkNavyBg, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Save & Update Receiving UPI Details", color = DarkNavyBg, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                  }
                }

                upiSaveMsg?.let { msg ->
                  Surface(
                    color = StatusGreen.copy(alpha = 0.15f),
                    shape = RoundedCornerShape(8.dp),
                    border = androidx.compose.foundation.BorderStroke(1.dp, StatusGreen)
                  ) {
                    Text(msg, fontSize = 11.sp, color = StatusGreen, modifier = Modifier.padding(8.dp))
                  }
                }
                upiSaveErr?.let { err ->
                  Surface(
                    color = StatusRed.copy(alpha = 0.15f),
                    shape = RoundedCornerShape(8.dp),
                    border = androidx.compose.foundation.BorderStroke(1.dp, StatusRed)
                  ) {
                    Text(err, fontSize = 11.sp, color = StatusRed, modifier = Modifier.padding(8.dp))
                  }
                }
              }
            }

            Spacer(modifier = Modifier.height(12.dp))
            Card(
              shape = RoundedCornerShape(14.dp),
              colors = CardDefaults.cardColors(containerColor = DarkNavyCard),
              border = androidx.compose.foundation.BorderStroke(1.dp, CardBorder),
              modifier = Modifier.fillMaxWidth().testTag("admin_observer_status_card")
            ) {
              val listenerGranted = remember { MerchantUpiObserverService.isNotificationAccessGranted(context) }
              Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                  Column(modifier = Modifier.weight(1f)) {
                    Text("Merchant Bank Credit Observer & Candidate Matching", fontWeight = FontWeight.Bold, fontSize = 15.sp, color = TextPrimary)
                    Text("Monitors whitelisted bank apps only • Ignores OTPs/PINs/Chats • Mandatory Admin Approval", fontSize = 11.sp, color = TextSecondary)
                  }
                  Surface(
                    color = if (listenerGranted) StatusGreen.copy(alpha = 0.15f) else AccentOrange.copy(alpha = 0.15f),
                    shape = RoundedCornerShape(6.dp)
                  ) {
                    Text(
                      if (listenerGranted) "LISTENER READY" else "PERMISSION NEEDED",
                      color = if (listenerGranted) StatusGreen else AccentOrange,
                      fontSize = 10.sp,
                      fontWeight = FontWeight.Bold,
                      modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                    )
                  }
                }
                HorizontalDivider(color = CardBorder)
                Text(
                  "Active VPA: ${GooglePayDirectUpiManager.MERCHANT_VPA} (${GooglePayDirectUpiManager.MERCHANT_PAYEE_NAME} • ${GooglePayDirectUpiManager.MERCHANT_BANK_NAME})",
                  fontSize = 12.sp,
                  fontWeight = FontWeight.SemiBold,
                  color = PrimaryTeal
                )
                Text(
                  "Observations: ${observerData.observations.size} • Unmatched Credits: ${observerData.unmatched_credits.size} • Duplicate Alerts: ${observerData.duplicate_alerts.size}",
                  fontSize = 11.sp,
                  color = TextSecondary
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                  OutlinedButton(
                    onClick = {
                      try {
                        context.startActivity(android.content.Intent("android.settings.ACTION_NOTIFICATION_LISTENER_SETTINGS").addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK))
                      } catch (_: Exception) {
                        Toast.makeText(context, "Open Android Settings -> Notification Access to enable RoamingIQ Observer.", Toast.LENGTH_LONG).show()
                      }
                    },
                    border = androidx.compose.foundation.BorderStroke(1.dp, PrimaryTeal),
                    modifier = Modifier.weight(1f)
                  ) {
                    Text("Notification Access", fontSize = 11.sp, color = PrimaryTeal)
                  }
                  OutlinedButton(
                    onClick = {
                      adminScope.launch {
                        RoamingRepository.registerObserverDeviceWithBackend(
                          deviceId = "OBS-ADMIN-ANDROID",
                          deviceName = android.os.Build.MODEL ?: "Merchant Android",
                          permissionGranted = MerchantUpiObserverService.isNotificationAccessGranted(context)
                        )
                        RoamingRepository.fetchAdminObserverObservationsWithBackend()
                      }
                    },
                    border = androidx.compose.foundation.BorderStroke(1.dp, PrimaryTeal),
                    modifier = Modifier.weight(1f)
                  ) {
                    Text("Sync Observer Feed", fontSize = 11.sp, color = PrimaryTeal)
                  }
                }

                observerData.observations.take(5).forEach { obs ->
                  Surface(
                    color = DarkNavyBg,
                    shape = RoundedCornerShape(8.dp),
                    border = androidx.compose.foundation.BorderStroke(
                      1.dp,
                      if (obs.duplicate_alert) StatusRed.copy(alpha = 0.6f) else PrimaryTeal.copy(alpha = 0.35f)
                    ),
                    modifier = Modifier.fillMaxWidth()
                  ) {
                    Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                      Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("₹${obs.amount_inr} • UTR: ${obs.utr_number.ifBlank { "N/A" }}", fontWeight = FontWeight.Bold, fontSize = 12.sp, color = TextPrimary)
                        Text(obs.match_type, fontSize = 10.sp, fontWeight = FontWeight.Bold, color = if (obs.duplicate_alert) StatusRed else PrimaryTeal)
                      }
                      Text("Confidence: ${obs.confidence} • Matched Order: ${obs.matched_booking_id ?: "Unmatched"}", fontSize = 11.sp, color = TextSecondary)
                      Text("Source: ${obs.bank_package}", fontSize = 10.sp, color = TextMuted)
                    }
                  }
                }
              }
            }
          }

          item {
            Spacer(modifier = Modifier.height(12.dp))
            val paymentConfig by RoamingRepository.paymentProviderConfigFlow.collectAsState()
            val activeUpiCfg by RoamingRepository.activeUpiConfigFlow.collectAsState()
            var isSavingProviders by remember { mutableStateOf(false) }

            fun persistProviderConfig(next: PaymentProviderConfig) {
              RoamingRepository.updatePaymentProviderConfig(next)
              isSavingProviders = true
              val supportedApps = listOf(
                BackendSupportedUpiAppDto("GPAY", "Google Pay", "com.google.android.apps.nbu.paisa.user", next.googlePayEnabled),
                BackendSupportedUpiAppDto("PHONEPE", "PhonePe", "com.phonepe.app", next.phonePeEnabled),
                BackendSupportedUpiAppDto("PAYTM", "Paytm", "net.one97.paytm", next.paytmEnabled),
                BackendSupportedUpiAppDto("BHIM", "BHIM / Any UPI App", "in.org.npci.upiapp", next.bhimEnabled),
                BackendSupportedUpiAppDto("QR_UPI", "Dynamic UPI QR & Copy VPA", "", next.qrUpiEnabled)
              )
              adminScope.launch {
                RoamingRepository.updateAdminUpiConfigWithBackend(
                  upiId = activeUpiCfg.upi_id.ifBlank { GooglePayDirectUpiManager.MERCHANT_VPA },
                  payeeName = activeUpiCfg.payee_name.ifBlank { GooglePayDirectUpiManager.MERCHANT_PAYEE_NAME },
                  bankName = activeUpiCfg.bank_name.ifBlank { "DBS Bank" },
                  accountMode = activeUpiCfg.account_mode.ifBlank { "MERCHANT" },
                  livePaymentsEnabled = activeUpiCfg.live_payments_enabled,
                  observerEnabled = activeUpiCfg.observer_enabled,
                  supportedApps = supportedApps
                ).onFailure { err ->
                  Toast.makeText(context, err.message ?: "Unable to save payment provider settings.", Toast.LENGTH_LONG).show()
                  RoamingRepository.fetchActiveUpiConfigWithBackend()
                }
                isSavingProviders = false
              }
            }

            Card(
              shape = RoundedCornerShape(14.dp),
              colors = CardDefaults.cardColors(containerColor = DarkNavyCard),
              border = androidx.compose.foundation.BorderStroke(1.dp, CardBorder),
              modifier = Modifier.fillMaxWidth().testTag("admin_payment_providers_config_card")
            ) {
              Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("Payment Provider Enable/Disable Toggles", fontWeight = FontWeight.Bold, fontSize = 15.sp, color = TextPrimary)
                Text("Toggle which payment methods are available to customers at checkout across the app.", fontSize = 11.sp, color = TextSecondary)
                HorizontalDivider(color = CardBorder)

                val toggles = listOf(
                  Triple("Google Pay (Direct UPI)", paymentConfig.googlePayEnabled) { v: Boolean ->
                    persistProviderConfig(paymentConfig.copy(googlePayEnabled = v))
                  },
                  Triple("PhonePe UPI", paymentConfig.phonePeEnabled) { v: Boolean ->
                    persistProviderConfig(paymentConfig.copy(phonePeEnabled = v))
                  },
                  Triple("Paytm Business / UPI", paymentConfig.paytmEnabled) { v: Boolean ->
                    persistProviderConfig(paymentConfig.copy(paytmEnabled = v))
                  },
                  Triple("BHIM / Universal UPI Chooser", paymentConfig.bhimEnabled) { v: Boolean ->
                    persistProviderConfig(paymentConfig.copy(bhimEnabled = v))
                  },
                  Triple("Scan QR & UPI ID Transfer", paymentConfig.qrUpiEnabled) { v: Boolean ->
                    persistProviderConfig(paymentConfig.copy(qrUpiEnabled = v))
                  },
                  Triple("Razorpay Payment Gateway", paymentConfig.razorpayEnabled) { v: Boolean ->
                    Toast.makeText(context, "Razorpay is not configured for production checkout.", Toast.LENGTH_LONG).show()
                  }
                )

                toggles.forEach { (label, isEnabled, onToggle) ->
                  Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                  ) {
                    Text(label, fontSize = 13.sp, color = TextPrimary, fontWeight = FontWeight.Medium)
                    Switch(
                      checked = isEnabled,
                      onCheckedChange = { onToggle(it) },
                      enabled = !isSavingProviders,
                      colors = SwitchDefaults.colors(checkedThumbColor = DarkNavyBg, checkedTrackColor = PrimaryTeal)
                    )
                  }
                }
              }
            }
          }

          // Reconciliation Queue Header, Status & Filter Chips
          item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
              Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text("Payment Verification Queue", fontWeight = FontWeight.Bold, fontSize = 16.sp, color = TextPrimary)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                  Surface(color = AccentOrange.copy(alpha = 0.2f), shape = RoundedCornerShape(6.dp)) {
                    val pendingCount = directUpiTxns.count {
                      it.verificationStatus.uppercase() in setOf("PENDING_VERIFICATION", "MANUAL_REVIEW") || it.status == "AWAITING_VERIFICATION"
                    }
                    Text("$pendingCount Pending", color = AccentOrange, fontSize = 11.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp))
                  }
                  OutlinedButton(
                    onClick = {
                      isRefreshingUpiQueue = true
                      upiQueueError = null
                      adminScope.launch {
                        RoamingRepository.fetchAdminGooglePayQueueWithBackend(
                          verificationStatusFilter = selectedUpiFilter.takeIf { it != "ALL" && it != "LEGACY" }
                        )
                          .onSuccess { resp -> reconciliationConfigured = resp.reconciliation_configured }
                          .onFailure { upiQueueError = it.message }
                        RoamingRepository.fetchFinancialLedgerFromBackend()
                        isRefreshingUpiQueue = false
                      }
                    },
                    enabled = !isRefreshingUpiQueue,
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                    modifier = Modifier.heightIn(min = 48.dp).testTag("admin_upi_refresh_button")
                  ) {
                    Text(if (isRefreshingUpiQueue) "Syncing..." else "Refresh", fontSize = 11.sp, color = PrimaryTeal)
                  }
                }
              }

              val filterOptions = listOf(
                "ALL" to "All",
                "PENDING_VERIFICATION" to "Pending Verification",
                "SUCCESS" to "Successful",
                "FAILED" to "Failed",
                "CANCELLED" to "Cancelled",
                "MANUAL_REVIEW" to "Manual Review",
                "LEGACY" to "Legacy"
              )
              LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                items(filterOptions, key = { it.first }) { (key, label) ->
                  FilterChip(
                    selected = selectedUpiFilter == key,
                    onClick = { selectedUpiFilter = key },
                    label = { Text(label, fontSize = 11.sp) },
                    modifier = Modifier.heightIn(min = 48.dp).testTag("admin_upi_filter_$key")
                  )
                }
              }

              val webhookStatusColor = when (reconciliationConfigured) {
                true -> StatusGreen
                false -> AccentOrange
                null -> AccentOrange
              }
              val webhookStatusText = when (reconciliationConfigured) {
                true -> "Automated Bank Verification: CONFIGURED (HMAC-SHA256) — Admin manual reconciliation also requires evidence."
                false -> "Automated Bank Verification: NOT CONFIGURED — Transactions stay PENDING_VERIFICATION until Admin reconciles with bank evidence."
                null -> "Direct UPI payments remain pending until Admin verifies bank credit evidence or signed bank webhook settles."
              }
              Surface(
                color = webhookStatusColor.copy(alpha = 0.12f),
                shape = RoundedCornerShape(8.dp),
                border = androidx.compose.foundation.BorderStroke(1.dp, webhookStatusColor.copy(alpha = 0.4f)),
                modifier = Modifier.fillMaxWidth()
              ) {
                Text(
                  webhookStatusText,
                  color = webhookStatusColor,
                  fontSize = 11.sp,
                  fontWeight = FontWeight.SemiBold,
                  modifier = Modifier.padding(10.dp)
                )
              }

              val qErr = upiQueueError
              if (qErr != null) {
                Text("Sync error: $qErr", color = StatusRed, fontSize = 11.sp)
              }
            }
          }

          if (selectedUpiFilter != "LEGACY") {
            val filteredTxns = directUpiTxns.filter { txn ->
              val vStatus = txn.verificationStatus.ifBlank {
                when (txn.status) {
                  "VERIFIED" -> "SUCCESS"
                  "REJECTED" -> "FAILED"
                  else -> "PENDING_VERIFICATION"
                }
              }.uppercase()
              selectedUpiFilter == "ALL" || vStatus == selectedUpiFilter
            }
            if (filteredTxns.isEmpty()) {
              item {
                Card(
                  shape = RoundedCornerShape(12.dp),
                  colors = CardDefaults.cardColors(containerColor = DarkNavyCard),
                  border = androidx.compose.foundation.BorderStroke(1.dp, CardBorder),
                  modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp)
                ) {
                  Box(modifier = Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) {
                    Text("No Google Pay Direct UPI transactions match filter '$selectedUpiFilter'.", color = TextSecondary, fontSize = 13.sp)
                  }
                }
              }
            } else {
              items(filteredTxns, key = { it.transactionId }) { txn ->
                val vStatus = txn.verificationStatus.ifBlank {
                  when (txn.status) {
                    "VERIFIED" -> "SUCCESS"
                    "REJECTED" -> "FAILED"
                    else -> "PENDING_VERIFICATION"
                  }
                }.uppercase()
                val isActionable = vStatus in setOf("PENDING_VERIFICATION", "MANUAL_REVIEW", "INITIATED")
                val statusColor = when (vStatus) {
                  "SUCCESS" -> StatusGreen
                  "FAILED", "CANCELLED", "EXPIRED" -> StatusRed
                  else -> AccentOrange
                }
                val currentEvidence = verificationEvidenceInputs[txn.transactionId] ?: txn.reconciliationEvidence
                val currentUtr = utrOverrideInputs[txn.transactionId] ?: txn.upiTxnId.ifBlank { txn.userSubmittedUtr }

                Card(
                  shape = RoundedCornerShape(12.dp),
                  colors = CardDefaults.cardColors(containerColor = DarkNavyCard),
                  border = androidx.compose.foundation.BorderStroke(1.dp, statusColor.copy(alpha = 0.5f)),
                  modifier = Modifier.fillMaxWidth().testTag("admin_upi_txn_${txn.transactionId}")
                ) {
                  Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.Top) {
                      Column(modifier = Modifier.weight(1f)) {
                        Text("Payment: ${txn.transactionId}", fontWeight = FontWeight.Bold, fontSize = 14.sp, color = TextPrimary)
                        Text("Booking: ${txn.bookingId} • Customer: ${txn.customerName}", fontSize = 11.sp, color = TextSecondary)
                        if (txn.transactionRef.isNotBlank()) {
                          Text("Txn Ref: ${txn.transactionRef} • GPay: ${txn.gpayResponseStatus.ifBlank { "AWAITING" }}", fontSize = 10.sp, color = TextMuted)
                        }
                      }
                      Column(horizontalAlignment = Alignment.End) {
                        Text("₹${txn.amountInr}", fontWeight = FontWeight.Bold, fontSize = 18.sp, color = PrimaryTeal)
                        Surface(color = statusColor.copy(alpha = 0.16f), shape = RoundedCornerShape(4.dp)) {
                          Text(vStatus, fontSize = 10.sp, fontWeight = FontWeight.Bold, color = statusColor, modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp))
                        }
                      }
                    }

                    Text(
                      "Payee: ${txn.upiIdUsed} (${txn.payeeName}) • UPI Txn ID: ${txn.upiTxnId.ifBlank { txn.userSubmittedUtr.ifBlank { "—" } }}",
                      fontSize = 11.sp,
                      color = TextMuted
                    )
                    if (txn.reconciliationEvidence.isNotBlank()) {
                      Text("Evidence: ${txn.reconciliationEvidence}", fontSize = 11.sp, color = PrimaryTeal)
                    }
                    if (!txn.verifiedBy.isNullOrBlank()) {
                      Text("Verified by: ${txn.verifiedBy}", fontSize = 11.sp, color = StatusGreen)
                    }

                    if (isActionable) {
                      OutlinedTextField(
                        value = currentEvidence,
                        onValueChange = { verificationEvidenceInputs = verificationEvidenceInputs + (txn.transactionId to it) },
                        label = { Text("Verification Evidence (Bank Ref / Statement Note) *") },
                        placeholder = { Text("e.g. HDFC stmt credit RRN 431298765432") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("admin_reconcile_evidence_${txn.transactionId}")
                      )
                      OutlinedTextField(
                        value = currentUtr,
                        onValueChange = { utrOverrideInputs = utrOverrideInputs + (txn.transactionId to it.uppercase()) },
                        label = { Text("Bank UTR / UPI Txn ID (Optional Override)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("admin_reconcile_utr_${txn.transactionId}")
                      )

                      Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                          onClick = {
                            reconcilingTxnId = txn.transactionId
                            upiQueueError = null
                            adminScope.launch {
                              val res = RoamingRepository.reconcileAdminGooglePayWithBackend(
                                paymentId = txn.transactionId,
                                action = "APPROVE",
                                verificationEvidence = currentEvidence,
                                utrNumber = currentUtr.takeIf { it.isNotBlank() },
                                creditedAmountInr = txn.amountInr,
                                notes = "Verified in Admin Portal"
                              )
                              res.onSuccess {
                                Toast.makeText(context, it.message.ifBlank { "Verified & booking confirmed." }, Toast.LENGTH_SHORT).show()
                              }.onFailure { err ->
                                val msg = err.message ?: "Admin verification failed"
                                upiQueueError = msg
                                Toast.makeText(context, msg, Toast.LENGTH_LONG).show()
                              }
                              reconcilingTxnId = null
                            }
                          },
                          enabled = reconcilingTxnId != txn.transactionId && currentEvidence.trim().length >= 6,
                          colors = ButtonDefaults.buttonColors(containerColor = PrimaryTeal),
                          modifier = Modifier.weight(1.2f).heightIn(min = 48.dp).testTag("admin_reconcile_approve_${txn.transactionId}")
                        ) {
                          Text(
                            if (reconcilingTxnId == txn.transactionId) "Verifying..." else "Verify & Confirm Paid",
                            fontSize = 11.sp,
                            color = DarkNavyBg,
                            fontWeight = FontWeight.Bold
                          )
                        }

                        OutlinedButton(
                          onClick = {
                            reconcilingTxnId = txn.transactionId
                            upiQueueError = null
                            adminScope.launch {
                              val res = RoamingRepository.reconcileAdminGooglePayWithBackend(
                                paymentId = txn.transactionId,
                                action = "MANUAL_REVIEW",
                                verificationEvidence = currentEvidence.ifBlank { "Escalated for bank statement review" },
                                notes = "Marked Manual Review in Admin Portal"
                              )
                              res.onSuccess {
                                Toast.makeText(context, it.message.ifBlank { "Marked for manual review." }, Toast.LENGTH_SHORT).show()
                              }.onFailure { err ->
                                upiQueueError = err.message
                              }
                              reconcilingTxnId = null
                            }
                          },
                          enabled = reconcilingTxnId != txn.transactionId,
                          border = androidx.compose.foundation.BorderStroke(1.dp, AccentOrange),
                          modifier = Modifier.weight(0.9f).heightIn(min = 48.dp).testTag("admin_reconcile_manual_${txn.transactionId}")
                        ) {
                          Text("Manual Review", fontSize = 10.sp, color = AccentOrange, fontWeight = FontWeight.Bold)
                        }

                        OutlinedButton(
                          onClick = {
                            reconcilingTxnId = txn.transactionId
                            upiQueueError = null
                            adminScope.launch {
                              val res = RoamingRepository.reconcileAdminGooglePayWithBackend(
                                paymentId = txn.transactionId,
                                action = "REJECT",
                                verificationEvidence = currentEvidence.ifBlank { "Credit not found in merchant bank feed" },
                                notes = "Rejected in Admin Portal"
                              )
                              res.onSuccess {
                                Toast.makeText(context, it.message.ifBlank { "Marked payment failed." }, Toast.LENGTH_SHORT).show()
                              }.onFailure { err ->
                                upiQueueError = err.message
                              }
                              reconcilingTxnId = null
                            }
                          },
                          enabled = reconcilingTxnId != txn.transactionId,
                          border = androidx.compose.foundation.BorderStroke(1.dp, StatusRed),
                          modifier = Modifier.weight(0.8f).heightIn(min = 48.dp).testTag("admin_reconcile_reject_${txn.transactionId}")
                        ) {
                          Text("Mark Failed", fontSize = 10.sp, color = StatusRed, fontWeight = FontWeight.Bold)
                        }
                      }
                    }

                    OutlinedButton(
                      onClick = {
                        auditDialogPaymentId = txn.transactionId
                        isLoadingAuditHistory = true
                        adminScope.launch {
                          RoamingRepository.fetchAdminPaymentAuditHistoryWithBackend(txn.transactionId)
                          isLoadingAuditHistory = false
                        }
                      },
                      border = androidx.compose.foundation.BorderStroke(1.dp, CardBorder),
                      modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("admin_audit_history_${txn.transactionId}")
                    ) {
                      Icon(Icons.Default.History, contentDescription = "View payment audit history", tint = TextSecondary, modifier = Modifier.size(16.dp))
                      Spacer(modifier = Modifier.width(6.dp))
                      Text("View Payment Audit History", fontSize = 11.sp, color = TextSecondary, fontWeight = FontWeight.SemiBold)
                    }
                  }
                }
              }
            }
          }

          // Historical Legacy Razorpay Orders (Preserved Read-Only)
          if (selectedUpiFilter == "ALL" || selectedUpiFilter == "LEGACY") {
            item {
              Text("Historical Razorpay Orders (Preserved Legacy)", fontWeight = FontWeight.Bold, fontSize = 15.sp, color = TextPrimary)
            }
            if (legacyRazorpayOrders.isEmpty()) {
              item {
                Card(
                  shape = RoundedCornerShape(10.dp),
                  colors = CardDefaults.cardColors(containerColor = DarkNavyCard),
                  border = androidx.compose.foundation.BorderStroke(1.dp, CardBorder),
                  modifier = Modifier.fillMaxWidth()
                ) {
                  Text(
                    "No legacy Razorpay order records returned for this query.",
                    fontSize = 12.sp,
                    color = TextSecondary,
                    modifier = Modifier.padding(14.dp)
                  )
                }
              }
            } else {
              items(legacyRazorpayOrders, key = { it.order_id }) { order ->
                Card(
                  shape = RoundedCornerShape(10.dp),
                  colors = CardDefaults.cardColors(containerColor = DarkNavyCard),
                  border = androidx.compose.foundation.BorderStroke(1.dp, CardBorder),
                  modifier = Modifier.fillMaxWidth().testTag("legacy_razorpay_order_${order.order_id}")
                ) {
                  Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                      Text("Order: ${order.order_id}", fontWeight = FontWeight.Bold, fontSize = 13.sp, color = TextPrimary)
                      Surface(color = PrimaryTeal.copy(alpha = 0.14f), shape = RoundedCornerShape(4.dp)) {
                        Text("HISTORICAL RAZORPAY", fontSize = 9.sp, fontWeight = FontWeight.Bold, color = PrimaryTeal, modifier = Modifier.padding(4.dp))
                      }
                    }
                    Text("Booking: ${order.booking_id} • ₹${order.amount_inr} ${order.currency} • Status: ${order.status}", fontSize = 11.sp, color = TextSecondary)
                    order.payment_id?.let { Text("Razorpay Payment ID: $it", fontSize = 10.sp, color = TextMuted) }
                  }
                }
              }
            }
          }

          // Active UPI Accounts Configuration Section
          item {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
              Text("Platform UPI Account Settings", fontWeight = FontWeight.Bold, fontSize = 16.sp, color = TextPrimary)
            }
          }

          items(RoamingRepository.upiAccountConfigs, key = { it.id }) { upi ->
            Card(
              shape = RoundedCornerShape(12.dp),
              colors = CardDefaults.cardColors(containerColor = DarkNavyCard),
              border = androidx.compose.foundation.BorderStroke(1.dp, if (upi.isDefault) PrimaryTeal else CardBorder),
              modifier = Modifier.fillMaxWidth()
            ) {
              Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                  Text(upi.upiId, fontWeight = FontWeight.Bold, fontSize = 15.sp, color = TextPrimary)
                  if (upi.isDefault) {
                    Surface(color = PrimaryTeal.copy(alpha = 0.2f), shape = RoundedCornerShape(4.dp)) {
                      Text("DEFAULT ACCOUNT", color = PrimaryTeal, fontSize = 10.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp))
                    }
                  }
                }
                Text("Payee Name: ${upi.payeeName}", fontSize = 12.sp, color = TextSecondary)
                Text("Bank: ${upi.bankName} (${upi.accountType})", fontSize = 11.sp, color = TextMuted)
                Text("Instructions: ${upi.paymentInstructions}", fontSize = 11.sp, color = TextMuted)
              }
            }
          }

          // Financial Ledger Trail
          item {
            Text("Reconciliation & Financial Ledger", fontWeight = FontWeight.Bold, fontSize = 16.sp, color = TextPrimary)
          }

          items(RoamingRepository.financialLedger) { ledger ->
            Card(
              shape = RoundedCornerShape(10.dp),
              colors = CardDefaults.cardColors(containerColor = DarkNavyCard),
              border = androidx.compose.foundation.BorderStroke(1.dp, CardBorder),
              modifier = Modifier.fillMaxWidth()
            ) {
              Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                  Text("${ledger.paymentMethod} • ${ledger.transactionType}", fontWeight = FontWeight.Bold, fontSize = 13.sp, color = PrimaryTeal)
                  Text("₹${ledger.amountInr}", fontWeight = FontWeight.Bold, fontSize = 14.sp, color = StatusGreen)
                }
                Text("Ref: ${ledger.referenceId} • Booking: ${ledger.bookingId}", fontSize = 11.sp, color = TextSecondary)
                Text(ledger.description, fontSize = 11.sp, color = TextMuted)
              }
            }
          }

          item {
            Spacer(modifier = Modifier.height(12.dp))
            AdminPaymentAuditSection()
          }
        }

        6 -> { // 7. CUSTOMER SUPPORT INBOX
          item {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
              Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text("Customer & Operator Support Inbox", fontWeight = FontWeight.Bold, fontSize = 16.sp, color = TextPrimary, modifier = Modifier.weight(1f))
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                  IconButton(
                    onClick = {
                      adminScope.launch {
                        RoamingRepository.fetchSupportThreadsFromBackend()
                          .onFailure { err ->
                            Toast.makeText(context, err.message ?: "Unable to refresh support inbox.", Toast.LENGTH_SHORT).show()
                          }
                      }
                    },
                    modifier = Modifier.testTag("admin_support_refresh_button")
                  ) {
                    Icon(Icons.Default.Refresh, contentDescription = "Refresh Support Inbox", tint = PrimaryTeal)
                  }
                  OutlinedButton(
                    onClick = { CsvExportHelper.exportSupportThreadsCsv(context, adminSupportThreads) },
                    border = androidx.compose.foundation.BorderStroke(1.dp, PrimaryTeal)
                  ) {
                    Icon(Icons.Default.Download, contentDescription = null, tint = PrimaryTeal, modifier = Modifier.size(14.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Export CSV", fontSize = 11.sp, color = PrimaryTeal)
                  }
                }
              }

              OutlinedTextField(
                value = supportSearchQuery,
                onValueChange = { supportSearchQuery = it },
                placeholder = { Text("Search by Name, User ID, Subject, or Thread ID...", fontSize = 12.sp) },
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, tint = PrimaryTeal) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
              )

              LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                items(listOf("All", "OPEN", "IN_PROGRESS", "WAITING_FOR_CUSTOMER", "RESOLVED", "CLOSED")) { st ->
                  FilterChip(
                    selected = selectedSupportStatus == st,
                    onClick = { selectedSupportStatus = st },
                    label = { Text(st, fontSize = 10.sp) }
                  )
                }
              }
            }
          }

          val filteredSupport = adminSupportThreads.filter { conv ->
            (selectedSupportStatus == "All" || conv.status.equals(selectedSupportStatus, ignoreCase = true)) &&
            (supportSearchQuery.isBlank() ||
              conv.userId.contains(supportSearchQuery, ignoreCase = true) ||
              conv.customerName.contains(supportSearchQuery, ignoreCase = true) ||
              conv.subject.contains(supportSearchQuery, ignoreCase = true) ||
              conv.conversationId.contains(supportSearchQuery, ignoreCase = true))
          }

          if (filteredSupport.isEmpty()) {
            item {
              Box(modifier = Modifier.fillMaxWidth().padding(32.dp), contentAlignment = Alignment.Center) {
                Text("No support conversations match filter criteria.", color = TextSecondary)
              }
            }
          } else {
            items(filteredSupport, key = { it.conversationId }) { conv ->
              Card(
                shape = RoundedCornerShape(12.dp),
                colors = CardDefaults.cardColors(containerColor = DarkNavyCard),
                border = androidx.compose.foundation.BorderStroke(1.dp, CardBorder),
                modifier = Modifier
                  .fillMaxWidth()
                  .clickable {
                    targetSupportChatForEdit = conv
                    showSupportChatModal = true
                  }
                  .testTag("admin_support_thread_${conv.conversationId}")
              ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                  Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    val senderLabel = if (conv.customerName.isNotBlank()) "${conv.customerName} (${conv.userId})" else conv.userId
                    Text(senderLabel, fontWeight = FontWeight.Bold, fontSize = 14.sp, color = TextPrimary, modifier = Modifier.weight(1f))
                    Surface(color = PrimaryTeal.copy(alpha = 0.15f), shape = RoundedCornerShape(4.dp)) {
                      Text(conv.status, color = PrimaryTeal, fontSize = 10.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(4.dp))
                    }
                  }
                  Text("Subject: ${conv.subject}", fontSize = 12.sp, color = TextSecondary)
                  val msgCount = maxOf(conv.messageCount, conv.messages.size)
                  val lastPreview = conv.messages.lastOrNull()?.text
                    ?: if (msgCount > 0) "$msgCount message(s) • Tap to open thread" else "Tap to view thread"
                  Text(lastPreview, fontSize = 11.sp, color = TextMuted)
                }
              }
            }
          }
        }

        7 -> { // 8. AI & TRAVEL ENGINE GOVERNANCE
          item {
            val aiSettings by RoamingRepository.aiSettingsFlow.collectAsState()
            Card(
              shape = RoundedCornerShape(14.dp),
              colors = CardDefaults.cardColors(containerColor = DarkNavyCard),
              border = androidx.compose.foundation.BorderStroke(1.dp, CardBorder),
              modifier = Modifier.fillMaxWidth().testTag("admin_ai_governance_card")
            ) {
              Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                  Text("AI Provider Telemetry & Governance", fontWeight = FontWeight.Bold, fontSize = 16.sp, color = TextPrimary)
                  Surface(color = PrimaryTeal.copy(alpha = 0.2f), shape = RoundedCornerShape(6.dp)) {
                    Text(
                      aiSettings.activeProvider,
                      color = PrimaryTeal,
                      fontSize = 11.sp,
                      fontWeight = FontWeight.Bold,
                      modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                    )
                  }
                }
                HorizontalDivider(color = CardBorder)

                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                  Text("Gemini Integration:", fontSize = 13.sp, color = TextSecondary)
                  Text(if (aiSettings.isGeminiKeyConfigured) "Active (Backend API)" else "Fallback (Deterministic Engine)", fontSize = 13.sp, color = if (aiSettings.isGeminiKeyConfigured) PrimaryTeal else Color(0xFFFFB74D), fontWeight = FontWeight.SemiBold)
                }

                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                  Text("Prompt Template Version:", fontSize = 13.sp, color = TextSecondary)
                  Text(aiSettings.promptTemplateVersion, fontSize = 13.sp, color = TextPrimary)
                }

                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                  Text("Rate Limit (per min):", fontSize = 13.sp, color = TextSecondary)
                  Text("${aiSettings.rateLimitPerMinute} requests", fontSize = 13.sp, color = TextPrimary)
                }

                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                  Text("Session Requests Logged: ${aiSettings.requestCountThisSession}", fontSize = 13.sp, color = TextSecondary)
                  Button(
                    onClick = {
                      adminScope.launch {
                        RoamingRepository.resetAiUsageWithBackend()
                          .onSuccess { Toast.makeText(context, it, Toast.LENGTH_SHORT).show() }
                          .onFailure { Toast.makeText(context, it.message ?: "Unable to reset AI usage.", Toast.LENGTH_LONG).show() }
                      }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = PrimaryTeal),
                    modifier = Modifier.height(34.dp).testTag("admin_reset_ai_usage_btn")
                  ) {
                    Text("Reset Quota", color = DarkNavyBg, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                  }
                }

                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                  Text("AI Research Cache: ${aiSettings.cachedItinerariesCount} entries", fontSize = 13.sp, color = TextSecondary)
                  OutlinedButton(
                    onClick = {
                      adminScope.launch {
                        RoamingRepository.clearAiCacheWithBackend()
                          .onSuccess { Toast.makeText(context, it, Toast.LENGTH_SHORT).show() }
                          .onFailure { Toast.makeText(context, it.message ?: "Unable to purge AI cache.", Toast.LENGTH_LONG).show() }
                      }
                    },
                    modifier = Modifier.height(34.dp).testTag("admin_purge_ai_cache_btn"),
                    border = androidx.compose.foundation.BorderStroke(1.dp, PrimaryTeal)
                  ) {
                    Text("Purge AI Cache", fontSize = 11.sp, color = PrimaryTeal)
                  }
                }
              }
            }
          }

          item {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
              Text("Destination Knowledge & Source Attributions", fontWeight = FontWeight.Bold, fontSize = 16.sp, color = TextPrimary)
              Surface(color = PrimaryTeal.copy(alpha = 0.2f), shape = RoundedCornerShape(6.dp)) {
                Text("${RoamingRepository.destinationKnowledgeBase.size} Verified Guides", color = PrimaryTeal, fontSize = 11.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp))
              }
            }
          }

          items(RoamingRepository.destinationKnowledgeBase, key = { it.id }) { dk ->
            Card(
              shape = RoundedCornerShape(12.dp),
              colors = CardDefaults.cardColors(containerColor = DarkNavyCard),
              border = androidx.compose.foundation.BorderStroke(1.dp, CardBorder),
              modifier = Modifier.fillMaxWidth()
            ) {
              Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                  Text("${dk.name}, ${dk.state}", fontWeight = FontWeight.Bold, fontSize = 15.sp, color = TextPrimary)
                  Surface(
                    color = if (dk.reviewStatus == "VERIFIED") PrimaryTeal.copy(alpha = 0.2f) else Color(0xFFFFB74D).copy(alpha = 0.2f),
                    shape = RoundedCornerShape(6.dp)
                  ) {
                    Text(
                      dk.reviewStatus,
                      color = if (dk.reviewStatus == "VERIFIED") PrimaryTeal else Color(0xFFFFB74D),
                      fontSize = 10.sp,
                      fontWeight = FontWeight.Bold,
                      modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                    )
                  }
                }
                Text(dk.overview, fontSize = 12.sp, color = TextSecondary, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Text("🔗 Source: ${dk.sourceUrl}", fontSize = 11.sp, color = PrimaryTeal, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text("⚖️ License: ${dk.licenseAttribution}", fontSize = 11.sp, color = TextMuted)
                Text("📅 Last Verified: ${dk.verifiedDate}", fontSize = 11.sp, color = TextMuted)

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 4.dp)) {
                  Button(
                    onClick = {
                      val newStatus = if (dk.reviewStatus == "VERIFIED") "UNDER_REVIEW" else "VERIFIED"
                      adminScope.launch {
                        RoamingRepository.updateKnowledgeReviewStatusWithBackend(dk.id, newStatus)
                          .onSuccess {
                            dk.reviewStatus = newStatus
                            Toast.makeText(context, "${dk.name} status: $newStatus", Toast.LENGTH_SHORT).show()
                          }
                          .onFailure { err ->
                            Toast.makeText(context, err.message ?: "Unable to update knowledge status.", Toast.LENGTH_LONG).show()
                          }
                      }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = PrimaryTeal),
                    modifier = Modifier.height(32.dp)
                  ) {
                    Text(if (dk.reviewStatus == "VERIFIED") "Flag for Review" else "Approve & Verify", color = DarkNavyBg, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                  }
                }
              }
            }
          }
        }

        9 -> { // 10. REPORTS & ANALYTICS
          item {
            Card(
              shape = RoundedCornerShape(14.dp),
              colors = CardDefaults.cardColors(containerColor = DarkNavyCard),
              border = androidx.compose.foundation.BorderStroke(1.dp, CardBorder),
              modifier = Modifier.fillMaxWidth()
            ) {
              Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("Platform Commission & Policy Controls", fontWeight = FontWeight.Bold, fontSize = 16.sp, color = TextPrimary)
                Divider(color = CardBorder)

                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                  Text("Platform Commission Rate: $platformCommission%", fontWeight = FontWeight.SemiBold, fontSize = 14.sp, color = TextPrimary)
                  Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    FilledTonalButton(onClick = { if (platformCommission > 5) platformCommission-- }) { Text("-") }
                    FilledTonalButton(onClick = { if (platformCommission < 25) platformCommission++ }) { Text("+") }
                  }
                }

                Text("Supported Cities: ${RoamingRepository.platformSettings.supportedCities.joinToString()}", fontSize = 12.sp, color = TextSecondary)
                Text("Cancellation Window: ${RoamingRepository.platformSettings.cancellationWindowHours} hours", fontSize = 12.sp, color = TextSecondary)

                Button(
                  onClick = {
                    if (!isSavingAdminSettings) {
                      isSavingAdminSettings = true
                      adminScope.launch {
                        RoamingRepository.saveAdminSettingsWithBackend(platformCommission)
                          .onSuccess { saved ->
                            Toast.makeText(context, "Saved platform commission (${saved.commission_rate}%) to backend.", Toast.LENGTH_SHORT).show()
                          }
                          .onFailure { err ->
                            Toast.makeText(context, err.message ?: "Unable to save policy settings.", Toast.LENGTH_LONG).show()
                          }
                        isSavingAdminSettings = false
                      }
                    }
                  },
                  enabled = !isSavingAdminSettings,
                  colors = ButtonDefaults.buttonColors(containerColor = PrimaryTeal),
                  modifier = Modifier.fillMaxWidth().testTag("save_admin_settings_btn")
                ) {
                  Text(if (isSavingAdminSettings) "Saving..." else "Save Policy Settings", color = DarkNavyBg, fontWeight = FontWeight.Bold)
                }
              }
            }
          }

          item {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
              Text("Administrative Audit Trail", fontWeight = FontWeight.Bold, fontSize = 15.sp, color = TextPrimary)
              OutlinedButton(
                onClick = { CsvExportHelper.exportAuditLogsCsv(context, RoamingRepository.auditLogs) },
                border = androidx.compose.foundation.BorderStroke(1.dp, PrimaryTeal)
              ) {
                Icon(Icons.Default.Download, contentDescription = null, tint = PrimaryTeal, modifier = Modifier.size(14.dp))
                Spacer(modifier = Modifier.width(4.dp))
                Text("Export Audit Logs CSV", fontSize = 11.sp, color = PrimaryTeal)
              }
            }
          }

          items(RoamingRepository.auditLogs) { log ->
            Card(
              shape = RoundedCornerShape(10.dp),
              colors = CardDefaults.cardColors(containerColor = DarkNavyCard),
              border = androidx.compose.foundation.BorderStroke(1.dp, CardBorder),
              modifier = Modifier.fillMaxWidth()
            ) {
              Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                  Text(log.action, fontWeight = FontWeight.Bold, fontSize = 13.sp, color = PrimaryTeal)
                  Text(log.timestamp, fontSize = 11.sp, color = TextMuted)
                }
                Text(log.details, fontSize = 12.sp, color = TextSecondary)
                Text("Actor: ${log.actorId}", fontSize = 11.sp, color = TextMuted)
              }
            }
          }
        }

        12 -> { // MEMBERSHIP & ITINERARY MONETIZATION CMS
          item {
            AdminMembershipMonetizationSection(actorRole = "ADMIN")
          }
        }
      }
    }
  }

  // PROPERTY EDITOR DIALOG
  if (showPropertyEditor) {
    PropertyEditorDialog(
      editingStay = targetStayForEdit,
      actorRole = "ADMIN",
      actorOperatorId = "admin_01",
      onDismiss = { showPropertyEditor = false },
      onSaved = { showPropertyEditor = false }
    )
  }

  // DESTINATION EDITOR DIALOG
  if (showDestinationEditor) {
    DestinationEditorDialog(
      editingDestination = targetDestinationForEdit,
      onDismiss = { showDestinationEditor = false },
      onSaved = { showDestinationEditor = false }
    )
  }

  // BUS ROUTE EDITOR DIALOG
  if (showBusEditor) {
    BusEditorDialog(
      editingBus = targetBusForEdit,
      onDismiss = { showBusEditor = false },
      onSaved = { showBusEditor = false }
    )
  }

  // TRAVEL PACKAGE EDITOR DIALOG
  if (showPackageEditor) {
    PackageEditorDialog(
      editingPackage = targetPackageForEdit,
      onDismiss = { showPackageEditor = false },
      onSaved = { showPackageEditor = false }
    )
  }

  // BOOKING DETAILS EDITOR DIALOG
  if (showBookingEditorModal && targetBookingForEdit != null) {
    BookingDetailsEditorDialog(
      booking = targetBookingForEdit!!,
      onDismiss = { showBookingEditorModal = false },
      onOpenLinkedSupportChat = { bookingId ->
        val b = targetBookingForEdit
        adminScope.launch {
          val existing = adminSupportThreads.find {
            it.bookingId == bookingId || it.subject.contains(bookingId, ignoreCase = true)
          }
          if (existing != null) {
            targetSupportChatForEdit = existing
            showSupportChatModal = true
          } else {
            val createRes = RoamingRepository.createSupportThreadWithBackend(
              subject = "Query regarding Booking #$bookingId",
              message = "Support follow-up opened for Booking #$bookingId.",
              category = "BOOKING",
              bookingId = bookingId,
              targetUserId = b?.userId?.takeIf { it.isNotBlank() }
            )
            createRes.onSuccess { created ->
              targetSupportChatForEdit = created
              showSupportChatModal = true
            }.onFailure { err ->
              Toast.makeText(context, err.message ?: "Unable to create booking support thread.", Toast.LENGTH_LONG).show()
            }
          }
        }
      },
      onSaved = { showBookingEditorModal = false }
    )
  }

  // SUPPORT CHAT DIALOG
  if (showSupportChatModal && targetSupportChatForEdit != null) {
    SupportChatDialog(
      conversation = targetSupportChatForEdit!!,
      actorRole = "ADMIN",
      onDismiss = { showSupportChatModal = false }
    )
  }

  // ACTIVITY EDITOR DIALOG
  if (showAddActivityDialog) {
    ActivityEditorDialog(
      editingActivity = targetActivityForEdit,
      onDismiss = { showAddActivityDialog = false },
      onSaved = { showAddActivityDialog = false }
    )
  }

  // PAYMENT AUDIT HISTORY DIALOG
  if (auditDialogPaymentId != null) {
    AlertDialog(
      onDismissRequest = { auditDialogPaymentId = null },
      containerColor = DarkNavyCard,
      title = {
        Text(
          "Payment Audit History (${auditDialogPaymentId})",
          fontWeight = FontWeight.Bold,
          fontSize = 15.sp,
          color = TextPrimary
        )
      },
      text = {
        Column(
          modifier = Modifier.fillMaxWidth().heightIn(max = 360.dp).verticalScroll(rememberScrollState()),
          verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
          if (isLoadingAuditHistory) {
            CircularProgressIndicator(modifier = Modifier.align(Alignment.CenterHorizontally), color = PrimaryTeal)
          } else if (selectedAuditLogs.isEmpty()) {
            Text("No audit history events recorded yet for this payment.", fontSize = 12.sp, color = TextSecondary)
          } else {
            selectedAuditLogs.forEach { entry ->
              Surface(
                color = DarkNavyBg,
                shape = RoundedCornerShape(8.dp),
                border = androidx.compose.foundation.BorderStroke(1.dp, CardBorder),
                modifier = Modifier.fillMaxWidth()
              ) {
                Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                  Text(
                    "${entry.eventType}: ${entry.previousStatus.ifBlank { "NONE" }} → ${entry.newStatus}",
                    fontWeight = FontWeight.Bold,
                    fontSize = 12.sp,
                    color = PrimaryTeal
                  )
                  Text("Actor: ${entry.actorId} (${entry.actorRole})", fontSize = 11.sp, color = TextSecondary)
                  if (entry.detailsJson.isNotBlank()) {
                    Text(entry.detailsJson, fontSize = 10.sp, color = TextMuted)
                  }
                }
              }
            }
          }
        }
      },
      confirmButton = {
        Button(
          onClick = { auditDialogPaymentId = null },
          colors = ButtonDefaults.buttonColors(containerColor = PrimaryTeal),
          modifier = Modifier.heightIn(min = 48.dp)
        ) {
          Text("Close", color = DarkNavyBg, fontWeight = FontWeight.Bold)
        }
      }
    )
  }

  if (adminSelectedTravelerForWallet != null) {
    val tr = adminSelectedTravelerForWallet!!
    AlertDialog(
      onDismissRequest = { adminSelectedTravelerForWallet = null },
      title = {
        Text("Grant Wallet Credits to ${tr.name}", fontWeight = FontWeight.Bold, fontSize = 16.sp, color = TextPrimary)
      },
      text = {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
          Text("Credit INR balance directly into ${tr.name}'s RoamingIQ cash wallet:", fontSize = 12.sp, color = TextSecondary)
          OutlinedTextField(
            value = adminWalletGrantAmountText,
            onValueChange = { adminWalletGrantAmountText = it.filter { ch -> ch.isDigit() } },
            label = { Text("Amount (₹)") },
            modifier = Modifier.fillMaxWidth().testTag("admin_grant_wallet_amount_input"),
            singleLine = true
          )
          OutlinedTextField(
            value = adminWalletGrantReasonText,
            onValueChange = { adminWalletGrantReasonText = it },
            label = { Text("Grant Reason / Audit Memo") },
            modifier = Modifier.fillMaxWidth().testTag("admin_grant_wallet_reason_input"),
            singleLine = true
          )
        }
      },
      confirmButton = {
        Button(
          onClick = {
            val amt = adminWalletGrantAmountText.toDoubleOrNull() ?: 0.0
            if (amt > 0.0) {
              RoamingRepository.adminGrantWalletCredits(tr.userId, amt, adminWalletGrantReasonText)
              Toast.makeText(context, "₹$amt granted to ${tr.name}!", Toast.LENGTH_SHORT).show()
              adminSelectedTravelerForWallet = null
            }
          },
          colors = ButtonDefaults.buttonColors(containerColor = PrimaryTeal),
          modifier = Modifier.testTag("admin_confirm_wallet_grant_button")
        ) {
          Text("Confirm Grant", color = DarkNavyBg, fontWeight = FontWeight.Bold)
        }
      },
      dismissButton = {
        TextButton(onClick = { adminSelectedTravelerForWallet = null }) { Text("Cancel", color = TextSecondary) }
      },
      containerColor = DarkNavyCard
    )
  }

  if (adminSelectedTravelerForCoins != null) {
    val tr = adminSelectedTravelerForCoins!!
    AlertDialog(
      onDismissRequest = { adminSelectedTravelerForCoins = null },
      title = {
        Text("Grant RoamingCoins to ${tr.name}", fontWeight = FontWeight.Bold, fontSize = 16.sp, color = AccentGold)
      },
      text = {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
          Text("Award reward points (100 coins = ₹50 cash credit) to ${tr.name}:", fontSize = 12.sp, color = TextSecondary)
          OutlinedTextField(
            value = adminCoinsGrantAmountText,
            onValueChange = { adminCoinsGrantAmountText = it.filter { ch -> ch.isDigit() } },
            label = { Text("Coins Amount") },
            modifier = Modifier.fillMaxWidth().testTag("admin_grant_coins_amount_input"),
            singleLine = true
          )
          OutlinedTextField(
            value = adminCoinsGrantReasonText,
            onValueChange = { adminCoinsGrantReasonText = it },
            label = { Text("Award Reason / Memo") },
            modifier = Modifier.fillMaxWidth().testTag("admin_grant_coins_reason_input"),
            singleLine = true
          )
        }
      },
      confirmButton = {
        Button(
          onClick = {
            val coins = adminCoinsGrantAmountText.toIntOrNull() ?: 0
            if (coins > 0) {
              RoamingRepository.adminGrantRewardCoins(tr.userId, coins, adminCoinsGrantReasonText)
              Toast.makeText(context, "$coins RoamingCoins awarded to ${tr.name}!", Toast.LENGTH_SHORT).show()
              adminSelectedTravelerForCoins = null
            }
          },
          colors = ButtonDefaults.buttonColors(containerColor = AccentGold),
          modifier = Modifier.testTag("admin_confirm_coins_grant_button")
        ) {
          Text("Award Coins", color = Color.Black, fontWeight = FontWeight.Bold)
        }
      },
      dismissButton = {
        TextButton(onClick = { adminSelectedTravelerForCoins = null }) { Text("Cancel", color = TextSecondary) }
      },
      containerColor = DarkNavyCard
    )
  }
}
