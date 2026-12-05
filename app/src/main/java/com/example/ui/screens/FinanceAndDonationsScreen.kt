package com.example.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.ReceiptLong
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.ScrollableTabRow
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.localization.LocalAppStrings
import com.example.model.DonationRecord
import com.example.model.FinanceExpense
import com.example.model.FinanceIncome
import com.example.model.FundAccount
import com.example.model.OrgPermission
import com.example.ui.components.ChandaLedgerQuickTabs
import com.example.ui.components.ConfirmActionDialog
import com.example.ui.components.EmptyStateView
import com.example.ui.components.OmCard
import com.example.ui.components.OmTopBar
import com.example.ui.components.PaymentMethodsAndQrCard
import com.example.ui.components.ScreenshotPickerField
import com.example.ui.components.ScreenshotThumbnailChip
import com.example.ui.components.StatusPill
import com.example.ui.components.ZoomableScreenshotDialog
import com.example.ui.components.formatCurrency
import com.example.ui.components.formatMillis
import com.example.ui.theme.ErrorCrimson
import com.example.ui.theme.IvoryBackground
import com.example.ui.theme.RoyalBlueAccent
import com.example.ui.theme.SaffronPrimary
import com.example.ui.theme.SuccessGreen
import com.example.ui.theme.TextSecondary
import com.example.util.PdfGenerator
import com.example.viewmodel.OmShivaViewModel
import java.util.Calendar

private val paymentMethodOptions = listOf("CASH", "BKASH", "NAGAD", "ROCKET", "BANK", "QR", "OTHER")

