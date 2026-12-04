package com.example.ui.screens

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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.localization.LocalAppStrings
import com.example.model.MemberProfile
import com.example.model.OrgPermission
import com.example.ui.components.OmAsyncOrEncodedImage
import com.example.ui.components.OmCard
import com.example.ui.components.OmTopBar
import com.example.ui.components.QrScannerPanel
import com.example.ui.components.StatusPill
import com.example.ui.components.formatCurrency
import com.example.ui.theme.IvoryBackground
import com.example.ui.theme.RoyalBlueAccent
import com.example.ui.theme.SacredGold
import com.example.ui.theme.SacredGoldLight
import com.example.ui.theme.SaffronPrimary
import com.example.ui.theme.SuccessGreen
import com.example.ui.theme.TextSecondary
import com.example.util.PdfGenerator
import com.example.util.QrCodeUtils
import com.example.viewmodel.OmShivaViewModel
import com.example.viewmodel.UiState
import kotlinx.coroutines.launch

@Composable
fun DigitalCardScreen(
    vm: OmShivaViewModel,
    onBack: () -> Unit
) {
    val strings = LocalAppStrings.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val access by vm.accessContext.collectAsState()
    val membersState by vm.membersState.collectAsState()
    val chandaList by vm.monthlyChandaList.collectAsState()

    val myMember = ((membersState as? UiState.Success)?.data ?: emptyList())
        .firstOrNull { it.userId == vm.currentUserId }
    val myChandas = chandaList.filter { it.memberUid == vm.currentUserId }
    val myPaid = myChandas.filter { it.status == "PAID" }.sumOf { if (it.paidAmount > 0) it.paidAmount else it.amount }
    val myDue = myChandas.filter { it.status == "DUE" || it.status == "PENDING_VERIFICATION" }.sumOf { it.amount }

    var showScanner by remember { mutableStateOf(false) }
    var showEditProfileDialog by remember { mutableStateOf(false) }
    var verifiedResult by remember { mutableStateOf<MemberProfile?>(null) }
    var scanStatusMessage by remember { mutableStateOf<String?>(null) }

    val canSeePrivateDetails = access.has(OrgPermission.MANAGE_MEMBERS) || access.has(OrgPermission.APPROVE_MEMBERS)

    Scaffold(
        containerColor = IvoryBackground,
        topBar = { OmTopBar(title = strings.digitalIdCard, onBack = onBack) }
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
                            "আপনার ডিজিটাল আইডি কার্ড পেতে নিচের বাটনে ক্লিক করে আপনার সদস্য প্রোফাইল তথ্য (নাম, ফোন, রক্তের গ্রুপ, ছবি) সংরক্ষণ করুন।",
                            style = MaterialTheme.typography.bodyMedium,
                            color = TextSecondary
                        )
                        Button(
                            onClick = { showEditProfileDialog = true },
                            modifier = Modifier.fillMaxWidth(),
                            colors = ButtonDefaults.buttonColors(containerColor = SaffronPrimary)
                        ) {
                            Icon(Icons.Default.Edit, contentDescription = null)
                            Spacer(Modifier.width(8.dp))
                            Text(strings.updateMyProfile)
                        }
                    }
                }
            } else {
                // Live Digital Membership ID Card (shows live preview even while PENDING, QR activates on APPROVED)
                DigitalIdCardView(
                    member = myMember,
                    myPaidTotal = myPaid,
                    myDueTotal = myDue
                )

                Button(
                    onClick = { showEditProfileDialog = true },
                    modifier = Modifier.fillMaxWidth(),
                    colors = ButtonDefaults.buttonColors(containerColor = RoyalBlueAccent)
                ) {
                    Icon(Icons.Default.Edit, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text(strings.updateMyProfile)
                }

                if (myMember.approvalStatus == "APPROVED") {
                    Button(
                        onClick = {
                            val res = PdfGenerator.exportMembershipCardPdf(context, myMember)
                            res.onSuccess { PdfGenerator.sharePdf(context, it) }
                                .onFailure { vm.showMessage("Export failed: ${it.localizedMessage}") }
                        },
                        modifier = Modifier.fillMaxWidth(),
                        colors = ButtonDefaults.buttonColors(containerColor = SaffronPrimary)
                    ) {
                        Icon(Icons.Default.Download, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text("Download / Share Card PDF")
                    }
                } else {
                    Text(
                        "আপনার প্রোফাইল তথ্য সংরক্ষিত আছে। অ্যাডমিন অনুমোদনের সাথে সাথে অফিসিয়াল QR ভেরিফিকেশন ও PDF কার্ড সক্রিয় হবে।",
                        style = MaterialTheme.typography.bodyMedium,
                        color = TextSecondary
                    )
                }
            }

            // QR Verification Section
            OutlinedButton(
                onClick = {
                    verifiedResult = null
                    scanStatusMessage = null
                    showScanner = !showScanner
                },
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(Icons.Default.QrCodeScanner, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text(strings.scanQr)
            }

            if (showScanner) {
                QrScannerPanel(
                    onQrScanned = { raw ->
                        showScanner = false
                        val parsed = QrCodeUtils.parseMemberQrPayload(raw)
                        if (parsed == null) {
                            scanStatusMessage = "Invalid Om Shiva QR code."
                        } else {
                            scope.launch {
                                val res = vm.verifyMemberQr(parsed.memberId, parsed.qrToken)
                                res.onSuccess { found ->
                                    if (found != null) {
                                        verifiedResult = found
                                        scanStatusMessage = "Verified Member"
                                    } else {
                                        scanStatusMessage = "Member verification failed or unauthorized."
                                    }
                                }.onFailure {
                                    scanStatusMessage = "Verification restricted: Only authorized administrators can verify other members' private profiles."
                                }
                            }
                        }
                    },
                    onCancel = { showScanner = false }
                )
            }

            if (scanStatusMessage != null) {
                OmCard {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.Verified, contentDescription = null, tint = if (verifiedResult != null) SuccessGreen else SaffronPrimary)
                            Spacer(Modifier.width(8.dp))
                            Text(scanStatusMessage ?: "", style = MaterialTheme.typography.titleMedium)
                        }
                        if (verifiedResult != null) {
                            val v = verifiedResult!!
                            Spacer(Modifier.height(8.dp))
                            Text("Name: ${v.fullName}", style = MaterialTheme.typography.bodyLarge)
                            Text("Membership No: ${v.membershipNumber} (${v.status})", style = MaterialTheme.typography.bodyMedium)
                            if (canSeePrivateDetails || v.userId == vm.currentUserId) {
                                Text("Phone: ${v.phone}", style = MaterialTheme.typography.bodyMedium)
                                Text("Blood Group: ${v.bloodGroup}", style = MaterialTheme.typography.bodyMedium)
                                Text("Address: ${v.presentAddress}", style = MaterialTheme.typography.bodyMedium)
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
    Surface(
        shape = RoundedCornerShape(24.dp),
        border = BorderStroke(2.dp, SacredGold),
        shadowElevation = 8.dp,
        modifier = modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.background(
                Brush.linearGradient(
                    listOf(RoyalBlueAccent, Color(0xFF1F4D96), Color(0xFF0E254D))
                )
            )
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(18.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Image(
                        painter = painterResource(id = R.drawable.om_shiva_logo),
                        contentDescription = "Om Shiva",
                        modifier = Modifier
                            .size(44.dp)
                            .clip(CircleShape)
                    )
                    Spacer(Modifier.width(10.dp))
                    Column {
                        Text("OM SHIVA SAMITY", color = SacredGoldLight, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        Text("Digital Member Identity Card", color = Color.White.copy(alpha = 0.8f), style = MaterialTheme.typography.labelSmall)
                    }
                }
                StatusPill(
                    if (member.approvalStatus == "APPROVED") member.status else member.approvalStatus,
                    if (member.approvalStatus == "APPROVED") member.status else member.approvalStatus
                )
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 18.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(shape = CircleShape, border = BorderStroke(2.dp, SacredGold)) {
                    if (member.photoUrl.isNotBlank()) {
                        OmAsyncOrEncodedImage(
                            source = member.photoUrl,
                            contentDescription = member.fullName,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .size(74.dp)
                                .clip(CircleShape)
                        )
                    } else {
                        Box(
                            modifier = Modifier
                                .size(74.dp)
                                .background(SacredGoldLight),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Default.Person, contentDescription = null, tint = RoyalBlueAccent, modifier = Modifier.size(38.dp))
                        }
                    }
                }
                Spacer(Modifier.width(14.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(member.fullName, color = Color.White, style = MaterialTheme.typography.titleLarge)
                    Text("No: ${member.membershipNumber}", color = SacredGoldLight, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                    Text("Phone: ${member.phone.ifBlank { "-" }}", color = Color.White.copy(alpha = 0.85f), style = MaterialTheme.typography.labelSmall)
                    Text("Category: ${member.category} • Blood: ${member.bloodGroup}", color = Color.White.copy(alpha = 0.85f), style = MaterialTheme.typography.labelSmall)
                    if (member.occupation.isNotBlank()) {
                        Text("Occupation: ${member.occupation}", color = Color.White.copy(alpha = 0.75f), style = MaterialTheme.typography.labelSmall)
                    }
                }
            }

            Spacer(Modifier.height(12.dp))

            Surface(
                color = Color.White.copy(alpha = 0.14f),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 18.dp)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("চাঁদা জমা: ${formatCurrency(myPaidTotal)}", color = Color.White, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                    Text("বকেয়া: ${formatCurrency(myDueTotal)}", color = SacredGoldLight, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                }
            }

            Spacer(Modifier.height(14.dp))

            if (member.approvalStatus == "APPROVED") {
                val qrBitmap = remember(member.id, member.membershipNumber, member.qrToken) {
                    val payload = QrCodeUtils.buildMemberQrPayload(member.id, member.membershipNumber, member.qrToken)
                    QrCodeUtils.generateQrBitmap(payload, 340).asImageBitmap()
                }
                Surface(
                    color = Color.White,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .align(Alignment.CenterHorizontally)
                        .padding(bottom = 18.dp)
                ) {
                    Image(
                        bitmap = qrBitmap,
                        contentDescription = "Member Verification QR",
                        modifier = Modifier
                            .size(144.dp)
                            .padding(10.dp)
                    )
                }
            } else {
                Spacer(Modifier.height(10.dp))
            }
        }
    }
}
