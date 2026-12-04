package com.example.ui.screens

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.SubcomposeAsyncImage
import com.example.BuildConfig
import com.example.data.AppEnvironment
import com.example.data.BackendClient
import com.example.data.EnvironmentVisualTone
import com.example.data.RoamingRepository
import com.example.data.resolveEnvironmentDisplayState
import com.example.ui.theme.*
import kotlinx.coroutines.launch

/**
 * Step 2.1: Never show internal status/debug banners ("PRODUCTION / VERIFIED / Gateway Online")
 * to end users in release builds unless the hidden developer diagnostics flag is explicitly enabled
 * (or the user is in non-production Demo/Preview mode). Debug builds preserve visibility for
 * QA/test diagnostics.
 */
fun shouldShowEnvironmentBanner(
  environment: AppEnvironment,
  isDebugBuild: Boolean = BuildConfig.DEBUG,
  devDiagnosticsEnabled: Boolean = false
): Boolean {
  return isDebugBuild || devDiagnosticsEnabled || environment != AppEnvironment.PRODUCTION
}

/**
 * Compact environment status pill bar for debug / dev-diagnostics / non-production environments.
 * Hidden completely for end users in release production builds.
 */
@Composable
fun EnvironmentStatusBanner(
  environment: AppEnvironment,
  modifier: Modifier = Modifier
) {
  val devDiagnosticsEnabled by RoamingRepository.devDiagnosticsEnabledFlow.collectAsState()
  if (!shouldShowEnvironmentBanner(environment, BuildConfig.DEBUG, devDiagnosticsEnabled)) {
    return
  }

  val configVersion by BackendClient.gatewayConfigVersionFlow.collectAsState()
  val healthSnapshot by BackendClient.gatewayHealthSnapshotFlow.collectAsState()
  val isAuthenticated by RoamingRepository.isBackendAuthenticatedFlow.collectAsState()

  val isConfigured = remember(environment, configVersion) {
    BackendClient.isBackendEndpointConfigured(environment)
  }
  val healthResult = remember(environment, configVersion, healthSnapshot) {
    val configuredUrl = BackendClient.getConfiguredBaseUrl(environment)
    val entry = healthSnapshot[environment]
    if (configuredUrl.isNotBlank() && entry != null && entry.first == configuredUrl) entry.second else null
  }
  val displayState = remember(environment, isConfigured, healthResult, isAuthenticated) {
    resolveEnvironmentDisplayState(
      environment = environment,
      isEndpointConfigured = isConfigured,
      healthResult = healthResult,
      isAuthenticated = isAuthenticated
    )
  }

  val accent = when (displayState.tone) {
    EnvironmentVisualTone.PRODUCTION_VERIFIED -> StatusGreen
    EnvironmentVisualTone.BACKEND_UNAVAILABLE -> StatusRed
    EnvironmentVisualTone.UNAUTHENTICATED -> RoamingOrange
    EnvironmentVisualTone.PREVIEW_ONLINE -> RoamingOrange
    EnvironmentVisualTone.PREVIEW_UNAVAILABLE -> StatusAmber
    EnvironmentVisualTone.DEMO_SIMULATED -> VerifiedTeal
  }
  val icon = when (displayState.tone) {
    EnvironmentVisualTone.PRODUCTION_VERIFIED -> Icons.Default.VerifiedUser
    EnvironmentVisualTone.BACKEND_UNAVAILABLE, EnvironmentVisualTone.PREVIEW_UNAVAILABLE -> Icons.Default.CloudOff
    EnvironmentVisualTone.UNAUTHENTICATED -> Icons.Default.LockOpen
    EnvironmentVisualTone.PREVIEW_ONLINE -> Icons.Default.Science
    EnvironmentVisualTone.DEMO_SIMULATED -> Icons.Default.Explore
  }

  val coroutineScope = rememberCoroutineScope()
  var isRetryingHealth by remember(environment, configVersion) { mutableStateOf(false) }

  Surface(
    shape = RoundedCornerShape(14.dp),
    color = RoamingCardSurface.copy(alpha = 0.92f),
    border = BorderStroke(1.dp, accent.copy(alpha = 0.38f)),
    modifier = modifier
      .fillMaxWidth()
      .testTag("environment_indicator_badge")
  ) {
    Row(
      modifier = Modifier
        .fillMaxWidth()
        .padding(horizontal = 12.dp, vertical = 6.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
      Box(
        modifier = Modifier
          .size(7.dp)
          .clip(CircleShape)
          .background(accent)
      )
      Icon(
        imageVector = icon,
        contentDescription = displayState.statusChipText,
        tint = accent,
        modifier = Modifier.size(14.dp)
      )
      Column(
        modifier = Modifier.weight(1f),
        verticalArrangement = Arrangement.spacedBy(1.dp)
      ) {
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
          Text(
            text = displayState.badgeLabel,
            color = TextPrimary,
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
          )
          Surface(
            shape = RoundedCornerShape(6.dp),
            color = accent.copy(alpha = 0.14f)
          ) {
            Text(
              text = displayState.statusChipText,
              color = accent,
              fontSize = 9.5.sp,
              fontWeight = FontWeight.Bold,
              maxLines = 1,
              modifier = Modifier
                .padding(horizontal = 6.dp, vertical = 2.dp)
                .testTag("environment_status_pill")
            )
          }
        }
        Text(
          text = displayState.subtitle,
          color = TextMuted,
          fontSize = 10.5.sp,
          lineHeight = 13.sp,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
          modifier = Modifier.testTag("environment_status_subtitle")
        )
      }

      if (environment == AppEnvironment.DEMO) {
        TextButton(
          onClick = {
            RoamingRepository.switchEnvironment(AppEnvironment.PRODUCTION, clearSession = true)
          },
          contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
          modifier = Modifier.heightIn(min = 48.dp).testTag("exit_demo_mode_button")
        ) {
          Text("Exit Demo", color = RoamingOrange, fontSize = 11.sp, fontWeight = FontWeight.Bold)
        }
      } else if (displayState.isBackendUnavailable && isConfigured) {
        TextButton(
          onClick = {
            if (!isRetryingHealth) {
              isRetryingHealth = true
              coroutineScope.launch {
                try {
                  BackendClient.verifyBackendConnectivity(env = environment)
                } finally {
                  isRetryingHealth = false
                }
              }
            }
          },
          enabled = !isRetryingHealth,
          contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
          modifier = Modifier
            .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
            .testTag("environment_retry_health_button")
        ) {
          Icon(
            imageVector = Icons.Default.Refresh,
            contentDescription = "Retry production backend check",
            tint = RoamingOrange,
            modifier = Modifier.size(14.dp)
          )
          Spacer(modifier = Modifier.width(4.dp))
          Text(
            text = if (isRetryingHealth) "Checking..." else "Retry",
            color = RoamingOrange,
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold
          )
        }
      }
    }
  }
}

