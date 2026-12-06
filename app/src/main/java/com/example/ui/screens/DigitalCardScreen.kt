package com.example.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.FlipToBack
import androidx.compose.material.icons.filled.FlipToFront
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.compose.material.icons.filled.Print
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.localization.LocalAppStrings
import com.example.model.MemberProfile
import com.example.model.OrgPermission
import com.example.model.VerifiedMemberCardResult
import com.example.model.collectedAmount
import com.example.model.isPaidStatus
import com.example.model.isPendingVerification
import com.example.model.isUnpaidDue
import com.example.model.totalPayable
import com.example.ui.components.OmAsyncOrEncodedImage
import com.example.ui.components.OmCard
import com.example.ui.components.OmTopBar
import com.example.ui.components.QrScannerPanel
import com.example.ui.components.StatusPill
import com.example.ui.components.formatCurrency
import com.example.ui.theme.ErrorCrimson
import com.example.ui.theme.ErrorCrimsonBg
import com.example.ui.theme.IvoryBackground
import com.example.ui.theme.RoyalBlueAccent
import com.example.ui.theme.SacredGold
import com.example.ui.theme.SacredGoldLight
import com.example.ui.theme.SaffronPrimary
import com.example.ui.theme.SoftGoldBorder
import com.example.ui.theme.SuccessGreen
import com.example.ui.theme.SuccessGreenBg
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.WarmCreamSurface
import com.example.util.PdfGenerator
import com.example.util.QrCodeUtils
import com.example.viewmodel.OmShivaViewModel
import com.example.viewmodel.UiState
import kotlinx.coroutines.launch

