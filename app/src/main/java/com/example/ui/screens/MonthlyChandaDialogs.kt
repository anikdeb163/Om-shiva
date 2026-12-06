package com.example.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Gavel
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.compose.material.icons.filled.ReceiptLong
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.localization.LocalAppStrings
import com.example.model.MemberProfile
import com.example.model.MonthlyChandaRecord
import com.example.model.PaymentSettingsDoc
import com.example.model.collectedAmount
import com.example.model.effectiveFine
import com.example.model.isPaidStatus
import com.example.model.isPendingVerification
import com.example.model.isUnpaidDue
import com.example.model.totalPayable
import com.example.ui.components.OmAsyncOrEncodedImage
import com.example.ui.components.OmCard
import com.example.ui.components.StatusPill
import com.example.ui.components.ZoomableQrCodeDialog
import com.example.ui.components.ZoomableScreenshotDialog
import com.example.ui.components.formatCurrency
import com.example.ui.components.formatDateOnly
import com.example.ui.theme.ErrorCrimson
import com.example.ui.theme.ErrorCrimsonBg
import com.example.ui.theme.RoyalBlueAccent
import com.example.ui.theme.SaffronPrimary
import com.example.ui.theme.SuccessGreen
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.WarningAmber
import com.example.util.PdfGenerator
import com.example.util.QrCodeUtils
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun PaymentSettingsDialog(
    initial: PaymentSettingsDoc?,
    onDismiss: () -> Unit,
    onSave: (PaymentSettingsDoc, Uri?) -> Unit
) {
    val strings = LocalAppStrings.current
    var defaultAmt by remember { mutableStateOf((initial?.defaultMonthlyChanda ?: 200.0).toInt().toString()) }
    var dueDayText by remember { mutableStateOf((initial?.installmentDueDay ?: 10).coerceIn(1, 28).toString()) }
    var fineText by remember { mutableStateOf((initial?.fineAmountPerInstallment ?: 10.0).toInt().toString()) }
    var bkash by remember { mutableStateOf(initial?.bkashNumber ?: "") }
    var instructions by remember { mutableStateOf(initial?.paymentInstructions ?: "") }
    var qrText by remember { mutableStateOf(initial?.qrPayloadText ?: "") }
    var existingQrUrl by remember { mutableStateOf(initial?.paymentQrImageUrl ?: "") }
    var pickedUri by remember { mutableStateOf<Uri?>(null) }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) pickedUri = uri
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("bKash ও বাংলা QR পেমেন্ট সেটিংস") },
        text = {
            Column(
                modifier = Modifier
                    .verticalScroll(rememberScrollState())
                    .fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(
                    onClick = { picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                ) {
                    Icon(Icons.Default.PhotoCamera, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text(
                        when {
                            pickedUri != null -> "নতুন বাংলা QR ছবি নির্বাচিত ✓"
                            existingQrUrl.isNotBlank() -> "কাস্টম বাংলা QR ছবি পরিবর্তন করুন"
                            else -> "কাস্টম বাংলা QR ছবি আপলোড করুন"
                        }
                    )
                }
                if (pickedUri != null) {
                    AsyncImage(
                        model = pickedUri,
                        contentDescription = "Selected QR",
                        contentScale = ContentScale.Fit,
                        modifier = Modifier
                            .size(120.dp)
                            .align(Alignment.CenterHorizontally)
                            .clip(RoundedCornerShape(10.dp))
                    )
                } else if (existingQrUrl.isNotBlank()) {
                    OmAsyncOrEncodedImage(
                        source = existingQrUrl,
                        contentDescription = "Current QR",
                        contentScale = ContentScale.Fit,
                        modifier = Modifier
                            .size(120.dp)
                            .align(Alignment.CenterHorizontally)
                            .clip(RoundedCornerShape(10.dp))
                    )
                    TextButton(
                        onClick = { existingQrUrl = "" },
                        modifier = Modifier.align(Alignment.CenterHorizontally)
                    ) {
                        Text("কাস্টম QR ছবি সরিয়ে অটো-QR ব্যবহার করুন", color = ErrorCrimson)
                    }
                }

                OutlinedTextField(
                    value = defaultAmt,
                    onValueChange = { defaultAmt = it },
                    label = { Text("মাসিক চাঁদার পরিমাণ (৳) *") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = bkash,
                    onValueChange = { bkash = it },
                    label = { Text("bKash নম্বর (Personal / Merchant) *") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("settings_bkash_input")
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = dueDayText,
                        onValueChange = { dueDayText = it },
                        label = { Text("শেষ তারিখ (১–২৮)") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = fineText,
                        onValueChange = { fineText = it },
                        label = { Text("বিলম্ব জরিমানা (৳)") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }
                OutlinedTextField(
                    value = qrText,
                    onValueChange = { qrText = it },
                    label = { Text("বাংলা QR / bKash পেমেন্ট টেক্সট (ঐচ্ছিক)") },
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = instructions,
                    onValueChange = { instructions = it },
                    label = { Text("পেমেন্ট নির্দেশনা") },
                    minLines = 2,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            val rate = defaultAmt.toDoubleOrNull() ?: 0.0
            val dueDay = (dueDayText.toIntOrNull() ?: 10).coerceIn(1, 28)
            val fine = (fineText.toDoubleOrNull() ?: 10.0).coerceAtLeast(0.0)
            Button(
                enabled = rate > 0.0 && bkash.trim().length >= 5,
                onClick = {
                    onSave(
                        PaymentSettingsDoc(
                            defaultMonthlyChanda = rate,
                            installmentDueDay = dueDay,
                            fineAmountPerInstallment = fine,
                            bkashNumber = bkash.trim(),
                            bankName = "",
                            bankAccountName = "",
                            bankAccountNumber = "",
                            bankBranchOrRouting = "",
                            nagadNumber = "",
                            rocketNumber = "",
                            paymentInstructions = instructions.trim(),
                            qrPayloadText = qrText.trim(),
                            paymentQrImageUrl = existingQrUrl
                        ),
                        pickedUri
                    )
                },
                modifier = Modifier.testTag("save_payment_settings_btn")
            ) { Text(strings.save) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(strings.cancel) } }
    )
}

@Composable
fun GenerateMonthlyChandaDialog(
    defaultRate: Double,
    defaultDueDay: Int = 10,
    members: List<MemberProfile> = emptyList(),
    existingRecords: List<MonthlyChandaRecord> = emptyList(),
    onDismiss: () -> Unit,
    onGenerate: (monthKey: String, monthLabel: String, amount: Double, dueDay: Int, selectedMemberIds: Set<String>?) -> Unit
) {
    val strings = LocalAppStrings.current
    val curKey = remember { SimpleDateFormat("yyyy-MM", Locale.ENGLISH).format(Date()) }
    val curLabel = remember { SimpleDateFormat("MMMM yyyy", Locale.ENGLISH).format(Date()) }

    var monthKey by remember { mutableStateOf(curKey) }
    var monthLabel by remember { mutableStateOf(curLabel) }
    var amount by remember { mutableStateOf(defaultRate.toInt().toString()) }
    var dueDayText by remember { mutableStateOf(defaultDueDay.coerceIn(1, 28).toString()) }
    var memberSearch by remember { mutableStateOf("") }

    val approvedMembers = remember(members) {
        members.filter { it.approvalStatus == "APPROVED" && it.status == "ACTIVE" }
            .sortedBy { it.fullName }
    }
    var selectedIds by remember(approvedMembers) {
        mutableStateOf(approvedMembers.map { it.id }.toSet())
    }

    val existingForMonthMemberKeys = remember(existingRecords, monthKey) {
        val target = monthKey.trim()
        existingRecords.filter { it.monthKey == target }
            .flatMap { listOfNotNull(it.memberId.takeIf(String::isNotBlank), it.memberUid.takeIf(String::isNotBlank)) }
            .toSet()
    }

    val visibleMembers = remember(approvedMembers, memberSearch) {
        approvedMembers.filter { m ->
            memberSearch.isBlank() ||
                m.fullName.contains(memberSearch, ignoreCase = true) ||
                m.membershipNumber.contains(memberSearch, ignoreCase = true) ||
                m.phone.contains(memberSearch, ignoreCase = true)
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("মাসের চাঁদা তৈরি করুন") },
        text = {
            Column(
                modifier = Modifier
                    .verticalScroll(rememberScrollState())
                    .fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    "নির্বাচিত সক্রিয় সদস্যদের জন্য নির্ধারিত শেষ তারিখসহ এই মাসের চাঁদার কিস্তি তৈরি হবে।",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary
                )
                OutlinedTextField(monthKey, { monthKey = it }, label = { Text("Month Key (e.g. 2026-12) *") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(monthLabel, { monthLabel = it }, label = { Text("মাসের নাম (e.g. ডিসেম্বর ২০২৬) *") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(amount, { amount = it }, label = { Text("চাঁদার পরিমাণ (৳) *") }, singleLine = true, modifier = Modifier.weight(1f))
                    OutlinedTextField(dueDayText, { dueDayText = it }, label = { Text("শেষ দিন (১-২৮)") }, singleLine = true, modifier = Modifier.weight(1f))
                }

                if (approvedMembers.isNotEmpty()) {
                    HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            "সদস্য নির্বাচন (${selectedIds.size}/${approvedMembers.size})",
                            style = MaterialTheme.typography.labelLarge,
                            color = RoyalBlueAccent
                        )
                        Row {
                            TextButton(
                                onClick = { selectedIds = approvedMembers.map { it.id }.toSet() },
                                modifier = Modifier.testTag("select_all_chanda_members")
                            ) { Text("সব নির্বাচন") }
                            TextButton(
                                onClick = { selectedIds = emptySet() },
                                modifier = Modifier.testTag("clear_all_chanda_members")
                            ) { Text("সব বাতিল") }
                        }
                    }
                    OutlinedTextField(
                        value = memberSearch,
                        onValueChange = { memberSearch = it },
                        placeholder = { Text("সদস্য খুঁজুন...") },
                        leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 200.dp)
                            .verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        visibleMembers.forEach { m ->
                            val isChecked = m.id in selectedIds
                            val alreadyCreated = m.id in existingForMonthMemberKeys || (m.userId.isNotBlank() && m.userId in existingForMonthMemberKeys)
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        selectedIds = if (isChecked) selectedIds - m.id else selectedIds + m.id
                                    }
                                    .padding(vertical = 2.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Checkbox(
                                    checked = isChecked,
                                    onCheckedChange = { checked ->
                                        selectedIds = if (checked) selectedIds + m.id else selectedIds - m.id
                                    }
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(m.fullName, style = MaterialTheme.typography.bodyMedium)
                                    Text(m.membershipNumber.ifBlank { m.phone }, style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                                }
                                if (alreadyCreated) {
                                    StatusPill("ইতিমধ্যে তৈরি", "PAID")
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            val amt = amount.toDoubleOrNull() ?: 0.0
            val dueDay = (dueDayText.toIntOrNull() ?: defaultDueDay).coerceIn(1, 28)
            Button(
                enabled = amt > 0.0 && monthKey.isNotBlank() && monthLabel.isNotBlank() && (approvedMembers.isEmpty() || selectedIds.isNotEmpty()),
                onClick = {
                    val filterSet = if (approvedMembers.isEmpty() || selectedIds.size == approvedMembers.size) null else selectedIds
                    onGenerate(monthKey.trim(), monthLabel.trim(), amt, dueDay, filterSet)
                },
                modifier = Modifier.testTag("confirm_generate_chanda_btn")
            ) { Text("তৈরি করুন (${selectedIds.size})") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(strings.cancel) } }
    )
}

@Composable
fun IndividualMemberPickerDialog(
    members: List<MemberProfile>,
    onDismiss: () -> Unit,
    onSelectMember: (MemberProfile) -> Unit
) {
    val strings = LocalAppStrings.current
    var query by remember { mutableStateOf("") }
    val approved = remember(members, query) {
        members.filter { it.approvalStatus == "APPROVED" }
            .filter { m ->
                query.isBlank() ||
                    m.fullName.contains(query, ignoreCase = true) ||
                    m.membershipNumber.contains(query, ignoreCase = true) ||
                    m.phone.contains(query, ignoreCase = true)
            }
            .sortedBy { it.fullName }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("ব্যক্তিগত চাঁদার জন্য সদস্য নির্বাচন") },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    placeholder = { Text("নাম, আইডি বা ফোন খুঁজুন...") },
                    leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("individual_member_search_input")
                )
                if (approved.isEmpty()) {
                    Text("কোনো অনুমোদিত সদস্য পাওয়া যায়নি।", style = MaterialTheme.typography.bodyMedium, color = TextSecondary)
                } else {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 280.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        items(approved, key = { it.id }) { m ->
                            OmCard(
                                onClick = { onSelectMember(m) },
                                modifier = Modifier.testTag("pick_member_${m.id}")
                            ) {
                                Column(modifier = Modifier.padding(12.dp)) {
                                    Text(m.fullName, style = MaterialTheme.typography.titleSmall)
                                    Text("${m.membershipNumber} • ${m.phone}", style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = { TextButton(onClick = onDismiss) { Text(strings.cancel) } }
    )
}

@Composable
fun ChandaEntryDialog(
    initial: MonthlyChandaRecord,
    isAdmin: Boolean,
    settings: PaymentSettingsDoc?,
    onDismiss: () -> Unit,
    onSave: (MonthlyChandaRecord, Uri?) -> Unit
) {
    val strings = LocalAppStrings.current
    val curKey = remember { SimpleDateFormat("yyyy-MM", Locale.ENGLISH).format(Date()) }
    val curLabel = remember { SimpleDateFormat("MMMM yyyy", Locale.ENGLISH).format(Date()) }

    var monthKey by remember { mutableStateOf(initial.monthKey.ifBlank { curKey }) }
    var monthLabel by remember { mutableStateOf(initial.monthLabel.ifBlank { curLabel }) }
    var amountText by remember {
        mutableStateOf(
            (if (initial.amount > 0) initial.amount else (settings?.defaultMonthlyChanda ?: 200.0)).toInt().toString()
        )
    }
    val allowedMethods = remember(isAdmin) {
        if (isAdmin) listOf("BKASH", "QR", "CASH") else listOf("BKASH", "QR")
    }
    var method by remember {
        mutableStateOf(
            initial.paymentMethod.takeIf { it in allowedMethods } ?: if (isAdmin) "CASH" else "BKASH"
        )
    }
    var txId by remember { mutableStateOf(initial.transactionId) }
    var notes by remember { mutableStateOf(initial.notes) }
    var status by remember {
        mutableStateOf(
            if (isAdmin) {
                when {
                    initial.id.isBlank() || initial.isPendingVerification() || initial.isPaidStatus() -> "APPROVED"
                    else -> initial.status
                }
            } else "PENDING"
        )
    }
    var pickedScreenshotUri by remember { mutableStateOf<Uri?>(null) }
    var zoomImageQrSource by remember { mutableStateOf<String?>(null) }
    var zoomGeneratedQrText by remember { mutableStateOf<String?>(null) }

    val screenshotPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) pickedScreenshotUri = uri
    }

    val amt = amountText.toDoubleOrNull() ?: 0.0
    val fineAmt = initial.effectiveFine()
    val totalToPay = (amt + fineAmt).coerceAtLeast(0.0)

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                when {
                    isAdmin && initial.id.isBlank() -> "সদস্যের চাঁদা যোগ করুন"
                    isAdmin -> "চাঁদা আপডেট / সংগ্রহ"
                    else -> "bKash / বাংলা QR পেমেন্ট"
                }
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .verticalScroll(rememberScrollState())
                    .fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (initial.memberName.isNotBlank()) {
                    Text(
                        "${initial.memberName} (${initial.memberNumber})",
                        style = MaterialTheme.typography.titleSmall,
                        color = RoyalBlueAccent
                    )
                }

                if (initial.status == "REJECTED" && initial.rejectionReason.isNotBlank()) {
                    Surface(
                        color = ErrorCrimsonBg,
                        border = BorderStroke(1.dp, ErrorCrimson.copy(alpha = 0.35f)),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            "পূর্বের পেমেন্ট বাতিল হয়েছে: ${initial.rejectionReason}",
                            style = MaterialTheme.typography.bodySmall,
                            color = ErrorCrimson,
                            modifier = Modifier.padding(10.dp)
                        )
                    }
                }

                Surface(
                    color = Color(0xFFF4F6FB),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        if (initial.dueDateMillis > 0L) {
                            Text(
                                "পরিশোধের শেষ তারিখ: ${formatDateOnly(initial.dueDateMillis)}",
                                style = MaterialTheme.typography.labelSmall,
                                color = TextSecondary
                            )
                        }
                        Text(
                            "মূল চাঁদা: ${formatCurrency(amt)}" +
                                if (fineAmt > 0.0) " + বিলম্ব জরিমানা: ${formatCurrency(fineAmt)}" else "",
                            style = MaterialTheme.typography.bodySmall,
                            color = if (fineAmt > 0.0) ErrorCrimson else TextSecondary
                        )
                        Text(
                            "মোট প্রদেয়: ${formatCurrency(totalToPay)}",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = RoyalBlueAccent
                        )
                    }
                }

                if (!isAdmin && settings != null) {
                    val qrPreviewText = buildPaymentQrText(settings)
                    if (settings.paymentQrImageUrl.isNotBlank()) {
                        Surface(
                            onClick = { zoomImageQrSource = settings.paymentQrImageUrl },
                            shape = RoundedCornerShape(12.dp),
                            color = Color.White,
                            modifier = Modifier.align(Alignment.CenterHorizontally)
                        ) {
                            OmAsyncOrEncodedImage(
                                source = settings.paymentQrImageUrl,
                                contentDescription = "Bangla QR - Tap to enlarge",
                                contentScale = ContentScale.Fit,
                                modifier = Modifier
                                    .size(136.dp)
                                    .padding(4.dp)
                                    .clip(RoundedCornerShape(10.dp))
                            )
                        }
                        Text(
                            "বড় করতে QR-এ ট্যাপ করুন",
                            style = MaterialTheme.typography.labelSmall,
                            color = RoyalBlueAccent,
                            modifier = Modifier.align(Alignment.CenterHorizontally)
                        )
                    } else if (qrPreviewText.isNotBlank()) {
                        val bmp = remember(qrPreviewText) { QrCodeUtils.generateQrBitmap(qrPreviewText, 260).asImageBitmap() }
                        Surface(
                            onClick = { zoomGeneratedQrText = qrPreviewText },
                            shape = RoundedCornerShape(12.dp),
                            color = Color.White,
                            modifier = Modifier.align(Alignment.CenterHorizontally)
                        ) {
                            Image(
                                bitmap = bmp,
                                contentDescription = "Bangla QR - Tap to enlarge",
                                modifier = Modifier
                                    .size(136.dp)
                                    .padding(4.dp)
                            )
                        }
                        Text(
                            "বড় করতে QR-এ ট্যাপ করুন",
                            style = MaterialTheme.typography.labelSmall,
                            color = RoyalBlueAccent,
                            modifier = Modifier.align(Alignment.CenterHorizontally)
                        )
                    }
                    if (settings.bkashNumber.isNotBlank()) {
                        Text(
                            "bKash নম্বর: ${settings.bkashNumber}",
                            style = MaterialTheme.typography.labelLarge,
                            color = RoyalBlueAccent,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.align(Alignment.CenterHorizontally)
                        )
                    }
                    if (settings.paymentInstructions.isNotBlank()) {
                        Text(settings.paymentInstructions, style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                    }
                }

                OutlinedTextField(
                    value = monthKey,
                    onValueChange = { if (initial.id.isBlank()) monthKey = it },
                    enabled = initial.id.isBlank(),
                    label = { Text("Month Key (YYYY-MM)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = monthLabel,
                    onValueChange = { if (initial.id.isBlank() || isAdmin) monthLabel = it },
                    enabled = initial.id.isBlank() || isAdmin,
                    label = { Text("মাসের নাম *") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = amountText,
                    onValueChange = { amountText = it },
                    enabled = isAdmin || initial.id.isBlank(),
                    label = { Text("মূল চাঁদা (৳) *") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                Text("পেমেন্ট মাধ্যম", style = MaterialTheme.typography.labelSmall)
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(allowedMethods) { m ->
                        FilterChip(
                            selected = method == m,
                            onClick = { method = m },
                            label = { Text(if (m == "QR") "Bangla QR" else m) }
                        )
                    }
                }

                OutlinedTextField(
                    value = txId,
                    onValueChange = { txId = it },
                    label = { Text(if (!isAdmin || method != "CASH") "bKash Transaction ID (TrxID) *" else "Transaction ID / Ref") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("chanda_tx_input")
                )

                if (method != "CASH") {
                    OutlinedButton(
                        onClick = { screenshotPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("pick_screenshot_btn")
                    ) {
                        Icon(Icons.Default.PhotoCamera, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text(
                            when {
                                pickedScreenshotUri != null -> "পেমেন্ট স্ক্রিনশট নির্বাচিত ✓"
                                initial.screenshotUrl.isNotBlank() -> "পেমেন্ট স্ক্রিনশট পরিবর্তন করুন"
                                else -> "পেমেন্ট স্ক্রিনশট আপলোড করুন *"
                            }
                        )
                    }
                    if (pickedScreenshotUri != null) {
                        AsyncImage(
                            model = pickedScreenshotUri,
                            contentDescription = "Selected Screenshot",
                            contentScale = ContentScale.Fit,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(140.dp)
                                .clip(RoundedCornerShape(10.dp))
                        )
                    } else if (initial.screenshotUrl.isNotBlank()) {
                        OmAsyncOrEncodedImage(
                            source = initial.screenshotUrl,
                            contentDescription = "Existing Screenshot",
                            contentScale = ContentScale.Fit,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(140.dp)
                                .clip(RoundedCornerShape(10.dp))
                        )
                    }
                }

                OutlinedTextField(notes, { notes = it }, label = { Text("নোট / মন্তব্য") }, modifier = Modifier.fillMaxWidth())

                if (isAdmin) {
                    Text("স্ট্যাটাস", style = MaterialTheme.typography.labelSmall)
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(listOf("APPROVED", "DUE", "OVERDUE", "WAIVED")) { st ->
                            FilterChip(selected = status == st, onClick = { status = st }, label = { Text(st) })
                        }
                    }
                }
            }
        },
        confirmButton = {
            val hasProof = method == "CASH" || (txId.trim().length >= 4 && (pickedScreenshotUri != null || initial.screenshotUrl.isNotBlank()))
            val canSubmit = amt > 0.0 && monthKey.isNotBlank() && (isAdmin || hasProof)
            Button(
                enabled = canSubmit,
                onClick = {
                    val paidAmt = if (status == "APPROVED" || !isAdmin) totalToPay else 0.0
                    onSave(
                        initial.copy(
                            monthKey = monthKey.trim(),
                            monthLabel = monthLabel.trim(),
                            amount = amt,
                            paidAmount = paidAmt,
                            status = if (isAdmin) status else "PENDING",
                            paymentMethod = method,
                            transactionId = txId.trim(),
                            notes = notes.trim()
                        ),
                        pickedScreenshotUri
                    )
                },
                modifier = Modifier.testTag("chanda_submit_btn")
            ) {
                Text(if (isAdmin) strings.save else "জমা দিন")
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(strings.cancel) } }
    )

    if (zoomImageQrSource != null) {
        ZoomableScreenshotDialog(
            source = zoomImageQrSource!!,
            title = "বাংলা QR / পেমেন্ট কোড",
            onDismiss = { zoomImageQrSource = null }
        )
    }

    if (zoomGeneratedQrText != null) {
        ZoomableQrCodeDialog(
            qrText = zoomGeneratedQrText!!,
            bkashNumber = settings?.bkashNumber.orEmpty(),
            onDismiss = { zoomGeneratedQrText = null }
        )
    }
}

@Composable
fun MemberChandaLedgerDialog(
    member: MemberProfile,
    records: List<MonthlyChandaRecord>,
    isAdmin: Boolean,
    onDismiss: () -> Unit,
    onAddNew: () -> Unit,
    onEditRecord: (MonthlyChandaRecord) -> Unit,
    onDeleteRecord: (MonthlyChandaRecord) -> Unit,
    onWaiveFine: (MonthlyChandaRecord) -> Unit
) {
    val context = LocalContext.current
    val totalPaid = records.filter { it.isPaidStatus() }.sumOf { it.collectedAmount() }
    val totalDue = records.filter { it.isUnpaidDue() || it.isPendingVerification() }.sumOf { it.totalPayable() }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Column {
                Text(member.fullName, style = MaterialTheme.typography.titleMedium)
                Text("${member.membershipNumber} • ${member.phone}", style = MaterialTheme.typography.labelSmall, color = TextSecondary)
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .verticalScroll(rememberScrollState())
                    .fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Surface(color = Color(0xFFF4F6FB), shape = RoundedCornerShape(12.dp), modifier = Modifier.fillMaxWidth()) {
                    Row(Modifier.padding(12.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                        Column {
                            Text("মোট জমা", style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                            Text(formatCurrency(totalPaid), fontWeight = FontWeight.Bold, color = SuccessGreen)
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            Text("মোট বকেয়া (জরিমানাসহ)", style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                            Text(formatCurrency(totalDue), fontWeight = FontWeight.Bold, color = ErrorCrimson)
                        }
                    }
                }
                if (isAdmin) {
                    Button(
                        onClick = onAddNew,
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = SaffronPrimary)
                    ) {
                        Icon(Icons.Default.Add, contentDescription = null)
                        Spacer(Modifier.width(6.dp))
                        Text("নতুন মাসের চাঁদা / নগদ আদায়")
                    }
                }
                if (records.isEmpty()) {
                    Text("এই সদস্যের কোনো চাঁদার রেকর্ড নেই।", style = MaterialTheme.typography.bodyMedium, color = TextSecondary)
                } else {
                    records.sortedByDescending { it.monthKey }.forEach { rec ->
                        val fine = rec.effectiveFine()
                        OmCard {
                            Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                    Text(rec.monthLabel.ifBlank { rec.monthKey }, style = MaterialTheme.typography.titleSmall)
                                    StatusPill(rec.status, rec.status)
                                }
                                Text(
                                    "মূল: ${formatCurrency(rec.amount)}" +
                                        (if (fine > 0.0) " + জরিমানা: ${formatCurrency(fine)}" else "") +
                                        " • মোট: ${formatCurrency(rec.totalPayable())}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = if (fine > 0.0) ErrorCrimson else TextSecondary
                                )
                                if (rec.dueDateMillis > 0L) {
                                    Text("শেষ তারিখ: ${formatDateOnly(rec.dueDateMillis)}", style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                                }
                                if (rec.transactionId.isNotBlank() || rec.paymentMethod.isNotBlank()) {
                                    Text("${rec.paymentMethod} • Tx: ${rec.transactionId.ifBlank { "-" }}", style = MaterialTheme.typography.labelSmall, color = RoyalBlueAccent)
                                }
                                if (rec.fineWaived) {
                                    Text("জরিমানা মওকুফ: ${rec.fineWaiveReason}", style = MaterialTheme.typography.labelSmall, color = WarningAmber)
                                }
                                if (rec.rejectionReason.isNotBlank() && rec.status == "REJECTED") {
                                    Text("বাতিল: ${rec.rejectionReason}", style = MaterialTheme.typography.labelSmall, color = ErrorCrimson)
                                }
                                if (rec.screenshotUrl.isNotBlank()) {
                                    OmAsyncOrEncodedImage(
                                        source = rec.screenshotUrl,
                                        contentDescription = "Payment Screenshot",
                                        contentScale = ContentScale.Fit,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(110.dp)
                                            .clip(RoundedCornerShape(8.dp))
                                    )
                                }
                                Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                                    if (rec.isPaidStatus()) {
                                        TextButton(onClick = {
                                            PdfGenerator.exportChandaReceiptPdf(context, rec)
                                                .onSuccess { PdfGenerator.sharePdf(context, it) }
                                        }) {
                                            Icon(Icons.Default.ReceiptLong, contentDescription = null, modifier = Modifier.size(16.dp))
                                            Spacer(Modifier.width(4.dp))
                                            Text("রসিদ")
                                        }
                                    }
                                    if (isAdmin && fine > 0.0 && !rec.isPaidStatus()) {
                                        TextButton(onClick = { onWaiveFine(rec) }) {
                                            Icon(Icons.Default.Gavel, contentDescription = null, tint = WarningAmber, modifier = Modifier.size(16.dp))
                                            Spacer(Modifier.width(4.dp))
                                            Text("জরিমানা মওকুফ", color = WarningAmber)
                                        }
                                    }
                                    if (isAdmin) {
                                        IconButton(onClick = { onEditRecord(rec) }) {
                                            Icon(Icons.Default.Edit, contentDescription = "Edit", tint = RoyalBlueAccent)
                                        }
                                        IconButton(onClick = { onDeleteRecord(rec) }) {
                                            Icon(Icons.Default.Delete, contentDescription = "Delete", tint = ErrorCrimson)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("বন্ধ করুন") }
        }
    )
}

fun buildPaymentQrText(settings: PaymentSettingsDoc): String {
    if (settings.qrPayloadText.isNotBlank()) return settings.qrPayloadText.trim()
    return if (settings.bkashNumber.isNotBlank()) "SHIVA_SANGHA_BKASH|${settings.bkashNumber}" else ""
}