@Composable
fun RoamingCardContainer(
  modifier: Modifier = Modifier,
  containerColor: Color = RoamingCard,
  borderColor: Color = RoamingBorder,
  cornerRadius: Dp = 18.dp,
  onClick: (() -> Unit)? = null,
  content: @Composable ColumnScope.() -> Unit
) {
  val cardModifier = if (onClick != null) {
    modifier.clickable(onClick = onClick)
  } else {
    modifier
  }
  Card(
    shape = RoundedCornerShape(cornerRadius),
    colors = CardDefaults.cardColors(containerColor = containerColor),
    border = BorderStroke(1.dp, borderColor),
    elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
    modifier = cardModifier
  ) {
    Column(content = content)
  }
}

@Composable
fun RoamingSectionHeader(
  title: String,
  modifier: Modifier = Modifier,
  subtitle: String? = null,
  actionLabel: String? = null,
  onActionClick: (() -> Unit)? = null
) {
  Row(
    modifier = modifier.fillMaxWidth(),
    horizontalArrangement = Arrangement.SpaceBetween,
    verticalAlignment = Alignment.CenterVertically
  ) {
    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
      Text(
        text = title,
        style = MaterialTheme.typography.titleLarge,
        color = TextPrimary
      )
      if (!subtitle.isNullOrBlank()) {
        Text(
          text = subtitle,
          style = MaterialTheme.typography.bodySmall,
          color = TextMuted
        )
      }
    }
    if (!actionLabel.isNullOrBlank() && onActionClick != null) {
      TextButton(
        onClick = onActionClick,
        modifier = Modifier.defaultMinSize(minHeight = 48.dp)
      ) {
        Text(
          text = actionLabel,
          style = MaterialTheme.typography.labelLarge,
          color = RoamingOrange
        )
      }
    }
  }
}

@Composable
fun AppHeader(
  title: String,
  modifier: Modifier = Modifier,
  subtitle: String? = null,
  onBack: (() -> Unit)? = null,
  backTestTag: String = "screen_back_button",
  subtitleTestTag: String? = null,
  actions: @Composable RowScope.() -> Unit = {}
) {
  Surface(
    color = RoamingNavy,
    tonalElevation = 0.dp,
    modifier = modifier
      .fillMaxWidth()
      .statusBarsPadding()
  ) {
    Column {
      Row(
        modifier = Modifier
          .fillMaxWidth()
          .padding(horizontal = RoamingSpacing.md, vertical = RoamingSpacing.sm),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(RoamingSpacing.sm)
      ) {
        if (onBack != null) {
          IconButton(
            onClick = onBack,
            modifier = Modifier
              .size(48.dp)
              .clip(CircleShape)
              .background(RoamingCardSurface)
              .testTag(backTestTag)
          ) {
            Icon(
              imageVector = Icons.AutoMirrored.Filled.ArrowBack,
              contentDescription = "Back",
              tint = TextPrimary
            )
          }
        }
        Column(modifier = Modifier.weight(1f)) {
          Text(
            text = title,
            style = MaterialTheme.typography.titleLarge,
            color = TextPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
          )
          if (!subtitle.isNullOrBlank()) {
            Text(
              text = subtitle,
              style = MaterialTheme.typography.bodySmall,
              color = TextMuted,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
              modifier = if (subtitleTestTag != null) Modifier.testTag(subtitleTestTag) else Modifier
            )
          }
        }
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(4.dp),
          content = actions
        )
      }
      HorizontalDivider(color = RoamingBorder.copy(alpha = 0.45f), thickness = 0.8.dp)
    }
  }
}

