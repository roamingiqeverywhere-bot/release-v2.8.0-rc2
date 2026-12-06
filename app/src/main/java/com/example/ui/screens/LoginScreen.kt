package com.example.ui.screens

import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.R
import com.example.data.*
import com.example.ui.theme.*
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun LoginScreen(
  onLoginSuccess: () -> Unit,
  onNavigateToRegister: () -> Unit,
  onNavigateToForgot: () -> Unit,
  onLoginAsOperator: (String) -> Unit = {},
  onLoginAsAdmin: () -> Unit = {},
  onNavigateToAdminLogin: () -> Unit = {},
  onNavigateToOperatorLogin: () -> Unit = {}
) {
  val branding by RoamingRepository.brandingFlow.collectAsState()
  val activeEnv by RoamingRepository.activeEnvironmentFlow.collectAsState()

  var email by remember { mutableStateOf("") }
  var password by remember { mutableStateOf("") }
  var passwordVisible by remember { mutableStateOf(false) }
  var isLoading by remember { mutableStateOf(false) }
  var errorMessage by remember { mutableStateOf<String?>(null) }
  var showStaffDialog by remember { mutableStateOf(false) }
  var showGatewayDialog by remember { mutableStateOf(false) }
  var gatewayVersionNonce by remember { mutableIntStateOf(0) }
  // Step 2.2: Staff & Partner portals stay hidden on public login until unlocked via hidden gesture
  var staffPortalsUnlocked by remember { mutableStateOf(false) }
  var logoTapCount by remember { mutableIntStateOf(0) }

  val configVersion by BackendClient.gatewayConfigVersionFlow.collectAsState()
  val healthSnapshot by BackendClient.gatewayHealthSnapshotFlow.collectAsState()

  val isGatewayConfigured = remember(activeEnv, gatewayVersionNonce, configVersion) {
    BackendClient.isBackendEndpointConfigured(activeEnv)
  }
  var remoteHealthResult by remember(activeEnv, gatewayVersionNonce, configVersion, healthSnapshot) {
    mutableStateOf(BackendClient.getRemoteHealthStatus(activeEnv))
  }
  var isCheckingGateway by remember(activeEnv, gatewayVersionNonce) { mutableStateOf(false) }

  LaunchedEffect(activeEnv, gatewayVersionNonce, isGatewayConfigured) {
    if (!isGatewayConfigured) {
      remoteHealthResult = null
      isCheckingGateway = false
    } else if (remoteHealthResult == null || remoteHealthResult?.reachable == false) {
      isCheckingGateway = true
      remoteHealthResult = BackendClient.verifyBackendConnectivity(env = activeEnv)
      isCheckingGateway = false
    }
  }

  val hasSavedSession = remember(activeEnv, gatewayVersionNonce) {
    RoamingRepository.hasPersistedSession()
  }

  val context = LocalContext.current
  val coroutineScope = rememberCoroutineScope()

  fun performCustomerLogin() {
    if (email.isBlank() || password.isBlank()) {
      errorMessage = "Please enter both email and password."
    } else {
      isLoading = true
      errorMessage = null
      coroutineScope.launch {
        val (custSuccess, custMsg) = RoamingRepository.loginCustomerBackend(email, password)
        isLoading = false
        if (custSuccess) {
          Toast.makeText(context, custMsg, Toast.LENGTH_SHORT).show()
          onLoginSuccess()
        } else {
          errorMessage = custMsg
        }
      }
    }
  }

  val primaryColor = RoamingOrange
  val secondaryColor = RoamingTeal

  Box(
    modifier = Modifier
      .fillMaxSize()
      .background(RoamingNavy)
  ) {
    Column(
      modifier = Modifier
        .fillMaxSize()
        .imePadding()
        .verticalScroll(rememberScrollState()),
      horizontalAlignment = Alignment.CenterHorizontally
    ) {
      // Login Option 4 Hero Header: Illustrated Hiker Panorama + Brand Lockup
      Box(
        modifier = Modifier
          .fillMaxWidth()
          .height(250.dp)
      ) {
        if (branding.enableLoginBackground &&
          branding.loginBackgroundUrl.isNotBlank() &&
          (branding.loginBackgroundUrl.startsWith("http") || branding.loginBackgroundUrl.startsWith("content"))
        ) {
          val scale = when (branding.loginBackgroundFitMode.lowercase()) {
            "contain" -> ContentScale.Fit
            "fill" -> ContentScale.FillBounds
            else -> ContentScale.Crop
          }
          AsyncImage(
            model = branding.loginBackgroundUrl,
            contentDescription = "Login Scenic Header",
            contentScale = scale,
            modifier = Modifier.fillMaxSize()
          )
        } else {
          Image(
            painter = painterResource(id = R.drawable.img_login_hiker_banner),
            contentDescription = "Scenic Mountain Hiker Header",
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize()
          )
        }

        Box(
          modifier = Modifier
            .fillMaxSize()
            .background(
              Brush.verticalGradient(
                colors = listOf(
                  RoamingNavy.copy(alpha = 0.72f),
                  Color.Transparent,
                  RoamingNavy.copy(alpha = 0.85f)
                )
              )
            )
        )

        Column(
          modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .padding(horizontal = 20.dp, vertical = 10.dp),
          horizontalAlignment = Alignment.CenterHorizontally,
          verticalArrangement = Arrangement.SpaceBetween
        ) {
          EnvironmentStatusBanner(environment = activeEnv)

          Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier
              .padding(bottom = 16.dp)
              .combinedClickable(
                onClick = {
                  logoTapCount += 1
                  if (logoTapCount >= 5 && !staffPortalsUnlocked) {
                    staffPortalsUnlocked = true
                    Toast.makeText(context, "Partner & Admin portals unlocked", Toast.LENGTH_SHORT).show()
                  }
                },
                onLongClick = {
                  if (!staffPortalsUnlocked) {
                    staffPortalsUnlocked = true
                    Toast.makeText(context, "Partner & Admin portals unlocked", Toast.LENGTH_SHORT).show()
                  }
                }
              )
              .testTag("login_brand_logo")
          ) {
            RoamingIqLogo(
              size = 64.dp,
              showWordmark = true,
              showTagline = true,
              textSize = 26.sp,
              customLogoUrl = branding.loginLogoUrl
            )
          }
        }
      }

      // Main Content Column overlapping scenic panorama slightly
      Column(
        modifier = Modifier
          .fillMaxWidth()
          .widthIn(max = 560.dp)
          .offset(y = (-22).dp)
          .padding(horizontal = 18.dp),
        horizontalAlignment = Alignment.CenterHorizontally
      ) {
        // Non-Production Sandbox/Gateway Controls (strictly hidden in Production when configured)
        if (activeEnv != AppEnvironment.PRODUCTION || !isGatewayConfigured) {
          Row(
            modifier = Modifier
              .fillMaxWidth()
              .padding(bottom = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
            verticalAlignment = Alignment.CenterVertically
          ) {
            if (activeEnv != AppEnvironment.PRODUCTION) {
              FilterChip(
                selected = activeEnv == AppEnvironment.PREVIEW,
                onClick = {
                  RoamingRepository.switchEnvironment(AppEnvironment.PREVIEW, clearSession = true)
                  errorMessage = null
                  Toast.makeText(context, "Switched to PREVIEW Sandbox", Toast.LENGTH_SHORT).show()
                },
                label = { Text("Preview Sandbox", fontSize = 11.sp, fontWeight = FontWeight.SemiBold) },
                modifier = Modifier.testTag("env_chip_preview")
              )
              FilterChip(
                selected = activeEnv == AppEnvironment.PRODUCTION,
                onClick = {
                  RoamingRepository.switchEnvironment(AppEnvironment.PRODUCTION, clearSession = true)
                  errorMessage = null
                  Toast.makeText(context, "Switched to PRODUCTION", Toast.LENGTH_SHORT).show()
                },
                label = { Text("Production", fontSize = 11.sp, fontWeight = FontWeight.SemiBold) },
                modifier = Modifier.testTag("env_chip_production")
              )
            }
            val gatewayVerifiedOk = isGatewayConfigured && remoteHealthResult?.reachable == true
            val gatewayFailedRemote = isGatewayConfigured && !isCheckingGateway && remoteHealthResult != null && !gatewayVerifiedOk
            val chipLabel = when {
              !isGatewayConfigured -> "Set Gateway"
              isCheckingGateway -> "Checking..."
              gatewayVerifiedOk -> "Gateway OK"
              gatewayFailedRemote -> "Backend Unavailable"
              else -> "Verify Gateway"
            }
            val chipColor = when {
              gatewayVerifiedOk -> StatusGreen
              gatewayFailedRemote -> StatusRed
              else -> AccentGold
            }
            val chipIcon = when {
              gatewayVerifiedOk -> Icons.Default.CloudDone
              gatewayFailedRemote -> Icons.Default.CloudOff
              isCheckingGateway -> Icons.Default.Sync
              isGatewayConfigured -> Icons.Default.CloudQueue
              else -> Icons.Default.SettingsEthernet
            }
            AssistChip(
              onClick = { showGatewayDialog = true },
              label = { Text(chipLabel, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = chipColor) },
              leadingIcon = {
                Icon(
                  imageVector = chipIcon,
                  contentDescription = "Backend Gateway Settings",
                  tint = chipColor,
                  modifier = Modifier.size(15.dp)
                )
              },
              modifier = Modifier.testTag("login_gateway_settings_button")
            )
          }
        }

        // Warm Cream Sheet Card (Login Option 4)
        Card(
          shape = RoundedCornerShape(28.dp),
          colors = CardDefaults.cardColors(containerColor = RoamingCream),
          border = BorderStroke(1.dp, RoamingCreamBorder),
          elevation = CardDefaults.cardElevation(defaultElevation = 10.dp),
          modifier = Modifier.fillMaxWidth()
        ) {
          Column(
            modifier = Modifier.padding(horizontal = 22.dp, vertical = 24.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
          ) {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
              Text(
                text = branding.headingText.ifBlank { "Welcome Back!" },
                style = MaterialTheme.typography.headlineLarge,
                color = RoamingInkDark
              )
              Text(
                text = branding.welcomeMessage.ifBlank { "Sign in to access your trips, AI guides & bookings." },
                style = MaterialTheme.typography.bodyMedium,
                color = Color(0xFF475569)
              )
            }

            val err = errorMessage
            if (err != null) {
              val isConnectivityOrGatewayError =
                err.contains("Gateway", ignoreCase = true) ||
                  err.contains("Backend URL", ignoreCase = true) ||
                  err.contains("Rejected", ignoreCase = true) ||
                  err.contains("not configured", ignoreCase = true) ||
                  err.contains("DNS", ignoreCase = true) ||
                  err.contains("timed out", ignoreCase = true) ||
                  err.contains("connect", ignoreCase = true)
              Surface(
                shape = RoundedCornerShape(12.dp),
                color = Color(0xFFFEE2E2),
                border = BorderStroke(1.dp, Color(0xFFFCA5A5)),
                modifier = Modifier.fillMaxWidth().testTag("login_error_banner")
              ) {
                Column(
                  modifier = Modifier.padding(12.dp),
                  verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                  Text(err, color = Color(0xFFB91C1C), style = MaterialTheme.typography.bodySmall)
                  if (isConnectivityOrGatewayError) {
                    Row(
                      modifier = Modifier.fillMaxWidth(),
                      horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                      if (activeEnv != AppEnvironment.PRODUCTION || !isGatewayConfigured) {
                        OutlinedButton(
                          onClick = { showGatewayDialog = true },
                          modifier = Modifier.weight(1f).defaultMinSize(minHeight = 48.dp).testTag("login_error_gateway_button"),
                          border = BorderStroke(1.dp, Color(0xFFB91C1C)),
                          contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)
                        ) {
                          Text("Gateway Settings", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Color(0xFF991B1B))
                        }
                      }
                      Button(
                        onClick = { performCustomerLogin() },
                        enabled = !isLoading,
                        modifier = Modifier.defaultMinSize(minHeight = 48.dp).testTag("login_retry_button"),
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFB91C1C)),
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 4.dp)
                      ) {
                        Text("Retry", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Color.White)
                      }
                    }
                  }
                }
              }
            }

            OutlinedTextField(
              value = email,
              onValueChange = { email = it; errorMessage = null },
              label = { Text("Email or Phone") },
              leadingIcon = { Icon(Icons.Default.Email, contentDescription = null, tint = RoamingOrange) },
              shape = RoundedCornerShape(14.dp),
              modifier = Modifier.fillMaxWidth().testTag("login_email_input"),
              singleLine = true,
              colors = OutlinedTextFieldDefaults.colors(
                focusedContainerColor = Color.White,
                unfocusedContainerColor = Color.White.copy(alpha = 0.72f),
                focusedTextColor = RoamingInkDark,
                unfocusedTextColor = RoamingInkDark,
                focusedBorderColor = primaryColor,
                unfocusedBorderColor = RoamingCreamBorder,
                focusedLabelColor = primaryColor,
                unfocusedLabelColor = Color(0xFF475569)
              )
            )

            OutlinedTextField(
              value = password,
              onValueChange = { password = it; errorMessage = null },
              label = { Text("Password") },
              leadingIcon = { Icon(Icons.Default.Lock, contentDescription = null, tint = RoamingTeal) },
              visualTransformation = if (passwordVisible) VisualTransformation.None else PasswordVisualTransformation(),
              trailingIcon = {
                IconButton(
                  onClick = { passwordVisible = !passwordVisible },
                  modifier = Modifier.size(48.dp)
                ) {
                  Icon(
                    imageVector = if (passwordVisible) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                    contentDescription = "Toggle password visibility",
                    tint = Color(0xFF475569)
                  )
                }
              },
              shape = RoundedCornerShape(14.dp),
              modifier = Modifier.fillMaxWidth().testTag("login_password_input"),
              singleLine = true,
              colors = OutlinedTextFieldDefaults.colors(
                focusedContainerColor = Color.White,
                unfocusedContainerColor = Color.White.copy(alpha = 0.72f),
                focusedTextColor = RoamingInkDark,
                unfocusedTextColor = RoamingInkDark,
                focusedBorderColor = primaryColor,
                unfocusedBorderColor = RoamingCreamBorder,
                focusedLabelColor = primaryColor,
                unfocusedLabelColor = Color(0xFF475569)
              )
            )

            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.End
            ) {
              TextButton(
                onClick = onNavigateToForgot,
                modifier = Modifier.defaultMinSize(minHeight = 48.dp)
              ) {
                Text(
                  text = "Forgot Password?",
                  style = MaterialTheme.typography.labelMedium,
                  color = RoamingTeal
                )
              }
            }

            Button(
              onClick = { performCustomerLogin() },
              enabled = !isLoading,
              modifier = Modifier
                .fillMaxWidth()
                .height(52.dp)
                .testTag("login_submit_button"),
              colors = ButtonDefaults.buttonColors(containerColor = primaryColor),
              shape = RoundedCornerShape(14.dp)
            ) {
              if (isLoading) {
                CircularProgressIndicator(modifier = Modifier.size(22.dp), color = Color.White, strokeWidth = 2.dp)
              } else {
                Text(
                  text = branding.loginButtonText.ifBlank { "Login" },
                  style = MaterialTheme.typography.labelLarge.copy(fontSize = 16.sp),
                  fontWeight = FontWeight.Bold,
                  color = Color.White
                )
              }
            }

            if (hasSavedSession) {
              OutlinedButton(
                onClick = {
                  isLoading = true
                  errorMessage = null
                  coroutineScope.launch {
                    val restored = RoamingRepository.restoreSessionBackend()
                    isLoading = false
                    restored.onSuccess { role ->
                      Toast.makeText(context, "Session restored ($role)", Toast.LENGTH_SHORT).show()
                      when (role.uppercase()) {
                        "ADMIN", "SUPERADMIN" -> onLoginAsAdmin()
                        "OPERATOR" -> {
                          val opId = RoamingRepository.currentOperatorId
                          if (!opId.isNullOrBlank()) onLoginAsOperator(opId) else onLoginSuccess()
                        }
                        else -> onLoginSuccess()
                      }
                    }.onFailure { err ->
                      errorMessage = err.message ?: "Unable to verify saved session."
                    }
                  }
                },
                enabled = !isLoading,
                modifier = Modifier
                  .fillMaxWidth()
                  .defaultMinSize(minHeight = 48.dp)
                  .testTag("resume_saved_session_button"),
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, secondaryColor)
              ) {
                Icon(Icons.Default.VerifiedUser, contentDescription = null, modifier = Modifier.size(18.dp), tint = secondaryColor)
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                  "Resume Saved ${activeEnv.shortBadge} Session",
                  style = MaterialTheme.typography.labelLarge,
                  color = secondaryColor
                )
              }
            }

            // Explore Demo App never exposed in Production mode
            if (activeEnv != AppEnvironment.PRODUCTION) {
              OutlinedButton(
                onClick = {
                  RoamingRepository.enterDemoMode()
                  Toast.makeText(context, "Entered Demo Mode (Simulated Sample Data Only)", Toast.LENGTH_SHORT).show()
                  onLoginSuccess()
                },
                modifier = Modifier
                  .fillMaxWidth()
                  .height(48.dp)
                  .testTag("explore_demo_button"),
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.outlinedButtonColors(
                  containerColor = VerifiedTeal.copy(alpha = 0.14f),
                  contentColor = RoamingTeal
                ),
                border = BorderStroke(1.5.dp, VerifiedTeal)
              ) {
                Icon(Icons.Default.Explore, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text("Explore Demo App (Simulated • No Real Payments)", fontSize = 12.5.sp, fontWeight = FontWeight.Bold)
              }
            }

            HorizontalDivider(color = RoamingCreamBorder)

            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.Center,
              verticalAlignment = Alignment.CenterVertically
            ) {
              Text("New to RoamingIQ?", style = MaterialTheme.typography.bodyMedium, color = Color(0xFF475569))
              TextButton(
                onClick = onNavigateToRegister,
                modifier = Modifier.defaultMinSize(minHeight = 48.dp)
              ) {
                Text(
                  "Create Account",
                  style = MaterialTheme.typography.labelLarge,
                  fontWeight = FontWeight.Bold,
                  color = primaryColor
                )
              }
            }
          }
        }

        if (activeEnv.allowsStaffPortals && (activeEnv != AppEnvironment.PRODUCTION || staffPortalsUnlocked)) {
          Spacer(modifier = Modifier.height(16.dp))
          Surface(
            shape = RoundedCornerShape(20.dp),
            color = RoamingCard,
            border = BorderStroke(1.dp, RoamingBorder),
            modifier = Modifier
              .fillMaxWidth()
              .testTag("staff_portals_container")
          ) {
            Column(
              modifier = Modifier.padding(16.dp),
              verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
              Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
              ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                  Icon(Icons.Default.Lock, contentDescription = null, tint = TextMuted, modifier = Modifier.size(15.dp))
                  Text(
                    "Staff & Partner Portals",
                    style = MaterialTheme.typography.titleSmall,
                    color = TextPrimary
                  )
                }
                Surface(
                  shape = RoundedCornerShape(8.dp),
                  color = VerifiedTeal.copy(alpha = 0.16f)
                ) {
                  Text(
                    "Authorized (${activeEnv.shortBadge})",
                    style = MaterialTheme.typography.labelSmall,
                    color = VerifiedTeal,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                  )
                }
              }

              Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
              ) {
                OutlinedButton(
                  onClick = onNavigateToOperatorLogin,
                  modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 48.dp)
                    .testTag("operator_portal_button"),
                  shape = RoundedCornerShape(12.dp),
                  border = BorderStroke(1.dp, VerifiedTeal.copy(alpha = 0.7f)),
                  colors = ButtonDefaults.outlinedButtonColors(
                    containerColor = VerifiedTeal.copy(alpha = 0.10f),
                    contentColor = VerifiedTeal
                  )
                ) {
                  Icon(Icons.Default.Storefront, contentDescription = null, modifier = Modifier.size(16.dp))
                  Spacer(modifier = Modifier.width(6.dp))
                  Text("Operator Login", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                }

                OutlinedButton(
                  onClick = onNavigateToAdminLogin,
                  modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 48.dp)
                    .testTag("admin_portal_button"),
                  shape = RoundedCornerShape(12.dp),
                  border = BorderStroke(1.dp, StatusRed.copy(alpha = 0.7f)),
                  colors = ButtonDefaults.outlinedButtonColors(
                    containerColor = StatusRed.copy(alpha = 0.10f),
                    contentColor = Color(0xFFFCA5A5)
                  )
                ) {
                  Icon(Icons.Default.Security, contentDescription = null, modifier = Modifier.size(16.dp))
                  Spacer(modifier = Modifier.width(6.dp))
                  Text("Admin Login", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                }
              }
            }
          }
        }

        Spacer(modifier = Modifier.height(24.dp))
      }
    }
  }

  if (showStaffDialog) {
    StaffLoginDialog(
      onDismiss = { showStaffDialog = false },
      onAdminSuccess = {
        showStaffDialog = false
        Toast.makeText(context, "Admin Session Authenticated", Toast.LENGTH_SHORT).show()
        onLoginAsAdmin()
      },
      onOperatorSuccess = { opId ->
        showStaffDialog = false
        Toast.makeText(context, "Operator Session Authenticated", Toast.LENGTH_SHORT).show()
        onLoginAsOperator(opId)
      }
    )
  }

  if (showGatewayDialog) {
    BackendGatewaySettingsDialog(
      activeEnv = activeEnv,
      onDismiss = {
        showGatewayDialog = false
        gatewayVersionNonce += 1
      },
      onGatewayUpdated = {
        gatewayVersionNonce += 1
        errorMessage = null
        Toast.makeText(
          context,
          if (it.isBlank()) "Cleared Gateway URL override" else "Gateway updated for ${activeEnv.shortBadge}",
          Toast.LENGTH_SHORT
        ).show()
      }
    )
  }
}

