package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccountCircle
import androidx.compose.material.icons.rounded.Email
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.MenuBook
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Phone
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import com.example.R
import com.example.data.firebase.attemptAutoSignIn
import com.example.data.firebase.onGoogleSignInClicked
import com.example.data.firebase.sendPasswordResetEmail
import com.example.data.firebase.signInWithEmail
import com.example.data.firebase.signUpWithEmail
import com.example.data.firebase.startPhoneOtpVerification
import com.example.data.firebase.verifyPhoneOtpCode
import com.example.ui.theme.LocalPyqColors
import com.google.firebase.auth.PhoneAuthProvider

@Composable
fun SplashAndAuthScreen(
    onAuthSuccess: () -> Unit,
    onContinueAsGuest: () -> Unit = {}
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }
    val pyqColors = LocalPyqColors.current

    // Silent startup auto sign-in check for returning users
    LaunchedEffect(Unit) {
        attemptAutoSignIn(
            context = context,
            credentialManager = credentialManager,
            onAuthSuccess = onAuthSuccess,
            onUnauthenticated = { /* Stay on sign-in screen */ },
            scope = scope
        )
    }

    // Auth method tabs: 0 = Email & Password, 1 = Phone OTP
    var authTab by rememberSaveable { mutableIntStateOf(0) }
    var isCreateAccount by rememberSaveable { mutableStateOf(false) }

    // Email form state
    var fullName by rememberSaveable { mutableStateOf("") }
    var email by rememberSaveable { mutableStateOf("") }
    var password by rememberSaveable { mutableStateOf("") }
    var passwordVisible by remember { mutableStateOf(false) }

    // Phone OTP state
    var phoneName by rememberSaveable { mutableStateOf("") }
    var countryCode by rememberSaveable { mutableStateOf("+91") }
    var phoneNumber by rememberSaveable { mutableStateOf("") }
    var otpCode by rememberSaveable { mutableStateOf("") }
    var verificationId by rememberSaveable { mutableStateOf<String?>(null) }
    var resendToken by remember { mutableStateOf<PhoneAuthProvider.ForceResendingToken?>(null) }

    // Busy / feedback state
    var isBusy by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var infoMessage by remember { mutableStateOf<String?>(null) }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .windowInsetsPadding(WindowInsets.safeDrawing),
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 460.dp)
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            // PYQora Brand Logo
            Image(
                painter = painterResource(id = R.drawable.pyqora_logo),
                contentDescription = "PYQora Logo",
                contentScale = ContentScale.Fit,
                modifier = Modifier
                    .size(64.dp)
                    .clip(RoundedCornerShape(16.dp))
            )

            Spacer(Modifier.height(14.dp))

            Text(
                text = "PYQora",
                style = MaterialTheme.typography.displaySmall,
                color = MaterialTheme.colorScheme.onBackground,
                textAlign = TextAlign.Center
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = "Verified Previous Year Questions & Study Archive",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )

            Spacer(Modifier.height(24.dp))

            // Primary Auth Card (flat 1.dp hairline border)
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
            ) {
                Column(
                    modifier = Modifier.padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    // Segmented Switcher: Email | Phone OTP
                    Surface(
                        color = pyqColors.subtleSurface,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(4.dp),
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            AuthSegmentButton(
                                label = "Email",
                                selected = authTab == 0,
                                enabled = !isBusy,
                                onClick = {
                                    authTab = 0
                                    errorMessage = null
                                    infoMessage = null
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("auth_tab_email")
                            )
                            AuthSegmentButton(
                                label = "Phone OTP",
                                selected = authTab == 1,
                                enabled = !isBusy,
                                onClick = {
                                    authTab = 1
                                    errorMessage = null
                                    infoMessage = null
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("auth_tab_phone")
                            )
                        }
                    }

                    // Inline Error / Info Notices
                    if (!errorMessage.isNullOrBlank()) {
                        Surface(
                            color = pyqColors.coralContainer,
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(1.dp, pyqColors.coralAccent.copy(alpha = 0.35f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = errorMessage!!,
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.Medium,
                                color = pyqColors.onCoralContainer,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
                            )
                        }
                    }

                    if (!infoMessage.isNullOrBlank()) {
                        Surface(
                            color = pyqColors.emeraldContainer,
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(1.dp, pyqColors.emeraldAccent.copy(alpha = 0.35f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = infoMessage!!,
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.Medium,
                                color = pyqColors.onEmeraldContainer,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
                            )
                        }
                    }

                    if (authTab == 0) {
                        // EMAIL & PASSWORD FLOW (Sign In / Create Account / Forgot Password)
                        if (isCreateAccount) {
                            OutlinedTextField(
                                value = fullName,
                                onValueChange = { fullName = it },
                                label = { Text("Full Name") },
                                leadingIcon = {
                                    Icon(Icons.Rounded.Person, contentDescription = null, modifier = Modifier.size(18.dp))
                                },
                                singleLine = true,
                                enabled = !isBusy,
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("full_name_input")
                            )
                        }

                        OutlinedTextField(
                            value = email,
                            onValueChange = { email = it },
                            label = { Text("Email address") },
                            leadingIcon = {
                                Icon(Icons.Rounded.Email, contentDescription = null, modifier = Modifier.size(18.dp))
                            },
                            singleLine = true,
                            enabled = !isBusy,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("email_input")
                        )

                        OutlinedTextField(
                            value = password,
                            onValueChange = { password = it },
                            label = { Text("Password") },
                            leadingIcon = {
                                Icon(Icons.Rounded.Lock, contentDescription = null, modifier = Modifier.size(18.dp))
                            },
                            trailingIcon = {
                                IconButton(onClick = { passwordVisible = !passwordVisible }) {
                                    Icon(
                                        imageVector = if (passwordVisible) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                                        contentDescription = if (passwordVisible) "Hide password" else "Show password"
                                    )
                                }
                            },
                            singleLine = true,
                            enabled = !isBusy,
                            visualTransformation = if (passwordVisible) VisualTransformation.None else PasswordVisualTransformation(),
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("password_input")
                        )

                        if (!isCreateAccount) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.End
                            ) {
                                TextButton(
                                    onClick = {
                                        errorMessage = null
                                        infoMessage = null
                                        isBusy = true
                                        sendPasswordResetEmail(
                                            email = email,
                                            onSuccess = { msg ->
                                                isBusy = false
                                                infoMessage = msg
                                            },
                                            onError = { msg ->
                                                isBusy = false
                                                errorMessage = msg
                                            },
                                            scope = scope
                                        )
                                    },
                                    enabled = !isBusy,
                                    modifier = Modifier.testTag("forgot_password_button")
                                ) {
                                    Text(
                                        text = "Forgot password?",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }
                            }
                        }

                        Button(
                            onClick = {
                                errorMessage = null
                                infoMessage = null
                                isBusy = true
                                if (isCreateAccount) {
                                    signUpWithEmail(
                                        fullName = fullName,
                                        email = email,
                                        password = password,
                                        onAuthSuccess = {
                                            isBusy = false
                                            onAuthSuccess()
                                        },
                                        onAuthError = { msg ->
                                            isBusy = false
                                            errorMessage = msg
                                        },
                                        scope = scope
                                    )
                                } else {
                                    signInWithEmail(
                                        email = email,
                                        password = password,
                                        onAuthSuccess = {
                                            isBusy = false
                                            onAuthSuccess()
                                        },
                                        onAuthError = { msg ->
                                            isBusy = false
                                            errorMessage = msg
                                        },
                                        scope = scope
                                    )
                                }
                            },
                            enabled = !isBusy,
                            shape = RoundedCornerShape(10.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = MaterialTheme.colorScheme.primary,
                                contentColor = MaterialTheme.colorScheme.onPrimary
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("email_submit_button")
                        ) {
                            if (isBusy) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(20.dp),
                                    color = MaterialTheme.colorScheme.onPrimary,
                                    strokeWidth = 2.dp
                                )
                                Spacer(Modifier.width(10.dp))
                                Text(if (isCreateAccount) "Creating account..." else "Signing in...")
                            } else {
                                Text(
                                    text = if (isCreateAccount) "Create Account" else "Sign In",
                                    style = MaterialTheme.typography.labelLarge
                                )
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = if (isCreateAccount) "Already have an account?" else "New to PYQora?",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            TextButton(
                                onClick = {
                                    isCreateAccount = !isCreateAccount
                                    errorMessage = null
                                    infoMessage = null
                                },
                                enabled = !isBusy,
                                modifier = Modifier.testTag("toggle_email_mode_button")
                            ) {
                                Text(
                                    text = if (isCreateAccount) "Sign In" else "Create Account",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                    } else {
                        // PHONE OTP FLOW
                        OutlinedTextField(
                            value = phoneName,
                            onValueChange = { phoneName = it },
                            label = { Text("Full Name (optional for returning users)") },
                            leadingIcon = {
                                Icon(Icons.Rounded.Person, contentDescription = null, modifier = Modifier.size(18.dp))
                            },
                            singleLine = true,
                            enabled = !isBusy && verificationId == null,
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("phone_name_input")
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedTextField(
                                value = countryCode,
                                onValueChange = { input ->
                                    val filtered = input.filter { it.isDigit() || it == '+' }.take(5)
                                    countryCode = if (filtered.startsWith("+")) filtered else "+$filtered"
                                },
                                label = { Text("Code") },
                                singleLine = true,
                                enabled = !isBusy && verificationId == null,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.width(88.dp)
                            )
                            OutlinedTextField(
                                value = phoneNumber,
                                onValueChange = { phoneNumber = it.filter { ch -> ch.isDigit() }.take(12) },
                                label = { Text("Mobile Number") },
                                leadingIcon = {
                                    Icon(Icons.Rounded.Phone, contentDescription = null, modifier = Modifier.size(18.dp))
                                },
                                singleLine = true,
                                enabled = !isBusy && verificationId == null,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("phone_input")
                            )
                        }

                        if (verificationId == null) {
                            Button(
                                onClick = {
                                    errorMessage = null
                                    infoMessage = null
                                    isBusy = true
                                    val fullPhone = "${countryCode.trim()}${phoneNumber.trim()}"
                                    startPhoneOtpVerification(
                                        context = context,
                                        phoneNumber = fullPhone,
                                        optionalFullName = phoneName,
                                        onCodeSent = { verId, token ->
                                            isBusy = false
                                            verificationId = verId
                                            resendToken = token
                                            infoMessage = "6-digit OTP sent to $fullPhone."
                                        },
                                        onAutoVerified = {
                                            isBusy = false
                                            onAuthSuccess()
                                        },
                                        onError = { msg ->
                                            isBusy = false
                                            errorMessage = msg
                                        },
                                        scope = scope
                                    )
                                },
                                enabled = !isBusy && phoneNumber.length >= 8,
                                shape = RoundedCornerShape(10.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = MaterialTheme.colorScheme.primary,
                                    contentColor = MaterialTheme.colorScheme.onPrimary
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(48.dp)
                                    .testTag("send_otp_button")
                            ) {
                                if (isBusy) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(20.dp),
                                        color = MaterialTheme.colorScheme.onPrimary,
                                        strokeWidth = 2.dp
                                    )
                                    Spacer(Modifier.width(10.dp))
                                    Text("Sending OTP...")
                                } else {
                                    Text("Send OTP", style = MaterialTheme.typography.labelLarge)
                                }
                            }
                        } else {
                            OutlinedTextField(
                                value = otpCode,
                                onValueChange = { otpCode = it.filter { ch -> ch.isDigit() }.take(6) },
                                label = { Text("Enter 6-digit OTP") },
                                singleLine = true,
                                enabled = !isBusy,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("otp_input")
                            )

                            Button(
                                onClick = {
                                    errorMessage = null
                                    infoMessage = null
                                    isBusy = true
                                    verifyPhoneOtpCode(
                                        verificationId = verificationId!!,
                                        smsCode = otpCode,
                                        optionalFullName = phoneName,
                                        onAuthSuccess = {
                                            isBusy = false
                                            onAuthSuccess()
                                        },
                                        onAuthError = { msg ->
                                            isBusy = false
                                            errorMessage = msg
                                        },
                                        scope = scope
                                    )
                                },
                                enabled = !isBusy && otpCode.length == 6,
                                shape = RoundedCornerShape(10.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = MaterialTheme.colorScheme.primary,
                                    contentColor = MaterialTheme.colorScheme.onPrimary
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(48.dp)
                                    .testTag("verify_otp_button")
                            ) {
                                if (isBusy) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(20.dp),
                                        color = MaterialTheme.colorScheme.onPrimary,
                                        strokeWidth = 2.dp
                                    )
                                    Spacer(Modifier.width(10.dp))
                                    Text("Verifying...")
                                } else {
                                    Text("Verify & Sign In", style = MaterialTheme.typography.labelLarge)
                                }
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                TextButton(
                                    onClick = {
                                        verificationId = null
                                        otpCode = ""
                                        errorMessage = null
                                        infoMessage = null
                                    },
                                    enabled = !isBusy
                                ) {
                                    Text("Change number", style = MaterialTheme.typography.labelMedium)
                                }
                                TextButton(
                                    onClick = {
                                        errorMessage = null
                                        infoMessage = null
                                        isBusy = true
                                        val fullPhone = "${countryCode.trim()}${phoneNumber.trim()}"
                                        startPhoneOtpVerification(
                                            context = context,
                                            phoneNumber = fullPhone,
                                            optionalFullName = phoneName,
                                            resendToken = resendToken,
                                            onCodeSent = { verId, token ->
                                                isBusy = false
                                                verificationId = verId
                                                resendToken = token
                                                infoMessage = "New OTP sent to $fullPhone."
                                            },
                                            onAutoVerified = {
                                                isBusy = false
                                                onAuthSuccess()
                                            },
                                            onError = { msg ->
                                                isBusy = false
                                                errorMessage = msg
                                            },
                                            scope = scope
                                        )
                                    },
                                    enabled = !isBusy
                                ) {
                                    Text("Resend OTP", style = MaterialTheme.typography.labelMedium)
                                }
                            }
                        }
                    }

                    // Hairline Divider
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        HorizontalDivider(
                            modifier = Modifier.weight(1f),
                            color = MaterialTheme.colorScheme.outlineVariant
                        )
                        Text(
                            text = "or",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        HorizontalDivider(
                            modifier = Modifier.weight(1f),
                            color = MaterialTheme.colorScheme.outlineVariant
                        )
                    }

                    // Google Sign-In
                    OutlinedButton(
                        onClick = {
                            errorMessage = null
                            infoMessage = null
                            isBusy = true
                            onGoogleSignInClicked(
                                context = context,
                                credentialManager = credentialManager,
                                onAuthSuccess = {
                                    isBusy = false
                                    onAuthSuccess()
                                },
                                onAuthError = { msg ->
                                    isBusy = false
                                    errorMessage = msg
                                },
                                scope = scope,
                                onAuthCancelled = {
                                    isBusy = false
                                }
                            )
                        },
                        enabled = !isBusy,
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("google_sign_in_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.AccountCircle,
                            contentDescription = "Google Sign-In",
                            tint = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(Modifier.width(10.dp))
                        Text(
                            text = "Continue with Google",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }

                    // Guest Mode
                    OutlinedButton(
                        onClick = onContinueAsGuest,
                        enabled = !isBusy,
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("continue_as_guest_button")
                    ) {
                        Text(
                            text = "Continue as Guest",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }

            Spacer(Modifier.height(16.dp))

            Text(
                text = "Your exam focus, solved history, bookmarks, and notes sync across Android and Web.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(horizontal = 8.dp)
            )
        }
    }
}

@Composable
private fun AuthSegmentButton(
    label: String,
    selected: Boolean,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        color = if (selected) MaterialTheme.colorScheme.surface else androidx.compose.ui.graphics.Color.Transparent,
        shape = RoundedCornerShape(8.dp),
        border = if (selected) BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant) else null,
        modifier = modifier
            .height(40.dp)
            .clip(RoundedCornerShape(8.dp))
            .clickable(enabled = enabled, onClick = onClick)
    ) {
        Box(contentAlignment = Alignment.Center) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                color = if (selected) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}
