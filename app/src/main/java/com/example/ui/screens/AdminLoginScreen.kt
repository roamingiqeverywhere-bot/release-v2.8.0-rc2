package com.example.ui.screens

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.RoamingRepository
import com.example.ui.theme.*
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AdminLoginScreen(
  onBack: () -> Unit,
  onAdminSuccess: () -> Unit
) {
  var adminEmail by remember { mutableStateOf("") }
  var adminPassword by remember { mutableStateOf("") }
  var passwordVisible by remember { mutableStateOf(false) }
  var errorMessage by remember { mutableStateOf<String?>(null) }
  var isLoading by remember { mutableStateOf(false) }

  val context = LocalContext.current
  val coroutineScope = rememberCoroutineScope()

  var gatewayUrlInput by remember { mutableStateOf(com.example.data.BackendClient.getConfiguredBaseUrl()) }
  var showGatewayConfig by remember { mutableStateOf(false) }
  var healthCheckMessage by remember { mutableStateOf<String?>(null) }

  fun performAdminLogin() {
    if (adminEmail.isBlank() || adminPassword.isBlank()) {
      errorMessage = "Please enter administrator email and password."
      return
    }
    isLoading = true
    errorMessage = null

    coroutineScope.launch {
      val (success, message) = RoamingRepository.loginAdminBackend(adminEmail, adminPassword)
      isLoading = false
      if (success) {
        Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
        onAdminSuccess()
      } else {
        errorMessage = message
      }
    }
  }

  Scaffold(
    topBar = {
      TopAppBar(
        title = {
          Text("Admin Central Access", fontWeight = FontWeight.Bold, fontSize = 18.sp, color = TextPrimary)
        },
        navigationIcon = {
          IconButton(onClick = onBack, modifier = Modifier.testTag("admin_login_back_button")) {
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
        .verticalScroll(rememberScrollState())
        .padding(horizontal = 24.dp, vertical = 20.dp),
      horizontalAlignment = Alignment.CenterHorizontally
    ) {
      Spacer(modifier = Modifier.height(12.dp))

      val activeEnv by RoamingRepository.activeEnvironmentFlow.collectAsState()
      EnvironmentStatusBanner(environment = activeEnv)

      Spacer(modifier = Modifier.height(16.dp))

      Surface(
        shape = RoundedCornerShape(20.dp),
        color = DarkNavyCard,
        border = androidx.compose.foundation.BorderStroke(1.dp, StatusRed.copy(alpha = 0.5f)),
        modifier = Modifier.size(80.dp)
      ) {
        Box(contentAlignment = Alignment.Center) {
          Icon(
            Icons.Default.Security,
            contentDescription = "Admin Shield",
            tint = StatusRed,
            modifier = Modifier.size(44.dp)
          )
        }
      }

      Spacer(modifier = Modifier.height(16.dp))
      Text("Platform Administration", fontWeight = FontWeight.ExtraBold, fontSize = 22.sp, color = TextPrimary)
      Text(
        "Server-verified administrator authentication required. Local/hardcoded admin bypasses are disabled.",
        fontSize = 12.sp,
        color = TextSecondary,
        textAlign = TextAlign.Center,
        modifier = Modifier.padding(horizontal = 16.dp)
      )

      Spacer(modifier = Modifier.height(20.dp))

      Card(
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = DarkNavyCard),
        border = androidx.compose.foundation.BorderStroke(1.dp, CardBorder),
        modifier = Modifier.fillMaxWidth()
      ) {
        Column(
          modifier = Modifier.padding(20.dp),
          verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
          val configuredUrl = com.example.data.BackendClient.getConfiguredBaseUrl(activeEnv)
          Surface(
            shape = RoundedCornerShape(10.dp),
            color = DarkNavyBg,
            border = androidx.compose.foundation.BorderStroke(1.dp, CardBorder),
            modifier = Modifier.fillMaxWidth().testTag("admin_gateway_status_card")
          ) {
            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
              Text(
                text = if (configuredUrl.isNotBlank()) "Gateway: $configuredUrl" else "Gateway: Not Configured (Deploy Cloudflare Worker first)",
                fontSize = 11.sp,
                color = if (configuredUrl.isNotBlank()) VerifiedTeal else RoamingOrange,
                fontWeight = FontWeight.SemiBold
              )
              Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(
                  onClick = {
                    coroutineScope.launch {
                      val check = com.example.data.BackendClient.verifyBackendConnectivity(env = activeEnv)
                      healthCheckMessage = check.statusMessage
                    }
                  },
                  modifier = Modifier.height(32.dp).testTag("admin_test_backend_button"),
                  contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp)
                ) {
                  Text("Check Backend Health", fontSize = 11.sp)
                }
                TextButton(
                  onClick = {
                    gatewayUrlInput = configuredUrl
                    showGatewayConfig = !showGatewayConfig
                  },
                  modifier = Modifier.height(32.dp).testTag("admin_configure_gateway_button"),
                  contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                ) {
                  Text(if (showGatewayConfig) "Hide URL Config" else "Set Worker URL", fontSize = 11.sp, color = RoamingOrange)
                }
              }
              if (showGatewayConfig) {
                OutlinedTextField(
                  value = gatewayUrlInput,
                  onValueChange = { gatewayUrlInput = it },
                  label = { Text("Cloudflare Worker / Backend HTTPS URL", fontSize = 11.sp) },
                  placeholder = { Text("https://roamingiq-worker-gateway.<subdomain>.workers.dev", fontSize = 11.sp) },
                  singleLine = true,
                  modifier = Modifier.fillMaxWidth().testTag("admin_gateway_url_input")
                )
                Button(
                  onClick = {
                    val (valid, normalizedOrErr) = com.example.data.BackendClient.validateGatewayUrlForEnvironment(gatewayUrlInput, activeEnv)
                    if (!valid) {
                      healthCheckMessage = normalizedOrErr
                    } else {
                      com.example.data.BackendClient.setRuntimeGatewayUrl(normalizedOrErr, activeEnv)
                      healthCheckMessage = if (normalizedOrErr.isBlank()) {
                        "Cleared custom Gateway URL."
                      } else {
                        "Saved Gateway URL for ${activeEnv.shortBadge}: $normalizedOrErr"
                      }
                      showGatewayConfig = false
                    }
                  },
                  modifier = Modifier.fillMaxWidth().height(36.dp).testTag("admin_save_gateway_url_button")
                ) {
                  Text("Save Gateway URL", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                }
              }
              healthCheckMessage?.let { msg ->
                Text(msg, fontSize = 11.sp, color = TextSecondary)
              }
            }
          }

          val err = errorMessage
          if (err != null) {
            Surface(
              shape = RoundedCornerShape(8.dp),
              color = StatusRed.copy(alpha = 0.15f),
              border = androidx.compose.foundation.BorderStroke(1.dp, StatusRed),
              modifier = Modifier.testTag("admin_login_error_banner")
            ) {
              Text(
                text = err,
                color = StatusRed,
                fontSize = 12.sp,
                modifier = Modifier.padding(10.dp)
              )
            }
          }

          OutlinedTextField(
            value = adminEmail,
            onValueChange = {
              adminEmail = it
              errorMessage = null
            },
            label = { Text("Admin Email", color = TextSecondary) },
            placeholder = { Text("Enter administrator email", color = TextMuted) },
            leadingIcon = { Icon(Icons.Default.AdminPanelSettings, contentDescription = null, tint = StatusRed) },
            singleLine = true,
            modifier = Modifier.fillMaxWidth().testTag("admin_email_input"),
            colors = OutlinedTextFieldDefaults.colors(
              focusedTextColor = TextPrimary,
              unfocusedTextColor = TextPrimary,
              focusedBorderColor = StatusRed,
              unfocusedBorderColor = CardBorder,
              cursorColor = StatusRed
            )
          )

          OutlinedTextField(
            value = adminPassword,
            onValueChange = {
              adminPassword = it
              errorMessage = null
            },
            label = { Text("Administrator Password", color = TextSecondary) },
            placeholder = { Text("Enter admin password", color = TextMuted) },
            leadingIcon = { Icon(Icons.Default.Lock, contentDescription = null, tint = StatusRed) },
            trailingIcon = {
              IconButton(onClick = { passwordVisible = !passwordVisible }) {
                Icon(
                  if (passwordVisible) Icons.Default.Visibility else Icons.Default.VisibilityOff,
                  contentDescription = "Toggle password visibility",
                  tint = TextMuted
                )
              }
            },
            visualTransformation = if (passwordVisible) VisualTransformation.None else PasswordVisualTransformation(),
            singleLine = true,
            modifier = Modifier.fillMaxWidth().testTag("admin_password_input"),
            colors = OutlinedTextFieldDefaults.colors(
              focusedTextColor = TextPrimary,
              unfocusedTextColor = TextPrimary,
              focusedBorderColor = StatusRed,
              unfocusedBorderColor = CardBorder,
              cursorColor = StatusRed
            )
          )

          Button(
            onClick = { performAdminLogin() },
            modifier = Modifier
              .fillMaxWidth()
              .height(48.dp)
              .testTag("admin_login_submit_button"),
            colors = ButtonDefaults.buttonColors(containerColor = StatusRed),
            shape = RoundedCornerShape(12.dp),
            enabled = !isLoading
          ) {
            if (isLoading) {
              CircularProgressIndicator(color = Color.White, modifier = Modifier.size(20.dp))
            } else {
              Text("Verify & Enter Admin Central", fontWeight = FontWeight.Bold, fontSize = 14.sp)
            }
          }
        }
      }

      Spacer(modifier = Modifier.height(24.dp))
      TextButton(onClick = onBack, modifier = Modifier.testTag("admin_return_customer_button")) {
        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = null, tint = TextSecondary, modifier = Modifier.size(16.dp))
        Spacer(modifier = Modifier.width(6.dp))
        Text("Return to Customer Application", color = TextSecondary, fontSize = 13.sp)
      }
    }
  }
}
