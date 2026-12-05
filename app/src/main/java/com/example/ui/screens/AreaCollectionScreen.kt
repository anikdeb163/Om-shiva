package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AddLocationAlt
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.TableChart
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.localization.LocalAppStrings
import com.example.model.AreaCampaign
import com.example.model.AreaCollectionEntry
import com.example.model.OrgPermission
import com.example.ui.components.ChandaLedgerQuickTabs
import com.example.ui.components.ConfirmActionDialog
import com.example.ui.components.EmptyStateView
import com.example.ui.components.OmCard
import com.example.ui.components.OmTopBar
import com.example.ui.components.StatusPill
import com.example.ui.components.formatBengaliCurrency
import com.example.ui.components.formatBengaliDate
import com.example.ui.components.toBengaliDigits
import com.example.ui.theme.CardWhite
import com.example.ui.theme.ErrorCrimson
import com.example.ui.theme.IvoryBackground
import com.example.ui.theme.RoyalBlueAccent
import com.example.ui.theme.SaffronPrimary
import com.example.ui.theme.SoftGoldBorder
import com.example.ui.theme.SuccessGreen
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.WarmCreamSurface
import com.example.ui.theme.WarningAmber
import com.example.ui.theme.WarningAmberBg
import com.example.util.ExcelGenerator
import com.example.util.PdfGenerator
import com.example.viewmodel.OmShivaViewModel

