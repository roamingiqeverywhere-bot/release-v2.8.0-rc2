package com.example.ui.screens

import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.BackendPasswordResetResponse
import com.example.data.RoamingRepository
import com.example.ui.theme.*
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ForgotPasswordScreen(onBackToLogin: () -> Unit) {
  var email by remember { mutableStateOf("") }
  var phone by remember { mutableStateOf("") }
  var resetResponse by remember { mutableStateOf<BackendPasswordResetResponse?>(null) }
  var errorMessage by remember { mutableStateOf<String?>(null) }
  var isLoading by remember { mutableStateOf(false) }

  var showTokenSection by remember { mutableStateOf(false) }
  var resetToken by remember { mutableStateOf("") }
  var newPassword by remember { mutableStateOf("") }
  var confirmPassword by remember { mutableStateOf("") }
  var isConfirming by remember { mutableStateOf(false) }
  var confirmMessage by remember { mutableStateOf<String?>(null) }
  var confirmError by remember { mutableStateOf<String?>(null) }

  val context = LocalContext.current
  val coroutineScope = rememberCoroutineScope()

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
      Box(
        modifier = Modifier
          .fillMaxWidth()
          .height(176.dp)
      ) {
        Image(
          painter = painterResource(id = R.drawable.img_splash_heritage),
          contentDescription = "Password Recovery",
          contentScale = ContentScale.Crop,
          modifier = Modifier.fillMaxSize()
        )
        Box(
          modifier = Modifier
            .fillMaxSize()
            .background(
              Brush.verticalGradient(
                colors = listOf(
                  RoamingNavy.copy(alpha = 0.80f),
                  RoamingNavy.copy(alpha = 0.50f),
                  RoamingNavy.copy(alpha = 0.94f)
                )
              )
            )
        )
        Column(
          modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .padding(horizontal = 16.dp, vertical = 8.dp),
          verticalArrangement = Arrangement.SpaceBetween
        ) {
          IconButton(
            onClick = onBackToLogin,
            modifier = Modifier.size(48.dp)
          ) {
            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back to Login", tint = Color.White)
          }
          Column(
            modifier = Modifier.fillMaxWidth().padding(bottom = 18.dp),
            horizontalAlignment = Alignment.CenterHorizontally
          ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
              Text("Roaming", style = MaterialTheme.typography.headlineLarge, color = Color.White)
              Text("IQ", style = MaterialTheme.typography.headlineLarge, color = RoamingOrange)
            }
            Text(
              "Account Recovery & Password Reset",
              style = MaterialTheme.typography.bodySmall,
              color = RoamingCream.copy(alpha = 0.85f)
            )
          }
        }
      }

      Column(
        modifier = Modifier
          .fillMaxWidth()
          .widthIn(max = 560.dp)
          .offset(y = (-18).dp)
          .padding(horizontal = 18.dp)
      ) {
        Card(
          shape = RoundedCornerShape(28.dp),
          colors = CardDefaults.cardColors(containerColor = RoamingCream),
          border = BorderStroke(1.dp, RoamingCreamBorder),
          elevation = CardDefaults.cardElevation(defaultElevation = 10.dp),
          modifier = Modifier.fillMaxWidth()
        ) {
          Column(
            modifier = Modifier.padding(22.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
          ) {
            Text("Reset Password", style = MaterialTheme.typography.headlineLarge, color = RoamingInkDark)
            Text(
              "Enter the email address and mobile number registered to your account. We will send a one-time reset token to your email.",
              style = MaterialTheme.typography.bodyMedium,
              color = Color(0xFF475569)
            )

            val creamFieldColors = OutlinedTextFieldDefaults.colors(
              focusedContainerColor = Color.White,
              unfocusedContainerColor = Color.White.copy(alpha = 0.72f),
              focusedBorderColor = RoamingOrange,
              unfocusedBorderColor = RoamingCreamBorder,
              focusedTextColor = RoamingInkDark,
              unfocusedTextColor = RoamingInkDark,
              focusedLabelColor = RoamingOrange,
              unfocusedLabelColor = Color(0xFF475569)
            )

            OutlinedTextField(
              value = email,
              onValueChange = { email = it; errorMessage = null },
              label = { Text("Email Address") },
              leadingIcon = { Icon(Icons.Default.Email, contentDescription = null, tint = RoamingTeal) },
              shape = RoundedCornerShape(14.dp),
              colors = creamFieldColors,
              modifier = Modifier.fillMaxWidth().testTag("forgot_email_input"),
              singleLine = true
            )

            OutlinedTextField(
              value = phone,
              onValueChange = { phone = it; errorMessage = null },
              label = { Text("Registered Mobile Number") },
              leadingIcon = { Icon(Icons.Default.Phone, contentDescription = null, tint = RoamingTeal) },
              shape = RoundedCornerShape(14.dp),
              colors = creamFieldColors,
              modifier = Modifier.fillMaxWidth().testTag("forgot_phone_input"),
              singleLine = true
            )

            if (errorMessage != null) {
              Surface(
                shape = RoundedCornerShape(10.dp),
                color = Color(0xFFFEE2E2),
                border = BorderStroke(1.dp, Color(0xFFFCA5A5)),
                modifier = Modifier.fillMaxWidth().testTag("forgot_error_banner")
              ) {
                Text(
                  errorMessage ?: "",
                  color = Color(0xFFB91C1C),
                  fontSize = 12.sp,
                  modifier = Modifier.padding(10.dp)
                )
              }
            }

            resetResponse?.let { resp ->
              val dispatched = resp.email_dispatched
              val bannerText = resp.delivery_notice.ifBlank { resp.message }.ifBlank {
                if (dispatched) "Password reset email dispatched." else "SMTP delivery unavailable."
              }
              if (dispatched && resp.smtp_configured) {
                Surface(
                  shape = RoundedCornerShape(10.dp),
                  color = Color(0xFFDCFCE7),
                  border = BorderStroke(1.dp, Color(0xFF86EFAC)),
                  modifier = Modifier.fillMaxWidth().testTag("forgot_email_dispatched_banner")
                ) {
                  Text(bannerText, color = Color(0xFF166534), fontSize = 12.sp, modifier = Modifier.padding(10.dp))
                }
              } else {
                Surface(
                  shape = RoundedCornerShape(10.dp),
                  color = RoamingOrange.copy(alpha = 0.14f),
                  border = BorderStroke(1.dp, RoamingOrange),
                  modifier = Modifier.fillMaxWidth().testTag("forgot_smtp_warning_banner")
                ) {
                  Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                      if (!resp.smtp_configured) "Email Dispatch Not Configured (${resp.delivery_status.ifBlank { "SMTP_NOT_CONFIGURED" }})"
                      else "Email Delivery Delayed (${resp.delivery_status.ifBlank { "DELIVERY_FAILED" }})",
                      color = Color(0xFF9A3412),
                      fontWeight = FontWeight.Bold,
                      fontSize = 12.sp
                    )
                    Text(bannerText, color = RoamingInkDark, fontSize = 11.5.sp)
                  }
                }
              }
            }

            Button(
              onClick = {
                val trimmed = email.trim()
                if (trimmed.isBlank() || phone.trim().isBlank()) {
                  Toast.makeText(context, "Please enter your registered email and mobile number", Toast.LENGTH_SHORT).show()
                  return@Button
                }
                if (!isLoading) {
                  isLoading = true
                  errorMessage = null
                  resetResponse = null
                  coroutineScope.launch {
                    val res = RoamingRepository.requestPasswordResetDetailed(trimmed, phone.trim())
                    isLoading = false
                    res.onSuccess { resp ->
                      resetResponse = resp
                      val notice = resp.delivery_notice.ifBlank { resp.message }
                      Toast.makeText(context, notice, Toast.LENGTH_SHORT).show()
                    }.onFailure { err ->
                      errorMessage = err.message ?: "Failed to request password reset."
                      Toast.makeText(context, errorMessage, Toast.LENGTH_LONG).show()
                    }
                  }
                }
              },
              enabled = !isLoading,
              modifier = Modifier
                .fillMaxWidth()
                .height(50.dp)
                .testTag("forgot_submit_button"),
              colors = ButtonDefaults.buttonColors(containerColor = RoamingOrange),
              shape = RoundedCornerShape(14.dp)
            ) {
              if (isLoading) {
                CircularProgressIndicator(modifier = Modifier.size(18.dp), color = Color.White, strokeWidth = 2.dp)
              } else {
                Text("Send Instructions", fontWeight = FontWeight.Bold, fontSize = 15.sp, color = Color.White)
              }
            }

            HorizontalDivider(color = RoamingCreamBorder)

            OutlinedButton(
              onClick = { showTokenSection = !showTokenSection },
              border = BorderStroke(1.dp, RoamingTeal.copy(alpha = 0.7f)),
              shape = RoundedCornerShape(12.dp),
              modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("forgot_toggle_token_section")
            ) {
              Icon(Icons.Default.VpnKey, contentDescription = null, tint = RoamingTeal, modifier = Modifier.size(16.dp))
              Spacer(modifier = Modifier.width(8.dp))
              Text(
                if (showTokenSection) "Hide Reset Token Form" else "Have a Reset Token?",
                color = RoamingTeal,
                fontWeight = FontWeight.SemiBold
              )
            }

            if (showTokenSection) {
              OutlinedTextField(
                value = resetToken,
                onValueChange = { resetToken = it; confirmError = null },
                label = { Text("Reset Token") },
                leadingIcon = { Icon(Icons.Default.ConfirmationNumber, contentDescription = null, tint = RoamingTeal) },
                shape = RoundedCornerShape(14.dp),
                colors = creamFieldColors,
                modifier = Modifier.fillMaxWidth().testTag("forgot_reset_token_input"),
                singleLine = true
              )

              OutlinedTextField(
                value = newPassword,
                onValueChange = { newPassword = it; confirmError = null },
                label = { Text("New Password (min 8 chars)") },
                leadingIcon = { Icon(Icons.Default.Lock, contentDescription = null, tint = RoamingTeal) },
                visualTransformation = PasswordVisualTransformation(),
                shape = RoundedCornerShape(14.dp),
                colors = creamFieldColors,
                modifier = Modifier.fillMaxWidth().testTag("forgot_new_password_input"),
                singleLine = true
              )

              OutlinedTextField(
                value = confirmPassword,
                onValueChange = { confirmPassword = it; confirmError = null },
                label = { Text("Confirm New Password") },
                leadingIcon = { Icon(Icons.Default.LockReset, contentDescription = null, tint = RoamingTeal) },
                visualTransformation = PasswordVisualTransformation(),
                shape = RoundedCornerShape(14.dp),
                colors = creamFieldColors,
                modifier = Modifier.fillMaxWidth().testTag("forgot_confirm_password_input"),
                singleLine = true
              )

              if (confirmError != null) {
                Surface(
                  shape = RoundedCornerShape(10.dp),
                  color = Color(0xFFFEE2E2),
                  border = BorderStroke(1.dp, Color(0xFFFCA5A5)),
                  modifier = Modifier.fillMaxWidth().testTag("forgot_confirm_error_banner")
                ) {
                  Text(confirmError ?: "", color = Color(0xFFB91C1C), fontSize = 12.sp, modifier = Modifier.padding(10.dp))
                }
              }

              if (confirmMessage != null) {
                Surface(
                  shape = RoundedCornerShape(10.dp),
                  color = Color(0xFFDCFCE7),
                  border = BorderStroke(1.dp, Color(0xFF86EFAC)),
                  modifier = Modifier.fillMaxWidth().testTag("forgot_confirm_success_banner")
                ) {
                  Text(confirmMessage ?: "", color = Color(0xFF166534), fontSize = 12.sp, modifier = Modifier.padding(10.dp))
                }
              }

              Button(
                onClick = {
                  val tok = resetToken.trim()
                  if (tok.isBlank()) {
                    confirmError = "Please enter the reset token."
                    return@Button
                  }
                  if (newPassword.length < 8) {
                    confirmError = "New password must be at least 8 characters."
                    return@Button
                  }
                  if (newPassword != confirmPassword) {
                    confirmError = "Passwords do not match."
                    return@Button
                  }
                  if (!isConfirming) {
                    isConfirming = true
                    confirmError = null
                    confirmMessage = null
                    coroutineScope.launch {
                      val res = RoamingRepository.confirmPasswordResetBackend(tok, newPassword)
                      isConfirming = false
                      res.onSuccess { okMsg ->
                        confirmMessage = okMsg
                        resetToken = ""
                        newPassword = ""
                        confirmPassword = ""
                        Toast.makeText(context, okMsg, Toast.LENGTH_LONG).show()
                      }.onFailure { err ->
                        confirmError = err.message ?: "Unable to update password."
                      }
                    }
                  }
                },
                enabled = !isConfirming,
                colors = ButtonDefaults.buttonColors(containerColor = RoamingTeal),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth().height(50.dp).testTag("forgot_confirm_submit_button")
              ) {
                if (isConfirming) {
                  CircularProgressIndicator(modifier = Modifier.size(18.dp), color = Color.White, strokeWidth = 2.dp)
                } else {
                  Text("Update Password", color = Color.White, fontWeight = FontWeight.Bold)
                }
              }
            }

            TextButton(
              onClick = onBackToLogin,
              modifier = Modifier
                .align(Alignment.CenterHorizontally)
                .defaultMinSize(minHeight = 48.dp)
                .testTag("forgot_back_to_login")
            ) {
              Text("Back to Sign In", color = RoamingTeal, fontWeight = FontWeight.Bold)
            }
          }
        }
        Spacer(modifier = Modifier.height(24.dp))
      }
    }
  }
}