@Composable
fun RoamingTopBar(
  title: String,
  subtitle: String? = null,
  onBack: (() -> Unit)? = null,
  backTestTag: String = "screen_back_button",
  actions: @Composable RowScope.() -> Unit = {}
) {
  AppHeader(
    title = title,
    subtitle = subtitle,
    onBack = onBack,
    backTestTag = backTestTag,
    actions = actions
  )
}

@Composable
fun AppButton(
  text: String,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
  enabled: Boolean = true,
  isLoading: Boolean = false,
  icon: ImageVector? = null,
  containerColor: Color = RoamingOrange
) {
  RoamingPrimaryButton(
    text = text,
    onClick = onClick,
    modifier = modifier,
    enabled = enabled,
    isLoading = isLoading,
    icon = icon,
    containerColor = containerColor
  )
}

@Composable
fun AppCard(
  modifier: Modifier = Modifier,
  containerColor: Color = RoamingCard,
  borderColor: Color = RoamingBorder,
  cornerRadius: Dp = 18.dp,
  onClick: (() -> Unit)? = null,
  content: @Composable ColumnScope.() -> Unit
) {
  RoamingCardContainer(
    modifier = modifier,
    containerColor = containerColor,
    borderColor = borderColor,
    cornerRadius = cornerRadius,
    onClick = onClick,
    content = content
  )
}

@Composable
fun AppChip(
  label: String,
  selected: Boolean,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
  leadingIcon: ImageVector? = null
) {
  RoamingFilterPill(
    label = label,
    selected = selected,
    onClick = onClick,
    modifier = modifier,
    leadingIcon = leadingIcon
  )
}

@Composable
fun EmptyState(
  icon: ImageVector,
  title: String,
  message: String,
  modifier: Modifier = Modifier,
  actionLabel: String? = null,
  onAction: (() -> Unit)? = null,
  accentColor: Color = RoamingOrange
) {
  RoamingEmptyStateCard(
    icon = icon,
    title = title,
    message = message,
    modifier = modifier,
    actionLabel = actionLabel,
    onAction = onAction,
    accentColor = accentColor
  )
}

@Composable
fun ErrorState(
  title: String = "Couldn't load right now",
  message: String = "Please check your connection and try again.",
  onRetry: () -> Unit,
  modifier: Modifier = Modifier,
  retryLabel: String = "Retry",
  testTagPrefix: String = "error_state"
) {
  RoamingCardContainer(
    modifier = modifier
      .fillMaxWidth()
      .testTag(testTagPrefix),
    containerColor = RoamingCard,
    borderColor = StatusRed.copy(alpha = 0.4f)
  ) {
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .padding(24.dp),
      horizontalAlignment = Alignment.CenterHorizontally,
      verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
      Box(
        modifier = Modifier
          .size(60.dp)
          .clip(CircleShape)
          .background(StatusRed.copy(alpha = 0.14f))
          .border(1.dp, StatusRed.copy(alpha = 0.35f), CircleShape),
        contentAlignment = Alignment.Center
      ) {
        Icon(
          imageVector = Icons.Default.WifiOff,
          contentDescription = title,
          tint = StatusRed,
          modifier = Modifier.size(28.dp)
        )
      }
      Text(
        text = title,
        style = MaterialTheme.typography.titleMedium,
        color = TextPrimary,
        textAlign = TextAlign.Center
      )
      Text(
        text = message,
        style = MaterialTheme.typography.bodyMedium,
        color = TextMuted,
        textAlign = TextAlign.Center
      )
      Spacer(modifier = Modifier.height(4.dp))
      AppButton(
        text = retryLabel,
        onClick = onRetry,
        icon = Icons.Default.Refresh,
        modifier = Modifier.testTag("${testTagPrefix}_retry_button")
      )
    }
  }
}

