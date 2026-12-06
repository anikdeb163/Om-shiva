package com.example.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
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
import androidx.compose.material.icons.filled.Gavel
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.QrCode2
import androidx.compose.material.icons.filled.ReceiptLong
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.TableChart
import androidx.compose.material3.AlertDialog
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
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.localization.LocalAppStrings
import com.example.model.MemberProfile
import com.example.model.MonthlyChandaRecord
import com.example.model.OrgPermission
import com.example.model.PaymentSettingsDoc
import com.example.model.collectedAmount
import com.example.model.effectiveFine
import com.example.model.isPaidStatus
import com.example.model.isPendingVerification
import com.example.model.isUnpaidDue
import com.example.model.totalPayable
import com.example.ui.components.ConfirmActionDialog
import com.example.ui.components.EmptyStateView
import com.example.ui.components.OmAsyncOrEncodedImage
import com.example.ui.components.OmCard
import com.example.ui.components.OmTopBar
import com.example.ui.components.StatusPill
import com.example.ui.components.formatCurrency
import com.example.ui.components.formatDateOnly
import com.example.ui.theme.ErrorCrimson
import com.example.ui.theme.ErrorCrimsonBg
import com.example.ui.theme.IvoryBackground
import com.example.ui.theme.RoyalBlueAccent
import com.example.ui.theme.SaffronPrimary
import com.example.ui.theme.SuccessGreen
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.WarningAmber
import com.example.util.ExcelGenerator
import com.example.util.PdfGenerator
import com.example.util.QrCodeUtils
import com.example.viewmodel.OmShivaViewModel
import com.example.viewmodel.UiState