@Composable
fun DigitalCardScreen(
    vm: OmShivaViewModel,
    initialLookupPayload: String? = null,
    onInitialLookupConsumed: () -> Unit = {},
    onBack: () -> Unit
) {
    val strings = LocalAppStrings.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val access by vm.accessContext.collectAsState()
    val membersState by vm.membersState.collectAsState()
    val chandaList by vm.monthlyChandaList.collectAsState()
    val isBusy by vm.isBusy.collectAsState()

    val myMember = ((membersState as? UiState.Success)?.data ?: emptyList())
        .firstOrNull { it.userId == vm.currentUserId }
    val myChandas = chandaList.filter { it.memberUid == vm.currentUserId }
    val myPaid = myChandas.filter { it.isPaidStatus() }.sumOf { it.collectedAmount() }
    val myDue = myChandas.filter { it.isUnpaidDue() || it.isPendingVerification() }.sumOf { it.totalPayable() }

    var showScanner by remember { mutableStateOf(false) }
    var showEditProfileDialog by remember { mutableStateOf(false) }
    var manualLookupId by remember { mutableStateOf("") }
    var verifiedResult by remember { mutableStateOf<VerifiedMemberCardResult?>(null) }
    var scanStatusMessage by remember { mutableStateOf<String?>(null) }
    var isVerifying by remember { mutableStateOf(false) }

    val quickPhotoPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            vm.updateMyCardPhoto(myMember, uri)
        }
    }

    fun runVerification(memberId: String, membershipNo: String, qrToken: String) {
        scope.launch {
            isVerifying = true
            val res = vm.verifyMemberQr(memberId, membershipNo, qrToken)
            isVerifying = false
            res.onSuccess { found ->
                if (found != null) {
                    verifiedResult = found
                    scanStatusMessage = "যাচাইকৃত সদস্য (Verified Member)"
                } else {
                    verifiedResult = null
                    scanStatusMessage = "সদস্য কার্ড যাচাই করা যায়নি বা অনুমোদিত নয়।"
                }
            }.onFailure { err ->
                verifiedResult = null
                scanStatusMessage = err.localizedMessage ?: "QR যাচাই ব্যর্থ হয়েছে।"
            }
        }
    }

    LaunchedEffect(initialLookupPayload) {
        val raw = initialLookupPayload ?: return@LaunchedEffect
        val parsed = QrCodeUtils.parseMemberQrPayload(raw)
        onInitialLookupConsumed()
        if (parsed == null) {
            verifiedResult = null
            scanStatusMessage = "অবৈধ শিব সংঘ QR কোড।"
        } else {
            runVerification(parsed.memberId, parsed.membershipNumber, parsed.qrToken)
        }
    }

    Scaffold(
        containerColor = IvoryBackground,
        topBar = { OmTopBar(title = strings.digitalIdCard, subtitle = "Smart NID সাইজ (85.6mm × 54mm)", onBack = onBack) }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            if (myMember == null) {
                OmCard {
                    Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(access.userAccount?.displayName?.ifBlank { "সম্মানিত সদস্য" } ?: "সম্মানিত সদস্য", style = MaterialTheme.typography.titleLarge)
                        Text(
                            "আপনার স্মার্ট NID সাইজের ডিজিটাল সদস্য কার্ড পেতে প্রোফাইল তথ্য ও ছবি সংরক্ষণ করুন।",
                            style = MaterialTheme.typography.bodyMedium,
                            color = TextSecondary
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedButton(
                                enabled = !isBusy,
                                onClick = { quickPhotoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                                modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                            ) {
                                Icon(Icons.Default.PhotoCamera, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("ছবি আপলোড")
                            }
                            Button(
                                onClick = { showEditProfileDialog = true },
                                modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = SaffronPrimary)
                            ) {
                                Icon(Icons.Default.Edit, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text(strings.updateMyProfile)
                            }
                        }
                    }
                }
            } else {
                DigitalIdCardView(
                    member = myMember,
                    myPaidTotal = myPaid,
                    myDueTotal = myDue
                )

                // Quick 1-tap photo upload & profile update row
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        enabled = !isBusy,
                        onClick = { quickPhotoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("card_quick_photo_btn")
                    ) {
                        if (isBusy) {
                            CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                        } else {
                            Icon(Icons.Default.PhotoCamera, contentDescription = null, modifier = Modifier.size(18.dp), tint = SaffronPrimary)
                        }
                        Spacer(Modifier.width(6.dp))
                        Text(if (myMember.photoUrl.isBlank()) "ছবি যুক্ত করুন" else "ছবি পরিবর্তন")
                    }
                    Button(
                        onClick = { showEditProfileDialog = true },
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("card_edit_profile_btn"),
                        colors = ButtonDefaults.buttonColors(containerColor = RoyalBlueAccent)
                    ) {
                        Icon(Icons.Default.Edit, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("তথ্য আপডেট")
                    }
                }

                if (myMember.approvalStatus == "APPROVED") {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Button(
                            onClick = {
                                PdfGenerator.printMembershipCard(context, myMember)
                                    .onFailure { vm.showMessage("Print failed: ${it.localizedMessage}") }
                            },
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("card_print_btn"),
                            colors = ButtonDefaults.buttonColors(containerColor = SaffronPrimary)
                        ) {
                            Icon(Icons.Default.Print, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("প্রিন্ট করুন (NID)")
                        }
                        OutlinedButton(
                            onClick = {
                                PdfGenerator.exportMembershipCardPdf(context, myMember)
                                    .onSuccess { PdfGenerator.sharePdf(context, it) }
                                    .onFailure { vm.showMessage("Export failed: ${it.localizedMessage}") }
                            },
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("card_pdf_btn")
                        ) {
                            Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(18.dp), tint = RoyalBlueAccent)
                            Spacer(Modifier.width(6.dp))
                            Text("PDF শেয়ার")
                        }
                    }
                } else {
                    Surface(
                        color = WarmCreamSurface,
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, SoftGoldBorder),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            "আপনার প্রোফাইল তথ্য সংরক্ষিত আছে। অ্যাডমিন অনুমোদনের সাথে সাথে অফিসিয়াল QR ভেরিফিকেশন ও NID প্রিন্ট/PDF সক্রিয় হবে।",
                            style = MaterialTheme.typography.bodyMedium,
                            color = TextSecondary,
                            modifier = Modifier.padding(12.dp)
                        )
                    }
                }
            }

            // QR & Membership Number Verification Panel
            OmCard {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text("সদস্য কার্ড যাচাই (QR / আইডি নম্বর)", style = MaterialTheme.typography.titleMedium, color = RoyalBlueAccent)
                    OutlinedButton(
                        onClick = {
                            verifiedResult = null
                            scanStatusMessage = null
                            showScanner = !showScanner
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("card_scan_qr_btn")
                    ) {
                        Icon(Icons.Default.QrCodeScanner, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text(if (showScanner) "ক্যামেরা বন্ধ করুন" else strings.scanQr)
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedTextField(
                            value = manualLookupId,
                            onValueChange = { manualLookupId = it },
                            label = { Text("সদস্য আইডি (যেমন: OS-2026-0001)") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        Button(
                            enabled = manualLookupId.trim().length >= 4 && !isVerifying,
                            onClick = {
                                verifiedResult = null
                                scanStatusMessage = null
                                runVerification("", manualLookupId.trim(), "")
                            },
                            modifier = Modifier.heightIn(min = 52.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = RoyalBlueAccent)
                        ) {
                            Icon(Icons.Default.Search, contentDescription = "Verify ID")
                        }
                    }
                }
            }

            if (showScanner) {
                QrScannerPanel(
                    onQrScanned = { raw ->
                        showScanner = false
                        val parsed = QrCodeUtils.parseMemberQrPayload(raw)
                        if (parsed == null) {
                            verifiedResult = null
                            scanStatusMessage = "অবৈধ শিব সংঘ QR কোড।"
                        } else {
                            runVerification(parsed.memberId, parsed.membershipNumber, parsed.qrToken)
                        }
                    },
                    onCancel = { showScanner = false }
                )
            }

            if (isVerifying) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(8.dp),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    CircularProgressIndicator(modifier = Modifier.size(22.dp), color = SaffronPrimary)
                    Spacer(Modifier.width(10.dp))
                    Text("কার্ড যাচাই করা হচ্ছে...", style = MaterialTheme.typography.bodyMedium)
                }
            }

            if (scanStatusMessage != null) {
                OmCard {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                Icons.Default.Verified,
                                contentDescription = null,
                                tint = if (verifiedResult != null) SuccessGreen else ErrorCrimson
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(
                                scanStatusMessage ?: "",
                                style = MaterialTheme.typography.titleMedium,
                                color = if (verifiedResult != null) SuccessGreen else ErrorCrimson
                            )
                        }
                        if (verifiedResult != null) {
                            val res = verifiedResult!!
                            val pub = res.publicProfile
                            val priv = res.privateProfile
                            HorizontalDivider(color = SoftGoldBorder.copy(alpha = 0.6f))
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                if (pub.photoUrl.isNotBlank()) {
                                    OmAsyncOrEncodedImage(
                                        source = pub.photoUrl,
                                        contentDescription = pub.fullName,
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier.size(58.dp).clip(RoundedCornerShape(10.dp))
                                    )
                                } else {
                                    Surface(color = WarmCreamSurface, shape = RoundedCornerShape(10.dp), modifier = Modifier.size(58.dp)) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Icon(Icons.Default.Person, contentDescription = null, tint = RoyalBlueAccent)
                                        }
                                    }
                                }
                                Spacer(Modifier.width(12.dp))
                                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Text(pub.fullName, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                                    Text("ID: ${pub.membershipNumber} • ${pub.category}", style = MaterialTheme.typography.bodyMedium, color = TextSecondary)
                                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        StatusPill(pub.status, pub.status)
                                        StatusPill("Blood: ${pub.bloodGroup}", "GOLD")
                                    }
                                }
                            }
                            if (pub.joiningDate.isNotBlank()) {
                                Text("যোগদানের তারিখ: ${pub.joiningDate}", style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                            }
                            if (priv != null) {
                                Text("ফোন: ${priv.phone.ifBlank { "-" }}", style = MaterialTheme.typography.bodyMedium)
                                Text("ঠিকানা: ${priv.presentAddress.ifBlank { "-" }}", style = MaterialTheme.typography.bodyMedium)
                                if (priv.emergencyContact.isNotBlank()) {
                                    Text("জরুরি যোগাযোগ: ${priv.emergencyContact}", style = MaterialTheme.typography.bodyMedium)
                                }
                            } else {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(Icons.Default.Lock, contentDescription = null, tint = TextSecondary, modifier = Modifier.size(14.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text(
                                        "নিরাপত্তার স্বার্থে ফোন নম্বর ও ঠিকানা শুধু অ্যাডমিনের জন্য সংরক্ষিত।",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = TextSecondary
                                    )
                                }
                            }
                            val exportProfile = priv ?: MemberProfile(
                                id = pub.id,
                                userId = pub.userId,
                                membershipNumber = pub.membershipNumber,
                                fullName = pub.fullName,
                                bloodGroup = pub.bloodGroup,
                                photoUrl = pub.photoUrl,
                                category = pub.category,
                                status = pub.status,
                                approvalStatus = pub.approvalStatus,
                                joiningDate = pub.joiningDate
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(top = 6.dp),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Button(
                                    onClick = {
                                        PdfGenerator.printMembershipCard(context, exportProfile)
                                            .onFailure { vm.showMessage("Print failed: ${it.localizedMessage}") }
                                    },
                                    modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("verified_card_print_btn"),
                                    colors = ButtonDefaults.buttonColors(containerColor = SaffronPrimary)
                                ) {
                                    Icon(Icons.Default.Print, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("প্রিন্ট (NID PDF)")
                                }
                                OutlinedButton(
                                    onClick = {
                                        PdfGenerator.exportMembershipCardPdf(context, exportProfile)
                                            .onSuccess { PdfGenerator.sharePdf(context, it) }
                                            .onFailure { vm.showMessage("PDF error: ${it.localizedMessage}") }
                                    },
                                    modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("verified_card_pdf_btn")
                                ) {
                                    Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(16.dp), tint = RoyalBlueAccent)
                                    Spacer(Modifier.width(4.dp))
                                    Text("PDF শেয়ার")
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showEditProfileDialog) {
        MemberFormDialog(
            initial = myMember ?: MemberProfile(
                userId = vm.currentUserId,
                fullName = access.userAccount?.displayName.orEmpty(),
                email = access.userAccount?.email.orEmpty(),
                phone = access.userAccount?.phone.orEmpty()
            ),
            isAdmin = access.has(OrgPermission.MANAGE_MEMBERS),
            onDismiss = { showEditProfileDialog = false },
            onSave = { updated, photoUri ->
                vm.saveMember(updated, photoUri)
                showEditProfileDialog = false
            }
        )
    }
}

@Composable
fun DigitalIdCardView(
    member: MemberProfile,
    myPaidTotal: Double,
    myDueTotal: Double,
    modifier: Modifier = Modifier
) {
    var showBackSide by remember { mutableStateOf(false) }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            FilterChip(
                selected = !showBackSide,
                onClick = { showBackSide = false },
                leadingIcon = { Icon(Icons.Default.FlipToFront, contentDescription = null, modifier = Modifier.size(16.dp)) },
                label = { Text("সামনের অংশ (Front)") },
                modifier = Modifier.weight(1f)
            )
            FilterChip(
                selected = showBackSide,
                onClick = { showBackSide = true },
                leadingIcon = { Icon(Icons.Default.FlipToBack, contentDescription = null, modifier = Modifier.size(16.dp)) },
                label = { Text("পিছনের অংশ & QR") },
                modifier = Modifier.weight(1f)
            )
        }

        Surface(
            shape = RoundedCornerShape(16.dp),
            border = BorderStroke(1.8.dp, SacredGold),
            shadowElevation = 8.dp,
            color = Color(0xFFFFFDF7),
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 218.dp)
        ) {
            if (!showBackSide) {
                NidCardFrontContent(member = member)
            } else {
                NidCardBackContent(member = member, myPaidTotal = myPaidTotal, myDueTotal = myDueTotal)
            }
        }
    }
}

