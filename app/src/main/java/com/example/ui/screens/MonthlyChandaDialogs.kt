package com.example.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.compose.material.icons.filled.ReceiptLong
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.localization.LocalAppStrings
import com.example.model.MemberProfile
import com.example.model.MonthlyChandaRecord
import com.example.model.PaymentSettingsDoc
import com.example.ui.components.OmAsyncOrEncodedImage
import com.example.ui.components.OmCard
import com.example.ui.components.StatusPill
import com.example.ui.components.formatCurrency
import com.example.ui.theme.ErrorCrimson
import com.example.ui.theme.RoyalBlueAccent
import com.example.ui.theme.SaffronPrimary
import com.example.ui.theme.SuccessGreen
import com.example.ui.theme.TextSecondary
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
    var bankName by remember { mutableStateOf(initial?.bankName ?: "") }
    var accName by remember { mutableStateOf(initial?.bankAccountName ?: "") }
    var accNo by remember { mutableStateOf(initial?.bankAccountNumber ?: "") }
    var branch by remember { mutableStateOf(initial?.bankBranchOrRouting ?: "") }
    var bkash by remember { mutableStateOf(initial?.bkashNumber ?: "") }
    var nagad by remember { mutableStateOf(initial?.nagadNumber ?: "") }
    var rocket by remember { mutableStateOf(initial?.rocketNumber ?: "") }
    var instructions by remember { mutableStateOf(initial?.paymentInstructions ?: "") }
    var qrText by remember { mutableStateOf(initial?.qrPayloadText ?: "") }
    var existingQrUrl by remember { mutableStateOf(initial?.paymentQrImageUrl ?: "") }
    var pickedUri by remember { mutableStateOf<Uri?>(null) }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) pickedUri = uri
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(strings.paymentSettingsTitle) },
        text = {
            Column(
                modifier = Modifier
                    .verticalScroll(rememberScrollState())
                    .fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(
                    onClick = { picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Default.PhotoCamera, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text(
                        when {
                            pickedUri != null -> "নতুন QR ছবি নির্বাচিত"
                            existingQrUrl.isNotBlank() -> "কাস্টম QR ছবি পরিবর্তন করুন"
                            else -> "কাস্টম পেমেন্ট QR ছবি আপলোড করুন"
                        }
                    )
                }
                if (pickedUri == null && existingQrUrl.isNotBlank()) {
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
                OutlinedTextField(defaultAmt, { defaultAmt = it }, label = { Text("মাসিক চাঁদার ডিফল্ট পরিমাণ (৳) *") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(bkash, { bkash = it }, label = { Text("bKash নম্বর (Personal/Merchant)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(nagad, { nagad = it }, label = { Text("Nagad নম্বর") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(rocket, { rocket = it }, label = { Text("Rocket নম্বর") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(bankName, { bankName = it }, label = { Text("ব্যাংকের নাম") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(accName, { accName = it }, label = { Text("অ্যাকাউন্টের নাম") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(accNo, { accNo = it }, label = { Text("অ্যাকাউন্ট নম্বর") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(branch, { branch = it }, label = { Text("শাখা / রাউটিং নম্বর") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(qrText, { qrText = it }, label = { Text("অটো-QR টেক্সট (ঐচ্ছিক)") }, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(instructions, { instructions = it }, label = { Text("পেমেন্ট নির্দেশনা") }, modifier = Modifier.fillMaxWidth())
            }
        },
        confirmButton = {
            val rate = defaultAmt.toDoubleOrNull() ?: 0.0
            Button(enabled = rate > 0.0, onClick = {
                onSave(
                    PaymentSettingsDoc(
                        defaultMonthlyChanda = rate,
                        bankName = bankName,
                        bankAccountName = accName,
                        bankAccountNumber = accNo,
                        bankBranchOrRouting = branch,
                        bkashNumber = bkash,
                        nagadNumber = nagad,
                        rocketNumber = rocket,
                        paymentInstructions = instructions,
                        qrPayloadText = qrText,
                        paymentQrImageUrl = existingQrUrl
                    ),
                    pickedUri
                )
            }) { Text(strings.save) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(strings.cancel) } }
    )
}

@Composable
fun GenerateMonthlyChandaDialog(
    defaultRate: Double,
    onDismiss: () -> Unit,
    onGenerate: (monthKey: String, monthLabel: String, amount: Double) -> Unit
) {
    val strings = LocalAppStrings.current
    val curKey = remember { SimpleDateFormat("yyyy-MM", Locale.ENGLISH).format(Date()) }
    val curLabel = remember { SimpleDateFormat("MMMM yyyy", Locale.ENGLISH).format(Date()) }

    var monthKey by remember { mutableStateOf(curKey) }
    var monthLabel by remember { mutableStateOf(curLabel) }
    var amount by remember { mutableStateOf(defaultRate.toInt().toString()) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("মাসের চাঁদা তৈরি করুন") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    "সকল অনুমোদিত সক্রিয় সদস্যের জন্য এই মাসের চাঁদার বকেয়া হিসাব তৈরি হবে।",
                    style = MaterialTheme.typography.bodyMedium,
                    color = TextSecondary
                )
                OutlinedTextField(monthKey, { monthKey = it }, label = { Text("Month Key (e.g. 2026-12) *") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(monthLabel, { monthLabel = it }, label = { Text("মাসের নাম (e.g. ডিসেম্বর ২০২৬) *") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(amount, { amount = it }, label = { Text("চাঁদার পরিমাণ (৳) *") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            }
        },
        confirmButton = {
            val amt = amount.toDoubleOrNull() ?: 0.0
            Button(enabled = amt > 0.0 && monthKey.isNotBlank() && monthLabel.isNotBlank(), onClick = {
                onGenerate(monthKey.trim(), monthLabel.trim(), amt)
            }) { Text("তৈরি করুন") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(strings.cancel) } }
    )
}

@Composable
fun ChandaEntryDialog(
    initial: MonthlyChandaRecord,
    isAdmin: Boolean,
    settings: PaymentSettingsDoc?,
    onDismiss: () -> Unit,
    onSave: (MonthlyChandaRecord) -> Unit
) {
    val strings = LocalAppStrings.current
    val curKey = remember { SimpleDateFormat("yyyy-MM", Locale.ENGLISH).format(Date()) }
    val curLabel = remember { SimpleDateFormat("MMMM yyyy", Locale.ENGLISH).format(Date()) }

    var monthKey by remember { mutableStateOf(initial.monthKey.ifBlank { curKey }) }
    var monthLabel by remember { mutableStateOf(initial.monthLabel.ifBlank { curLabel }) }
    var amountText by remember { mutableStateOf((if (initial.amount > 0) initial.amount else (settings?.defaultMonthlyChanda ?: 200.0)).toInt().toString()) }
    var method by remember { mutableStateOf(initial.paymentMethod.ifBlank { if (isAdmin) "CASH" else "BKASH" }) }
    var txId by remember { mutableStateOf(initial.transactionId) }
    var notes by remember { mutableStateOf(initial.notes) }
    var status by remember {
        mutableStateOf(
            if (isAdmin) (if (initial.status == "PENDING_VERIFICATION" || initial.id.isBlank()) "PAID" else initial.status)
            else "PENDING_VERIFICATION"
        )
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                when {
                    isAdmin && initial.id.isBlank() -> "সদস্যের চাঁদা যোগ করুন"
                    isAdmin -> "চাঁদা আপডেট / সংগ্রহ"
                    else -> "মাসিক চাঁদা পরিশোধ"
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
                if (!isAdmin && settings != null) {
                    val qrPreviewText = buildPaymentQrText(settings)
                    if (settings.paymentQrImageUrl.isNotBlank()) {
                        OmAsyncOrEncodedImage(
                            source = settings.paymentQrImageUrl,
                            contentDescription = "Payment QR",
                            contentScale = ContentScale.Fit,
                            modifier = Modifier
                                .size(130.dp)
                                .align(Alignment.CenterHorizontally)
                                .clip(RoundedCornerShape(10.dp))
                        )
                    } else if (qrPreviewText.isNotBlank()) {
                        val bmp = remember(qrPreviewText) { QrCodeUtils.generateQrBitmap(qrPreviewText, 260).asImageBitmap() }
                        Image(
                            bitmap = bmp,
                            contentDescription = "Payment QR",
                            modifier = Modifier
                                .size(130.dp)
                                .align(Alignment.CenterHorizontally)
                        )
                    }
                    val quickInfo = listOfNotNull(
                        settings.bkashNumber.takeIf { it.isNotBlank() }?.let { "bKash: $it" },
                        settings.nagadNumber.takeIf { it.isNotBlank() }?.let { "Nagad: $it" },
                        settings.bankAccountNumber.takeIf { it.isNotBlank() }?.let { "Bank (${settings.bankName}): $it" }
                    ).joinToString(" • ")
                    if (quickInfo.isNotBlank()) {
                        Text(quickInfo, style = MaterialTheme.typography.labelSmall, color = RoyalBlueAccent)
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
                    label = { Text("পরিমাণ (৳) *") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Text("পেমেন্ট মাধ্যম", style = MaterialTheme.typography.labelSmall)
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(listOf("BKASH", "NAGAD", "ROCKET", "BANK", "QR", "CASH")) { m ->
                        FilterChip(selected = method == m, onClick = { method = m }, label = { Text(m) })
                    }
                }
                OutlinedTextField(txId, { txId = it }, label = { Text("Transaction ID / Ref") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(notes, { notes = it }, label = { Text("নোট / মন্তব্য") }, modifier = Modifier.fillMaxWidth())

                if (isAdmin) {
                    Text("স্ট্যাটাস", style = MaterialTheme.typography.labelSmall)
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(listOf("PAID", "DUE", "WAIVED")) { st ->
                            FilterChip(selected = status == st, onClick = { status = st }, label = { Text(st) })
                        }
                    }
                }
            }
        },
        confirmButton = {
            val amt = amountText.toDoubleOrNull() ?: 0.0
            Button(
                enabled = amt > 0.0 && monthKey.isNotBlank() && (isAdmin || method == "CASH" || txId.isNotBlank()),
                onClick = {
                    val paidAmt = if (status == "PAID" || !isAdmin) amt else 0.0
                    onSave(
                        initial.copy(
                            monthKey = monthKey.trim(),
                            monthLabel = monthLabel.trim(),
                            amount = amt,
                            paidAmount = paidAmt,
                            status = if (isAdmin) status else "PENDING_VERIFICATION",
                            paymentMethod = method,
                            transactionId = txId.trim(),
                            notes = notes.trim()
                        )
                    )
                }
            ) {
                Text(if (isAdmin) strings.save else "জমা দিন")
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(strings.cancel) } }
    )
}

@Composable
fun MemberChandaLedgerDialog(
    member: MemberProfile,
    records: List<MonthlyChandaRecord>,
    isAdmin: Boolean,
    onDismiss: () -> Unit,
    onAddNew: () -> Unit,
    onEditRecord: (MonthlyChandaRecord) -> Unit,
    onDeleteRecord: (MonthlyChandaRecord) -> Unit
) {
    val context = LocalContext.current
    val totalPaid = records.filter { it.status == "PAID" }.sumOf { if (it.paidAmount > 0) it.paidAmount else it.amount }
    val totalDue = records.filter { it.status == "DUE" || it.status == "PENDING_VERIFICATION" }.sumOf { it.amount }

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
                            Text("মোট বকেয়া", style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                            Text(formatCurrency(totalDue), fontWeight = FontWeight.Bold, color = ErrorCrimson)
                        }
                    }
                }
                if (isAdmin) {
                    Button(
                        onClick = onAddNew,
                        modifier = Modifier.fillMaxWidth(),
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
                        OmCard {
                            Column(modifier = Modifier.padding(10.dp)) {
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                    Text(rec.monthLabel.ifBlank { rec.monthKey }, style = MaterialTheme.typography.titleSmall)
                                    StatusPill(rec.status, rec.status)
                                }
                                Text(
                                    "পরিমাণ: ${formatCurrency(rec.amount)} • পদ্ধতি: ${rec.paymentMethod.ifBlank { "-" }}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = TextSecondary
                                )
                                if (rec.transactionId.isNotBlank()) {
                                    Text("Tx: ${rec.transactionId}", style = MaterialTheme.typography.labelSmall, color = RoyalBlueAccent)
                                }
                                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                    if (rec.status == "PAID") {
                                        TextButton(onClick = {
                                            PdfGenerator.exportChandaReceiptPdf(context, rec)
                                                .onSuccess { PdfGenerator.sharePdf(context, it) }
                                        }) {
                                            Icon(Icons.Default.ReceiptLong, contentDescription = null, modifier = Modifier.size(16.dp))
                                            Spacer(Modifier.width(4.dp))
                                            Text("রসিদ")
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
    val parts = buildList {
        if (settings.bkashNumber.isNotBlank()) add("bKash:${settings.bkashNumber}")
        if (settings.nagadNumber.isNotBlank()) add("Nagad:${settings.nagadNumber}")
        if (settings.rocketNumber.isNotBlank()) add("Rocket:${settings.rocketNumber}")
        if (settings.bankAccountNumber.isNotBlank()) add("Bank(${settings.bankName}):${settings.bankAccountNumber}")
    }
    return if (parts.isEmpty()) "" else "OM_SHIVA_PAY|" + parts.joinToString("|")
}
