package com.example.ui.auth

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.Badge
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.HourglassTop
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.UploadFile
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.R
import com.example.localization.LocalAppStrings
import com.example.model.MemberProfile
import com.example.model.UserAccount
import com.example.ui.components.OmAsyncOrEncodedImage
import com.example.ui.components.StatusPill
import com.example.ui.theme.CardWhite
import com.example.ui.theme.ErrorCrimson
import com.example.ui.theme.ErrorCrimsonBg
import com.example.ui.theme.IvoryBackground
import com.example.ui.theme.LotusGlassWhite
import com.example.ui.theme.RoyalBlueAccent
import com.example.ui.theme.SacredGold
import com.example.ui.theme.SacredGoldLight
import com.example.ui.theme.SaffronContainer
import com.example.ui.theme.SaffronPrimary
import com.example.ui.theme.SoftGoldBorder
import com.example.ui.theme.TempleNightIndigo
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.WarmCreamSurface
import com.example.ui.theme.WarningAmber
import com.example.ui.theme.WarningAmberBg

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun RegistrationSubmissionScreen(
    userAccount: UserAccount,
    existingMember: MemberProfile?,
    isBusy: Boolean,
    errorMessage: String?,
    isResubmission: Boolean,
    onSubmit: (MemberProfile, Uri?, Uri?, Boolean) -> Unit,
    onSignOut: () -> Unit
) {
    val strings = LocalAppStrings.current
    var fullName by remember(existingMember, userAccount) {
        mutableStateOf(existingMember?.fullName?.ifBlank { userAccount.displayName } ?: userAccount.displayName)
    }
    var fatherName by remember(existingMember) { mutableStateOf(existingMember?.fatherName.orEmpty()) }
    var motherName by remember(existingMember) { mutableStateOf(existingMember?.motherName.orEmpty()) }
    var dob by remember(existingMember) { mutableStateOf(existingMember?.dateOfBirth.orEmpty()) }
    var bloodGroup by remember(existingMember) { mutableStateOf(existingMember?.bloodGroup ?: "O+") }
    var gender by remember(existingMember) { mutableStateOf(existingMember?.gender ?: "Male") }
    var phone by remember(existingMember, userAccount) {
        mutableStateOf(existingMember?.phone?.ifBlank { userAccount.phone } ?: userAccount.phone)
    }
    var email by remember(existingMember, userAccount) {
        mutableStateOf(existingMember?.email?.ifBlank { userAccount.email } ?: userAccount.email)
    }
    var presentAddress by remember(existingMember) { mutableStateOf(existingMember?.presentAddress.orEmpty()) }
    var permanentAddress by remember(existingMember) { mutableStateOf(existingMember?.permanentAddress.orEmpty()) }
    var occupation by remember(existingMember) { mutableStateOf(existingMember?.occupation.orEmpty()) }
    var emergencyContact by remember(existingMember) { mutableStateOf(existingMember?.emergencyContact.orEmpty()) }
    var memberCategory by remember(existingMember) {
        mutableStateOf(existingMember?.category?.trim()?.uppercase()?.takeIf { it.isNotBlank() } ?: "")
    }
    var documentType by remember(existingMember) { mutableStateOf(existingMember?.documentType?.ifBlank { "NID" } ?: "NID") }
    var documentNumber by remember(existingMember) { mutableStateOf(existingMember?.documentNumber.orEmpty()) }

    var memberPhotoUri by remember { mutableStateOf<Uri?>(null) }
    var docPhotoUri by remember { mutableStateOf<Uri?>(null) }
    var localError by remember { mutableStateOf<String?>(null) }

    val memberPhotoPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        memberPhotoUri = uri
    }
    val docPhotoPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        docPhotoUri = uri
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
                            TempleNightIndigo.copy(alpha = 0.62f),
                            Color(0xFF1F140B).copy(alpha = 0.58f),
                            TempleNightIndigo.copy(alpha = 0.78f)
                        )
                    )
                )
        )
        Box(
            modifier = Modifier
                .fillMaxSize()
                .safeDrawingPadding()
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            contentAlignment = Alignment.TopCenter
        ) {
            Column(
                modifier = Modifier.widthIn(max = 580.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Surface(
                    color = LotusGlassWhite,
                    shape = RoundedCornerShape(18.dp),
                    border = BorderStroke(1.2.dp, SacredGold.copy(alpha = 0.65f))
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = strings.registrationGateTitle,
                                style = MaterialTheme.typography.headlineSmall,
                                color = RoyalBlueAccent,
                                fontWeight = FontWeight.Bold
                            )
                            TextButton(onClick = onSignOut, modifier = Modifier.testTag("reg_sign_out_btn")) {
                                Icon(Icons.AutoMirrored.Filled.Logout, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(4.dp))
                                Text(strings.signOut)
                            }
                        }
                        Text(
                            text = strings.registrationGateSubtitle,
                            style = MaterialTheme.typography.bodyMedium,
                            color = TextSecondary
                        )
                    }
                }

                if (isResubmission && (userAccount.rejectionReason.isNotBlank() || existingMember?.rejectionReason?.isNotBlank() == true)) {
                    val reason = userAccount.rejectionReason.ifBlank { existingMember?.rejectionReason.orEmpty() }
                    Surface(color = ErrorCrimsonBg, shape = RoundedCornerShape(14.dp), modifier = Modifier.fillMaxWidth()) {
                        Column(modifier = Modifier.padding(14.dp)) {
                            Text("${strings.rejectionReasonLabel}:", style = MaterialTheme.typography.labelLarge, color = ErrorCrimson, fontWeight = FontWeight.Bold)
                            Spacer(Modifier.height(4.dp))
                            Text(reason, style = MaterialTheme.typography.bodyMedium, color = ErrorCrimson)
                        }
                    }
                }

                val err = localError ?: errorMessage
                if (!err.isNullOrBlank()) {
                    Surface(color = ErrorCrimsonBg, shape = RoundedCornerShape(12.dp), modifier = Modifier.fillMaxWidth()) {
                        Text(err, color = ErrorCrimson, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(12.dp))
                    }
                }

                // Card 1: ব্যক্তিগত তথ্য ও ছবি
                Card(
                    shape = RoundedCornerShape(22.dp),
                    colors = CardDefaults.cardColors(containerColor = LotusGlassWhite),
                    border = BorderStroke(1.2.dp, SacredGold.copy(alpha = 0.6f))
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            "১. ব্যক্তিগত তথ্য ও প্রোফাইল ছবি",
                            style = MaterialTheme.typography.titleMedium,
                            color = RoyalBlueAccent,
                            fontWeight = FontWeight.Bold
                        )
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            if (memberPhotoUri != null) {
                                AsyncImage(
                                    model = memberPhotoUri,
                                    contentDescription = "Member Photo",
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.size(64.dp).clip(CircleShape)
                                )
                            } else if (!existingMember?.photoUrl.isNullOrBlank()) {
                                OmAsyncOrEncodedImage(
                                    source = existingMember?.photoUrl.orEmpty(),
                                    contentDescription = "Member Photo",
                                    modifier = Modifier.size(64.dp).clip(CircleShape)
                                )
                            }
                            OutlinedButton(onClick = {
                                memberPhotoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                            }) {
                                Icon(Icons.Default.PhotoCamera, contentDescription = null)
                                Spacer(Modifier.width(6.dp))
                                Text("প্রোফাইল ছবি (ঐচ্ছিক)")
                            }
                        }

                        OutlinedTextField(fullName, { fullName = it }, label = { Text("পূর্ণ নাম *") }, singleLine = true, modifier = Modifier.fillMaxWidth().testTag("reg_full_name"))
                        OutlinedTextField(fatherName, { fatherName = it }, label = { Text("পিতার নাম") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                        OutlinedTextField(motherName, { motherName = it }, label = { Text("মাতার নাম") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                        OutlinedTextField(phone, { phone = it }, label = { Text("মোবাইল নম্বর *") }, singleLine = true, modifier = Modifier.fillMaxWidth().testTag("reg_phone"))
                        OutlinedTextField(email, { email = it }, label = { Text("ইমেইল / Gmail") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                        OutlinedTextField(dob, { dob = it }, label = { Text("জন্ম তারিখ (DD-MM-YYYY)") }, singleLine = true, modifier = Modifier.fillMaxWidth())

                        Text("রক্তের গ্রুপ", style = MaterialTheme.typography.labelLarge)
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            listOf("A+", "A-", "B+", "B-", "AB+", "AB-", "O+", "O-").forEach { bg ->
                                FilterChip(selected = bloodGroup == bg, onClick = { bloodGroup = bg }, label = { Text(bg) })
                            }
                        }

                        Text("লিঙ্গ", style = MaterialTheme.typography.labelLarge)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf("Male" to "পুরুষ", "Female" to "মহিলা", "Other" to "অন্যান্য").forEach { (code, label) ->
                                FilterChip(selected = gender == code, onClick = { gender = code }, label = { Text(label) })
                            }
                        }
                    }
                }

                // Card 2: ঠিকানা ও সদস্যের ধরণ
                Card(
                    shape = RoundedCornerShape(22.dp),
                    colors = CardDefaults.cardColors(containerColor = LotusGlassWhite),
                    border = BorderStroke(1.2.dp, SacredGold.copy(alpha = 0.6f))
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            "২. ঠিকানা ও সদস্যের ধরণ",
                            style = MaterialTheme.typography.titleMedium,
                            color = RoyalBlueAccent,
                            fontWeight = FontWeight.Bold
                        )
                        OutlinedTextField(presentAddress, { presentAddress = it }, label = { Text("বর্তমান ঠিকানা") }, modifier = Modifier.fillMaxWidth())
                        OutlinedTextField(permanentAddress, { permanentAddress = it }, label = { Text("স্থায়ী ঠিকানা") }, modifier = Modifier.fillMaxWidth())
                        OutlinedTextField(occupation, { occupation = it }, label = { Text("পেশা") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                        OutlinedTextField(
                            value = emergencyContact,
                            onValueChange = { emergencyContact = it },
                            label = { Text("জরুরি যোগাযোগ নম্বর *") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth().testTag("reg_emergency_contact")
                        )

                        Spacer(Modifier.height(4.dp))
                        Text("সদস্যের ধরণ *", style = MaterialTheme.typography.titleSmall, color = RoyalBlueAccent, fontWeight = FontWeight.Bold)
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            listOf(
                                "GENERAL" to "সাধারণ সদস্য",
                                "LIFETIME" to "আজীবন সদস্য",
                                "PATRON" to "উপদেষ্টা / পৃষ্ঠপোষক",
                                "YOUTH" to "যুব সদস্য",
                                "FOUNDER" to "প্রতিষ্ঠাতা সদস্য"
                            ).forEach { (code, label) ->
                                FilterChip(
                                    selected = memberCategory == code,
                                    onClick = { memberCategory = code },
                                    label = { Text(label) },
                                    modifier = Modifier.testTag("reg_category_${code.lowercase()}")
                                )
                            }
                        }
                    }
                }

                // Card 3: পরিচয়পত্র (NID) ও জমা
                Card(
                    shape = RoundedCornerShape(22.dp),
                    colors = CardDefaults.cardColors(containerColor = LotusGlassWhite),
                    border = BorderStroke(1.2.dp, SacredGold.copy(alpha = 0.6f))
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            "৩. পরিচয়পত্র (NID) ও নিবন্ধন জমা",
                            style = MaterialTheme.typography.titleMedium,
                            color = RoyalBlueAccent,
                            fontWeight = FontWeight.Bold
                        )
                        Text("${strings.documentTypeLabel} (ঐচ্ছিক)", style = MaterialTheme.typography.titleSmall, color = RoyalBlueAccent, fontWeight = FontWeight.Bold)
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            listOf("NID" to "NID (জাতীয় পরিচয়পত্র)", "BIRTH_CERT" to "জন্ম নিবন্ধন", "PASSPORT" to "পাসপোর্ট").forEach { (code, label) ->
                                FilterChip(selected = documentType == code, onClick = { documentType = code }, label = { Text(label) })
                            }
                        }

                        OutlinedTextField(
                            value = documentNumber,
                            onValueChange = { documentNumber = it },
                            label = { Text("${strings.documentNumberLabel} (ঐচ্ছিক)") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth().testTag("reg_doc_number")
                        )

                        OutlinedButton(
                            onClick = {
                                docPhotoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                            },
                            modifier = Modifier.fillMaxWidth().testTag("reg_doc_photo_btn")
                        ) {
                            Icon(Icons.Default.UploadFile, contentDescription = null)
                            Spacer(Modifier.width(8.dp))
                            Text(if (docPhotoUri != null || !existingMember?.documentImageUrl.isNullOrBlank()) "ডকুমেন্ট ছবি পরিবর্তন করুন (সংযুক্ত আছে)" else "${strings.uploadDocumentPhoto} (ঐচ্ছিক)")
                        }

                        if (docPhotoUri != null) {
                            AsyncImage(
                                model = docPhotoUri,
                                contentDescription = "Document Preview",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxWidth().height(170.dp).clip(RoundedCornerShape(14.dp))
                            )
                        } else if (!existingMember?.documentImageUrl.isNullOrBlank()) {
                            OmAsyncOrEncodedImage(
                                source = existingMember?.documentImageUrl.orEmpty(),
                                contentDescription = "Document Preview",
                                modifier = Modifier.fillMaxWidth().height(170.dp).clip(RoundedCornerShape(14.dp))
                            )
                        }

                        Spacer(Modifier.height(4.dp))
                        Button(
                            onClick = {
                                localError = null
                                if (fullName.trim().length < 2) {
                                    localError = "সঠিক সম্পূর্ণ নাম লিখুন।"
                                    return@Button
                                }
                                if (phone.trim().length < 7) {
                                    localError = "সঠিক মোবাইল নম্বর দিন।"
                                    return@Button
                                }
                                if (emergencyContact.trim().length < 7) {
                                    localError = "সঠিক জরুরি যোগাযোগ নম্বর দেওয়া বাধ্যতামূলক।"
                                    return@Button
                                }
                                if (memberCategory.isBlank()) {
                                    localError = "সদস্যের ধরণ নির্বাচন করা বাধ্যতামূলক।"
                                    return@Button
                                }
                                val memberPayload = (existingMember ?: MemberProfile(userId = userAccount.userId)).copy(
                                    userId = userAccount.userId,
                                    fullName = fullName.trim(),
                                    fatherName = fatherName.trim(),
                                    motherName = motherName.trim(),
                                    dateOfBirth = dob.trim(),
                                    gender = gender,
                                    bloodGroup = bloodGroup,
                                    phone = phone.trim(),
                                    email = email.trim(),
                                    presentAddress = presentAddress.trim(),
                                    permanentAddress = permanentAddress.trim(),
                                    occupation = occupation.trim(),
                                    emergencyContact = emergencyContact.trim(),
                                    documentType = documentType,
                                    documentNumber = documentNumber.trim(),
                                    category = memberCategory
                                )
                                onSubmit(memberPayload, memberPhotoUri, docPhotoUri, isResubmission)
                            },
                            enabled = !isBusy,
                            modifier = Modifier.fillMaxWidth().height(52.dp).testTag("reg_submit_btn"),
                            shape = RoundedCornerShape(14.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = SaffronPrimary)
                        ) {
                            if (isBusy) {
                                CircularProgressIndicator(Modifier.size(20.dp), color = Color.White, strokeWidth = 2.dp)
                            } else {
                                Icon(Icons.Default.Badge, contentDescription = null)
                                Spacer(Modifier.width(8.dp))
                                Text(strings.submitRegistrationBtn, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
        }
        }
    }
}

@Composable
fun PendingApprovalScreen(
    userAccount: UserAccount,
    onRefresh: () -> Unit,
    onSignOut: () -> Unit
) {
    val strings = LocalAppStrings.current
    GateStatusCardScaffold(
        icon = Icons.Default.HourglassTop,
        iconBg = WarningAmberBg,
        iconTint = WarningAmber,
        title = strings.pendingApprovalTitle,
        badgeText = "PENDING",
        badgeType = "PENDING",
        body = strings.pendingApprovalBody,
        userSummary = "${userAccount.displayName}\n${userAccount.phone.ifBlank { userAccount.email }}",
        primaryLabel = strings.retry,
        primaryIcon = Icons.Default.Refresh,
        onPrimary = onRefresh,
        onSignOut = onSignOut
    )
}

@Composable
fun RejectedAccountScreen(
    userAccount: UserAccount,
    rejectionReason: String,
    onEditAndResubmit: () -> Unit,
    onSignOut: () -> Unit
) {
    val strings = LocalAppStrings.current
    val reasonText = rejectionReason.ifBlank { "অনুগ্রহ করে সঠিক তথ্য ও স্পষ্ট ডকুমেন্টসহ পুনরায় জমা দিন।" }
    GateStatusCardScaffold(
        icon = Icons.Default.ErrorOutline,
        iconBg = ErrorCrimsonBg,
        iconTint = ErrorCrimson,
        title = strings.rejectedAccountTitle,
        badgeText = "REJECTED",
        badgeType = "REJECTED",
        body = "${strings.rejectionReasonLabel}: $reasonText",
        userSummary = "${userAccount.displayName}\n${userAccount.phone.ifBlank { userAccount.email }}",
        primaryLabel = strings.resubmitRegistrationBtn,
        primaryIcon = Icons.Default.Badge,
        onPrimary = onEditAndResubmit,
        onSignOut = onSignOut
    )
}

@Composable
fun SuspendedAccountScreen(
    userAccount: UserAccount,
    reason: String,
    onSignOut: () -> Unit
) {
    val strings = LocalAppStrings.current
    val reasonText = if (reason.isNotBlank()) "কারণ: $reason" else "বিস্তারিত জানতে সংগঠনের অ্যাডমিনের সাথে যোগাযোগ করুন।"
    GateStatusCardScaffold(
        icon = Icons.Default.Block,
        iconBg = ErrorCrimsonBg,
        iconTint = ErrorCrimson,
        title = strings.suspendedAccountTitle,
        badgeText = "SUSPENDED",
        badgeType = "SUSPENDED",
        body = reasonText,
        userSummary = "${userAccount.displayName}\n${userAccount.phone.ifBlank { userAccount.email }}",
        primaryLabel = null,
        primaryIcon = null,
        onPrimary = {},
        onSignOut = onSignOut
    )
}

@Composable
private fun GateStatusCardScaffold(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    iconBg: Color,
    iconTint: Color,
    title: String,
    badgeText: String,
    badgeType: String,
    body: String,
    userSummary: String,
    primaryLabel: String?,
    primaryIcon: androidx.compose.ui.graphics.vector.ImageVector?,
    onPrimary: () -> Unit,
    onSignOut: () -> Unit
) {
    val strings = LocalAppStrings.current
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
                            TempleNightIndigo.copy(alpha = 0.56f),
                            Color(0xFF23140A).copy(alpha = 0.54f),
                            TempleNightIndigo.copy(alpha = 0.76f)
                        )
                    )
                )
        )
        Box(
            modifier = Modifier
                .fillMaxSize()
                .safeDrawingPadding()
                .padding(24.dp),
            contentAlignment = Alignment.Center
        ) {
            Card(
                modifier = Modifier.widthIn(max = 460.dp).fillMaxWidth(),
                shape = RoundedCornerShape(26.dp),
                colors = CardDefaults.cardColors(containerColor = LotusGlassWhite),
                border = BorderStroke(1.5.dp, SacredGold.copy(alpha = 0.65f)),
                elevation = CardDefaults.cardElevation(defaultElevation = 10.dp)
            ) {
                Column(
                    modifier = Modifier.fillMaxWidth().padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Surface(color = iconBg, shape = CircleShape, modifier = Modifier.size(72.dp)) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(icon, contentDescription = null, tint = iconTint, modifier = Modifier.size(36.dp))
                        }
                    }
                    StatusPill(badgeText, badgeType)
                    Text(title, style = MaterialTheme.typography.titleLarge, color = RoyalBlueAccent, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
                    Text(body, style = MaterialTheme.typography.bodyMedium, color = TextSecondary, textAlign = TextAlign.Center)
                    Surface(color = WarmCreamSurface, shape = RoundedCornerShape(12.dp), modifier = Modifier.fillMaxWidth()) {
                        Text(
                            userSummary,
                            style = MaterialTheme.typography.labelLarge,
                            color = RoyalBlueAccent,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.padding(12.dp)
                        )
                    }
                    if (primaryLabel != null && primaryIcon != null) {
                        Button(
                            onClick = onPrimary,
                            modifier = Modifier.fillMaxWidth().height(48.dp).testTag("gate_primary_btn"),
                            shape = RoundedCornerShape(14.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = SaffronPrimary)
                        ) {
                            Icon(primaryIcon, contentDescription = null)
                            Spacer(Modifier.width(8.dp))
                            Text(primaryLabel, fontWeight = FontWeight.Bold)
                        }
                    }
                    OutlinedButton(
                        onClick = onSignOut,
                        modifier = Modifier.fillMaxWidth().height(48.dp).testTag("gate_sign_out_btn"),
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        Icon(Icons.AutoMirrored.Filled.Logout, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text(strings.signOut)
                    }
                }
            }
        }
    }
}