@Composable
private fun NidCardFrontContent(member: MemberProfile) {
    Column(modifier = Modifier.fillMaxWidth()) {
        // Bangladesh NID-style top emblem band
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(Brush.horizontalGradient(listOf(RoyalBlueAccent, Color(0xFF1E448A))))
                .padding(horizontal = 14.dp, vertical = 10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                    Surface(shape = CircleShape, border = BorderStroke(1.2.dp, SacredGoldLight)) {
                        Image(
                            painter = painterResource(id = R.drawable.om_shiva_logo),
                            contentDescription = "Shiva Sangha Crest",
                            modifier = Modifier.size(34.dp).clip(CircleShape)
                        )
                    }
                    Spacer(Modifier.width(10.dp))
                    Column {
                        Text(
                            "শিব সংঘ সমিতি • SHIVA SANGHA",
                            color = SacredGoldLight,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            "সদস্য পরিচয়পত্র / MEMBER IDENTITY CARD",
                            color = Color.White.copy(alpha = 0.9f),
                            style = MaterialTheme.typography.labelSmall,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                Spacer(Modifier.width(6.dp))
                val pillLabel = if (member.approvalStatus == "APPROVED") member.status else member.approvalStatus
                StatusPill(pillLabel, pillLabel)
            }
        }
        // Saffron & Gold ribbon
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(3.5.dp)
                .background(Brush.horizontalGradient(listOf(SaffronPrimary, SacredGold, SaffronPrimary)))
        )

        // NID Body (Left Portrait + Blood Group, Right Structured Details)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(
                    Brush.verticalGradient(listOf(Color(0xFFFFFDF7), Color(0xFFFFF7E8)))
                )
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.Top
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    border = BorderStroke(1.5.dp, SacredGold),
                    color = WarmCreamSurface
                ) {
                    if (member.photoUrl.isNotBlank()) {
                        OmAsyncOrEncodedImage(
                            source = member.photoUrl,
                            contentDescription = member.fullName,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.size(width = 74.dp, height = 90.dp)
                        )
                    } else {
                        Box(
                            modifier = Modifier.size(width = 74.dp, height = 90.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                Icons.Default.Person,
                                contentDescription = null,
                                tint = RoyalBlueAccent,
                                modifier = Modifier.size(40.dp)
                            )
                        }
                    }
                }

                Surface(
                    color = ErrorCrimson,
                    shape = RoundedCornerShape(6.dp)
                ) {
                    Text(
                        "রক্ত: ${member.bloodGroup.ifBlank { "O+" }}",
                        color = Color.White,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                    )
                }
            }

            Spacer(Modifier.width(12.dp))

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text("নাম / Name", style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                Text(
                    member.fullName.ifBlank { "Shiva Sangha Member" },
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = Color(0xFF0F172A),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )

                Text("সদস্য নং / ID No", style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                Text(
                    member.membershipNumber.ifBlank { "OS-PENDING" },
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = ErrorCrimson
                )

                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("শ্রেণি / Category", style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                        Text(member.category, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold)
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text("যোগদান / Joined", style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                        Text(member.joiningDate.ifBlank { "-" }, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold)
                    }
                }

                Text(
                    "ফোন: ${member.phone.ifBlank { "-" }}",
                    style = MaterialTheme.typography.bodySmall,
                    color = RoyalBlueAccent,
                    fontWeight = FontWeight.Medium
                )
            }
        }

        // NID-style bottom micro-strip
        Surface(color = WarmCreamSurface, modifier = Modifier.fillMaxWidth()) {
            Text(
                "CR80 Smart NID Format (85.6mm × 54mm) • Shiva Sangha",
                style = MaterialTheme.typography.labelSmall,
                color = SaffronPrimary,
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 5.dp)
            )
        }
    }
}

