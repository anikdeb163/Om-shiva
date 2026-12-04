package com.example.ui.screens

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
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.ReceiptLong
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.localization.LocalAppStrings
import com.example.model.OrgPermission
import com.example.ui.components.EmptyStateView
import com.example.ui.components.OmCard
import com.example.ui.components.OmTopBar
import com.example.ui.components.StatusPill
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

@Composable
fun FinanceAndDonationsScreen(
    vm: OmShivaViewModel,
    initialTab: Int = 0
) {
    val strings = LocalAppStrings.current
    val context = LocalContext.current
    val access by vm.accessContext.collectAsState()
    val funds by vm.funds.collectAsState()
    val incomes by vm.incomeList.collectAsState()
    val expenses by vm.expenseList.collectAsState()
    val donations by vm.donations.collectAsState()
    val transactions by vm.transactions.collectAsState()

    var selectedTab by remember { mutableIntStateOf(initialTab) }
    var reportPeriod by remember { mutableStateOf("MONTHLY") }
    var showIncomeDialog by remember { mutableStateOf(false) }
    var showExpenseDialog by remember { mutableStateOf(false) }
    var showDonationDialog by remember { mutableStateOf(false) }
    var showFundDialog by remember { mutableStateOf(false) }

    val canManageFinance = access.has(OrgPermission.MANAGE_FINANCE)
    val canApproveTx = access.has(OrgPermission.APPROVE_TRANSACTIONS)
    val canManageDonations = access.has(OrgPermission.MANAGE_DONATIONS)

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
                        val verifiedIncome = incomes.filter { it.approvalStatus == "APPROVED" }.sumOf { it.amount }
                        val verifiedExpense = expenses.filter { it.approvalStatus == "APPROVED" }.sumOf { it.amount }
                        val verifiedDonations = donations.filter { it.status == "VERIFIED" }.sumOf { it.amount }
                        val res = PdfGenerator.exportFinancialReportPdf(
                            context = context,
                            reportTitle = "$reportPeriod Financial Report",
                            totalIncome = verifiedIncome + verifiedDonations,
                            totalExpense = verifiedExpense,
                            netBalance = (verifiedIncome + verifiedDonations) - verifiedExpense,
                            transactions = transactions
                        )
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
                0 -> if (canManageFinance) FloatingActionButton(onClick = { showFundDialog = true }, containerColor = SaffronPrimary, contentColor = Color.White) {
                    Icon(Icons.Default.Add, contentDescription = "Create Fund")
                }
                1 -> if (canManageFinance) FloatingActionButton(onClick = { showIncomeDialog = true }, containerColor = SaffronPrimary, contentColor = Color.White) {
                    Icon(Icons.Default.Add, contentDescription = "Record Income")
                }
                2 -> if (canManageFinance) FloatingActionButton(onClick = { showExpenseDialog = true }, containerColor = SaffronPrimary, contentColor = Color.White) {
                    Icon(Icons.Default.Add, contentDescription = "Record Expense")
                }
                3 -> FloatingActionButton(onClick = { showDonationDialog = true }, containerColor = SaffronPrimary, contentColor = Color.White) {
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
                                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                            Text(fund.name, style = MaterialTheme.typography.titleMedium)
                                            StatusPill(fund.category)
                                        }
                                        Spacer(Modifier.height(6.dp))
                                        Text("Balance: ${formatCurrency(fund.currentBalance)}", style = MaterialTheme.typography.titleLarge, color = RoyalBlueAccent)
                                        Text(
                                            "Income: ${formatCurrency(fund.totalIncome)} • Expense: ${formatCurrency(fund.totalExpense)}",
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = TextSecondary
                                        )
                                    }
                                }
                            }
                        }
                    }
                    1 -> {
                        if (incomes.isEmpty()) {
                            item { EmptyStateView(strings.noDataYet) }
                        } else {
                            items(incomes, key = { it.id }) { inc ->
                                OmCard {
                                    Column(modifier = Modifier.padding(14.dp)) {
                                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                            Text(inc.category.replace('_', ' '), style = MaterialTheme.typography.titleMedium)
                                            StatusPill(inc.approvalStatus, inc.approvalStatus)
                                        }
                                        Text(formatCurrency(inc.amount), style = MaterialTheme.typography.titleLarge, color = SuccessGreen)
                                        Text("${inc.referenceNumber} • ${inc.description}", style = MaterialTheme.typography.bodyMedium, color = TextSecondary)
                                        Text(formatMillis(inc.dateMillis), style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                                        if (canApproveTx && inc.approvalStatus == "PENDING") {
                                            Spacer(Modifier.height(8.dp))
                                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                                Button(onClick = { vm.approveIncome(inc, true) }) {
                                                    Icon(Icons.Default.Check, contentDescription = null)
                                                    Spacer(Modifier.width(4.dp))
                                                    Text(strings.approve)
                                                }
                                                OutlinedButton(onClick = { vm.approveIncome(inc, false) }) {
                                                    Icon(Icons.Default.Close, contentDescription = null)
                                                    Text(strings.reject)
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                    2 -> {
                        if (expenses.isEmpty()) {
                            item { EmptyStateView(strings.noDataYet) }
                        } else {
                            items(expenses, key = { it.id }) { exp ->
                                OmCard {
                                    Column(modifier = Modifier.padding(14.dp)) {
                                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                            Text(exp.category.replace('_', ' '), style = MaterialTheme.typography.titleMedium)
                                            StatusPill(exp.approvalStatus, exp.approvalStatus)
                                        }
                                        Text(formatCurrency(exp.amount), style = MaterialTheme.typography.titleLarge, color = ErrorCrimson)
                                        Text("${exp.referenceNumber} • ${exp.description}", style = MaterialTheme.typography.bodyMedium, color = TextSecondary)
                                        Text(formatMillis(exp.dateMillis), style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                                        if (canApproveTx && exp.approvalStatus == "PENDING") {
                                            Spacer(Modifier.height(8.dp))
                                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                                Button(onClick = { vm.approveExpense(exp, true) }) {
                                                    Text(strings.approve)
                                                }
                                                OutlinedButton(onClick = { vm.approveExpense(exp, false) }) {
                                                    Text(strings.reject)
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                    3 -> {
                        if (donations.isEmpty()) {
                            item { EmptyStateView(strings.noDataYet) }
                        } else {
                            items(donations, key = { it.id }) { don ->
                                OmCard {
                                    Column(modifier = Modifier.padding(14.dp)) {
                                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                            Text(if (don.anonymous) "Anonymous Devotee" else don.donorName, style = MaterialTheme.typography.titleMedium)
                                            StatusPill(don.status, don.status)
                                        }
                                        Text(formatCurrency(don.amount), style = MaterialTheme.typography.titleLarge, color = RoyalBlueAccent)
                                        Text("${don.category} • ${don.paymentMethod} • ${don.purpose}", style = MaterialTheme.typography.bodyMedium, color = TextSecondary)
                                        Text("Receipt: ${don.receiptNumber} • Tx: ${don.transactionId}", style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                                        Spacer(Modifier.height(8.dp))
                                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                            OutlinedButton(onClick = {
                                                PdfGenerator.exportDonationReceiptPdf(context, don)
                                                    .onSuccess { PdfGenerator.sharePdf(context, it) }
                                            }) {
                                                Icon(Icons.Default.ReceiptLong, contentDescription = null)
                                                Spacer(Modifier.width(4.dp))
                                                Text("PDF Receipt")
                                            }
                                            if ((canManageDonations || canApproveTx) && don.status == "PENDING") {
                                                Button(onClick = { vm.verifyDonation(don, true) }) {
                                                    Text("Verify")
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
            title = { Text("Create Fund Account") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(name, { name = it }, label = { Text("Fund Name") }, singleLine = true)
                    OutlinedTextField(category, { category = it }, label = { Text("Category") }, singleLine = true)
                }
            },
            confirmButton = {
                Button(enabled = name.isNotBlank(), onClick = {
                    vm.createFund(name, category)
                    showFundDialog = false
                }) { Text(strings.save) }
            },
            dismissButton = { TextButton(onClick = { showFundDialog = false }) { Text(strings.cancel) } }
        )
    }

    if (showIncomeDialog) {
        var cat by remember { mutableStateOf("SUBSCRIPTION") }
        var amount by remember { mutableStateOf("") }
        var fundId by remember { mutableStateOf(funds.firstOrNull()?.id ?: "general_fund") }
        var memberName by remember { mutableStateOf("") }
        var desc by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showIncomeDialog = false },
            title = { Text("Record Income") },
            text = {
                Column(modifier = Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(listOf("SUBSCRIPTION", "MONTHLY_CONTRIBUTION", "DONATION", "SPECIAL_DONATION", "FESTIVAL_CONTRIBUTION", "OTHER")) { c ->
                            FilterChip(selected = cat == c, onClick = { cat = c }, label = { Text(c) })
                        }
                    }
                    OutlinedTextField(amount, { amount = it }, label = { Text("Amount *") }, singleLine = true)
                    OutlinedTextField(fundId, { fundId = it }, label = { Text("Fund ID") }, singleLine = true)
                    OutlinedTextField(memberName, { memberName = it }, label = { Text("Member / Payer Name") }, singleLine = true)
                    OutlinedTextField(desc, { desc = it }, label = { Text("Description *") })
                }
            },
            confirmButton = {
                val amt = amount.toDoubleOrNull() ?: 0.0
                Button(enabled = amt > 0 && desc.trim().length >= 2, onClick = {
                    vm.recordIncome(cat, amt, fundId, desc, memberName)
                    showIncomeDialog = false
                }) { Text(strings.save) }
            },
            dismissButton = { TextButton(onClick = { showIncomeDialog = false }) { Text(strings.cancel) } }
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
                    OutlinedTextField(amount, { amount = it }, label = { Text("Amount *") }, singleLine = true)
                    OutlinedTextField(fundId, { fundId = it }, label = { Text("Fund ID") }, singleLine = true)
                    OutlinedTextField(desc, { desc = it }, label = { Text("Description *") })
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

    if (showDonationDialog) {
        var donorName by remember { mutableStateOf(access.userAccount?.displayName ?: "") }
        var amount by remember { mutableStateOf("") }
        var cat by remember { mutableStateOf("GENERAL") }
        var method by remember { mutableStateOf("BKASH") }
        var txId by remember { mutableStateOf("") }
        var purpose by remember { mutableStateOf("") }
        var anonymous by remember { mutableStateOf(false) }

        AlertDialog(
            onDismissRequest = { showDonationDialog = false },
            title = { Text(strings.donateNow) },
            text = {
                Column(modifier = Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(donorName, { donorName = it }, label = { Text("Donor Name *") }, singleLine = true)
                    OutlinedTextField(amount, { amount = it }, label = { Text("Amount *") }, singleLine = true)
                    OutlinedTextField(purpose, { purpose = it }, label = { Text("Purpose *") }, singleLine = true)
                    OutlinedTextField(txId, { txId = it }, label = { Text("Transaction ID") }, singleLine = true)
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(listOf("GENERAL", "PUJA", "WELFARE", "BUILDING", "ANNADAN", "EMERGENCY")) { c ->
                            FilterChip(selected = cat == c, onClick = { cat = c }, label = { Text(c) })
                        }
                    }
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(listOf("CASH", "BKASH", "NAGAD", "BANK", "CARD", "OTHER")) { m ->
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
                    vm.recordDonation(donorName, amt, cat, method, txId, purpose, anonymous)
                    showDonationDialog = false
                }) { Text(strings.save) }
            },
            dismissButton = { TextButton(onClick = { showDonationDialog = false }) { Text(strings.cancel) } }
        )
    }
}