@Composable
fun StaffLoginDialog(
  onDismiss: () -> Unit,
  onAdminSuccess: () -> Unit,
  onOperatorSuccess: (String) -> Unit
) {
  var selectedTab by remember { mutableIntStateOf(0) }
  var staffEmail by remember { mutableStateOf("") }
  var staffPassword by remember { mutableStateOf("") }
  var staffError by remember { mutableStateOf<String?>(null) }
  var isLoading by remember { mutableStateOf(false) }
  val coroutineScope = rememberCoroutineScope()

  AlertDialog(
    onDismissRequest = onDismiss,
    title = {
      Column {
        Text("RoamingIQ Staff Portal Login", style = MaterialTheme.typography.titleLarge, color = Color.White)
        Text("Authorized Personnel Only", style = MaterialTheme.typography.bodySmall, color = TextMuted)
      }
    },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        TabRow(
          selectedTabIndex = selectedTab,
          containerColor = RoamingCardSurface,
          contentColor = VerifiedTeal
        ) {
          Tab(
            selected = selectedTab == 0,
            onClick = {
              selectedTab = 0
              staffEmail = ""
              staffPassword = ""
              staffError = null
            },
            text = { Text("Admin Login", fontWeight = FontWeight.Bold) },
            modifier = Modifier.testTag("staff_tab_admin")
          )
          Tab(
            selected = selectedTab == 1,
            onClick = {
              selectedTab = 1
              staffEmail = ""
              staffPassword = ""
              staffError = null
            },
            text = { Text("Operator Login", fontWeight = FontWeight.Bold) },
            modifier = Modifier.testTag("staff_tab_operator")
          )
        }

        val err = staffError
        if (err != null) {
          Surface(
            shape = RoundedCornerShape(8.dp),
            color = StatusRed.copy(alpha = 0.15f),
            border = BorderStroke(1.dp, StatusRed)
          ) {
            Text(err, color = StatusRed, fontSize = 12.sp, modifier = Modifier.padding(8.dp))
          }
        }

        OutlinedTextField(
          value = staffEmail,
          onValueChange = { staffEmail = it; staffError = null },
          label = { Text(if (selectedTab == 0) "Admin Email / ID" else "Operator Email / ID") },
          modifier = Modifier.fillMaxWidth().testTag("staff_email_input"),
          singleLine = true
        )

        OutlinedTextField(
          value = staffPassword,
          onValueChange = { staffPassword = it; staffError = null },
          label = { Text("Password") },
          visualTransformation = PasswordVisualTransformation(),
          modifier = Modifier.fillMaxWidth().testTag("staff_password_input"),
          singleLine = true
        )

        Surface(color = VerifiedTeal.copy(alpha = 0.12f), shape = RoundedCornerShape(8.dp)) {
          Text(
            if (selectedTab == 0)
              "Admin login grants access to operator approvals, user management, and global CMS."
            else
              "Operator login grants access to property inventory, bus schedules, and payouts.",
            fontSize = 11.sp,
            color = VerifiedTeal,
            modifier = Modifier.padding(8.dp)
          )
        }
      }
    },
    confirmButton = {
      Button(
        onClick = {
          isLoading = true
          staffError = null
          coroutineScope.launch {
            if (selectedTab == 0) {
              val (success, msg) = RoamingRepository.loginAdminBackend(staffEmail, staffPassword)
              isLoading = false
              if (success) onAdminSuccess() else staffError = msg
            } else {
              val (success, msg, opId) = RoamingRepository.loginOperatorBackend(staffEmail, staffPassword)
              isLoading = false
              if (success && opId != null) onOperatorSuccess(opId) else staffError = msg
            }
          }
        },
        enabled = !isLoading,
        colors = ButtonDefaults.buttonColors(containerColor = RoamingOrange),
        modifier = Modifier.defaultMinSize(minHeight = 48.dp).testTag("staff_login_submit_button")
      ) {
        if (isLoading) {
          CircularProgressIndicator(modifier = Modifier.size(18.dp), color = Color.White, strokeWidth = 2.dp)
        } else {
          Text("Authenticate & Enter", color = Color.White, fontWeight = FontWeight.Bold)
        }
      }
    },
    dismissButton = {
      TextButton(onClick = onDismiss, modifier = Modifier.defaultMinSize(minHeight = 48.dp)) {
        Text("Cancel", color = TextMuted)
      }
    },
    containerColor = RoamingCard
  )
}