@Composable
fun LoadingSkeleton(
  modifier: Modifier = Modifier,
  cardCount: Int = 3,
  cardHeight: Dp = 112.dp
) {
  val transition = rememberInfiniteTransition(label = "roaming_shimmer")
  val alpha by transition.animateFloat(
    initialValue = 0.35f,
    targetValue = 0.85f,
    animationSpec = infiniteRepeatable(
      animation = tween(durationMillis = 850),
      repeatMode = RepeatMode.Reverse
    ),
    label = "shimmer_alpha"
  )
  Column(
    modifier = modifier
      .fillMaxWidth()
      .testTag("loading_skeleton"),
    verticalArrangement = Arrangement.spacedBy(12.dp)
  ) {
    repeat(cardCount) {
      Surface(
        shape = RoundedCornerShape(18.dp),
        color = RoamingCard.copy(alpha = alpha),
        border = BorderStroke(1.dp, RoamingBorder.copy(alpha = 0.5f)),
        modifier = Modifier
          .fillMaxWidth()
          .height(cardHeight)
      ) {
        Column(
          modifier = Modifier
            .fillMaxSize()
            .padding(16.dp),
          verticalArrangement = Arrangement.SpaceBetween
        ) {
          Box(
            modifier = Modifier
              .fillMaxWidth(0.55f)
              .height(14.dp)
              .clip(RoundedCornerShape(6.dp))
              .background(RoamingCardElevated.copy(alpha = alpha))
          )
          Box(
            modifier = Modifier
              .fillMaxWidth(0.85f)
              .height(12.dp)
              .clip(RoundedCornerShape(6.dp))
              .background(RoamingCardSurface.copy(alpha = alpha))
          )
          Box(
            modifier = Modifier
              .fillMaxWidth(0.35f)
              .height(12.dp)
              .clip(RoundedCornerShape(6.dp))
              .background(RoamingCardSurface.copy(alpha = alpha))
          )
        }
      }
    }
  }
}

private fun destinationPlaceholderPalette(category: String): Pair<List<Color>, ImageVector> {
  val c = category.lowercase()
  return when {
    c.contains("beach") || c.contains("coast") || c.contains("island") ->
      listOf(Color(0xFF0E3A4D), Color(0xFF155E63), Color(0xFF2DD4BF).copy(alpha = 0.55f)) to Icons.Default.BeachAccess
    c.contains("hill") || c.contains("mountain") || c.contains("snow") || c.contains("nature") ->
      listOf(Color(0xFF102A3A), Color(0xFF1E4858), Color(0xFF38BDF8).copy(alpha = 0.45f)) to Icons.Default.Terrain
    c.contains("heritage") || c.contains("royal") || c.contains("culture") || c.contains("history") ->
      listOf(Color(0xFF3D2110), Color(0xFF6B3414), RoamingOrange.copy(alpha = 0.65f)) to Icons.Default.AccountBalance
    c.contains("adventure") || c.contains("trek") ->
      listOf(Color(0xFF1B2A38), Color(0xFF3A2D1F), RoamingOrange.copy(alpha = 0.55f)) to Icons.Default.Hiking
    c.contains("spiritual") || c.contains("temple") ->
      listOf(Color(0xFF3A1F14), Color(0xFF5A2E1A), AccentGold.copy(alpha = 0.55f)) to Icons.Default.SelfImprovement
    c.contains("wildlife") || c.contains("safari") || c.contains("forest") ->
      listOf(Color(0xFF0E2F26), Color(0xFF184D3D), VerifiedTeal.copy(alpha = 0.5f)) to Icons.Default.Forest
    else ->
      listOf(RoamingNavyMid, Color(0xFF213C52), RoamingOrange.copy(alpha = 0.5f)) to Icons.Default.Landscape
  }
}

/**
 * Step 4.2: Branded destination photo with warm orange/navy/teal gradient + category icon fallback.
 * Never shows a broken image icon or blank white/black box.
 */
@Composable
fun BrandedDestinationImage(
  imageUrl: String?,
  title: String,
  category: String = "",
  modifier: Modifier = Modifier,
  contentScale: ContentScale = ContentScale.Crop
) {
  val (gradientColors, icon) = remember(category) { destinationPlaceholderPalette(category) }
  val cleanUrl = imageUrl?.trim().orEmpty()

  @Composable
  fun BrandedPlaceholder() {
    Box(
      modifier = Modifier
        .fillMaxSize()
        .background(Brush.linearGradient(colors = gradientColors)),
      contentAlignment = Alignment.Center
    ) {
      Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp),
        modifier = Modifier.padding(12.dp)
      ) {
        Box(
          modifier = Modifier
            .size(44.dp)
            .clip(CircleShape)
            .background(RoamingCream.copy(alpha = 0.16f))
            .border(1.dp, RoamingCream.copy(alpha = 0.35f), CircleShape),
          contentAlignment = Alignment.Center
        ) {
          Icon(
            imageVector = icon,
            contentDescription = title,
            tint = RoamingCream,
            modifier = Modifier.size(22.dp)
          )
        }
        Text(
          text = title,
          style = MaterialTheme.typography.labelMedium,
          color = RoamingCream.copy(alpha = 0.9f),
          fontWeight = FontWeight.SemiBold,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis
        )
      }
    }
  }

  if (cleanUrl.isBlank()) {
    Box(modifier = modifier) { BrandedPlaceholder() }
  } else {
    SubcomposeAsyncImage(
      model = cleanUrl,
      contentDescription = title,
      contentScale = contentScale,
      modifier = modifier,
      loading = { BrandedPlaceholder() },
      error = { BrandedPlaceholder() }
    )
  }
}

