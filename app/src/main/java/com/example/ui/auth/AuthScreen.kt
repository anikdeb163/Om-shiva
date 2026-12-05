package com.example.ui.auth

import android.app.Activity
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.PhoneAndroid
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.ScrollableTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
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
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import com.example.R
import com.example.localization.AppLang
import com.example.localization.LocalAppStrings
import com.example.ui.theme.CardWhite
import com.example.ui.theme.LotusGlassWhite
import com.example.ui.theme.RoyalBlueAccent
import com.example.ui.theme.SacredGold
import com.example.ui.theme.SacredGoldLight
import com.example.ui.theme.SaffronPrimary
import com.example.ui.theme.SuccessGreen
import com.example.ui.theme.SuccessGreenBg
import com.example.ui.theme.TempleNightIndigo
import com.example.ui.theme.TextSecondary
import com.google.firebase.Firebase
import com.google.firebase.auth.PhoneAuthProvider
import com.google.firebase.auth.auth
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await

@Composable
fun AuthScreen(
    selectedLanguage: AppLang,
    onLanguageChange: (AppLang) -> Unit,
    onAuthSuccess: () -> Unit
) {
    val strings = LocalAppStrings.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember { CredentialManager.create(context) }

    var selectedTab by remember { mutableIntStateOf(0) }
    var isLoading by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var infoMessage by remember { mutableStateOf<String?>(null) }

    // Email/Password state
    var isSignUpMode by remember { mutableStateOf(false) }
    var email by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var confirmPassword by remember { mutableStateOf("") }
    var showPassword by remember { mutableStateOf(false) }
    var showForgotDialog by remember { mutableStateOf(false) }

    // Phone OTP state
    var phoneInput by remember { mutableStateOf("") }
    var otpCode by remember { mutableStateOf("") }
    var verificationId by remember { mutableStateOf<String?>(null) }
    var resendToken by remember { mutableStateOf<PhoneAuthProvider.ForceResendingToken?>(null) }
    var resendSecondsLeft by remember { mutableIntStateOf(0) }

    LaunchedEffect(Unit) {
        CredentialAuthHelper.attemptAutoSignIn(
            context = context,
            credentialManager = credentialManager,
            onAuthSuccess = onAuthSuccess,
            onUnauthenticated = {},
            scope = scope
        )
    }

    LaunchedEffect(resendSecondsLeft) {
        if (resendSecondsLeft > 0) {
            delay(1000L)
            resendSecondsLeft -= 1
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        Image(
            painter = painterResource(id = R.drawable.img_temple_auth_bg),
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize()
        )
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        listOf(
                            TempleNightIndigo.copy(alpha = 0.52f),
                            Color(0xFF23140A).copy(alpha = 0.50f),
                            TempleNightIndigo.copy(alpha = 0.72f)
                        )
                    )
                )
        )
        Box(
            modifier = Modifier
                .fillMaxSize()
                .safeDrawingPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 18.dp, vertical = 20.dp),
            contentAlignment = Alignment.Center
        ) {
            Column(
                modifier = Modifier.widthIn(max = 460.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Surface(
                    color = TempleNightIndigo.copy(alpha = 0.72f),
                    shape = RoundedCornerShape(50),
                    border = BorderStroke(1.dp, SacredGold.copy(alpha = 0.75f))
                ) {
                    Text(
                        text = "ॐ নমঃ শিবায় • Sacred Samity Portal",
                        color = SacredGoldLight,
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)
                    )
                }

                Spacer(Modifier.height(10.dp))

                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    AppLang.entries.forEach { lang ->
                        FilterChip(
                            selected = selectedLanguage == lang,
                            onClick = { onLanguageChange(lang) },
                            label = {
                                Text(
                                    lang.label,
                                    color = if (selectedLanguage == lang) Color.White else Color.White.copy(alpha = 0.9f),
                                    fontWeight = FontWeight.SemiBold
                                )
                            },
                            colors = FilterChipDefaults.filterChipColors(
                                containerColor = TempleNightIndigo.copy(alpha = 0.58f),
                                selectedContainerColor = SaffronPrimary
                            ),
                            border = FilterChipDefaults.filterChipBorder(
                                enabled = true,
                                selected = selectedLanguage == lang,
                                borderColor = SacredGold.copy(alpha = 0.65f),
                                selectedBorderColor = SacredGoldLight
                            ),
                            modifier = Modifier.testTag("auth_lang_${lang.code}")
                        )
                    }
                }

                Spacer(Modifier.height(14.dp))

                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(28.dp),
                    colors = CardDefaults.cardColors(containerColor = LotusGlassWhite),
                    border = BorderStroke(1.5.dp, SacredGold.copy(alpha = 0.65f)),
                    elevation = CardDefaults.cardElevation(defaultElevation = 10.dp)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Surface(
                            shape = CircleShape,
                            color = CardWhite,
                            border = BorderStroke(2.5.dp, SacredGold),
                            shadowElevation = 6.dp
                        ) {
                            Image(
                                painter = painterResource(id = R.drawable.om_shiva_logo),
                                contentDescription = "Om Shiva Logo",
                                modifier = Modifier
                                    .size(88.dp)
                                    .clip(CircleShape)
                            )
                        }

                        Spacer(Modifier.height(12.dp))
                        Text(
                            text = strings.appName,
                            style = MaterialTheme.typography.headlineMedium,
                            color = RoyalBlueAccent,
                            fontWeight = FontWeight.Bold,
                            textAlign = TextAlign.Center
                        )
                        Text(
                            text = strings.orgTagline,
                            style = MaterialTheme.typography.bodyMedium,
                            color = SaffronPrimary,
                            fontWeight = FontWeight.Medium,
                            textAlign = TextAlign.Center
                        )

                        Spacer(Modifier.height(14.dp))

                    ScrollableTabRow(
                        selectedTabIndex = selectedTab,
                        edgePadding = 0.dp,
                        containerColor = Color.Transparent,
                        contentColor = SaffronPrimary
                    ) {
                        Tab(
                            selected = selectedTab == 0,
                            onClick = {
                                selectedTab = 0
                                errorMessage = null
                                infoMessage = null
                            },
                            text = { Text(strings.googleSignInTab, maxLines = 1) },
                            modifier = Modifier.testTag("auth_tab_google")
                        )
                        Tab(
                            selected = selectedTab == 1,
                            onClick = {
                                selectedTab = 1
                                errorMessage = null
                                infoMessage = null
                            },
                            text = { Text(strings.emailSignInTab, maxLines = 1) },
                            modifier = Modifier.testTag("auth_tab_email")
                        )
                        Tab(
                            selected = selectedTab == 2,
                            onClick = {
                                selectedTab = 2
                                errorMessage = null
                                infoMessage = null
                            },
                            text = { Text(strings.phoneSignInTab, maxLines = 1) },
                            modifier = Modifier.testTag("auth_tab_phone")
                        )
                    }

                    Spacer(Modifier.height(16.dp))

                    if (errorMessage != null) {
                        Surface(
                            color = MaterialTheme.colorScheme.errorContainer,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(bottom = 12.dp)
                        ) {
                            Text(
                                text = errorMessage ?: "",
                                color = MaterialTheme.colorScheme.onErrorContainer,
                                style = MaterialTheme.typography.bodySmall,
                                modifier = Modifier.padding(12.dp)
                            )
                        }
                    }

                    if (infoMessage != null) {
                        Surface(
                            color = SuccessGreenBg,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(bottom = 12.dp)
                        ) {
                            Text(
                                text = infoMessage ?: "",
                                color = SuccessGreen,
                                style = MaterialTheme.typography.bodySmall,
                                modifier = Modifier.padding(12.dp)
                            )
                        }
                    }

                    when (selectedTab) {
                        0 -> {
                            Text(
                                text = strings.signInTitle,
                                style = MaterialTheme.typography.titleMedium,
                                textAlign = TextAlign.Center
                            )
                            Spacer(Modifier.height(6.dp))
                            Text(
                                text = strings.signInSubtitle,
                                style = MaterialTheme.typography.bodySmall,
                                color = TextSecondary,
                                textAlign = TextAlign.Center
                            )
                            Spacer(Modifier.height(18.dp))
                            Button(
                                onClick = {
                                    errorMessage = null
                                    infoMessage = null
                                    isLoading = true
                                    CredentialAuthHelper.onGoogleSignInClicked(
                                        context = context,
                                        credentialManager = credentialManager,
                                        onAuthSuccess = {
                                            isLoading = false
                                            onAuthSuccess()
                                        },
                                        onAuthError = { msg ->
                                            isLoading = false
                                            errorMessage = msg
                                        },
                                        scope = scope,
                                        onAuthCancelled = { isLoading = false }
                                    )
                                },
                                enabled = !isLoading,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(52.dp)
                                    .testTag("google_sign_in_button"),
                                shape = RoundedCornerShape(14.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = SaffronPrimary,
                                    contentColor = Color.White
                                )
                            ) {
                                if (isLoading) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(22.dp),
                                        color = Color.White,
                                        strokeWidth = 2.5.dp
                                    )
                                } else {
                                    Icon(Icons.Default.VerifiedUser, contentDescription = null)
                                    Spacer(Modifier.width(10.dp))
                                    Text(
                                        text = strings.signInWithGoogle,
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                        }

                        1 -> {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                FilterChip(
                                    selected = !isSignUpMode,
                                    onClick = { isSignUpMode = false; errorMessage = null },
                                    label = { Text("লগইন") },
                                    modifier = Modifier.weight(1f)
                                )
                                FilterChip(
                                    selected = isSignUpMode,
                                    onClick = { isSignUpMode = true; errorMessage = null },
                                    label = { Text("নতুন অ্যাকাউন্ট (Sign Up)") },
                                    modifier = Modifier.weight(1f)
                                )
                            }
                            Spacer(Modifier.height(10.dp))
                            OutlinedTextField(
                                value = email,
                                onValueChange = { email = it },
                                label = { Text("ইমেইল / Gmail") },
                                leadingIcon = { Icon(Icons.Default.Email, contentDescription = null) },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                                singleLine = true,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("auth_email_input")
                            )
                            Spacer(Modifier.height(8.dp))
                            OutlinedTextField(
                                value = password,
                                onValueChange = { password = it },
                                label = { Text("পাসওয়ার্ড (কমপক্ষে ৬ অক্ষর)") },
                                leadingIcon = { Icon(Icons.Default.Lock, contentDescription = null) },
                                trailingIcon = {
                                    IconButton(onClick = { showPassword = !showPassword }) {
                                        Icon(
                                            if (showPassword) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                                            contentDescription = "Toggle password"
                                        )
                                    }
                                },
                                visualTransformation = if (showPassword) VisualTransformation.None else PasswordVisualTransformation(),
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                                singleLine = true,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("auth_password_input")
                            )
                            if (isSignUpMode) {
                                Spacer(Modifier.height(8.dp))
                                OutlinedTextField(
                                    value = confirmPassword,
                                    onValueChange = { confirmPassword = it },
                                    label = { Text("পাসওয়ার্ড নিশ্চিত করুন") },
                                    leadingIcon = { Icon(Icons.Default.Lock, contentDescription = null) },
                                    visualTransformation = if (showPassword) VisualTransformation.None else PasswordVisualTransformation(),
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth()
                                )
                            } else {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.End
                                ) {
                                    TextButton(onClick = { showForgotDialog = true }) {
                                        Text(strings.forgotPassword)
                                    }
                                }
                            }
                            Spacer(Modifier.height(10.dp))
                            Button(
                                onClick = {
                                    val cleanEmail = email.trim()
                                    if (!cleanEmail.contains("@") || cleanEmail.length < 5) {
                                        errorMessage = "সঠিক ইমেইল / Gmail ঠিকানা দিন।"
                                        return@Button
                                    }
                                    if (password.length < 6) {
                                        errorMessage = "পাসওয়ার্ড কমপক্ষে ৬ অক্ষরের হতে হবে।"
                                        return@Button
                                    }
                                    if (isSignUpMode && password != confirmPassword) {
                                        errorMessage = "পাসওয়ার্ড দুটি মিলছে না।"
                                        return@Button
                                    }
                                    errorMessage = null
                                    infoMessage = null
                                    isLoading = true
                                    scope.launch {
                                        try {
                                            if (isSignUpMode) {
                                                Firebase.auth.createUserWithEmailAndPassword(cleanEmail, password).await()
                                            } else {
                                                Firebase.auth.signInWithEmailAndPassword(cleanEmail, password).await()
                                            }
                                            isLoading = false
                                            onAuthSuccess()
                                        } catch (e: Exception) {
                                            isLoading = false
                                            errorMessage = PhoneAuthHelper.mapFirebaseAuthError(e)
                                        }
                                    }
                                },
                                enabled = !isLoading,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(50.dp)
                                    .testTag("auth_email_submit_btn"),
                                shape = RoundedCornerShape(14.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = SaffronPrimary)
                            ) {
                                if (isLoading) {
                                    CircularProgressIndicator(Modifier.size(20.dp), color = Color.White, strokeWidth = 2.dp)
                                } else {
                                    Text(if (isSignUpMode) "সাইন আপ করুন" else "ইমেইল দিয়ে লগইন করুন", fontWeight = FontWeight.Bold)
                                }
                            }
                        }

                        2 -> {
                            OutlinedTextField(
                                value = phoneInput,
                                onValueChange = { phoneInput = it },
                                label = { Text("মোবাইল নম্বর (01XXXXXXXXX বা +880...)") },
                                leadingIcon = { Icon(Icons.Default.PhoneAndroid, contentDescription = null) },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                                singleLine = true,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("auth_phone_input")
                            )
                            if (verificationId != null) {
                                Spacer(Modifier.height(10.dp))
                                OutlinedTextField(
                                    value = otpCode,
                                    onValueChange = { otpCode = it.filter { ch -> ch.isDigit() }.take(6) },
                                    label = { Text("৬ ডিজিটের OTP কোড লিখুন") },
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                    singleLine = true,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("auth_otp_input")
                                )
                            }
                            Spacer(Modifier.height(14.dp))
                            if (verificationId == null) {
                                Button(
                                    onClick = {
                                        val act = context as? Activity
                                        if (act == null) {
                                            errorMessage = "Activity পাওয়া যায়নি।"
                                            return@Button
                                        }
                                        errorMessage = null
                                        infoMessage = null
                                        isLoading = true
                                        PhoneAuthHelper.startVerification(
                                            activity = act,
                                            rawPhone = phoneInput,
                                            resendToken = resendToken,
                                            onCodeSent = { verId, token ->
                                                isLoading = false
                                                verificationId = verId
                                                resendToken = token
                                                resendSecondsLeft = 60
                                                infoMessage = "${PhoneAuthHelper.formatBdPhoneNumber(phoneInput)} নম্বরে OTP কোড পাঠানো হয়েছে।"
                                            },
                                            onAutoVerified = { credential ->
                                                scope.launch {
                                                    try {
                                                        Firebase.auth.signInWithCredential(credential).await()
                                                        isLoading = false
                                                        onAuthSuccess()
                                                    } catch (e: Exception) {
                                                        isLoading = false
                                                        errorMessage = PhoneAuthHelper.mapFirebaseAuthError(e)
                                                    }
                                                }
                                            },
                                            onError = { msg ->
                                                isLoading = false
                                                errorMessage = msg
                                            }
                                        )
                                    },
                                    enabled = !isLoading,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(50.dp)
                                        .testTag("auth_send_otp_btn"),
                                    shape = RoundedCornerShape(14.dp),
                                    colors = ButtonDefaults.buttonColors(containerColor = SaffronPrimary)
                                ) {
                                    if (isLoading) {
                                        CircularProgressIndicator(Modifier.size(20.dp), color = Color.White, strokeWidth = 2.dp)
                                    } else {
                                        Text(strings.sendOtp, fontWeight = FontWeight.Bold)
                                    }
                                }
                            } else {
                                Button(
                                    onClick = {
                                        val verId = verificationId ?: return@Button
                                        if (otpCode.length < 6) {
                                            errorMessage = "৬ ডিজিটের সঠিক OTP কোড দিন।"
                                            return@Button
                                        }
                                        errorMessage = null
                                        isLoading = true
                                        scope.launch {
                                            try {
                                                val cred = PhoneAuthHelper.buildCredential(verId, otpCode)
                                                Firebase.auth.signInWithCredential(cred).await()
                                                isLoading = false
                                                onAuthSuccess()
                                            } catch (e: Exception) {
                                                isLoading = false
                                                errorMessage = PhoneAuthHelper.mapFirebaseAuthError(e)
                                            }
                                        }
                                    },
                                    enabled = !isLoading,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(50.dp)
                                        .testTag("auth_verify_otp_btn"),
                                    shape = RoundedCornerShape(14.dp),
                                    colors = ButtonDefaults.buttonColors(containerColor = SaffronPrimary)
                                ) {
                                    if (isLoading) {
                                        CircularProgressIndicator(Modifier.size(20.dp), color = Color.White, strokeWidth = 2.dp)
                                    } else {
                                        Text(strings.verifyOtp, fontWeight = FontWeight.Bold)
                                    }
                                }
                                Spacer(Modifier.height(8.dp))
                                OutlinedButton(
                                    onClick = {
                                        val act = context as? Activity ?: return@OutlinedButton
                                        errorMessage = null
                                        isLoading = true
                                        PhoneAuthHelper.startVerification(
                                            activity = act,
                                            rawPhone = phoneInput,
                                            resendToken = resendToken,
                                            onCodeSent = { verId, token ->
                                                isLoading = false
                                                verificationId = verId
                                                resendToken = token
                                                resendSecondsLeft = 60
                                                infoMessage = "পুনরায় OTP পাঠানো হয়েছে।"
                                            },
                                            onAutoVerified = { credential ->
                                                scope.launch {
                                                    try {
                                                        Firebase.auth.signInWithCredential(credential).await()
                                                        isLoading = false
                                                        onAuthSuccess()
                                                    } catch (e: Exception) {
                                                        isLoading = false
                                                        errorMessage = PhoneAuthHelper.mapFirebaseAuthError(e)
                                                    }
                                                }
                                            },
                                            onError = { msg ->
                                                isLoading = false
                                                errorMessage = msg
                                            }
                                        )
                                    },
                                    enabled = !isLoading && resendSecondsLeft == 0,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text(
                                        if (resendSecondsLeft > 0) "${strings.resendOtp} (${resendSecondsLeft}s)"
                                        else strings.resendOtp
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

    if (showForgotDialog) {
        var resetEmail by remember { mutableStateOf(email) }
        AlertDialog(
            onDismissRequest = { showForgotDialog = false },
            title = { Text(strings.resetPasswordTitle) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "আপনার নিবন্ধিত ইমেইল লিখুন। পাসওয়ার্ড পরিবর্তনের রিসেট লিংক পাঠানো হবে।",
                        style = MaterialTheme.typography.bodySmall
                    )
                    OutlinedTextField(
                        value = resetEmail,
                        onValueChange = { resetEmail = it },
                        label = { Text("Email / Gmail") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(onClick = {
                    val clean = resetEmail.trim()
                    if (!clean.contains("@")) {
                        errorMessage = "সঠিক ইমেইল ঠিকানা দিন।"
                        return@Button
                    }
                    showForgotDialog = false
                    scope.launch {
                        try {
                            Firebase.auth.sendPasswordResetEmail(clean).await()
                            infoMessage = "$clean ঠিকানায় পাসওয়ার্ড রিসেট ইমেইল পাঠানো হয়েছে (ইনবক্স ও স্প্যাম চেক করুন)।"
                            errorMessage = null
                        } catch (e: Exception) {
                            errorMessage = PhoneAuthHelper.mapFirebaseAuthError(e)
                        }
                    }
                }) {
                    Text(strings.sendResetEmail)
                }
            },
            dismissButton = {
                TextButton(onClick = { showForgotDialog = false }) { Text(strings.cancel) }
            }
        )
    }
}