@Composable
fun AreaCollectionScreen(
    vm: OmShivaViewModel,
    onBack: () -> Unit,
    onNavigate: (String) -> Unit = {}
) {
    val strings = LocalAppStrings.current
    val context = LocalContext.current
    val access by vm.accessContext.collectAsState()
    val campaigns by vm.areaCampaigns.collectAsState()
    val entries by vm.areaCollections.collectAsState()

    val canManageArea = access.isSuperAdmin ||
        access.has(OrgPermission.MANAGE_FINANCE) ||
        access.has(OrgPermission.MANAGE_DONATIONS) ||
        access.has(OrgPermission.APPROVE_TRANSACTIONS)

    var selectedCampaignId by remember { mutableStateOf<String?>(null) }
    var searchQuery by remember { mutableStateOf("") }
    var editingCampaign by remember { mutableStateOf<AreaCampaign?>(null) }
    var editingEntry by remember { mutableStateOf<AreaCollectionEntry?>(null) }
    var deletingCampaign by remember { mutableStateOf<AreaCampaign?>(null) }
    var deletingEntry by remember { mutableStateOf<AreaCollectionEntry?>(null) }

    val filteredEntries = remember(entries, selectedCampaignId, searchQuery) {
        entries.filter { e ->
            val matchesCampaign = selectedCampaignId.isNullOrBlank() || e.campaignId == selectedCampaignId
            val matchesQuery = searchQuery.isBlank() ||
                e.donorName.contains(searchQuery, ignoreCase = true) ||
                e.areaName.contains(searchQuery, ignoreCase = true) ||
                e.houseOrShop.contains(searchQuery, ignoreCase = true) ||
                e.phone.contains(searchQuery, ignoreCase = true) ||
                e.notes.contains(searchQuery, ignoreCase = true)
            matchesCampaign && matchesQuery
        }
    }

    val activeCamp = remember(campaigns, selectedCampaignId) {
        campaigns.firstOrNull { it.id == selectedCampaignId }
    }
    val activeAreaLabel = activeCamp?.areaName?.ifBlank { "সকল এলাকা" } ?: "সকল এলাকা"
    val activeOccasionLabel = activeCamp?.let {
        it.occasion.ifBlank { it.campaignTitle }
    }?.ifBlank { "সকল অনুষ্ঠান" } ?: "সকল অনুষ্ঠান"
    val latestMillis = remember(filteredEntries) {
        filteredEntries.maxOfOrNull { it.dateMillis } ?: System.currentTimeMillis()
    }
    val filteredTotal = remember(filteredEntries) { filteredEntries.sumOf { it.amount } }

    Scaffold(
        containerColor = IvoryBackground,
        topBar = {
            OmTopBar(
                title = strings.areaCollectionTitle,
                onBack = onBack,
                actions = {
                    if (canManageArea) {
                        IconButton(onClick = { editingCampaign = AreaCampaign() }) {
                            Icon(Icons.Default.AddLocationAlt, contentDescription = "নতুন এলাকা যোগ", tint = SaffronPrimary)
                        }
                        if (campaigns.isNotEmpty() || filteredEntries.isNotEmpty()) {
                            IconButton(onClick = {
                                PdfGenerator.exportAreaCollectionsPdf(context, campaigns, filteredEntries)
                                    .onSuccess { PdfGenerator.sharePdf(context, it) }
                                    .onFailure { vm.showMessage("PDF error: ${it.localizedMessage}") }
                            }) {
                                Icon(Icons.Default.PictureAsPdf, contentDescription = strings.exportPdf, tint = SaffronPrimary)
                            }
                            IconButton(onClick = {
                                ExcelGenerator.exportAreaCollectionsExcel(context, campaigns, filteredEntries)
                                    .onSuccess { ExcelGenerator.shareExcel(context, it) }
                                    .onFailure { vm.showMessage("Excel error: ${it.localizedMessage}") }
                            }) {
                                Icon(Icons.Default.TableChart, contentDescription = strings.exportExcel, tint = RoyalBlueAccent)
                            }
                        }
                    }
                }
            )
        },
        floatingActionButton = {
            if (canManageArea) {
                FloatingActionButton(
                    onClick = {
                        val targetCamp = campaigns.firstOrNull { it.id == selectedCampaignId } ?: campaigns.firstOrNull()
                        if (targetCamp == null) {
                            editingCampaign = AreaCampaign()
                        } else {
                            editingEntry = AreaCollectionEntry(
                                campaignId = targetCamp.id,
                                areaName = targetCamp.areaName
                            )
                        }
                    },
                    containerColor = SaffronPrimary,
                    contentColor = Color.White,
                    modifier = Modifier.testTag("add_area_entry_btn")
                ) {
                    Icon(Icons.Default.Add, contentDescription = "এলাকার চাঁদা যোগ করুন")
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
                activeIndex = 2,
                onNavigate = onNavigate
            )

            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (campaigns.isNotEmpty()) {
                    item {
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            item {
                                FilterChip(
                                    selected = selectedCampaignId.isNullOrBlank(),
                                    onClick = { selectedCampaignId = null },
                                    label = { Text("সকল এলাকা") }
                                )
                            }
                            items(campaigns, key = { it.id }) { camp ->
                                FilterChip(
                                    selected = selectedCampaignId == camp.id,
                                    onClick = { selectedCampaignId = if (selectedCampaignId == camp.id) null else camp.id },
                                    label = {
                                        Text(
                                            if (camp.occasion.isNotBlank()) "${camp.areaName} (${camp.occasion})"
                                            else camp.areaName
                                        )
                                    }
                                )
                            }
                        }
                    }
                }

                // Warm Saffron Summary Banner matching traditional Chanda Register
                item {
                    Surface(
                        color = Color(0xFFFFF3E0),
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(1.dp, SoftGoldBorder),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 12.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                text = "এলাকা: $activeAreaLabel • উপলক্ষ্য: $activeOccasionLabel",
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = Color(0xFF5D4037),
                                textAlign = TextAlign.Center
                            )
                            Text(
                                text = "তারিখ: ${formatBengaliDate(latestMillis)} • মোট ক্রমিক: ${toBengaliDigits(filteredEntries.size.toString())} জন • মোট: ${formatBengaliCurrency(filteredTotal)}",
                                style = MaterialTheme.typography.bodyMedium,
                                color = Color(0xFF6D4C41),
                                textAlign = TextAlign.Center
                            )
                        }
                    }
                }

                if (canManageArea) {
                    item {
                        OutlinedTextField(
                            value = searchQuery,
                            onValueChange = { searchQuery = it },
                            placeholder = { Text("দাতা, এলাকা, পাড়া বা ফোন খুঁজুন...") },
                            leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                            singleLine = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("area_entry_search")
                        )
                    }
                }

                // Campaign Progress & Edit/Delete Controls Card(s)
                if (campaigns.isEmpty()) {
                    item {
                        EmptyStateView(
                            message = "এখনো কোনো এলাকার চাঁদা তালিকা তৈরি হয়নি।",
                            icon = Icons.Default.LocationOn,
                            actionLabel = if (canManageArea) "+ নতুন এলাকা তৈরি করুন" else null,
                            onAction = if (canManageArea) { { editingCampaign = AreaCampaign() } } else null
                        )
                    }
                } else {
                    val visibleCampaigns = if (activeCamp != null) listOf(activeCamp) else campaigns
                    item {
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            items(visibleCampaigns, key = { it.id }) { camp ->
                                OmCard(
                                    modifier = Modifier.width(300.dp),
                                    onClick = { selectedCampaignId = if (selectedCampaignId == camp.id) null else camp.id }
                                ) {
                                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                                        Row(
                                            Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(
                                                    camp.areaName,
                                                    style = MaterialTheme.typography.titleMedium,
                                                    color = RoyalBlueAccent,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                                Text(
                                                    camp.occasion.ifBlank { camp.campaignTitle },
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = TextSecondary,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }
                                            StatusPill(camp.status, camp.status)
                                        }
                                        if (camp.targetAmount > 0) {
                                            val progress = (camp.collectedAmount / camp.targetAmount).toFloat().coerceIn(0f, 1f)
                                            LinearProgressIndicator(progress = { progress }, modifier = Modifier.fillMaxWidth(), color = SaffronPrimary)
                                        }
                                        Text(
                                            "আদায়: ${formatBengaliCurrency(camp.collectedAmount)} • ক্রমিক: ${toBengaliDigits(camp.entryCount.toString())} জন",
                                            style = MaterialTheme.typography.labelMedium,
                                            color = SuccessGreen,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                        if (canManageArea) {
                                            Row(
                                                Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                OutlinedButton(
                                                    onClick = { editingEntry = AreaCollectionEntry(campaignId = camp.id, areaName = camp.areaName) },
                                                    modifier = Modifier.heightIn(min = 48.dp)
                                                ) {
                                                    Text("+ দাতা যোগ")
                                                }
                                                Row {
                                                    IconButton(
                                                        onClick = { editingCampaign = camp },
                                                        modifier = Modifier.testTag("edit_campaign_${camp.id}")
                                                    ) {
                                                        Icon(Icons.Default.Edit, contentDescription = strings.edit, tint = RoyalBlueAccent)
                                                    }
                                                    IconButton(
                                                        onClick = { deletingCampaign = camp },
                                                        modifier = Modifier.testTag("delete_campaign_${camp.id}")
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

                // Traditional Bengali Register Table
                if (canManageArea) {
                    if (filteredEntries.isEmpty()) {
                        item { EmptyStateView("এই এলাকায় কোনো চাঁদার ক্রমিক পাওয়া যায়নি।") }
                    } else {
                        item {
                            Surface(
                                color = WarmCreamSurface,
                                shape = RoundedCornerShape(topStart = 12.dp, topEnd = 12.dp),
                                border = BorderStroke(1.dp, SoftGoldBorder),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 14.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "নং",
                                        style = MaterialTheme.typography.labelLarge,
                                        color = TextSecondary,
                                        fontWeight = FontWeight.SemiBold,
                                        modifier = Modifier.width(42.dp)
                                    )
                                    Text(
                                        text = "দাতার নাম ও বিবরণ",
                                        style = MaterialTheme.typography.labelLarge,
                                        color = TextSecondary,
                                        fontWeight = FontWeight.SemiBold,
                                        modifier = Modifier.weight(1f)
                                    )
                                    Text(
                                        text = "টাকা (৳)",
                                        style = MaterialTheme.typography.labelLarge,
                                        color = TextSecondary,
                                        fontWeight = FontWeight.SemiBold,
                                        textAlign = TextAlign.End
                                    )
                                }
                            }
                        }

                        itemsIndexed(filteredEntries, key = { _, item -> item.id }) { idx, entry ->
                            val isZero = entry.amount == 0.0
                            val serialBn = toBengaliDigits((idx + 1).toString().padStart(2, '0'))
                            val subtitleText = listOfNotNull(
                                entry.houseOrShop.takeIf { it.isNotBlank() },
                                entry.areaName.takeIf { it.isNotBlank() },
                                entry.phone.takeIf { it.isNotBlank() }
                            ).joinToString(" • ").ifBlank { entry.areaName }

                            Surface(
                                color = CardWhite,
                                border = BorderStroke(0.6.dp, SoftGoldBorder.copy(alpha = 0.7f)),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(start = 14.dp, end = 6.dp, top = 12.dp, bottom = 12.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = serialBn,
                                            style = MaterialTheme.typography.titleMedium,
                                            color = SaffronPrimary,
                                            fontWeight = FontWeight.Bold,
                                            modifier = Modifier.width(42.dp)
                                        )
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = entry.donorName,
                                                style = MaterialTheme.typography.titleMedium,
                                                color = TextPrimary,
                                                fontWeight = FontWeight.SemiBold
                                            )
                                            if (subtitleText.isNotBlank()) {
                                                Text(
                                                    text = subtitleText,
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = TextSecondary
                                                )
                                            }
                                            if (entry.notes.isNotBlank() || entry.paymentMethod != "CASH") {
                                                Text(
                                                    text = listOfNotNull(
                                                        entry.paymentMethod.takeIf { it.isNotBlank() && it != "CASH" },
                                                        entry.notes.takeIf { it.isNotBlank() }
                                                    ).joinToString(" • "),
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = RoyalBlueAccent
                                                )
                                            }
                                        }
                                        Column(horizontalAlignment = Alignment.End) {
                                            if (isZero) {
                                                Surface(
                                                    color = WarningAmberBg,
                                                    shape = RoundedCornerShape(50)
                                                ) {
                                                    Text(
                                                        text = "৳ ০",
                                                        style = MaterialTheme.typography.labelLarge,
                                                        color = WarningAmber,
                                                        fontWeight = FontWeight.Bold,
                                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                                    )
                                                }
                                            } else {
                                                Text(
                                                    text = formatBengaliCurrency(entry.amount),
                                                    style = MaterialTheme.typography.titleMedium,
                                                    color = SuccessGreen,
                                                    fontWeight = FontWeight.Bold
                                                )
                                            }
                                            Row {
                                                IconButton(
                                                    onClick = { editingEntry = entry },
                                                    modifier = Modifier.testTag("edit_area_entry_${entry.id}")
                                                ) {
                                                    Icon(Icons.Default.Edit, contentDescription = strings.edit, tint = RoyalBlueAccent)
                                                }
                                                IconButton(
                                                    onClick = { deletingEntry = entry },
                                                    modifier = Modifier.testTag("delete_area_entry_${entry.id}")
                                                ) {
                                                    Icon(Icons.Default.Delete, contentDescription = strings.delete, tint = ErrorCrimson)
                                                }
                                            }
                                        }
                                    }
                                    HorizontalDivider(thickness = 0.5.dp, color = SoftGoldBorder.copy(alpha = 0.45f))
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (editingCampaign != null) {
        val c = editingCampaign!!
        var areaName by remember { mutableStateOf(c.areaName) }
        var title by remember { mutableStateOf(c.campaignTitle) }
        var occasion by remember { mutableStateOf(c.occasion) }
        var target by remember { mutableStateOf(if (c.targetAmount > 0) c.targetAmount.toInt().toString() else "") }
        var collector by remember { mutableStateOf(c.collectorName) }
        var status by remember { mutableStateOf(c.status.ifBlank { "ACTIVE" }) }
        var notes by remember { mutableStateOf(c.notes) }

        AlertDialog(
            onDismissRequest = { editingCampaign = null },
            title = { Text(if (c.id.isBlank()) "নতুন এলাকার চাঁদা তালিকা" else "এলাকা তালিকা এডিট") },
            text = {
                Column(modifier = Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(areaName, { areaName = it }, label = { Text("এলাকার নাম (যেমন: হিলচিয়া মধ্য পাড়া) *") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(occasion, { occasion = it }, label = { Text("উপলক্ষ্য / অনুষ্ঠান (যেমন: শ্যামা পূজা)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(title, { title = it }, label = { Text("চাঁদার শিরোনাম *") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(target, { target = it }, label = { Text("লক্ষ্যমাত্রা (৳)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(collector, { collector = it }, label = { Text("সংগ্রহকারীর নাম") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(notes, { notes = it }, label = { Text("বিবরণ / নোট") }, modifier = Modifier.fillMaxWidth())
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(listOf("ACTIVE", "COMPLETED")) { st ->
                            FilterChip(selected = status == st, onClick = { status = st }, label = { Text(st) })
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    enabled = areaName.trim().length >= 2 && title.trim().length >= 2,
                    onClick = {
                        vm.saveAreaCampaign(
                            c.copy(
                                areaName = areaName,
                                campaignTitle = title,
                                occasion = occasion,
                                targetAmount = target.toDoubleOrNull() ?: 0.0,
                                collectorName = collector,
                                status = status,
                                notes = notes
                            )
                        )
                        editingCampaign = null
                    }
                ) { Text(strings.save) }
            },
            dismissButton = { TextButton(onClick = { editingCampaign = null }) { Text(strings.cancel) } }
        )
    }

    if (editingEntry != null) {
        val e = editingEntry!!
        var campId by remember { mutableStateOf(e.campaignId.ifBlank { campaigns.firstOrNull()?.id.orEmpty() }) }
        var areaName by remember { mutableStateOf(e.areaName.ifBlank { campaigns.firstOrNull { it.id == campId }?.areaName.orEmpty() }) }
        var donor by remember { mutableStateOf(e.donorName) }
        var phone by remember { mutableStateOf(e.phone) }
        var house by remember { mutableStateOf(e.houseOrShop) }
        var amount by remember {
            mutableStateOf(
                if (e.id.isBlank()) "0"
                else if (e.amount % 1.0 == 0.0) e.amount.toInt().toString()
                else e.amount.toString()
            )
        }
        var method by remember { mutableStateOf(e.paymentMethod.ifBlank { "CASH" }) }
        var notes by remember { mutableStateOf(e.notes) }

        AlertDialog(
            onDismissRequest = { editingEntry = null },
            title = { Text(if (e.id.isBlank()) "দাতার চাঁদা যোগ করুন" else "চাঁদার এন্ট্রি এডিট") },
            text = {
                Column(modifier = Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (campaigns.isNotEmpty()) {
                        Text("এলাকা নির্বাচন করুন", style = MaterialTheme.typography.labelSmall)
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            items(campaigns) { c ->
                                FilterChip(
                                    selected = campId == c.id,
                                    onClick = {
                                        campId = c.id
                                        areaName = c.areaName
                                    },
                                    label = { Text(c.areaName) }
                                )
                            }
                        }
                    }
                    OutlinedTextField(donor, { donor = it }, label = { Text("দাতার নাম *") }, singleLine = true, modifier = Modifier.fillMaxWidth().testTag("area_donor_input"))
                    OutlinedTextField(
                        value = amount,
                        onValueChange = { amount = it },
                        label = { Text("টাকার পরিমাণ (৳) — ০ টাকাও অনুমোদিত *") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("area_amount_input")
                    )
                    OutlinedTextField(house, { house = it }, label = { Text("পাড়া / বাড়ি / দোকান") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(phone, { phone = it }, label = { Text("ফোন নম্বর") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(listOf("CASH", "BKASH", "QR", "OTHER")) { m ->
                            FilterChip(selected = method == m, onClick = { method = m }, label = { Text(m) })
                        }
                    }
                    OutlinedTextField(notes, { notes = it }, label = { Text("মন্তব্য / নোট") }, modifier = Modifier.fillMaxWidth())
                }
            },
            confirmButton = {
                val amt = amount.trim().ifBlank { "0" }.toDoubleOrNull()
                Button(
                    enabled = donor.trim().length >= 2 && amt != null && amt >= 0.0 && areaName.isNotBlank(),
                    onClick = {
                        vm.saveAreaCollectionEntry(
                            e.copy(
                                campaignId = campId,
                                areaName = areaName,
                                donorName = donor,
                                phone = phone,
                                houseOrShop = house,
                                amount = amt ?: 0.0,
                                paymentMethod = method,
                                notes = notes
                            )
                        )
                        editingEntry = null
                    },
                    modifier = Modifier.testTag("area_entry_save_btn")
                ) { Text(strings.save) }
            },
            dismissButton = { TextButton(onClick = { editingEntry = null }) { Text(strings.cancel) } }
        )
    }

    if (deletingCampaign != null) {
        ConfirmActionDialog(
            title = "এলাকা তালিকা মুছুন",
            message = "\"${deletingCampaign!!.areaName}\" এবং এর সকল সংগ্রহের এন্ট্রি মুছে ফেলতে চান?",
            confirmLabel = strings.delete,
            isDestructive = true,
            onConfirm = {
                if (selectedCampaignId == deletingCampaign!!.id) selectedCampaignId = null
                vm.deleteAreaCampaign(deletingCampaign!!.id)
                deletingCampaign = null
            },
            onDismiss = { deletingCampaign = null }
        )
    }

    if (deletingEntry != null) {
        ConfirmActionDialog(
            title = "এন্ট্রি মুছে ফেলুন",
            message = "${deletingEntry!!.donorName} (${formatBengaliCurrency(deletingEntry!!.amount)}) এন্ট্রিটি মুছে ফেলতে চান?",
            confirmLabel = strings.delete,
            isDestructive = true,
            onConfirm = {
                vm.deleteAreaCollectionEntry(deletingEntry!!)
                deletingEntry = null
            },
            onDismiss = { deletingEntry = null }
        )
    }
}