/**
 * Raised-navy segmented pill selector matching Concept Board screens #3, #4, #5, #7, #11.
 */
@Composable
fun RoamingSegmentedTabs(
  options: List<String>,
  selectedIndex: Int,
  onSelect: (Int) -> Unit,
  modifier: Modifier = Modifier,
  scrollable: Boolean = false
) {
  Surface(
    shape = RoundedCornerShape(16.dp),
    color = RoamingCardSurface,
    border = BorderStroke(1.dp, RoamingBorder),
    modifier = modifier.fillMaxWidth()
  ) {
    val rowModifier = if (scrollable) {
      Modifier
        .fillMaxWidth()
        .horizontalScroll(rememberScrollState())
        .padding(4.dp)
    } else {
      Modifier
        .fillMaxWidth()
        .padding(4.dp)
    }
    Row(
      modifier = rowModifier,
      horizontalArrangement = Arrangement.spacedBy(4.dp),
      verticalAlignment = Alignment.CenterVertically
    ) {
      options.forEachIndexed { index, label ->
        val isSelected = selectedIndex == index
        val itemModifier = (if (scrollable) Modifier else Modifier.weight(1f))
          .heightIn(min = 42.dp)
          .clip(RoundedCornerShape(12.dp))
          .background(if (isSelected) RoamingOrange else Color.Transparent)
          .clickable { onSelect(index) }
          .padding(horizontal = 14.dp, vertical = 8.dp)
        Box(
          modifier = itemModifier,
          contentAlignment = Alignment.Center
        ) {
          Text(
            text = label,
            style = MaterialTheme.typography.labelLarge.copy(fontSize = 12.5.sp),
            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
            color = if (isSelected) Color.White else TextMuted,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
          )
        }
      }
    }
  }
}

@Composable
fun RoamingFilterPill(
  label: String,
  selected: Boolean,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
  leadingIcon: ImageVector? = null
) {
  Surface(
    onClick = onClick,
    shape = RoundedCornerShape(24.dp),
    color = if (selected) RoamingOrange else RoamingCard,
    border = BorderStroke(1.dp, if (selected) RoamingOrange else RoamingBorder),
    modifier = modifier.heightIn(min = 48.dp)
  ) {
    Row(
      modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
      if (leadingIcon != null) {
        Icon(
          imageVector = leadingIcon,
          contentDescription = null,
          tint = if (selected) Color.White else TextMuted,
          modifier = Modifier.size(16.dp)
        )
      }
      Text(
        text = label,
        style = MaterialTheme.typography.labelLarge.copy(fontSize = 13.sp),
        color = if (selected) Color.White else TextSecondaryLight,
        maxLines = 1
      )
    }
  }
}

@Composable
fun RoamingPrimaryButton(
  text: String,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
  enabled: Boolean = true,
  isLoading: Boolean = false,
  icon: ImageVector? = null,
  containerColor: Color = RoamingOrange
) {
  Button(
    onClick = onClick,
    enabled = enabled && !isLoading,
    shape = RoundedCornerShape(14.dp),
    colors = ButtonDefaults.buttonColors(
      containerColor = containerColor,
      contentColor = Color.White,
      disabledContainerColor = containerColor.copy(alpha = 0.45f),
      disabledContentColor = Color.White.copy(alpha = 0.7f)
    ),
    modifier = modifier
      .fillMaxWidth()
      .heightIn(min = 50.dp)
  ) {
    if (isLoading) {
      CircularProgressIndicator(
        modifier = Modifier.size(20.dp),
        color = Color.White,
        strokeWidth = 2.dp
      )
    } else {
      if (icon != null) {
        Icon(imageVector = icon, contentDescription = null, modifier = Modifier.size(18.dp))
        Spacer(modifier = Modifier.width(8.dp))
      }
      Text(
        text = text,
        style = MaterialTheme.typography.labelLarge,
        fontWeight = FontWeight.Bold
      )
    }
  }
}

