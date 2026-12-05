package com.example.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Link
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import com.example.localization.LocalAppStrings
import com.example.ui.auth.CredentialAuthHelper
import com.example.ui.auth.PhoneAuthHelper
import com.example.ui.components.OmCard
import com.example.ui.components.StatusPill
import com.example.ui.theme.RoyalBlueAccent
import com.example.ui.theme.TextSecondary
import com.example.viewmodel.AccessContext
import com.example.viewmodel.OmShivaViewModel
import com.google.firebase.Firebase
import com.google.firebase.auth.EmailAuthProvider
import com.google.firebase.auth.auth
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await

@Composable
fun AccountLinkingCard(
    vm: OmShivaViewModel,
    access: AccessContext
) {
    val strings = LocalAppStrings.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember { CredentialManager.create(context) }
    var refreshTick by remember { mutableIntStateOf(0) }

    val currentUser = Firebase.auth.currentUser
    val linkedProviders = remember(refreshTick, access.userAccount?.authProviders, currentUser?.providerData?.size) {
        val firebaseProviders = currentUser?.providerData?.map { it.providerId }?.filter { it != "firebase" }.orEmpty()
        (firebaseProviders + access.userAccount?.authProviders.orEmpty()).toSet()
    }

    var isLinking by remember { mutableStateOf(false) }
    var showEmailLinkDialog by remember { mutableStateOf(false) }

    OmCard {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.Link, contentDescription = null, tint = RoyalBlueAccent)
                Spacer(Modifier.width(8.dp))
                Text("সংযুক্ত লগইন মাধ্যম (Account Linking)", style = MaterialTheme.typography.titleMedium, color = RoyalBlueAccent)
            }
            Text(
                "আপনার একই অ্যাকাউন্টে Google এবং Gmail/Password যুক্ত রাখুন—যেকোনো একটি দিয়ে লগইন করতে পারবেন।",
                style = MaterialTheme.typography.bodySmall,
                color = TextSecondary
            )

            ProviderLinkRow(
                label = "Google Sign-In",
                isLinked = linkedProviders.contains("google.com"),
                actionLabel = "Google লিংক করুন",
                enabled = !isLinking,
                testTag = "link_google_button",
                onLinkClick = {
                    isLinking = true
                    CredentialAuthHelper.obtainGoogleAuthCredential(
                        context = context,
                        credentialManager = credentialManager,
                        scope = scope,
                        onCredentialReady = { cred ->
                            scope.launch {
                                try {
                                    Firebase.auth.currentUser?.linkWithCredential(cred)?.await()
                                    refreshTick++
                                    vm.syncLinkedAccount()
                                } catch (e: Exception) {
                                    vm.showMessage(PhoneAuthHelper.mapFirebaseAuthError(e))
                                } finally {
                                    isLinking = false
                                }
                            }
                        },
                        onAuthError = { msg ->
                            isLinking = false
                            vm.showMessage(msg)
                        },
                        onAuthCancelled = { isLinking = false }
                    )
                }
            )

            ProviderLinkRow(
                label = "ইমেইল ও পাসওয়ার্ড",
                isLinked = linkedProviders.contains("password"),
                actionLabel = "ইমেইল/পাসওয়ার্ড সেট করুন",
                enabled = !isLinking,
                testTag = "link_email_button",
                onLinkClick = { showEmailLinkDialog = true }
            )
        }
    }

    if (showEmailLinkDialog) {
        var email by remember { mutableStateOf(currentUser?.email ?: access.userAccount?.email.orEmpty()) }
        var password by remember { mutableStateOf("") }
        var confirmPass by remember { mutableStateOf("") }
        var localError by remember { mutableStateOf<String?>(null) }

        AlertDialog(
            onDismissRequest = { if (!isLinking) showEmailLinkDialog = false },
            title = { Text("ইমেইল ও পাসওয়ার্ড লিংক করুন") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = email,
                        onValueChange = { email = it },
                        label = { Text("ইমেইল *") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = password,
                        onValueChange = { password = it },
                        label = { Text("পাসওয়ার্ড (কমপক্ষে ৬ অক্ষর) *") },
                        visualTransformation = PasswordVisualTransformation(),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = confirmPass,
                        onValueChange = { confirmPass = it },
                        label = { Text("পাসওয়ার্ড নিশ্চিত করুন *") },
                        visualTransformation = PasswordVisualTransformation(),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    if (localError != null) {
                        Text(localError!!, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                    }
                }
            },
            confirmButton = {
                Button(
                    enabled = !isLinking && email.contains("@") && password.length >= 6 && password == confirmPass,
                    onClick = {
                        isLinking = true
                        localError = null
                        scope.launch {
                            try {
                                val cred = EmailAuthProvider.getCredential(email.trim(), password)
                                Firebase.auth.currentUser?.linkWithCredential(cred)?.await()
                                refreshTick++
                                vm.syncLinkedAccount()
                                showEmailLinkDialog = false
                            } catch (e: Exception) {
                                localError = PhoneAuthHelper.mapFirebaseAuthError(e)
                            } finally {
                                isLinking = false
                            }
                        }
                    }
                ) { Text(strings.save) }
            },
            dismissButton = {
                TextButton(enabled = !isLinking, onClick = { showEmailLinkDialog = false }) { Text(strings.cancel) }
            }
        )
    }
}

@Composable
private fun ProviderLinkRow(
    label: String,
    isLinked: Boolean,
    actionLabel: String,
    enabled: Boolean,
    testTag: String,
    onLinkClick: () -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(label, style = MaterialTheme.typography.bodyMedium)
        }
        if (isLinked) {
            StatusPill("সংযুক্ত ✓", "APPROVED")
        } else {
            OutlinedButton(
                enabled = enabled,
                onClick = onLinkClick,
                modifier = Modifier.heightIn(min = 48.dp).testTag(testTag)
            ) {
                Text(actionLabel)
            }
        }
    }
}
