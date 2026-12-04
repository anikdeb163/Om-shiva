package com.example.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.QrCode2
import androidx.compose.material.icons.filled.ReceiptLong
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.TableChart
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.ScrollableTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.localization.LocalAppStrings
import com.example.model.MemberProfile
import com.example.model.MonthlyChandaRecord
import com.example.model.OrgPermission
import com.example.model.PaymentSettingsDoc
import com.example.ui.components.ConfirmActionDialog
import com.example.ui.components.EmptyStateView
import com.example.ui.components.OmAsyncOrEncodedImage
import com.example.ui.components.OmCard
import com.example.ui.components.OmTopBar
import com.example.ui.components.StatusPill
import com.example.ui.components.formatCurrency
import com.example.ui.theme.ErrorCrimson
import com.example.ui.theme.IvoryBackground
import com.example.ui.theme.RoyalBlueAccent
import com.example.ui.theme.SacredGold
import com.example.ui.theme.SaffronPrimary
import com.example.ui.theme.SuccessGreen
import com.example.ui.theme.TextSecondary
import com.example.util.ExcelGenerator
import com.example.util.PdfGenerator
import com.example.util.QrCodeUtils
import com.example.viewmodel.OmShivaViewModel
import com.example.viewmodel.UiState

@Composable
fun MonthlyChandaScreen(
    vm: OmShivaViewModel,
    onBack: () -> Unit
) {
    val strings = LocalAppStrings.current
    val context = LocalContext.current
    val access by vm.accessContext.collectAsState()
    val chandaList by vm.monthlyChandaList.collectAsState()
    val paymentSettings by vm.paymentSettings.collectAsState()
    val membersState by vm.membersState.collectAsState()

    val canManageChanda = access.has(OrgPermission.MANAGE_FINANCE) ||
        access.has(OrgPermission.APPROVE_TRANSACTIONS) ||
        access.has(OrgPermission.MANAGE_DONATIONS)
    val canCustomizePayment = canManageChanda || access.has(OrgPermission.MANAGE_SETTINGS)

    val allMembers = (membersState as? UiState.Success)?.data ?: emptyList()
    val myMember = allMembers.firstOrNull { it.userId == vm.currentUserId }
    val myRecords = remember(chandaList, vm.currentUserId) {
        chandaList.filter { it.memberUid == vm.currentUserId }
    }

    var selectedTab by remember { mutableIntStateOf(if (canManageChanda) 1 else 0) }
    var searchQuery by remember { mutableStateOf("") }
    var showPaymentDialog by remember { mutableStateOf(false) }
    var showGenerateDialog by remember { mutableStateOf(false) }
    var editingChanda by remember { mutableStateOf<MonthlyChandaRecord?>(null) }
    var selectedMemberLedger by remember { mutableStateOf<MemberProfile?>(null) }
    var deletingRecord by remember { mutableStateOf<MonthlyChandaRecord?>(null) }

    val defaultRate = paymentSettings?.defaultMonthlyChanda?.takeIf { it > 0 } ?: 200.0

    Scaffold(
        containerColor = IvoryBackground,
        topBar = {
            OmTopBar(
                title = strings.monthlyChandaTitle,
                onBack = onBack,
                actions = {
                    val exportList = if (canManageChanda && selectedTab == 1) chandaList else myRecords
                    if (exportList.isNotEmpty()) {
                        IconButton(onClick = {
                            PdfGenerator.exportMonthlyChandaPdf(context, exportList)
                                .onSuccess { PdfGenerator.sharePdf(context, it) }
                                .onFailure { vm.showMessage("PDF error: ${it.localizedMessage}") }
                        }) {
                            Icon(Icons.Default.PictureAsPdf, contentDescription = strings.exportPdf, tint = SaffronPrimary)
                        }
                        IconButton(onClick = {
                            ExcelGenerator.exportMonthlyChandaExcel(context, exportList)
                                .onSuccess { ExcelGenerator.shareExcel(context, it) }
                                .onFailure { vm.showMessage("Excel error: ${it.localizedMessage}") }
                        }) {
                            Icon(Icons.Default.TableChart, contentDescription = strings.exportExcel, tint = RoyalBlueAccent)
                        }
                    }
                    if (canCustomizePayment) {
                        IconButton(onClick = { showPaymentDialog = true }) {
                            Icon(Icons.Default.Settings, contentDescription = strings.paymentSettingsTitle, tint = RoyalBlueAccent)
                        }
                    }
                }
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
        ) {
            if (canManageChanda) {
                ScrollableTabRow(selectedTabIndex = selectedTab, edgePadding = 16.dp) {
                    Tab(selected = selectedTab == 0, onClick = { selectedTab = 0 }, text = { Text("আমার চাঁদা", maxLines = 1) })
                    Tab(selected = selectedTab == 1, onClick = { selectedTab = 1 }, text = { Text("সদস্যদের হিসাব ও আদায়", maxLines = 1) })
                }
            }

            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // Payment Methods & QR Card (Visible to everyone, editable by Admin)
                item {
                    PaymentMethodsAndQrCard(
                        settings = paymentSettings,
                        canCustomize = canCustomizePayment,
                        onCopy = { label, text ->
                            val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                            cm.setPrimaryClip(ClipData.newPlainText(label, text))
                            vm.showMessage("$label কপি করা হয়েছে")
                        },
                        onCustomize = { showPaymentDialog = true }
                    )
                }

                if (!canManageChanda || selectedTab == 0) {
                    // Personal Chanda Account & History
                    val myPaid = myRecords.filter { it.status == "PAID" }.sumOf { if (it.paidAmount > 0) it.paidAmount else it.amount }
                    val myDue = myRecords.filter { it.status == "DUE" || it.status == "PENDING_VERIFICATION" }.sumOf { it.amount }

                    item {
                        OmCard {
                            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                Text("আমার নিজস্ব চাঁদার হিসাব", style = MaterialTheme.typography.titleMedium, color = RoyalBlueAccent)
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                    Column {
                                        Text("মোট পরিশোধিত", style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                                        Text(formatCurrency(myPaid), style = MaterialTheme.typography.titleLarge, color = SuccessGreen, fontWeight = FontWeight.Bold)
                                    }
                                    Column(horizontalAlignment = Alignment.End) {
                                        Text("মোট বকেয়া", style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                                        Text(formatCurrency(myDue), style = MaterialTheme.typography.titleLarge, color = ErrorCrimson, fontWeight = FontWeight.Bold)
                                    }
                                }
                                Button(
                                    onClick = {
                                        editingChanda = MonthlyChandaRecord(
                                            memberId = myMember?.id ?: vm.currentUserId,
                                            memberUid = vm.currentUserId,
                                            memberNumber = myMember?.membershipNumber.orEmpty(),
                                            memberName = myMember?.fullName ?: access.userAccount?.displayName.orEmpty(),
                                            memberPhone = myMember?.phone ?: access.userAccount?.phone.orEmpty(),
                                            amount = defaultRate,
                                            status = "PENDING_VERIFICATION"
                                        )
                                    },
                                    modifier = Modifier.fillMaxWidth(),
                                    colors = ButtonDefaults.buttonColors(containerColor = SaffronPrimary)
                                ) {
                                    Icon(Icons.Default.Add, contentDescription = null)
                                    Spacer(Modifier.width(6.dp))
                                    Text("নতুন মাসের চাঁদা পরিশোধ / জমা দিন")
                                }
                            }
                        }
                    }

                    if (myRecords.isEmpty()) {
                        item { EmptyStateView("আপনার কোনো মাসিক চাঁদার রেকর্ড এখনো নেই।") }
                    } else {
                        items(myRecords, key = { it.id }) { rec ->
                            OmCard {
                                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                        Text(rec.monthLabel.ifBlank { rec.monthKey }, style = MaterialTheme.typography.titleMedium)
                                        StatusPill(rec.status, rec.status)
                                    }
                                    Text(
                                        "নির্ধারিত: ${formatCurrency(rec.amount)} • জমা: ${formatCurrency(rec.paidAmount)}",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = TextSecondary
                                    )
                                    if (rec.paymentMethod.isNotBlank() || rec.transactionId.isNotBlank()) {
                                        Text("মাধ্যম: ${rec.paymentMethod} • Tx: ${rec.transactionId.ifBlank { "-" }}", style = MaterialTheme.typography.labelSmall, color = RoyalBlueAccent)
                                    }
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 6.dp)) {
                                        if (rec.status == "DUE") {
                                            Button(onClick = { editingChanda = rec }) {
                                                Text("এখনই পেমেন্ট জমা দিন")
                                            }
                                        }
                                        if (rec.status == "PAID") {
                                            OutlinedButton(onClick = {
                                                PdfGenerator.exportChandaReceiptPdf(context, rec)
                                                    .onSuccess { PdfGenerator.sharePdf(context, it) }
                                            }) {
                                                Icon(Icons.Default.ReceiptLong, contentDescription = null, modifier = Modifier.size(16.dp))
                                                Spacer(Modifier.width(4.dp))
                                                Text("রসিদ PDF")
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                } else {
                    // Admin All Members Collection & Per-Member Account Tracking
                    val totalCollected = chandaList.filter { it.status == "PAID" }.sumOf { if (it.paidAmount > 0) it.paidAmount else it.amount }
                    val totalDue = chandaList.filter { it.status == "DUE" || it.status == "PENDING_VERIFICATION" }.sumOf { it.amount }
                    val pendingVerifications = chandaList.filter { it.status == "PENDING_VERIFICATION" }

                    item {
                        OmCard {
                            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                Text("সমিতির মাসিক চাঁদা কার্যক্রম", style = MaterialTheme.typography.titleMedium, color = RoyalBlueAccent)
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                    Column {
                                        Text("মোট আদায়", style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                                        Text(formatCurrency(totalCollected), style = MaterialTheme.typography.titleMedium, color = SuccessGreen, fontWeight = FontWeight.Bold)
                                    }
                                    Column {
                                        Text("মোট বকেয়া", style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                                        Text(formatCurrency(totalDue), style = MaterialTheme.typography.titleMedium, color = ErrorCrimson, fontWeight = FontWeight.Bold)
                                    }
                                    Column(horizontalAlignment = Alignment.End) {
                                        Text("যাচাই বাকি", style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                                        Text(pendingVerifications.size.toString(), style = MaterialTheme.typography.titleMedium, color = SaffronPrimary, fontWeight = FontWeight.Bold)
                                    }
                                }
                                Button(
                                    onClick = { showGenerateDialog = true },
                                    modifier = Modifier.fillMaxWidth(),
                                    colors = ButtonDefaults.buttonColors(containerColor = SaffronPrimary)
                                ) {
                                    Icon(Icons.Default.Add, contentDescription = null)
                                    Spacer(Modifier.width(6.dp))
                                    Text("সকল সদস্যের নতুন মাসের চাঁদা জেনারেট করুন")
                                }
                            }
                        }
                    }

                    if (pendingVerifications.isNotEmpty()) {
                        item {
                            Text("পেমেন্ট যাচাইয়ের অপেক্ষায় (${pendingVerifications.size})", style = MaterialTheme.typography.titleMedium, color = SaffronPrimary)
                        }
                        items(pendingVerifications, key = { "pv_${it.id}" }) { pv ->
                            OmCard {
                                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                        Text("${pv.memberName} (${pv.monthLabel})", style = MaterialTheme.typography.titleSmall)
                                        StatusPill(pv.status, pv.status)
                                    }
                                    Text("পরিমাণ: ${formatCurrency(pv.amount)} • ${pv.paymentMethod} • Tx: ${pv.transactionId.ifBlank { "-" }}", style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 6.dp)) {
                                        Button(onClick = { vm.verifyMonthlyChanda(pv, true) }) {
                                            Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(16.dp))
                                            Spacer(Modifier.width(4.dp))
                                            Text("অনুমোদন (PAID)")
                                        }
                                        OutlinedButton(onClick = { vm.verifyMonthlyChanda(pv, false) }) {
                                            Icon(Icons.Default.Close, contentDescription = null, modifier = Modifier.size(16.dp))
                                            Spacer(Modifier.width(4.dp))
                                            Text("বকেয়া রাখুন")
                                        }
                                    }
                                }
                            }
                        }
                    }

                    item {
                        OutlinedTextField(
                            value = searchQuery,
                            onValueChange = { searchQuery = it },
                            placeholder = { Text("সদস্যের নাম, আইডি বা ফোন খুঁজুন...") },
                            leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }

                    val filteredMembers = allMembers.filter { m ->
                        searchQuery.isBlank() ||
                            m.fullName.contains(searchQuery, ignoreCase = true) ||
                            m.membershipNumber.contains(searchQuery, ignoreCase = true) ||
                            m.phone.contains(searchQuery, ignoreCase = true)
                    }

                    if (filteredMembers.isEmpty()) {
                        item { EmptyStateView("কোনো সদস্য পাওয়া যায়নি।") }
                    } else {
                        items(filteredMembers, key = { it.id }) { member ->
                            val memberRecs = chandaList.filter { it.memberId == member.id || (member.userId.isNotBlank() && it.memberUid == member.userId) }
                            val mPaid = memberRecs.filter { it.status == "PAID" }.sumOf { if (it.paidAmount > 0) it.paidAmount else it.amount }
                            val mDue = memberRecs.filter { it.status == "DUE" || it.status == "PENDING_VERIFICATION" }.sumOf { it.amount }
                            val dueMonths = memberRecs.count { it.status == "DUE" }

                            OmCard(onClick = { selectedMemberLedger = member }) {
                                Row(
                                    modifier = Modifier.padding(14.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(member.fullName, style = MaterialTheme.typography.titleMedium)
                                        Text("${member.membershipNumber} • ${member.phone}", style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                                        Text(
                                            "পরিশোধ: ${formatCurrency(mPaid)} • বকেয়া: ${formatCurrency(mDue)} ($dueMonths মাস)",
                                            style = MaterialTheme.typography.labelMedium,
                                            color = if (mDue > 0) ErrorCrimson else SuccessGreen,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                    }
                                    OutlinedButton(onClick = {
                                        editingChanda = MonthlyChandaRecord(
                                            memberId = member.id,
                                            memberUid = member.userId,
                                            memberNumber = member.membershipNumber,
                                            memberName = member.fullName,
                                            memberPhone = member.phone,
                                            amount = defaultRate,
                                            status = "PAID"
                                        )
                                    }) {
                                        Text("+ আদায়")
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showPaymentDialog) {
        PaymentSettingsDialog(
            initial = paymentSettings,
            onDismiss = { showPaymentDialog = false },
            onSave = { doc, uri ->
                vm.savePaymentSettings(doc, uri)
                showPaymentDialog = false
            }
        )
    }

    if (showGenerateDialog) {
        GenerateMonthlyChandaDialog(
            defaultRate = defaultRate,
            onDismiss = { showGenerateDialog = false },
            onGenerate = { key, label, amt ->
                vm.generateMonthlyChandaForMonth(key, label, amt)
                showGenerateDialog = false
            }
        )
    }

    if (editingChanda != null) {
        ChandaEntryDialog(
            initial = editingChanda!!,
            isAdmin = canManageChanda,
            settings = paymentSettings,
            onDismiss = { editingChanda = null },
            onSave = { rec ->
                vm.saveMonthlyChanda(rec)
                editingChanda = null
            }
        )
    }

    if (selectedMemberLedger != null) {
        val m = selectedMemberLedger!!
        val recs = chandaList.filter { it.memberId == m.id || (m.userId.isNotBlank() && it.memberUid == m.userId) }
        MemberChandaLedgerDialog(
            member = m,
            records = recs,
            isAdmin = canManageChanda,
            onDismiss = { selectedMemberLedger = null },
            onAddNew = {
                editingChanda = MonthlyChandaRecord(
                    memberId = m.id,
                    memberUid = m.userId,
                    memberNumber = m.membershipNumber,
                    memberName = m.fullName,
                    memberPhone = m.phone,
                    amount = defaultRate,
                    status = "PAID"
                )
            },
            onEditRecord = { editingChanda = it },
            onDeleteRecord = { deletingRecord = it }
        )
    }

    if (deletingRecord != null) {
        ConfirmActionDialog(
            title = "চাঁদার রেকর্ড মুছে ফেলুন",
            message = "${deletingRecord!!.memberName} (${deletingRecord!!.monthLabel})-এর চাঁদার হিসাব মুছে ফেলতে চান?",
            confirmLabel = strings.delete,
            isDestructive = true,
            onConfirm = {
                vm.deleteMonthlyChanda(deletingRecord!!.id)
                deletingRecord = null
            },
            onDismiss = { deletingRecord = null }
        )
    }
}

@Composable
private fun PaymentMethodsAndQrCard(
    settings: PaymentSettingsDoc?,
    canCustomize: Boolean,
    onCopy: (String, String) -> Unit,
    onCustomize: () -> Unit
) {
    val qrText = remember(settings) { if (settings != null) buildPaymentQrText(settings) else "" }
    OmCard {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.QrCode2, contentDescription = null, tint = SaffronPrimary)
                    Spacer(Modifier.width(8.dp))
                    Text("ব্যাংকিং নম্বর ও পেমেন্ট QR কোড", style = MaterialTheme.typography.titleMedium, color = RoyalBlueAccent)
                }
                if (canCustomize) {
                    OutlinedButton(onClick = onCustomize) {
                        Text("কাস্টমাইজ")
                    }
                }
            }

            if (settings == null || (settings.bkashNumber.isBlank() && settings.nagadNumber.isBlank() && settings.rocketNumber.isBlank() && settings.bankAccountNumber.isBlank() && settings.paymentQrImageUrl.isBlank() && settings.qrPayloadText.isBlank())) {
                Text(
                    "এডমিন এখনো অনলাইন ব্যাংকিং নম্বর বা QR কোড যোগ করেননি।",
                    style = MaterialTheme.typography.bodyMedium,
                    color = TextSecondary
                )
            } else {
                Text(
                    "মাসিক চাঁদার হার: ${formatCurrency(settings.defaultMonthlyChanda)}",
                    style = MaterialTheme.typography.labelLarge,
                    color = SaffronPrimary,
                    fontWeight = FontWeight.Bold
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        if (settings.bkashNumber.isNotBlank()) CopyableNumberRow("bKash", settings.bkashNumber, onCopy)
                        if (settings.nagadNumber.isNotBlank()) CopyableNumberRow("Nagad", settings.nagadNumber, onCopy)
                        if (settings.rocketNumber.isNotBlank()) CopyableNumberRow("Rocket", settings.rocketNumber, onCopy)
                        if (settings.bankAccountNumber.isNotBlank()) {
                            Text(
                                "ব্যাংক: ${settings.bankName}\nনাম: ${settings.bankAccountName}\nA/C: ${settings.bankAccountNumber} (${settings.bankBranchOrRouting})",
                                style = MaterialTheme.typography.bodySmall,
                                color = TextSecondary
                            )
                        }
                        if (settings.paymentInstructions.isNotBlank()) {
                            Text(settings.paymentInstructions, style = MaterialTheme.typography.labelSmall, color = RoyalBlueAccent)
                        }
                    }

                    if (settings.paymentQrImageUrl.isNotBlank()) {
                        Surface(shape = RoundedCornerShape(12.dp), shadowElevation = 2.dp, color = Color.White) {
                            OmAsyncOrEncodedImage(
                                source = settings.paymentQrImageUrl,
                                contentDescription = "Payment QR",
                                contentScale = ContentScale.Fit,
                                modifier = Modifier
                                    .size(116.dp)
                                    .padding(6.dp)
                                    .clip(RoundedCornerShape(8.dp))
                            )
                        }
                    } else if (qrText.isNotBlank()) {
                        val qrBmp = remember(qrText) { QrCodeUtils.generateQrBitmap(qrText, 280).asImageBitmap() }
                        Surface(shape = RoundedCornerShape(12.dp), shadowElevation = 2.dp, color = Color.White) {
                            Image(
                                bitmap = qrBmp,
                                contentDescription = "Payment QR",
                                modifier = Modifier
                                    .size(116.dp)
                                    .padding(6.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CopyableNumberRow(label: String, number: String, onCopy: (String, String) -> Unit) {
    Surface(color = Color(0xFFF6F7FB), shape = RoundedCornerShape(8.dp), modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text("$label: $number", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
            IconButton(onClick = { onCopy(label, number) }, modifier = Modifier.size(32.dp)) {
                Icon(Icons.Default.ContentCopy, contentDescription = "Copy $label", tint = RoyalBlueAccent, modifier = Modifier.size(16.dp))
            }
        }
    }
}