@Composable
fun RoamingEmptyStateCard(
  icon: ImageVector,
  title: String,
  message: String,
  modifier: Modifier = Modifier,
  actionLabel: String? = null,
  onAction: (() -> Unit)? = null,
  accentColor: Color = RoamingOrange
) {
  RoamingCardContainer(
    modifier = modifier.fillMaxWidth(),
    containerColor = RoamingCard,
    borderColor = RoamingBorder
  ) {
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .padding(24.dp),
      horizontalAlignment = Alignment.CenterHorizontally,
      verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
      Box(
        modifier = Modifier
          .size(64.dp)
          .clip(CircleShape)
          .background(accentColor.copy(alpha = 0.14f))
          .border(1.dp, accentColor.copy(alpha = 0.35f), CircleShape),
        contentAlignment = Alignment.Center
      ) {
        Icon(
          imageVector = icon,
          contentDescription = title,
          tint = accentColor,
          modifier = Modifier.size(30.dp)
        )
      }
      Text(
        text = title,
        style = MaterialTheme.typography.titleMedium,
        color = TextPrimary,
        textAlign = TextAlign.Center
      )
      Text(
        text = message,
        style = MaterialTheme.typography.bodyMedium,
        color = TextMuted,
        textAlign = TextAlign.Center
      )
      if (!actionLabel.isNullOrBlank() && onAction != null) {
        Spacer(modifier = Modifier.height(4.dp))
        RoamingPrimaryButton(
          text = actionLabel,
          onClick = onAction,
          containerColor = accentColor
        )
      }
    }
  }
}

@Composable
fun MetricCard(
  title: String,
  value: String,
  modifier: Modifier = Modifier,
  valueColor: Color = TextPrimary
) {
  Box(
    modifier = modifier
      .background(RoamingCard, RoundedCornerShape(14.dp))
      .border(1.dp, RoamingBorder, RoundedCornerShape(14.dp))
      .padding(14.dp)
  ) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
      Text(title, style = MaterialTheme.typography.labelMedium, color = TextMuted, maxLines = 1)
      Text(value, style = MaterialTheme.typography.titleLarge, color = valueColor)
    }
  }
}

@Composable
fun SettlementRow(
  label: String,
  value: String,
  valueColor: Color = TextPrimary,
  isBold: Boolean = false
) {
  Row(
    modifier = Modifier
      .fillMaxWidth()
      .padding(vertical = 4.dp),
    horizontalArrangement = Arrangement.SpaceBetween
  ) {
    Text(
      text = label,
      color = if (isBold) TextPrimary else TextMuted,
      style = MaterialTheme.typography.bodyMedium,
      fontWeight = if (isBold) FontWeight.SemiBold else FontWeight.Normal
    )
    Text(
      text = value,
      color = valueColor,
      style = MaterialTheme.typography.bodyMedium,
      fontWeight = if (isBold) FontWeight.Bold else FontWeight.Medium
    )
  }
}

enum class RoamingNavTab {
  HOME, EXPLORE, COMMUNITY, PLAN, TRIPS, PROFILE
}

