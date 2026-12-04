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
fun OperatorLoginScreen(
  onBack: () -> Unit,
  onOperatorSuccess: (String) -> Unit
) {
  var operatorEmail by remember { mutableStateOf("") }
  var operatorPassword by remember { mutableStateOf("") }
  var passwordVisible by remember { mutableStateOf(false) }
  var errorMessage by remember { mutableStateOf<String?>(null) }
  var isLoading by remember { mutableStateOf(false) }
  var showGatewayDialog by remember { mutableStateOf(false) }

  val activeEnv by RoamingRepository.activeEnvironmentFlow.collectAsState()
  val context = LocalContext.current
  val coroutineScope = rememberCoroutineScope()

  fun performOperatorLogin() {
    if (operatorEmail.isBlank() || operatorPassword.isBlank()) {
      errorMessage = "Please enter registered operator email and password."
      return
    }
    isLoading = true
    errorMessage = null

    coroutineScope.launch {
      val (success, message, opId) = RoamingRepository.loginOperatorBackend(operatorEmail, operatorPassword)
      isLoading = false
      if (success && opId != null) {
        Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
        onOperatorSuccess(opId)
      } else {
        errorMessage = message
      }
    }
  }

  Scaffold(
    topBar = {
      TopAppBar(
        title = {
          Text("Operator Portal Access", fontWeight = FontWeight.Bold, fontSize = 18.sp, color = TextPrimary)
        },
        navigationIcon = {
          IconButton(onClick = onBack, modifier = Modifier.testTag("operator_login_back_button")) {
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
      EnvironmentStatusBanner(environment = activeEnv)

      Spacer(modifier = Modifier.height(16.dp))

      Surface(
        shape = RoundedCornerShape(20.dp),
        color = DarkNavyCard,
        border = androidx.compose.foundation.BorderStroke(1.dp, PrimaryTeal.copy(alpha = 0.5f)),
        modifier = Modifier.size(80.dp)
      ) {
        Box(contentAlignment = Alignment.Center) {
          Icon(
            Icons.Default.Storefront,
            contentDescription = "Operator Storefront",
            tint = PrimaryTeal,
            modifier = Modifier.size(44.dp)
          )
        }
      }

      Spacer(modifier = Modifier.height(16.dp))
      Text("Travel Partner & Operator Portal", fontWeight = FontWeight.ExtraBold, fontSize = 22.sp, color = TextPrimary)
      Text(
        "Manage your assigned fleet, hotel rooms, schedules, and guest booking requests.",
        fontSize = 12.sp,
        color = TextSecondary,
        textAlign = TextAlign.Center,
        modifier = Modifier.padding(horizontal = 16.dp)
      )

      Spacer(modifier = Modifier.height(28.dp))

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
          val err = errorMessage
          if (err != null) {
            val isSubmittedWarning = err.contains("SUBMITTED", ignoreCase = true)
            val isGatewayErr =
              err.contains("Gateway", ignoreCase = true) ||
                err.contains("Backend URL", ignoreCase = true) ||
                err.contains("Rejected", ignoreCase = true) ||
                err.contains("not configured", ignoreCase = true) ||
                err.contains("DNS", ignoreCase = true) ||
                err.contains("timed out", ignoreCase = true) ||
                err.contains("connect", ignoreCase = true)
            Surface(
              shape = RoundedCornerShape(8.dp),
              color = if (isSubmittedWarning) StatusAmber.copy(alpha = 0.15f) else StatusRed.copy(alpha = 0.15f),
              border = androidx.compose.foundation.BorderStroke(1.dp, if (isSubmittedWarning) StatusAmber else StatusRed)
            ) {
              Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                  text = err,
                  color = if (isSubmittedWarning) StatusAmber else StatusRed,
                  fontSize = 12.sp
                )
                if (isGatewayErr) {
                  Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                      onClick = { showGatewayDialog = true },
                      modifier = Modifier.defaultMinSize(minHeight = 48.dp).testTag("operator_gateway_settings_button")
                    ) {
                      Text("Gateway Settings", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    }
                    Button(
                      onClick = { performOperatorLogin() },
                      enabled = !isLoading,
                      modifier = Modifier.defaultMinSize(minHeight = 48.dp).testTag("operator_login_retry_button"),
                      colors = ButtonDefaults.buttonColors(containerColor = PrimaryTeal)
                    ) {
                      Text("Retry", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    }
                  }
                }
              }
            }
          }

          OutlinedTextField(
            value = operatorEmail,
            onValueChange = {
              operatorEmail = it
              errorMessage = null
            },
            label = { Text("Registered Email or Operator ID", color = TextSecondary) },
            placeholder = { Text("Enter registered operator email", color = TextMuted) },
            leadingIcon = { Icon(Icons.Default.Business, contentDescription = null, tint = PrimaryTeal) },
            singleLine = true,
            modifier = Modifier.fillMaxWidth().testTag("operator_email_input"),
            colors = OutlinedTextFieldDefaults.colors(
              focusedTextColor = TextPrimary,
              unfocusedTextColor = TextPrimary,
              focusedBorderColor = PrimaryTeal,
              unfocusedBorderColor = CardBorder,
              cursorColor = PrimaryTeal
            )
          )

          OutlinedTextField(
            value = operatorPassword,
            onValueChange = {
              operatorPassword = it
              errorMessage = null
            },
            label = { Text("Operator Password", color = TextSecondary) },
            placeholder = { Text("Enter partner password", color = TextMuted) },
            leadingIcon = { Icon(Icons.Default.Lock, contentDescription = null, tint = PrimaryTeal) },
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
            modifier = Modifier.fillMaxWidth().testTag("operator_password_input"),
            colors = OutlinedTextFieldDefaults.colors(
              focusedTextColor = TextPrimary,
              unfocusedTextColor = TextPrimary,
              focusedBorderColor = PrimaryTeal,
              unfocusedBorderColor = CardBorder,
              cursorColor = PrimaryTeal
            )
          )

          Button(
            onClick = { performOperatorLogin() },
            modifier = Modifier
              .fillMaxWidth()
              .height(48.dp)
              .testTag("operator_login_submit_button"),
            colors = ButtonDefaults.buttonColors(containerColor = PrimaryTeal),
            shape = RoundedCornerShape(12.dp),
            enabled = !isLoading
          ) {
            if (isLoading) {
              CircularProgressIndicator(color = Color.White, modifier = Modifier.size(20.dp))
            } else {
              Text("Sign In to Operator Console", fontWeight = FontWeight.Bold, fontSize = 14.sp)
            }
          }
        }
      }

      TextButton(onClick = { showGatewayDialog = true }, modifier = Modifier.defaultMinSize(minHeight = 48.dp)) {
        Icon(Icons.Default.SettingsEthernet, contentDescription = null, tint = PrimaryTeal, modifier = Modifier.size(16.dp))
        Spacer(modifier = Modifier.width(6.dp))
        Text("Backend Gateway Settings", color = PrimaryTeal, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
      }

      Spacer(modifier = Modifier.height(8.dp))
      TextButton(onClick = onBack, modifier = Modifier.testTag("operator_return_customer_button")) {
        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = null, tint = TextSecondary, modifier = Modifier.size(16.dp))
        Spacer(modifier = Modifier.width(6.dp))
        Text("Return to Customer Application", color = TextSecondary, fontSize = 13.sp)
      }
    }
  }

  if (showGatewayDialog) {
    BackendGatewaySettingsDialog(
      activeEnv = activeEnv,
      onDismiss = { showGatewayDialog = false },
      onGatewayUpdated = {
        errorMessage = null
        Toast.makeText(context, "Gateway updated for ${activeEnv.shortBadge}", Toast.LENGTH_SHORT).show()
      }
    )
  }
}