@Composable
fun FinanceAndDonationsScreen(
    vm: OmShivaViewModel,
    initialTab: Int = 0,
    onNavigate: (String) -> Unit = {}
) {
    val strings = LocalAppStrings.current
    val context = LocalContext.current
    val access by vm.accessContext.collectAsState()
    val funds by vm.funds.collectAsState()
    val incomes by vm.incomeList.collectAsState()
    val expenses by vm.expenseList.collectAsState()
    val donations by vm.donations.collectAsState()
    val transactions by vm.transactions.collectAsState()
    val paymentSettings by vm.paymentSettings.collectAsState()

    var selectedTab by remember { mutableIntStateOf(initialTab) }
    LaunchedEffect(initialTab) {
        selectedTab = initialTab
    }

    var reportPeriod by remember { mutableStateOf("MONTHLY") }
    var showIncomeDialog by remember { mutableStateOf(false) }
    var showExpenseDialog by remember { mutableStateOf(false) }
    var showDonationDialog by remember { mutableStateOf(false) }
    var showFundDialog by remember { mutableStateOf(false) }
    var showPaymentSettingsDialog by remember { mutableStateOf(false) }
    var previewImageSource by remember { mutableStateOf<String?>(null) }

    var editingIncome by remember { mutableStateOf<FinanceIncome?>(null) }
    var deletingIncome by remember { mutableStateOf<FinanceIncome?>(null) }
    var rejectingIncome by remember { mutableStateOf<FinanceIncome?>(null) }

    var editingExpense by remember { mutableStateOf<FinanceExpense?>(null) }
    var deletingExpense by remember { mutableStateOf<FinanceExpense?>(null) }

    var editingDonation by remember { mutableStateOf<DonationRecord?>(null) }
    var deletingDonation by remember { mutableStateOf<DonationRecord?>(null) }
    var rejectingDonation by remember { mutableStateOf<DonationRecord?>(null) }

    var editingFund by remember { mutableStateOf<FundAccount?>(null) }
    var deletingFund by remember { mutableStateOf<FundAccount?>(null) }

    val canManageFinance = access.has(OrgPermission.MANAGE_FINANCE)
    val canApproveTx = access.has(OrgPermission.APPROVE_TRANSACTIONS)
    val canManageDonations = access.has(OrgPermission.MANAGE_DONATIONS)
    val canCustomizePayment = access.isSuperAdmin || canManageFinance || canManageDonations || access.has(OrgPermission.MANAGE_SETTINGS)

    val copyPaymentText: (String, String) -> Unit = { label, text ->
        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        cm.setPrimaryClip(ClipData.newPlainText(label, text))
        vm.showMessage("$label কপি করা হয়েছে")
    }

    val cutoffMillis = remember(reportPeriod) {
        val cal = Calendar.getInstance()
        when (reportPeriod) {
            "DAILY" -> cal.add(Calendar.DAY_OF_YEAR, -1)
            "MONTHLY" -> cal.add(Calendar.MONTH, -1)
            else -> cal.add(Calendar.YEAR, -1)
        }
        cal.timeInMillis
    }
    val periodTx = remember(transactions, cutoffMillis) {
        transactions.filter { it.dateMillis >= cutoffMillis }
    }

    val tabs = listOf(strings.fundsTab, strings.incomeTab, strings.expenseTab, strings.donationsTitle, strings.reportsTab)

    Scaffold(
        containerColor = IvoryBackground,
        topBar = {
            OmTopBar(
                title = strings.financeTitle,
                actions = {
                    IconButton(onClick = {
                        val res = when (selectedTab) {
                            1 -> PdfGenerator.exportIncomeStatementPdf(context, incomes)
                            2 -> PdfGenerator.exportExpenseStatementPdf(context, expenses)
                            else -> {
                                val verifiedIncome = incomes.filter { it.approvalStatus == "APPROVED" }.sumOf { it.amount }
                                val verifiedExpense = expenses.filter { it.approvalStatus == "APPROVED" }.sumOf { it.amount }
                                val verifiedDonations = donations.filter { it.status == "VERIFIED" }.sumOf { it.amount }
                                PdfGenerator.exportFinancialReportPdf(
                                    context = context,
                                    reportTitle = "$reportPeriod Financial Report",
                                    totalIncome = verifiedIncome + verifiedDonations,
                                    totalExpense = verifiedExpense,
                                    netBalance = (verifiedIncome + verifiedDonations) - verifiedExpense,
                                    transactions = transactions
                                )
                            }
                        }
                        res.onSuccess { PdfGenerator.sharePdf(context, it) }
                            .onFailure { vm.showMessage("PDF error: ${it.localizedMessage}") }
                    }) {
                        Icon(Icons.Default.PictureAsPdf, contentDescription = strings.exportPdf, tint = SaffronPrimary)
                    }
                }
            )
        },
        floatingActionButton = {
            when (selectedTab) {
                0 -> if (canManageFinance) FloatingActionButton(
                    onClick = { showFundDialog = true },
                    containerColor = SaffronPrimary,
                    contentColor = Color.White,
                    modifier = Modifier.testTag("add_fund_fab")
                ) {
                    Icon(Icons.Default.Add, contentDescription = "Create Fund")
                }
                1 -> if (access.isApprovedMemberAccess) FloatingActionButton(
                    onClick = { showIncomeDialog = true },
                    containerColor = SaffronPrimary,
                    contentColor = Color.White,
                    modifier = Modifier.testTag("add_income_fab")
                ) {
                    Icon(Icons.Default.Add, contentDescription = "Record Income")
                }
                2 -> if (canManageFinance) FloatingActionButton(
                    onClick = { showExpenseDialog = true },
                    containerColor = SaffronPrimary,
                    contentColor = Color.White,
                    modifier = Modifier.testTag("add_expense_fab")
                ) {
                    Icon(Icons.Default.Add, contentDescription = "Record Expense")
                }
                3 -> if (access.isApprovedMemberAccess) FloatingActionButton(
                    onClick = { showDonationDialog = true },
                    containerColor = SaffronPrimary,
                    contentColor = Color.White,
                    modifier = Modifier.testTag("add_donation_fab")
                ) {
                    Icon(Icons.Default.Add, contentDescription = strings.donateNow)
                }
            }
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
        ) {
            ChandaLedgerQuickTabs(
                activeIndex = if (selectedTab == 3) 0 else 3,
                onNavigate = onNavigate
            )

            ScrollableTabRow(selectedTabIndex = selectedTab, edgePadding = 12.dp) {
                tabs.forEachIndexed { index, title ->
                    Tab(
                        selected = selectedTab == index,
                        onClick = { selectedTab = index },
                        text = { Text(title, maxLines = 1) }
                    )
                }
            }

            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(16.dp, 16.dp, 16.dp, 88.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                when (selectedTab) {
                    0 -> {
                        if (funds.isEmpty()) {
                            item { EmptyStateView(strings.noDataYet) }
                        } else {
                            items(funds, key = { it.id }) { fund ->
                                OmCard {
                                    Column(modifier = Modifier.padding(14.dp)) {
                                        Row(
                                            Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Text(fund.name, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                                            StatusPill(fund.category)
                                        }
                                        Spacer(Modifier.height(6.dp))
                                        Text("Balance: ${formatCurrency(fund.currentBalance)}", style = MaterialTheme.typography.titleLarge, color = RoyalBlueAccent)
                                        Row(
                                            Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Text(
                                                "Income: ${formatCurrency(fund.totalIncome)} • Expense: ${formatCurrency(fund.totalExpense)}",
                                                style = MaterialTheme.typography.bodyMedium,
                                                color = TextSecondary,
                                                modifier = Modifier.weight(1f)
                                            )
                                            if (access.isSuperAdmin || canManageFinance) {
                                                Row {
                                                    IconButton(
                                                        onClick = { editingFund = fund },
                                                        modifier = Modifier.testTag("edit_fund_${fund.id}")
                                                    ) {
                                                        Icon(Icons.Default.Edit, contentDescription = strings.edit, tint = RoyalBlueAccent)
                                                    }
                                                    IconButton(
                                                        onClick = { deletingFund = fund },
                                                        modifier = Modifier.testTag("delete_fund_${fund.id}")
                                                    ) {
                                                        Icon(Icons.Default.Delete, contentDescription = strings.delete, tint = ErrorCrimson)
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                    1 -> {
                        item {
                            PaymentMethodsAndQrCard(
                                settings = paymentSettings,
                                canCustomize = canCustomizePayment,
                                showMonthlyMeta = false,
                                onCopy = copyPaymentText,
                                onCustomize = { showPaymentSettingsDialog = true },
                                onQrPreview = { previewImageSource = it }
                            )
                        }
                        if (incomes.isNotEmpty()) {
                            item {
                                OutlinedButton(
                                    onClick = {
                                        PdfGenerator.exportIncomeStatementPdf(context, incomes)
                                            .onSuccess { PdfGenerator.sharePdf(context, it) }
                                            .onFailure { vm.showMessage("PDF error: ${it.localizedMessage}") }
                                    },
                                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("income_mini_statement_btn")
                                ) {
                                    Icon(Icons.Default.PictureAsPdf, contentDescription = null, tint = SaffronPrimary)
                                    Spacer(Modifier.width(6.dp))
                                    Text("আয় খাত মিনি স্টেটমেন্ট PDF ডাউনলোড")
                                }
                            }
                        }
                        if (incomes.isEmpty()) {
                            item { EmptyStateView(strings.noDataYet) }
                        } else {
                            items(incomes, key = { it.id }) { inc ->
                                OmCard {
                                    Column(
                                        modifier = Modifier.padding(14.dp),
                                        verticalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Row(
                                            Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Text(inc.category.replace('_', ' '), style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                                            StatusPill(inc.approvalStatus, inc.approvalStatus)
                                        }
                                        Text(formatCurrency(inc.amount), style = MaterialTheme.typography.titleLarge, color = SuccessGreen)
                                        Text("${inc.referenceNumber} • ${inc.description}", style = MaterialTheme.typography.bodyMedium, color = TextSecondary)
                                        val payerPart = if (inc.memberName.isNotBlank()) "${inc.memberName} • " else ""
                                        val txPart = if (inc.transactionId.isNotBlank()) " • Tx: ${inc.transactionId}" else ""
                                        Text(
                                            "${payerPart}পদ্ধতি: ${inc.paymentMethod.ifBlank { "CASH" }}$txPart",
                                            style = MaterialTheme.typography.labelMedium,
                                            color = RoyalBlueAccent
                                        )
                                        Text(formatMillis(inc.dateMillis), style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                                        if (inc.rejectionReason.isNotBlank()) {
                                            Text("বাতিলের কারণ: ${inc.rejectionReason}", style = MaterialTheme.typography.bodySmall, color = ErrorCrimson)
                                        }
                                        if (inc.screenshotUrl.isNotBlank()) {
                                            Spacer(Modifier.height(4.dp))
                                            ScreenshotThumbnailChip(
                                                source = inc.screenshotUrl,
                                                onClick = { previewImageSource = inc.screenshotUrl }
                                            )
                                        }
                                        val showApprove = canApproveTx && inc.approvalStatus == "PENDING"
                                        if (showApprove || access.isSuperAdmin) {
                                            Spacer(Modifier.height(4.dp))
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                if (showApprove) {
                                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                                        Button(
                                                            onClick = { vm.approveIncome(inc, true) },
                                                            modifier = Modifier.heightIn(min = 48.dp)
                                                        ) {
                                                            Icon(Icons.Default.Check, contentDescription = null)
                                                            Spacer(Modifier.width(4.dp))
                                                            Text(strings.approve)
                                                        }
                                                        OutlinedButton(
                                                            onClick = { rejectingIncome = inc },
                                                            modifier = Modifier.heightIn(min = 48.dp)
                                                        ) {
                                                            Icon(Icons.Default.Close, contentDescription = null)
                                                            Spacer(Modifier.width(4.dp))
                                                            Text(strings.reject)
                                                        }
                                                    }
                                                } else {
                                                    Spacer(Modifier.width(1.dp))
                                                }
                                                if (access.isSuperAdmin) {
                                                    Row {
                                                        IconButton(
                                                            onClick = { editingIncome = inc },
                                                            modifier = Modifier.testTag("edit_income_${inc.id}")
                                                        ) {
                                                            Icon(Icons.Default.Edit, contentDescription = strings.edit, tint = RoyalBlueAccent)
                                                        }
                                                        IconButton(
                                                            onClick = { deletingIncome = inc },
                                                            modifier = Modifier.testTag("delete_income_${inc.id}")
                                                        ) {
                                                            Icon(Icons.Default.Delete, contentDescription = strings.delete, tint = ErrorCrimson)
                                                        }
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                    2 -> {
                        if (expenses.isNotEmpty()) {
                            item {
                                OutlinedButton(
                                    onClick = {
                                        PdfGenerator.exportExpenseStatementPdf(context, expenses)
                                            .onSuccess { PdfGenerator.sharePdf(context, it) }
                                            .onFailure { vm.showMessage("PDF error: ${it.localizedMessage}") }
                                    },
                                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("expense_mini_statement_btn")
                                ) {
                                    Icon(Icons.Default.PictureAsPdf, contentDescription = null, tint = SaffronPrimary)
                                    Spacer(Modifier.width(6.dp))
                                    Text("ব্যয় খাত মিনি স্টেটমেন্ট PDF ডাউনলোড")
                                }
                            }
                        }
                        if (expenses.isEmpty()) {
                            item { EmptyStateView(strings.noDataYet) }
                        } else {
                            items(expenses, key = { it.id }) { exp ->
                                OmCard {
                                    Column(
                                        modifier = Modifier.padding(14.dp),
                                        verticalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Row(
                                            Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Text(exp.category.replace('_', ' '), style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                                            StatusPill(exp.approvalStatus, exp.approvalStatus)
                                        }
                                        Text(formatCurrency(exp.amount), style = MaterialTheme.typography.titleLarge, color = ErrorCrimson)
                                        Text("${exp.referenceNumber} • ${exp.description}", style = MaterialTheme.typography.bodyMedium, color = TextSecondary)
                                        Text(formatMillis(exp.dateMillis), style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                                        val showApprove = canApproveTx && exp.approvalStatus == "PENDING"
                                        if (showApprove || access.isSuperAdmin) {
                                            Spacer(Modifier.height(4.dp))
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                if (showApprove) {
                                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                                        Button(
                                                            onClick = { vm.approveExpense(exp, true) },
                                                            modifier = Modifier.heightIn(min = 48.dp)
                                                        ) {
                                                            Text(strings.approve)
                                                        }
                                                        OutlinedButton(
                                                            onClick = { vm.approveExpense(exp, false) },
                                                            modifier = Modifier.heightIn(min = 48.dp)
                                                        ) {
                                                            Text(strings.reject)
                                                        }
                                                    }
                                                } else {
                                                    Spacer(Modifier.width(1.dp))
                                                }
                                                if (access.isSuperAdmin) {
                                                    Row {
                                                        IconButton(
                                                            onClick = { editingExpense = exp },
                                                            modifier = Modifier.testTag("edit_expense_${exp.id}")
                                                        ) {
                                                            Icon(Icons.Default.Edit, contentDescription = strings.edit, tint = RoyalBlueAccent)
                                                        }
                                                        IconButton(
                                                            onClick = { deletingExpense = exp },
                                                            modifier = Modifier.testTag("delete_expense_${exp.id}")
                                                        ) {
                                                            Icon(Icons.Default.Delete, contentDescription = strings.delete, tint = ErrorCrimson)
                                                        }
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                    3 -> {
                        item {
                            PaymentMethodsAndQrCard(
                                settings = paymentSettings,
                                canCustomize = canCustomizePayment,
                                showMonthlyMeta = false,
                                onCopy = copyPaymentText,
                                onCustomize = { showPaymentSettingsDialog = true },
                                onQrPreview = { previewImageSource = it }
                            )
                        }
                        if (donations.isEmpty()) {
                            item { EmptyStateView(strings.noDataYet) }
                        } else {
                            items(donations, key = { it.id }) { don ->
                                OmCard {
                                    Column(
                                        modifier = Modifier.padding(14.dp),
                                        verticalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Row(
                                            Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Text(if (don.anonymous) "Anonymous Devotee" else don.donorName, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                                            StatusPill(don.status, don.status)
                                        }
                                        Text(formatCurrency(don.amount), style = MaterialTheme.typography.titleLarge, color = RoyalBlueAccent)
                                        Text("${don.category} • ${don.paymentMethod} • ${don.purpose}", style = MaterialTheme.typography.bodyMedium, color = TextSecondary)
                                        Text(
                                            "Receipt: ${don.receiptNumber}" + if (don.transactionId.isNotBlank()) " • Tx: ${don.transactionId}" else "",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = TextSecondary
                                        )
                                        if (don.rejectionReason.isNotBlank()) {
                                            Text("বাতিলের কারণ: ${don.rejectionReason}", style = MaterialTheme.typography.bodySmall, color = ErrorCrimson)
                                        }
                                        if (don.screenshotUrl.isNotBlank()) {
                                            Spacer(Modifier.height(4.dp))
                                            ScreenshotThumbnailChip(
                                                source = don.screenshotUrl,
                                                onClick = { previewImageSource = don.screenshotUrl }
                                            )
                                        }
                                        Spacer(Modifier.height(4.dp))
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            LazyRow(
                                                modifier = Modifier.weight(1f),
                                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                                            ) {
                                                item {
                                                    OutlinedButton(
                                                        onClick = {
                                                            PdfGenerator.exportDonationReceiptPdf(context, don)
                                                                .onSuccess { PdfGenerator.sharePdf(context, it) }
                                                        },
                                                        modifier = Modifier.heightIn(min = 48.dp)
                                                    ) {
                                                        Icon(Icons.Default.ReceiptLong, contentDescription = null)
                                                        Spacer(Modifier.width(4.dp))
                                                        Text("PDF Receipt")
                                                    }
                                                }
                                                if ((canManageDonations || canApproveTx) && don.status == "PENDING") {
                                                    item {
                                                        Button(
                                                            onClick = { vm.verifyDonation(don, true) },
                                                            modifier = Modifier.heightIn(min = 48.dp)
                                                        ) {
                                                            Text("Verify")
                                                        }
                                                    }
                                                    item {
                                                        OutlinedButton(
                                                            onClick = { rejectingDonation = don },
                                                            modifier = Modifier.heightIn(min = 48.dp)
                                                        ) {
                                                            Text(strings.reject)
                                                        }
                                                    }
                                                }
                                            }
                                            if (access.isSuperAdmin) {
                                                Row {
                                                    IconButton(
                                                        onClick = { editingDonation = don },
                                                        modifier = Modifier.testTag("edit_donation_${don.id}")
                                                    ) {
                                                        Icon(Icons.Default.Edit, contentDescription = strings.edit, tint = RoyalBlueAccent)
                                                    }
                                                    IconButton(
                                                        onClick = { deletingDonation = don },
                                                        modifier = Modifier.testTag("delete_donation_${don.id}")
                                                    ) {
                                                        Icon(Icons.Default.Delete, contentDescription = strings.delete, tint = ErrorCrimson)
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                    4 -> {
                        item {
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                items(listOf("DAILY", "MONTHLY", "YEARLY")) { p ->
                                    FilterChip(selected = reportPeriod == p, onClick = { reportPeriod = p }, label = { Text(p) })
                                }
                            }
                        }
                        item {
                            val pInc = periodTx.filter { it.type == "INCOME" && it.approvalStatus == "APPROVED" }.sumOf { it.amount }
                            val pExp = periodTx.filter { it.type == "EXPENSE" && it.approvalStatus == "APPROVED" }.sumOf { it.amount }
                            val pDon = donations.filter { it.dateMillis >= cutoffMillis && it.status == "VERIFIED" }.sumOf { it.amount }

                            OmCard {
                                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Text("$reportPeriod Verified Summary", style = MaterialTheme.typography.titleMedium, color = RoyalBlueAccent)
                                    Text("Verified Income: ${formatCurrency(pInc)}", fontWeight = FontWeight.SemiBold, color = SuccessGreen)
                                    Text("Verified Donations: ${formatCurrency(pDon)}", fontWeight = FontWeight.SemiBold, color = RoyalBlueAccent)
                                    Text("Verified Expenses: ${formatCurrency(pExp)}", fontWeight = FontWeight.SemiBold, color = ErrorCrimson)
                                    Text("Net Balance: ${formatCurrency((pInc + pDon) - pExp)}", style = MaterialTheme.typography.titleMedium)
                                }
                            }
                        }
                        items(periodTx, key = { it.id }) { tx ->
                            OmCard {
                                Column(modifier = Modifier.padding(12.dp)) {
                                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                        Text("${tx.type} • ${tx.referenceNumber}", style = MaterialTheme.typography.titleSmall)
                                        StatusPill(tx.approvalStatus, tx.approvalStatus)
                                    }
                                    Text("${formatCurrency(tx.amount)} — ${tx.description}", style = MaterialTheme.typography.bodyMedium)
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showFundDialog) {
        var name by remember { mutableStateOf("") }
        var category by remember { mutableStateOf("PUJA") }
        AlertDialog(
            onDismissRequest = { showFundDialog = false },
            title = { Text("নতুন তহবিল তৈরি করুন") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(name, { name = it }, label = { Text("তহবিলের নাম *") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(category, { category = it }, label = { Text("ধরন / Category *") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                }
            },
            confirmButton = {
                Button(enabled = name.trim().length >= 2 && category.trim().length >= 2, onClick = {
                    vm.createFund(name, category)
                    showFundDialog = false
                }) { Text(strings.save) }
            },
            dismissButton = { TextButton(onClick = { showFundDialog = false }) { Text(strings.cancel) } }
        )
    }

    if (editingFund != null) {
        val f = editingFund!!
        var name by remember { mutableStateOf(f.name) }
        var category by remember { mutableStateOf(f.category.ifBlank { "GENERAL" }) }
        AlertDialog(
            onDismissRequest = { editingFund = null },
            title = { Text("তহবিল এডিট করুন") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(name, { name = it }, label = { Text("তহবিলের নাম *") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(category, { category = it }, label = { Text("ধরন / Category *") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                }
            },
            confirmButton = {
                Button(enabled = name.trim().length >= 2 && category.trim().length >= 2, onClick = {
                    vm.updateFund(f.id, name, category)
                    editingFund = null
                }) { Text(strings.save) }
            },
            dismissButton = { TextButton(onClick = { editingFund = null }) { Text(strings.cancel) } }
        )
    }

    if (deletingFund != null) {
        ConfirmActionDialog(
            title = "তহবিল মুছে ফেলুন",
            message = "\"${deletingFund!!.name}\" তহবিলটি স্থায়ীভাবে মুছে ফেলতে চান?",
            confirmLabel = strings.delete,
            isDestructive = true,
            onConfirm = {
                vm.deleteFund(deletingFund!!.id)
                deletingFund = null
            },
            onDismiss = { deletingFund = null }
        )
    }

    if (showIncomeDialog) {
        var cat by remember { mutableStateOf("SUBSCRIPTION") }
        var amount by remember { mutableStateOf("") }
        var fundId by remember { mutableStateOf(funds.firstOrNull()?.id ?: "general_fund") }
        var memberName by remember { mutableStateOf(access.userAccount?.displayName ?: "") }
        var method by remember { mutableStateOf("BKASH") }
        var txId by remember { mutableStateOf("") }
        var desc by remember { mutableStateOf("") }
        var screenshotUri by remember { mutableStateOf<Uri?>(null) }

        val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
            if (uri != null) screenshotUri = uri
        }

        AlertDialog(
            onDismissRequest = { showIncomeDialog = false },
            title = { Text("আয় / পেমেন্ট জমা দিন") },
            text = {
                Column(modifier = Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("আয়ের খাত", style = MaterialTheme.typography.labelSmall)
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(listOf("SUBSCRIPTION", "MONTHLY_CONTRIBUTION", "DONATION", "SPECIAL_DONATION", "FESTIVAL_CONTRIBUTION", "OTHER")) { c ->
                            FilterChip(selected = cat == c, onClick = { cat = c }, label = { Text(c) })
                        }
                    }
                    OutlinedTextField(amount, { amount = it }, label = { Text("পরিমাণ (৳) *") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(fundId, { fundId = it }, label = { Text("তহবিল আইডি") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(memberName, { memberName = it }, label = { Text("সদস্য / প্রদানকারীর নাম") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    Text("পেমেন্ট পদ্ধতি", style = MaterialTheme.typography.labelSmall)
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(paymentMethodOptions) { m ->
                            FilterChip(selected = method == m, onClick = { method = m }, label = { Text(m) })
                        }
                    }
                    OutlinedTextField(txId, { txId = it }, label = { Text("Transaction ID (bKash/QR/Bank)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(desc, { desc = it }, label = { Text("বিবরণ *") }, modifier = Modifier.fillMaxWidth())
                    ScreenshotPickerField(
                        selectedUri = screenshotUri,
                        onPickClick = { picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }
                    )
                }
            },
            confirmButton = {
                val amt = amount.toDoubleOrNull() ?: 0.0
                Button(enabled = amt > 0 && desc.trim().length >= 2, onClick = {
                    vm.recordIncome(cat, amt, fundId, desc, memberName, method, txId, screenshotUri)
                    showIncomeDialog = false
                }) { Text(strings.save) }
            },
            dismissButton = { TextButton(onClick = { showIncomeDialog = false }) { Text(strings.cancel) } }
        )
    }

    if (editingIncome != null) {
        val inc = editingIncome!!
        var cat by remember { mutableStateOf(inc.category.ifBlank { "SUBSCRIPTION" }) }
        var amount by remember { mutableStateOf(if (inc.amount % 1.0 == 0.0) inc.amount.toInt().toString() else inc.amount.toString()) }
        var fundId by remember { mutableStateOf(inc.fundId.ifBlank { "general_fund" }) }
        var method by remember { mutableStateOf(inc.paymentMethod.ifBlank { "CASH" }) }
        var txId by remember { mutableStateOf(inc.transactionId) }
        var desc by remember { mutableStateOf(inc.description) }

        AlertDialog(
            onDismissRequest = { editingIncome = null },
            title = { Text("আয় তথ্য এডিট (সুপার এডমিন)") },
            text = {
                Column(modifier = Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(listOf("SUBSCRIPTION", "MONTHLY_CONTRIBUTION", "DONATION", "SPECIAL_DONATION", "FESTIVAL_CONTRIBUTION", "OTHER")) { c ->
                            FilterChip(selected = cat == c, onClick = { cat = c }, label = { Text(c) })
                        }
                    }
                    OutlinedTextField(amount, { amount = it }, label = { Text("পরিমাণ (৳) *") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(fundId, { fundId = it }, label = { Text("তহবিল আইডি") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(paymentMethodOptions) { m ->
                            FilterChip(selected = method == m, onClick = { method = m }, label = { Text(m) })
                        }
                    }
                    OutlinedTextField(txId, { txId = it }, label = { Text("Transaction ID") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(desc, { desc = it }, label = { Text("বিবরণ *") }, modifier = Modifier.fillMaxWidth())
                }
            },
            confirmButton = {
                val amt = amount.toDoubleOrNull() ?: 0.0
                Button(enabled = amt > 0 && desc.trim().length >= 2, onClick = {
                    vm.updateIncome(inc.id, cat, amt, fundId, desc, method, txId)
                    editingIncome = null
                }) { Text(strings.save) }
            },
            dismissButton = { TextButton(onClick = { editingIncome = null }) { Text(strings.cancel) } }
        )
    }

    if (showExpenseDialog) {
        var cat by remember { mutableStateOf("RELIGIOUS_CEREMONY") }
        var amount by remember { mutableStateOf("") }
        var fundId by remember { mutableStateOf(funds.firstOrNull()?.id ?: "general_fund") }
        var desc by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showExpenseDialog = false },
            title = { Text("Record Expense") },
            text = {
                Column(modifier = Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(listOf("EVENT", "RELIGIOUS_CEREMONY", "ORGANIZATIONAL", "CHARITY", "EMERGENCY", "OTHER")) { c ->
                            FilterChip(selected = cat == c, onClick = { cat = c }, label = { Text(c) })
                        }
                    }
                    OutlinedTextField(amount, { amount = it }, label = { Text("Amount *") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(fundId, { fundId = it }, label = { Text("Fund ID") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(desc, { desc = it }, label = { Text("Description *") }, modifier = Modifier.fillMaxWidth())
                }
            },
            confirmButton = {
                val amt = amount.toDoubleOrNull() ?: 0.0
                Button(enabled = amt > 0 && desc.trim().length >= 2, onClick = {
                    vm.recordExpense(cat, amt, fundId, desc, "")
                    showExpenseDialog = false
                }) { Text(strings.save) }
            },
            dismissButton = { TextButton(onClick = { showExpenseDialog = false }) { Text(strings.cancel) } }
        )
    }

    if (editingExpense != null) {
        val exp = editingExpense!!
        var cat by remember { mutableStateOf(exp.category.ifBlank { "ORGANIZATIONAL" }) }
        var amount by remember { mutableStateOf(if (exp.amount % 1.0 == 0.0) exp.amount.toInt().toString() else exp.amount.toString()) }
        var fundId by remember { mutableStateOf(exp.fundId.ifBlank { "general_fund" }) }
        var desc by remember { mutableStateOf(exp.description) }
        AlertDialog(
            onDismissRequest = { editingExpense = null },
            title = { Text("ব্যয় তথ্য এডিট (সুপার এডমিন)") },
            text = {
                Column(modifier = Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(listOf("EVENT", "RELIGIOUS_CEREMONY", "ORGANIZATIONAL", "CHARITY", "EMERGENCY", "OTHER")) { c ->
                            FilterChip(selected = cat == c, onClick = { cat = c }, label = { Text(c) })
                        }
                    }
                    OutlinedTextField(amount, { amount = it }, label = { Text("পরিমাণ (৳) *") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(fundId, { fundId = it }, label = { Text("তহবিল আইডি") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(desc, { desc = it }, label = { Text("বিবরণ *") }, modifier = Modifier.fillMaxWidth())
                }
            },
            confirmButton = {
                val amt = amount.toDoubleOrNull() ?: 0.0
                Button(enabled = amt > 0 && desc.trim().length >= 2, onClick = {
                    vm.updateExpense(exp.id, cat, amt, fundId, desc, exp.eventId)
                    editingExpense = null
                }) { Text(strings.save) }
            },
            dismissButton = { TextButton(onClick = { editingExpense = null }) { Text(strings.cancel) } }
        )
    }

    if (showDonationDialog) {
        var donorName by remember { mutableStateOf(access.userAccount?.displayName ?: "") }
        var amount by remember { mutableStateOf("") }
        var cat by remember { mutableStateOf("GENERAL") }
        var method by remember { mutableStateOf("BKASH") }
        var txId by remember { mutableStateOf("") }
        var purpose by remember { mutableStateOf("") }
        var anonymous by remember { mutableStateOf(false) }
        var screenshotUri by remember { mutableStateOf<Uri?>(null) }

        val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
            if (uri != null) screenshotUri = uri
        }

        AlertDialog(
            onDismissRequest = { showDonationDialog = false },
            title = { Text(strings.donateNow) },
            text = {
                Column(modifier = Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(donorName, { donorName = it }, label = { Text("দাতার নাম *") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(amount, { amount = it }, label = { Text("পরিমাণ (৳) *") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(purpose, { purpose = it }, label = { Text("অনুদানের উদ্দেশ্য *") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(txId, { txId = it }, label = { Text("Transaction ID (bKash/QR)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(listOf("GENERAL", "PUJA", "WELFARE", "BUILDING", "ANNADAN", "EMERGENCY")) { c ->
                            FilterChip(selected = cat == c, onClick = { cat = c }, label = { Text(c) })
                        }
                    }
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(paymentMethodOptions) { m ->
                            FilterChip(selected = method == m, onClick = { method = m }, label = { Text(m) })
                        }
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(checked = anonymous, onCheckedChange = { anonymous = it })
                        Text(strings.anonymousDonation)
                    }
                    ScreenshotPickerField(
                        selectedUri = screenshotUri,
                        onPickClick = { picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }
                    )
                }
            },
            confirmButton = {
                val amt = amount.toDoubleOrNull() ?: 0.0
                Button(enabled = amt > 0 && donorName.isNotBlank() && purpose.trim().length >= 2, onClick = {
                    vm.recordDonation(donorName, amt, cat, method, txId, purpose, anonymous, screenshotUri)
                    showDonationDialog = false
                }) { Text(strings.save) }
            },
            dismissButton = { TextButton(onClick = { showDonationDialog = false }) { Text(strings.cancel) } }
        )
    }

    if (editingDonation != null) {
        val don = editingDonation!!
        var donorName by remember { mutableStateOf(don.donorName) }
        var amount by remember { mutableStateOf(if (don.amount % 1.0 == 0.0) don.amount.toInt().toString() else don.amount.toString()) }
        var cat by remember { mutableStateOf(don.category.ifBlank { "GENERAL" }) }
        var method by remember { mutableStateOf(don.paymentMethod.ifBlank { "BKASH" }) }
        var txId by remember { mutableStateOf(don.transactionId) }
        var purpose by remember { mutableStateOf(don.purpose) }
        var anonymous by remember { mutableStateOf(don.anonymous) }

        AlertDialog(
            onDismissRequest = { editingDonation = null },
            title = { Text("অনুদানের তথ্য এডিট (সুপার এডমিন)") },
            text = {
                Column(modifier = Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(donorName, { donorName = it }, label = { Text("দাতার নাম *") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(amount, { amount = it }, label = { Text("পরিমাণ (৳) *") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(purpose, { purpose = it }, label = { Text("উদ্দেশ্য *") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(txId, { txId = it }, label = { Text("Transaction ID") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(listOf("GENERAL", "PUJA", "WELFARE", "BUILDING", "ANNADAN", "EMERGENCY")) { c ->
                            FilterChip(selected = cat == c, onClick = { cat = c }, label = { Text(c) })
                        }
                    }
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(paymentMethodOptions) { m ->
                            FilterChip(selected = method == m, onClick = { method = m }, label = { Text(m) })
                        }
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(checked = anonymous, onCheckedChange = { anonymous = it })
                        Text(strings.anonymousDonation)
                    }
                }
            },
            confirmButton = {
                val amt = amount.toDoubleOrNull() ?: 0.0
                Button(enabled = amt > 0 && donorName.isNotBlank() && purpose.trim().length >= 2, onClick = {
                    vm.updateDonation(don, donorName, amt, cat, method, txId, purpose, anonymous)
                    editingDonation = null
                }) { Text(strings.save) }
            },
            dismissButton = { TextButton(onClick = { editingDonation = null }) { Text(strings.cancel) } }
        )
    }

    if (rejectingIncome != null) {
        val inc = rejectingIncome!!
        var reason by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { rejectingIncome = null },
            title = { Text("আয় এন্ট্রি বাতিলের কারণ") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("${inc.referenceNumber} (${formatCurrency(inc.amount)}) বাতিলের কারণ লিখুন।")
                    OutlinedTextField(
                        value = reason,
                        onValueChange = { reason = it },
                        label = { Text("বাতিলের কারণ *") },
                        minLines = 2,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    enabled = reason.trim().length >= 3,
                    colors = ButtonDefaults.buttonColors(containerColor = ErrorCrimson),
                    onClick = {
                        vm.approveIncome(inc, false, reason.trim())
                        rejectingIncome = null
                    }
                ) { Text("বাতিল করুন") }
            },
            dismissButton = { TextButton(onClick = { rejectingIncome = null }) { Text(strings.cancel) } }
        )
    }

    if (rejectingDonation != null) {
        val don = rejectingDonation!!
        var reason by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { rejectingDonation = null },
            title = { Text("অনুদান বাতিলের কারণ") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("${don.donorName} (${formatCurrency(don.amount)}) অনুদান বাতিলের কারণ লিখুন।")
                    OutlinedTextField(
                        value = reason,
                        onValueChange = { reason = it },
                        label = { Text("বাতিলের কারণ *") },
                        minLines = 2,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    enabled = reason.trim().length >= 3,
                    colors = ButtonDefaults.buttonColors(containerColor = ErrorCrimson),
                    onClick = {
                        vm.verifyDonation(don, false, reason.trim())
                        rejectingDonation = null
                    }
                ) { Text("বাতিল করুন") }
            },
            dismissButton = { TextButton(onClick = { rejectingDonation = null }) { Text(strings.cancel) } }
        )
    }

    if (deletingIncome != null) {
        ConfirmActionDialog(
            title = "আয় এন্ট্রি মুছুন",
            message = "${deletingIncome!!.referenceNumber} (${formatCurrency(deletingIncome!!.amount)}) স্থায়ীভাবে মুছে ফেলতে চান?",
            confirmLabel = strings.delete,
            isDestructive = true,
            onConfirm = {
                vm.deleteIncome(deletingIncome!!.id)
                deletingIncome = null
            },
            onDismiss = { deletingIncome = null }
        )
    }

    if (deletingExpense != null) {
        ConfirmActionDialog(
            title = "ব্যয় এন্ট্রি মুছুন",
            message = "${deletingExpense!!.referenceNumber} (${formatCurrency(deletingExpense!!.amount)}) স্থায়ীভাবে মুছে ফেলতে চান?",
            confirmLabel = strings.delete,
            isDestructive = true,
            onConfirm = {
                vm.deleteExpense(deletingExpense!!.id)
                deletingExpense = null
            },
            onDismiss = { deletingExpense = null }
        )
    }

    if (deletingDonation != null) {
        ConfirmActionDialog(
            title = "অনুদান এন্ট্রি মুছুন",
            message = "${deletingDonation!!.donorName} (${formatCurrency(deletingDonation!!.amount)}) স্থায়ীভাবে মুছে ফেলতে চান?",
            confirmLabel = strings.delete,
            isDestructive = true,
            onConfirm = {
                vm.deleteDonation(deletingDonation!!.id)
                deletingDonation = null
            },
            onDismiss = { deletingDonation = null }
        )
    }

    if (showPaymentSettingsDialog) {
        PaymentSettingsDialog(
            initial = paymentSettings,
            onDismiss = { showPaymentSettingsDialog = false },
            onSave = { doc, uri ->
                vm.savePaymentSettings(doc, uri)
                showPaymentSettingsDialog = false
            }
        )
    }

    if (previewImageSource != null) {
        ZoomableScreenshotDialog(
            source = previewImageSource!!,
            onDismiss = { previewImageSource = null }
        )
    }
}