@Composable
fun RoamingBottomNavigationBar(
  currentTab: RoamingNavTab,
  onNavigateToHome: () -> Unit,
  onNavigateToExplore: () -> Unit,
  onNavigateToPlan: () -> Unit = {},
  onNavigateToCommunity: () -> Unit = {},
  onNavigateToTrips: () -> Unit,
  onNavigateToProfile: () -> Unit,
  modifier: Modifier = Modifier
) {
  Surface(
    color = Color(0xFF0C1925),
    tonalElevation = 0.dp,
    modifier = modifier.fillMaxWidth()
  ) {
    Column(modifier = Modifier.navigationBarsPadding()) {
      HorizontalDivider(color = RoamingBorder.copy(alpha = 0.65f), thickness = 1.dp)
      Row(
        modifier = Modifier
          .fillMaxWidth()
          .padding(horizontal = 6.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.SpaceEvenly,
        verticalAlignment = Alignment.CenterVertically
      ) {
        RoamingBottomNavItem(
          selected = currentTab == RoamingNavTab.HOME,
          label = "Home",
          icon = if (currentTab == RoamingNavTab.HOME) Icons.Filled.Home else Icons.Outlined.Home,
          contentDesc = "Home",
          testTag = "nav_tab_home",
          onClick = onNavigateToHome,
          modifier = Modifier.weight(1f)
        )
        RoamingBottomNavItem(
          selected = currentTab == RoamingNavTab.EXPLORE,
          label = "Explore",
          icon = if (currentTab == RoamingNavTab.EXPLORE) Icons.Filled.Explore else Icons.Outlined.Explore,
          contentDesc = "Explore",
          testTag = "nav_tab_explore",
          onClick = onNavigateToExplore,
          modifier = Modifier.weight(1f)
        )
        RoamingBottomNavItem(
          selected = currentTab == RoamingNavTab.PLAN,
          label = "Plan",
          icon = Icons.Filled.AutoAwesome,
          contentDesc = "Plan",
          testTag = "nav_tab_plan",
          onClick = onNavigateToPlan,
          highlightAsPrimary = true,
          modifier = Modifier.weight(1f)
        )
        RoamingBottomNavItem(
          selected = currentTab == RoamingNavTab.TRIPS,
          label = "My Trips",
          icon = if (currentTab == RoamingNavTab.TRIPS) Icons.Filled.Luggage else Icons.Outlined.Luggage,
          contentDesc = "My Trips",
          testTag = "nav_tab_trips",
          onClick = onNavigateToTrips,
          modifier = Modifier.weight(1f)
        )
        RoamingBottomNavItem(
          selected = currentTab == RoamingNavTab.PROFILE,
          label = "Profile",
          icon = if (currentTab == RoamingNavTab.PROFILE) Icons.Filled.Person else Icons.Outlined.Person,
          contentDesc = "Profile",
          testTag = "nav_tab_profile",
          onClick = onNavigateToProfile,
          modifier = Modifier.weight(1f)
        )
      }
    }
  }
}

@Composable
private fun RoamingBottomNavItem(
  selected: Boolean,
  label: String,
  icon: ImageVector,
  contentDesc: String,
  testTag: String,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
  highlightAsPrimary: Boolean = false
) {
  val activeTint = if (selected) RoamingOrange else if (highlightAsPrimary) VerifiedTeal else TextMuted
  val pillBg = when {
    selected -> RoamingOrange.copy(alpha = 0.16f)
    highlightAsPrimary -> VerifiedTeal.copy(alpha = 0.08f)
    else -> Color.Transparent
  }
  Column(
    modifier = modifier
      .heightIn(min = 52.dp)
      .clip(RoundedCornerShape(14.dp))
      .clickable(onClick = onClick)
      .padding(vertical = 4.dp)
      .testTag(testTag),
    horizontalAlignment = Alignment.CenterHorizontally,
    verticalArrangement = Arrangement.Center
  ) {
    Box(
      modifier = Modifier
        .clip(RoundedCornerShape(12.dp))
        .background(pillBg)
        .padding(horizontal = 12.dp, vertical = 4.dp),
      contentAlignment = Alignment.Center
    ) {
      Icon(
        imageVector = icon,
        contentDescription = contentDesc,
        tint = activeTint,
        modifier = Modifier.size(22.dp)
      )
    }
    Spacer(modifier = Modifier.height(2.dp))
    Text(
      text = label,
      style = MaterialTheme.typography.labelSmall,
      fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
      color = if (selected) Color.White else TextMuted,
      maxLines = 1
    )
  }
}

@Composable
fun BackendGatewaySettingsDialog(
  activeEnv: AppEnvironment,
  onDismiss: () -> Unit,
  onGatewayUpdated: (String) -> Unit = {}
) {
  val initialUrl = remember(activeEnv) { BackendClient.getConfiguredBaseUrl(activeEnv) }
  var urlInput by remember(activeEnv) { mutableStateOf(initialUrl) }
  var isChecking by remember { mutableStateOf(false) }
  var statusMessage by remember { mutableStateOf<String?>(null) }
  var isErrorStatus by remember { mutableStateOf(false) }
  val scope = rememberCoroutineScope()

  AlertDialog(
    onDismissRequest = onDismiss,
    containerColor = RoamingCard,
    title = {
      val healthSnapshot by BackendClient.gatewayHealthSnapshotFlow.collectAsState()
      val configVersion by BackendClient.gatewayConfigVersionFlow.collectAsState()
      val isAuth by RoamingRepository.isBackendAuthenticatedFlow.collectAsState()
      val dialogState = remember(activeEnv, healthSnapshot, configVersion, isAuth) {
        resolveEnvironmentDisplayState(
          environment = activeEnv,
          isEndpointConfigured = BackendClient.isBackendEndpointConfigured(activeEnv),
          healthResult = BackendClient.getRemoteHealthStatus(activeEnv),
          isAuthenticated = isAuth
        )
      }
      Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text("Backend Gateway Settings", style = MaterialTheme.typography.titleLarge, color = TextPrimary)
        Text(
          text = "Environment: ${activeEnv.displayName} (${dialogState.statusChipText})",
          fontSize = 11.sp,
          color = if (dialogState.isProductionVerified) StatusGreen else if (dialogState.isBackendUnavailable) StatusRed else RoamingOrange,
          fontWeight = FontWeight.SemiBold
        )
      }
    },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        val buildDefault = when (activeEnv) {
          AppEnvironment.PRODUCTION -> com.example.BuildConfig.API_BASE_URL.trim().ifBlank { BackendClient.DEFAULT_PRODUCTION_URL }
          AppEnvironment.PREVIEW, AppEnvironment.DEMO -> com.example.BuildConfig.PREVIEW_API_BASE_URL.trim()
        }
        val buildStatusNotice = when (activeEnv) {
          AppEnvironment.PRODUCTION -> com.example.BuildConfig.API_BASE_URL_STATUS.trim()
          AppEnvironment.PREVIEW, AppEnvironment.DEMO -> com.example.BuildConfig.PREVIEW_API_BASE_URL_STATUS.trim()
        }
        Surface(
          shape = RoundedCornerShape(10.dp),
          color = RoamingNavy,
          border = BorderStroke(1.dp, RoamingBorder),
          modifier = Modifier.fillMaxWidth()
        ) {
          Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(
              text = if (buildDefault.isNotBlank()) "APK BuildConfig URL: $buildDefault" else "APK BuildConfig URL: Not embedded at build time",
              fontSize = 11.sp,
              color = TextMuted
            )
            if (buildDefault.isBlank() && buildStatusNotice.isNotBlank()) {
              Text(
                text = buildStatusNotice,
                fontSize = 11.sp,
                color = StatusAmber
              )
            }
            Text(
              text = if (BackendClient.hasRuntimeGatewayOverride(activeEnv)) "Active Source: Runtime Gateway Override" else "Active Source: Build Configuration",
              fontSize = 11.sp,
              color = VerifiedTeal,
              fontWeight = FontWeight.Medium
            )
          }
        }

        OutlinedTextField(
          value = urlInput,
          onValueChange = {
            urlInput = it
            statusMessage = null
            isErrorStatus = false
          },
          label = { Text("Cloudflare Worker / Backend HTTPS URL", fontSize = 12.sp, color = TextMuted) },
          placeholder = { Text("https://roamingiq-worker-gateway.<subdomain>.workers.dev", fontSize = 11.sp, color = TextMuted) },
          singleLine = true,
          modifier = Modifier.fillMaxWidth().testTag("gateway_settings_url_input"),
          colors = OutlinedTextFieldDefaults.colors(
            focusedTextColor = TextPrimary,
            unfocusedTextColor = TextPrimary,
            focusedBorderColor = VerifiedTeal,
            unfocusedBorderColor = RoamingBorder
          )
        )

        val msg = statusMessage
        if (msg != null) {
          val tone = if (isErrorStatus) StatusRed else StatusGreen
          Surface(
            shape = RoundedCornerShape(8.dp),
            color = tone.copy(alpha = 0.14f),
            border = BorderStroke(1.dp, tone),
            modifier = Modifier.fillMaxWidth().testTag("gateway_settings_status_banner")
          ) {
            Text(msg, color = tone, fontSize = 11.sp, modifier = Modifier.padding(10.dp))
          }
        }

        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
          OutlinedButton(
            onClick = {
              if (!isChecking) {
                isChecking = true
                statusMessage = "Testing /api/v1/health..."
                isErrorStatus = false
                scope.launch {
                  val (valid, normalizedOrErr) = BackendClient.validateGatewayUrlForEnvironment(urlInput, activeEnv)
                  if (!valid) {
                    isChecking = false
                    isErrorStatus = true
                    statusMessage = normalizedOrErr
                    return@launch
                  }
                  val check = BackendClient.verifyBackendConnectivity(customUrl = normalizedOrErr, env = activeEnv)
                  isChecking = false
                  isErrorStatus = !check.reachable
                  statusMessage = check.statusMessage
                }
              }
            },
            enabled = !isChecking,
            modifier = Modifier.weight(1f).height(48.dp).testTag("gateway_settings_check_button"),
            shape = RoundedCornerShape(10.dp)
          ) {
            if (isChecking) {
              CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = VerifiedTeal)
            } else {
              Text("Test Health", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
            }
          }

          if (BackendClient.hasRuntimeGatewayOverride(activeEnv)) {
            OutlinedButton(
              onClick = {
                BackendClient.setRuntimeGatewayUrl("", activeEnv)
                val reverted = BackendClient.getConfiguredBaseUrl(activeEnv)
                urlInput = reverted
                isErrorStatus = false
                statusMessage = "Cleared custom runtime URL override."
                onGatewayUpdated(reverted)
              },
              modifier = Modifier.height(48.dp).testTag("gateway_settings_clear_button"),
              shape = RoundedCornerShape(10.dp)
            ) {
              Text("Reset", fontSize = 12.sp, color = TextMuted)
            }
          }
        }
      }
    },
    confirmButton = {
      Button(
        onClick = {
          val (valid, normalizedOrErr) = BackendClient.validateGatewayUrlForEnvironment(urlInput, activeEnv)
          if (!valid) {
            isErrorStatus = true
            statusMessage = normalizedOrErr
          } else {
            BackendClient.setRuntimeGatewayUrl(normalizedOrErr, activeEnv)
            onGatewayUpdated(normalizedOrErr)
            onDismiss()
          }
        },
        colors = ButtonDefaults.buttonColors(containerColor = RoamingOrange),
        modifier = Modifier.defaultMinSize(minHeight = 48.dp).testTag("gateway_settings_save_button")
      ) {
        Text("Save Gateway URL", color = Color.White, fontWeight = FontWeight.Bold)
      }
    },
    dismissButton = {
      TextButton(
        onClick = onDismiss,
        modifier = Modifier.defaultMinSize(minHeight = 48.dp)
      ) {
        Text("Close", color = TextMuted)
      }
    }
  )
}