@Composable
fun MonthlyChandaScreen(
    vm: OmShivaViewModel,
    onBack: () -> Unit,
    onNavigate: (String) -> Unit = {}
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
    var showIndividualPicker by remember { mutableStateOf(false) }
    var editingChanda by remember { mutableStateOf<MonthlyChandaRecord?>(null) }
    var selectedMemberLedger by remember { mutableStateOf<MemberProfile?>(null) }
    var deletingRecord by remember { mutableStateOf<MonthlyChandaRecord?>(null) }
    var rejectingPayment by remember { mutableStateOf<MonthlyChandaRecord?>(null) }
    var waivingFineRecord by remember { mutableStateOf<MonthlyChandaRecord?>(null) }

    val defaultRate = paymentSettings?.defaultMonthlyChanda?.takeIf { it > 0 } ?: 200.0
    val defaultDueDay = paymentSettings?.installmentDueDay?.coerceIn(1, 28) ?: 10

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
            com.example.ui.components.ChandaLedgerQuickTabs(
                activeIndex = 1,
                onNavigate = onNavigate
            )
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
                item {
                    com.example.ui.components.PaymentMethodsAndQrCard(
                        settings = paymentSettings,
                        canCustomize = canCustomizePayment,
                        showMonthlyMeta = true,
                        onCopy = { label, text ->
                            val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                            cm.setPrimaryClip(ClipData.newPlainText(label, text))
                            vm.showMessage("$label কপি করা হয়েছে")
                        },
                        onCustomize = { showPaymentDialog = true }
                    )
                }

                if (!canManageChanda || selectedTab == 0) {
                    val myPaid = myRecords.filter { it.isPaidStatus() }.sumOf { it.collectedAmount() }
                    val myDue = myRecords.filter { it.isUnpaidDue() || it.isPendingVerification() }.sumOf { it.totalPayable() }
                    val myFine = myRecords.filter { it.isUnpaidDue() || it.isPendingVerification() }.sumOf { it.effectiveFine() }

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
                                        Text("মোট বকেয়া (জরিমানাসহ)", style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                                        Text(formatCurrency(myDue), style = MaterialTheme.typography.titleLarge, color = ErrorCrimson, fontWeight = FontWeight.Bold)
                                        if (myFine > 0.0) {
                                            Text("এর মধ্যে জরিমানা: ${formatCurrency(myFine)}", style = MaterialTheme.typography.labelSmall, color = ErrorCrimson)
                                        }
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
                                            status = "PENDING"
                                        )
                                    },
                                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("pay_new_chanda_btn"),
                                    colors = ButtonDefaults.buttonColors(containerColor = SaffronPrimary)
                                ) {
                                    Icon(Icons.Default.Add, contentDescription = null)
                                    Spacer(Modifier.width(6.dp))
                                    Text("নতুন মাসের চাঁদা পরিশোধ / জমা দিন")
                                }
                                if (myRecords.isNotEmpty()) {
                                    OutlinedButton(
                                        onClick = {
                                            PdfGenerator.exportMonthlyChandaPdf(
                                                context = context,
                                                records = myRecords,
                                                reportTitle = "আমার মাসিক চাঁদা মিনি স্টেটমেন্ট"
                                            ).onSuccess { PdfGenerator.sharePdf(context, it) }
                                                .onFailure { vm.showMessage("PDF error: ${it.localizedMessage}") }
                                        },
                                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("my_chanda_mini_statement_btn")
                                    ) {
                                        Icon(Icons.Default.PictureAsPdf, contentDescription = null, tint = SaffronPrimary)
                                        Spacer(Modifier.width(6.dp))
                                        Text("মিনি স্টেটমেন্ট PDF ডাউনলোড")
                                    }
                                }
                            }
                        }
                    }

                    if (myRecords.isEmpty()) {
                        item { EmptyStateView("আপনার কোনো মাসিক চাঁদার রেকর্ড এখনো নেই।") }
                    } else {
                        items(myRecords, key = { it.id }) { rec ->
                            val fine = rec.effectiveFine()
                            OmCard {
                                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                        Text(rec.monthLabel.ifBlank { rec.monthKey }, style = MaterialTheme.typography.titleMedium)
                                        StatusPill(rec.status, rec.status)
                                    }
                                    Text(
                                        "নির্ধারিত: ${formatCurrency(rec.amount)}" +
                                            (if (fine > 0.0) " + জরিমানা: ${formatCurrency(fine)}" else "") +
                                            " • মোট প্রদেয়: ${formatCurrency(rec.totalPayable())}",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = if (fine > 0.0 && !rec.isPaidStatus()) ErrorCrimson else TextSecondary
                                    )
                                    if (rec.dueDateMillis > 0L) {
                                        Text("শেষ তারিখ: ${formatDateOnly(rec.dueDateMillis)}", style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                                    }
                                    if (rec.paymentMethod.isNotBlank() || rec.transactionId.isNotBlank()) {
                                        Text("মাধ্যম: ${rec.paymentMethod} • Tx: ${rec.transactionId.ifBlank { "-" }}", style = MaterialTheme.typography.labelSmall, color = RoyalBlueAccent)
                                    }
                                    if (rec.status == "REJECTED" && rec.rejectionReason.isNotBlank()) {
                                        Surface(
                                            color = ErrorCrimsonBg,
                                            border = BorderStroke(1.dp, ErrorCrimson.copy(alpha = 0.35f)),
                                            shape = RoundedCornerShape(8.dp),
                                            modifier = Modifier.fillMaxWidth()
                                        ) {
                                            Text("বাতিলের কারণ: ${rec.rejectionReason}", style = MaterialTheme.typography.bodySmall, color = ErrorCrimson, modifier = Modifier.padding(8.dp))
                                        }
                                    }
                                    if (rec.fineWaived) {
                                        Text("জরিমানা মওকুফ: ${rec.fineWaiveReason}", style = MaterialTheme.typography.labelSmall, color = WarningAmber)
                                    }
                                    if (rec.screenshotUrl.isNotBlank()) {
                                        OmAsyncOrEncodedImage(
                                            source = rec.screenshotUrl,
                                            contentDescription = "Payment Screenshot",
                                            contentScale = ContentScale.Fit,
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .height(120.dp)
                                                .clip(RoundedCornerShape(8.dp))
                                        )
                                    }
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 6.dp)) {
                                        if (rec.isUnpaidDue()) {
                                            Button(
                                                onClick = { editingChanda = rec },
                                                modifier = Modifier.heightIn(min = 48.dp)
                                            ) {
                                                Text(if (rec.status == "REJECTED") "পুনরায় পেমেন্ট জমা দিন" else "এখনই পেমেন্ট জমা দিন")
                                            }
                                        }
                                        if (rec.isPaidStatus()) {
                                            OutlinedButton(
                                                onClick = {
                                                    PdfGenerator.exportChandaReceiptPdf(context, rec)
                                                        .onSuccess { PdfGenerator.sharePdf(context, it) }
                                                },
                                                modifier = Modifier.heightIn(min = 48.dp)
                                            ) {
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
                    val totalCollected = chandaList.filter { it.isPaidStatus() }.sumOf { it.collectedAmount() }
                    val totalDue = chandaList.filter { it.isUnpaidDue() || it.isPendingVerification() }.sumOf { it.totalPayable() }
                    val totalFines = chandaList.filter { it.isUnpaidDue() || it.isPendingVerification() }.sumOf { it.effectiveFine() }
                    val pendingVerifications = chandaList.filter { it.isPendingVerification() }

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
                                        if (totalFines > 0.0) {
                                            Text("জরিমানা: ${formatCurrency(totalFines)}", style = MaterialTheme.typography.labelSmall, color = ErrorCrimson)
                                        }
                                    }
                                    Column(horizontalAlignment = Alignment.End) {
                                        Text("যাচাই বাকি", style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                                        Text(pendingVerifications.size.toString(), style = MaterialTheme.typography.titleMedium, color = SaffronPrimary, fontWeight = FontWeight.Bold)
                                    }
                                }
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                                    Button(
                                        onClick = { showGenerateDialog = true },
                                        modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                                        colors = ButtonDefaults.buttonColors(containerColor = SaffronPrimary)
                                    ) {
                                        Icon(Icons.Default.Add, contentDescription = null)
                                        Spacer(Modifier.width(4.dp))
                                        Text("মাস জেনারেট")
                                    }
                                    OutlinedButton(
                                        onClick = { vm.reconcileFinesManually() },
                                        modifier = Modifier.heightIn(min = 48.dp).testTag("reconcile_fines_button")
                                    ) {
                                        Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text("বকেয়া জরিমানা আপডেট")
                                    }
                                }
                                OutlinedButton(
                                    onClick = { showIndividualPicker = true },
                                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("add_individual_chanda_btn")
                                ) {
                                    Icon(Icons.Default.Add, contentDescription = null, tint = RoyalBlueAccent)
                                    Spacer(Modifier.width(6.dp))
                                    Text("+ ব্যক্তিগত চাঁদা (নির্দিষ্ট সদস্য)")
                                }
                                if (chandaList.isNotEmpty()) {
                                    OutlinedButton(
                                        onClick = {
                                            PdfGenerator.exportMonthlyChandaPdf(
                                                context = context,
                                                records = chandaList,
                                                reportTitle = "মাসিক চাঁদা মিনি স্টেটমেন্ট"
                                            ).onSuccess { PdfGenerator.sharePdf(context, it) }
                                                .onFailure { vm.showMessage("PDF error: ${it.localizedMessage}") }
                                        },
                                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("all_chanda_mini_statement_btn")
                                    ) {
                                        Icon(Icons.Default.PictureAsPdf, contentDescription = null, tint = SaffronPrimary)
                                        Spacer(Modifier.width(6.dp))
                                        Text("মাসিক চাঁদা মিনি স্টেটমেন্ট PDF ডাউনলোড")
                                    }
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
                                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                        Text("${pv.memberName} (${pv.monthLabel})", style = MaterialTheme.typography.titleSmall)
                                        StatusPill(pv.status, pv.status)
                                    }
                                    Text(
                                        "মোট প্রদেয়: ${formatCurrency(pv.totalPayable())}" +
                                            (if (pv.effectiveFine() > 0.0) " (মূল ${formatCurrency(pv.amount)} + জরিমানা ${formatCurrency(pv.effectiveFine())})" else "") +
                                            " • ${pv.paymentMethod} • Tx: ${pv.transactionId.ifBlank { "-" }}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = TextSecondary
                                    )
                                    if (pv.screenshotUrl.isNotBlank()) {
                                        Text("পেমেন্ট স্ক্রিনশট:", style = MaterialTheme.typography.labelSmall, color = RoyalBlueAccent)
                                        OmAsyncOrEncodedImage(
                                            source = pv.screenshotUrl,
                                            contentDescription = "Member Payment Screenshot",
                                            contentScale = ContentScale.Fit,
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .height(180.dp)
                                                .clip(RoundedCornerShape(10.dp))
                                        )
                                    } else {
                                        Text("স্ক্রিনশট সংযুক্ত নেই", style = MaterialTheme.typography.labelSmall, color = ErrorCrimson)
                                    }
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 4.dp)) {
                                        Button(
                                            onClick = { vm.verifyMonthlyChanda(pv, true) },
                                            colors = ButtonDefaults.buttonColors(containerColor = SuccessGreen),
                                            modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("approve_chanda_${pv.id}")
                                        ) {
                                            Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(16.dp))
                                            Spacer(Modifier.width(4.dp))
                                            Text("অনুমোদন")
                                        }
                                        OutlinedButton(
                                            onClick = { rejectingPayment = pv },
                                            modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("reject_chanda_${pv.id}")
                                        ) {
                                            Icon(Icons.Default.Close, contentDescription = null, tint = ErrorCrimson, modifier = Modifier.size(16.dp))
                                            Spacer(Modifier.width(4.dp))
                                            Text("বাতিল", color = ErrorCrimson)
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
                            val mPaid = memberRecs.filter { it.isPaidStatus() }.sumOf { it.collectedAmount() }
                            val mDue = memberRecs.filter { it.isUnpaidDue() || it.isPendingVerification() }.sumOf { it.totalPayable() }
                            val mFine = memberRecs.filter { it.isUnpaidDue() || it.isPendingVerification() }.sumOf { it.effectiveFine() }
                            val dueMonths = memberRecs.count { it.isUnpaidDue() }

                            OmCard(onClick = { selectedMemberLedger = member }) {
                                Row(
                                    modifier = Modifier.padding(14.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(member.fullName, style = MaterialTheme.typography.titleMedium)
                                        Text("${member.membershipNumber} • ${member.phone}", style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                                        Text(
                                            "পরিশোধ: ${formatCurrency(mPaid)} • বকেয়া: ${formatCurrency(mDue)} ($dueMonths মাস)" +
                                                if (mFine > 0.0) " • জরিমানা: ${formatCurrency(mFine)}" else "",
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
                                            status = "APPROVED"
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
            defaultDueDay = defaultDueDay,
            members = allMembers,
            existingRecords = chandaList,
            onDismiss = { showGenerateDialog = false },
            onGenerate = { key, label, amt, dueDay, selectedIds ->
                vm.generateMonthlyChandaForMonth(key, label, amt, dueDay, selectedIds)
                showGenerateDialog = false
            }
        )
    }

    if (showIndividualPicker) {
        IndividualMemberPickerDialog(
            members = allMembers,
            onDismiss = { showIndividualPicker = false },
            onSelectMember = { member ->
                showIndividualPicker = false
                editingChanda = MonthlyChandaRecord(
                    memberId = member.id,
                    memberUid = member.userId,
                    memberNumber = member.membershipNumber,
                    memberName = member.fullName,
                    memberPhone = member.phone,
                    amount = defaultRate,
                    status = "APPROVED"
                )
            }
        )
    }

    if (editingChanda != null) {
        ChandaEntryDialog(
            initial = editingChanda!!,
            isAdmin = canManageChanda,
            settings = paymentSettings,
            onDismiss = { editingChanda = null },
            onSave = { rec, uri ->
                vm.saveMonthlyChanda(rec, uri)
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
                    status = "APPROVED"
                )
            },
            onEditRecord = { editingChanda = it },
            onDeleteRecord = { deletingRecord = it },
            onWaiveFine = { waivingFineRecord = it }
        )
    }

    if (rejectingPayment != null) {
        val pv = rejectingPayment!!
        var reason by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { rejectingPayment = null },
            title = { Text("পেমেন্ট বাতিলের কারণ") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("${pv.memberName} (${pv.monthLabel})-এর bKash পেমেন্ট বাতিলের কারণ লিখুন।")
                    OutlinedTextField(
                        value = reason,
                        onValueChange = { reason = it },
                        label = { Text("বাতিলের কারণ *") },
                        minLines = 2,
                        modifier = Modifier.fillMaxWidth().testTag("reject_chanda_reason_input")
                    )
                }
            },
            confirmButton = {
                Button(
                    enabled = reason.trim().length >= 3,
                    colors = ButtonDefaults.buttonColors(containerColor = ErrorCrimson),
                    onClick = {
                        vm.verifyMonthlyChanda(pv, false, reason.trim())
                        rejectingPayment = null
                    }
                ) { Text("বাতিল করুন") }
            },
            dismissButton = { TextButton(onClick = { rejectingPayment = null }) { Text(strings.cancel) } }
        )
    }

    if (waivingFineRecord != null) {
        val rec = waivingFineRecord!!
        var reason by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { waivingFineRecord = null },
            title = { Text("বিলম্ব জরিমানা মওকুফ") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("${rec.memberName} (${rec.monthLabel})-এর ${formatCurrency(rec.effectiveFine())} জরিমানা মওকুফের কারণ লিখুন।")
                    OutlinedTextField(
                        value = reason,
                        onValueChange = { reason = it },
                        label = { Text("মওকুফের কারণ *") },
                        minLines = 2,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    enabled = reason.trim().length >= 3,
                    onClick = {
                        vm.waiveMonthlyChandaFine(rec, reason.trim())
                        waivingFineRecord = null
                    }
                ) {
                    Icon(Icons.Default.Gavel, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("মওকুফ করুন")
                }
            },
            dismissButton = { TextButton(onClick = { waivingFineRecord = null }) { Text(strings.cancel) } }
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
