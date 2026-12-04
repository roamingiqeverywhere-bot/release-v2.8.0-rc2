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
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.RoamingRepository
import com.example.ui.theme.*
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RegisterScreen(
  onRegisterSuccess: () -> Unit,
  onNavigateToLogin: () -> Unit
) {
  var fullName by remember { mutableStateOf("") }
  var email by remember { mutableStateOf("") }
  var mobile by remember { mutableStateOf("") }
  var password by remember { mutableStateOf("") }
  var confirmPassword by remember { mutableStateOf("") }
  var passwordVisible by remember { mutableStateOf(false) }
  var termsAccepted by remember { mutableStateOf(false) }
  var isLoading by remember { mutableStateOf(false) }
  var errorMessage by remember { mutableStateOf<String?>(null) }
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
      // Unified Scenic Auth Top Header
      Box(
        modifier = Modifier
          .fillMaxWidth()
          .height(176.dp)
      ) {
        Image(
          painter = painterResource(id = R.drawable.img_login_hiker_banner),
          contentDescription = "Join RoamingIQ",
          contentScale = ContentScale.Crop,
          modifier = Modifier.fillMaxSize()
        )
        Box(
          modifier = Modifier
            .fillMaxSize()
            .background(
              Brush.verticalGradient(
                colors = listOf(
                  RoamingNavy.copy(alpha = 0.78f),
                  RoamingNavy.copy(alpha = 0.45f),
                  RoamingNavy.copy(alpha = 0.92f)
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
            onClick = onNavigateToLogin,
            modifier = Modifier.size(48.dp).testTag("register_back_button")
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
              "Start planning smarter journeys across India",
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
            modifier = Modifier.padding(horizontal = 22.dp, vertical = 22.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
          ) {
            Text(
              "Create Account",
              style = MaterialTheme.typography.headlineLarge,
              color = RoamingInkDark
            )

            val err = errorMessage
            if (err != null) {
              Surface(
                shape = RoundedCornerShape(12.dp),
                color = Color(0xFFFEE2E2),
                border = BorderStroke(1.dp, Color(0xFFFCA5A5)),
                modifier = Modifier.fillMaxWidth()
              ) {
                Text(
                  err,
                  color = Color(0xFFB91C1C),
                  style = MaterialTheme.typography.bodySmall,
                  modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                )
              }
            }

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
              value = fullName,
              onValueChange = { fullName = it; errorMessage = null },
              label = { Text("Full Name") },
              leadingIcon = { Icon(Icons.Default.Person, contentDescription = null, tint = RoamingOrange) },
              shape = RoundedCornerShape(14.dp),
              colors = creamFieldColors,
              modifier = Modifier.fillMaxWidth().testTag("register_name_input"),
              singleLine = true
            )

            OutlinedTextField(
              value = email,
              onValueChange = { email = it; errorMessage = null },
              label = { Text("Email Address") },
              leadingIcon = { Icon(Icons.Default.Email, contentDescription = null, tint = RoamingTeal) },
              shape = RoundedCornerShape(14.dp),
              colors = creamFieldColors,
              modifier = Modifier.fillMaxWidth().testTag("register_email_input"),
              singleLine = true
            )

            OutlinedTextField(
              value = mobile,
              onValueChange = { mobile = it; errorMessage = null },
              label = { Text("Mobile Number") },
              leadingIcon = { Icon(Icons.Default.Phone, contentDescription = null, tint = RoamingTeal) },
              shape = RoundedCornerShape(14.dp),
              colors = creamFieldColors,
              modifier = Modifier.fillMaxWidth().testTag("register_mobile_input"),
              singleLine = true
            )

            OutlinedTextField(
              value = password,
              onValueChange = { password = it; errorMessage = null },
              label = { Text("Password") },
              leadingIcon = { Icon(Icons.Default.Lock, contentDescription = null, tint = RoamingTeal) },
              trailingIcon = {
                IconButton(
                  onClick = { passwordVisible = !passwordVisible },
                  modifier = Modifier.size(48.dp)
                ) {
                  Icon(
                    if (passwordVisible) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                    contentDescription = "Toggle password visibility",
                    tint = Color(0xFF475569)
                  )
                }
              },
              visualTransformation = if (passwordVisible) VisualTransformation.None else PasswordVisualTransformation(),
              shape = RoundedCornerShape(14.dp),
              colors = creamFieldColors,
              modifier = Modifier.fillMaxWidth().testTag("register_password_input"),
              singleLine = true
            )

            OutlinedTextField(
              value = confirmPassword,
              onValueChange = { confirmPassword = it; errorMessage = null },
              label = { Text("Confirm Password") },
              leadingIcon = { Icon(Icons.Default.LockReset, contentDescription = null, tint = RoamingTeal) },
              visualTransformation = if (passwordVisible) VisualTransformation.None else PasswordVisualTransformation(),
              shape = RoundedCornerShape(14.dp),
              colors = creamFieldColors,
              modifier = Modifier.fillMaxWidth().testTag("register_confirm_password_input"),
              singleLine = true
            )

            Row(
              verticalAlignment = Alignment.CenterVertically,
              modifier = Modifier.fillMaxWidth()
            ) {
              Checkbox(
                checked = termsAccepted,
                onCheckedChange = { termsAccepted = it; errorMessage = null },
                modifier = Modifier.testTag("terms_checkbox"),
                colors = CheckboxDefaults.colors(checkedColor = RoamingOrange, checkmarkColor = Color.White)
              )
              Text(
                "I agree to the Terms & Privacy Policy",
                style = MaterialTheme.typography.bodySmall,
                color = Color(0xFF334155)
              )
            }

            Button(
              onClick = {
                if (fullName.isBlank() || email.isBlank() || password.isBlank()) {
                  errorMessage = "Please fill in all required fields."
                } else if (confirmPassword.isNotBlank() && confirmPassword != password) {
                  errorMessage = "Passwords do not match."
                } else if (!termsAccepted) {
                  errorMessage = "Please accept the Terms & Privacy Policy."
                } else {
                  isLoading = true
                  errorMessage = null
                  coroutineScope.launch {
                    val (success, msg) = RoamingRepository.registerCustomerBackend(email, password, fullName, mobile)
                    isLoading = false
                    if (success) {
                      Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                      onRegisterSuccess()
                    } else {
                      errorMessage = msg
                    }
                  }
                }
              },
              enabled = !isLoading,
              modifier = Modifier
                .fillMaxWidth()
                .height(52.dp)
                .testTag("register_submit_button"),
              colors = ButtonDefaults.buttonColors(containerColor = RoamingOrange),
              shape = RoundedCornerShape(14.dp)
            ) {
              if (isLoading) {
                CircularProgressIndicator(modifier = Modifier.size(22.dp), color = Color.White, strokeWidth = 2.dp)
              } else {
                Text(
                  "Create Account",
                  style = MaterialTheme.typography.labelLarge.copy(fontSize = 15.sp),
                  fontWeight = FontWeight.Bold,
                  color = Color.White
                )
              }
            }

            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.Center,
              verticalAlignment = Alignment.CenterVertically
            ) {
              Text("Already have an account?", style = MaterialTheme.typography.bodyMedium, color = Color(0xFF475569))
              TextButton(
                onClick = onNavigateToLogin,
                modifier = Modifier.defaultMinSize(minHeight = 48.dp).testTag("login_link")
              ) {
                Text("Sign In", style = MaterialTheme.typography.labelLarge, color = RoamingTeal)
              }
            }
          }
        }
        Spacer(modifier = Modifier.height(24.dp))
      }
    }
  }
}