@Composable
private fun NidCardBackContent(
    member: MemberProfile,
    myPaidTotal: Double,
    myDueTotal: Double
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(RoyalBlueAccent)
                .padding(horizontal = 14.dp, vertical = 8.dp)
        ) {
            Text(
                "যাচাইকরণ ও জরুরি তথ্য • VERIFICATION & DETAILS",
                color = SacredGoldLight,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold
            )
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(3.dp)
                .background(SacredGold)
        )

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(Color(0xFFFFFDF7))
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                Text("বর্তমান ঠিকানা / Address", style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                Text(
                    member.presentAddress.ifBlank { "Shiva Sangha Area" },
                    style = MaterialTheme.typography.bodySmall,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )

                Text("পেশা / জরুরি যোগাযোগ", style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                Text(
                    listOfNotNull(
                        member.occupation.takeIf { it.isNotBlank() },
                        member.emergencyContact.takeIf { it.isNotBlank() }
                    ).joinToString(" • ").ifBlank { member.phone.ifBlank { "-" } },
                    style = MaterialTheme.typography.bodySmall,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )

                Surface(
                    color = WarmCreamSurface,
                    shape = RoundedCornerShape(8.dp),
                    border = BorderStroke(0.8.dp, SoftGoldBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp)) {
                        Text(
                            "চাঁদা জমা: ${formatCurrency(myPaidTotal)}",
                            style = MaterialTheme.typography.labelSmall,
                            color = SuccessGreen,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            "বকেয়া: ${formatCurrency(myDueTotal)}",
                            style = MaterialTheme.typography.labelSmall,
                            color = if (myDueTotal > 0) ErrorCrimson else TextSecondary,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }

            Spacer(Modifier.width(12.dp))

            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                if (member.approvalStatus == "APPROVED") {
                    val qrBitmap = remember(member.id, member.membershipNumber, member.qrToken) {
                        val payload = QrCodeUtils.buildMemberQrPayload(member.id, member.membershipNumber, member.qrToken)
                        QrCodeUtils.generateQrBitmap(payload, 320).asImageBitmap()
                    }
                    Surface(
                        color = Color.White,
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, SoftGoldBorder)
                    ) {
                        Image(
                            bitmap = qrBitmap,
                            contentDescription = "Member Verification QR",
                            modifier = Modifier.size(102.dp).padding(6.dp)
                        )
                    }
                    Spacer(Modifier.height(4.dp))
                    Text("SCAN TO VERIFY", style = MaterialTheme.typography.labelSmall, color = RoyalBlueAccent, fontWeight = FontWeight.Bold)
                } else {
                    Surface(
                        color = ErrorCrimsonBg,
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, ErrorCrimson.copy(alpha = 0.35f)),
                        modifier = Modifier.size(102.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(8.dp)) {
                            Text(
                                "অনুমোদনের পর QR সক্রিয় হবে",
                                style = MaterialTheme.typography.labelSmall,
                                color = ErrorCrimson
                            )
                        }
                    }
                }
            }
        }

        Surface(color = SuccessGreenBg.copy(alpha = 0.55f), modifier = Modifier.fillMaxWidth()) {
            Text(
                "কার্ডটি শিব সংঘ সমিতির সম্পত্তি • ID: ${member.membershipNumber.ifBlank { "-" }}",
                style = MaterialTheme.typography.labelSmall,
                color = RoyalBlueAccent,
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 5.dp)
            )
        }
    }
}
