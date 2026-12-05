package com.example.ui.components

import android.net.Uri
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.QrCode2
import androidx.compose.material.icons.filled.UploadFile
import androidx.compose.material.icons.filled.ZoomIn
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import coil.compose.AsyncImage
import com.example.model.PaymentSettingsDoc
import com.example.ui.navigation.Routes
import com.example.ui.screens.buildPaymentQrText
import com.example.ui.theme.CardWhite
import com.example.ui.theme.ErrorCrimson
import com.example.ui.theme.RoyalBlueAccent
import com.example.ui.theme.SaffronDark
import com.example.ui.theme.SaffronPrimary
import com.example.ui.theme.SoftGoldBorder
import com.example.ui.theme.TextSecondary
import com.example.util.QrCodeUtils
import java.util.Calendar
import java.util.Locale

private val bengaliDigits = charArrayOf('০', '১', '২', '৩', '৪', '৫', '৬', '৭', '৮', '৯')

fun toBengaliDigits(input: String): String = buildString(input.length) {
    for (ch in input) {
        if (ch in '0'..'9') {
            append(bengaliDigits[ch - '0'])
        } else {
            append(ch)
        }
    }
}

fun formatBengaliCurrency(amount: Double): String {
    val rounded = if (kotlin.math.abs(amount - amount.toLong().toDouble()) < 0.005) {
        String.format(Locale.ENGLISH, "%,d", amount.toLong())
    } else {
        String.format(Locale.ENGLISH, "%,.2f", amount)
    }
    return "৳ ${toBengaliDigits(rounded)}"
}

private val bengaliMonthNames = arrayOf(
    "জানুয়ারি", "ফেব্রুয়ারি", "মার্চ", "এপ্রিল", "মে", "জুন",
    "জুলাই", "আগস্ট", "সেপ্টেম্বর", "অক্টোবর", "নভেম্বর", "ডিসেম্বর"
)

fun formatBengaliDate(millis: Long): String {
    val targetMillis = if (millis > 0L) millis else System.currentTimeMillis()
    val cal = Calendar.getInstance().apply { timeInMillis = targetMillis }
    val day = toBengaliDigits(cal.get(Calendar.DAY_OF_MONTH).toString())
    val month = bengaliMonthNames[cal.get(Calendar.MONTH).coerceIn(0, 11)]
    val year = toBengaliDigits(cal.get(Calendar.YEAR).toString())
    return "$day $month, $year"
}

@Composable
fun ChandaLedgerQuickTabs(
    activeIndex: Int,
    onNavigate: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val tabs = listOf(
        Triple("অনুদান", Routes.DONATIONS, "quick_tab_donations"),
        Triple("মাসিক চাঁদা", Routes.MONTHLY_CHANDA, "quick_tab_monthly_chanda"),
        Triple("এলাকার চাঁদা", Routes.AREA_COLLECTION, "quick_tab_area_collection"),
        Triple("ব্যয়ের হিসাব", Routes.FINANCE, "quick_tab_finance")
    )
    Surface(color = CardWhite, modifier = modifier.fillMaxWidth()) {
        Column {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                tabs.forEachIndexed { idx, (label, route, tag) ->
                    val selected = idx == activeIndex
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .clickable { if (!selected) onNavigate(route) }
                            .testTag(tag),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(
                            text = label,
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                            color = if (selected) SaffronDark else TextSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(horizontal = 4.dp, vertical = 12.dp)
                        )
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(2.5.dp)
                                .background(if (selected) SaffronPrimary else Color.Transparent)
                        )
                    }
                }
            }
            HorizontalDivider(thickness = 0.8.dp, color = SoftGoldBorder.copy(alpha = 0.7f))
        }
    }
}

@Composable
fun PaymentMethodsAndQrCard(
    settings: PaymentSettingsDoc?,
    canCustomize: Boolean,
    showMonthlyMeta: Boolean = true,
    onCopy: (String, String) -> Unit,
    onCustomize: () -> Unit,
    onQrPreview: ((String) -> Unit)? = null
) {
    val qrText = remember(settings) { if (settings != null) buildPaymentQrText(settings) else "" }
    var internalZoomImageSource by remember { mutableStateOf<String?>(null) }
    var internalZoomQrPayload by remember { mutableStateOf<String?>(null) }

    OmCard {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                    Icon(Icons.Default.QrCode2, contentDescription = null, tint = SaffronPrimary)
                    Spacer(Modifier.width(8.dp))
                    Text("bKash ও বাংলা QR পেমেন্ট", style = MaterialTheme.typography.titleMedium, color = RoyalBlueAccent)
                }
                if (canCustomize) {
                    OutlinedButton(onClick = onCustomize) {
                        Text("কাস্টমাইজ")
                    }
                }
            }

            val hasAnyMethod = settings != null && (
                settings.bkashNumber.isNotBlank() ||
                    settings.nagadNumber.isNotBlank() ||
                    settings.rocketNumber.isNotBlank() ||
                    settings.bankAccountNumber.isNotBlank() ||
                    settings.paymentQrImageUrl.isNotBlank() ||
                    settings.qrPayloadText.isNotBlank()
                )

            if (!hasAnyMethod || settings == null) {
                Text(
                    "এডমিন এখনো bKash নম্বর বা বাংলা QR কোড যোগ করেননি।",
                    style = MaterialTheme.typography.bodyMedium,
                    color = TextSecondary
                )
            } else {
                if (showMonthlyMeta) {
                    Text(
                        "মাসিক চাঁদার হার: ${formatCurrency(settings.defaultMonthlyChanda)} • শেষ তারিখ: প্রতি মাসের ${settings.installmentDueDay} তারিখ",
                        style = MaterialTheme.typography.labelLarge,
                        color = SaffronPrimary,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        "বিলম্ব জরিমানা: ${formatCurrency(settings.fineAmountPerInstallment)} (নির্ধারিত তারিখের পর যোগ হবে)",
                        style = MaterialTheme.typography.labelSmall,
                        color = ErrorCrimson
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        if (settings.bkashNumber.isNotBlank()) CopyablePaymentRow("bKash", settings.bkashNumber, onCopy)
                        if (settings.nagadNumber.isNotBlank()) CopyablePaymentRow("Nagad", settings.nagadNumber, onCopy)
                        if (settings.rocketNumber.isNotBlank()) CopyablePaymentRow("Rocket", settings.rocketNumber, onCopy)
                        if (settings.bankAccountNumber.isNotBlank()) {
                            val bankLabel = settings.bankName.ifBlank { "Bank" }
                            CopyablePaymentRow(bankLabel, settings.bankAccountNumber, onCopy)
                        }
                        if (settings.paymentInstructions.isNotBlank()) {
                            Text(settings.paymentInstructions, style = MaterialTheme.typography.labelSmall, color = RoyalBlueAccent)
                        }
                    }

                    if (settings.paymentQrImageUrl.isNotBlank()) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Surface(
                                onClick = {
                                    if (onQrPreview != null) {
                                        onQrPreview(settings.paymentQrImageUrl)
                                    } else {
                                        internalZoomImageSource = settings.paymentQrImageUrl
                                    }
                                },
                                shape = RoundedCornerShape(12.dp),
                                shadowElevation = 2.dp,
                                color = Color.White,
                                border = BorderStroke(1.dp, SoftGoldBorder),
                                modifier = Modifier.testTag("payment_qr_image_box")
                            ) {
                                OmAsyncOrEncodedImage(
                                    source = settings.paymentQrImageUrl,
                                    contentDescription = "Bangla QR - Tap to enlarge",
                                    contentScale = ContentScale.Fit,
                                    modifier = Modifier
                                        .size(112.dp)
                                        .padding(6.dp)
                                        .clip(RoundedCornerShape(8.dp))
                                )
                            }
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(2.dp),
                                modifier = Modifier.clickable {
                                    if (onQrPreview != null) {
                                        onQrPreview(settings.paymentQrImageUrl)
                                    } else {
                                        internalZoomImageSource = settings.paymentQrImageUrl
                                    }
                                }
                            ) {
                                Icon(Icons.Default.ZoomIn, contentDescription = null, tint = RoyalBlueAccent, modifier = Modifier.size(14.dp))
                                Text("বড় করতে ট্যাপ", style = MaterialTheme.typography.labelSmall, color = RoyalBlueAccent)
                            }
                        }
                    } else if (qrText.isNotBlank()) {
                        val qrBmp = remember(qrText) { QrCodeUtils.generateQrBitmap(qrText, 280).asImageBitmap() }
                        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Surface(
                                onClick = { internalZoomQrPayload = qrText },
                                shape = RoundedCornerShape(12.dp),
                                shadowElevation = 2.dp,
                                color = Color.White,
                                border = BorderStroke(1.dp, SoftGoldBorder),
                                modifier = Modifier.testTag("payment_qr_generated_box")
                            ) {
                                Image(
                                    bitmap = qrBmp,
                                    contentDescription = "Bangla QR - Tap to enlarge",
                                    modifier = Modifier
                                        .size(112.dp)
                                        .padding(6.dp)
                                )
                            }
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(2.dp),
                                modifier = Modifier.clickable { internalZoomQrPayload = qrText }
                            ) {
                                Icon(Icons.Default.ZoomIn, contentDescription = null, tint = RoyalBlueAccent, modifier = Modifier.size(14.dp))
                                Text("বড় করতে ট্যাপ", style = MaterialTheme.typography.labelSmall, color = RoyalBlueAccent)
                            }
                        }
                    }
                }
            }
        }
    }

    if (internalZoomImageSource != null) {
        ZoomableScreenshotDialog(
            source = internalZoomImageSource!!,
            title = "বাংলা QR / পেমেন্ট কোড",
            onDismiss = { internalZoomImageSource = null }
        )
    }

    if (internalZoomQrPayload != null) {
        ZoomableQrCodeDialog(
            qrText = internalZoomQrPayload!!,
            bkashNumber = settings?.bkashNumber.orEmpty(),
            onDismiss = { internalZoomQrPayload = null }
        )
    }
}

@Composable
private fun CopyablePaymentRow(label: String, number: String, onCopy: (String, String) -> Unit) {
    Surface(color = Color(0xFFF6F7FB), shape = RoundedCornerShape(8.dp), modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                "$label: $number",
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.weight(1f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            IconButton(onClick = { onCopy(label, number) }, modifier = Modifier.size(36.dp)) {
                Icon(Icons.Default.ContentCopy, contentDescription = "Copy $label", tint = RoyalBlueAccent, modifier = Modifier.size(18.dp))
            }
        }
    }
}

@Composable
fun ScreenshotPickerField(
    selectedUri: Uri?,
    existingSource: String = "",
    onPickClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedButton(
            onClick = onPickClick,
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
        ) {
            Icon(Icons.Default.UploadFile, contentDescription = null)
            Spacer(Modifier.width(8.dp))
            Text(
                when {
                    selectedUri != null -> "পেমেন্ট স্ক্রিনশট নির্বাচিত (পরিবর্তন)"
                    existingSource.isNotBlank() -> "স্ক্রিনশট পরিবর্তন করুন"
                    else -> "পেমেন্ট স্ক্রিনশট যুক্ত করুন (bKash/QR)"
                }
            )
        }
        if (selectedUri != null) {
            AsyncImage(
                model = selectedUri,
                contentDescription = "Selected Payment Screenshot",
                contentScale = ContentScale.Fit,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(140.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(Color(0xFFF5F5F5))
            )
        } else if (existingSource.isNotBlank()) {
            OmAsyncOrEncodedImage(
                source = existingSource,
                contentDescription = "Existing Payment Screenshot",
                contentScale = ContentScale.Fit,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(140.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(Color(0xFFF5F5F5))
            )
        }
    }
}

@Composable
fun ScreenshotThumbnailChip(
    source: String,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        color = Color(0xFFF2F5FC),
        shape = RoundedCornerShape(10.dp),
        border = BorderStroke(1.dp, SoftGoldBorder),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            OmAsyncOrEncodedImage(
                source = source,
                contentDescription = "Payment Screenshot Preview",
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .size(54.dp)
                    .clip(RoundedCornerShape(8.dp))
            )
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.Image, contentDescription = null, tint = RoyalBlueAccent, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("পেমেন্ট স্ক্রিনশট সংযুক্ত", style = MaterialTheme.typography.labelLarge, color = RoyalBlueAccent, fontWeight = FontWeight.SemiBold)
                }
                Text("বড় করে দেখতে ট্যাপ করুন", style = MaterialTheme.typography.labelSmall, color = TextSecondary)
            }
        }
    }
}

@Composable
fun ZoomableScreenshotDialog(
    source: String,
    title: String = "পেমেন্ট স্ক্রিনশট",
    onDismiss: () -> Unit
) {
    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(18.dp),
            color = CardWhite,
            border = BorderStroke(1.2.dp, SoftGoldBorder)
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(title, style = MaterialTheme.typography.titleMedium, color = RoyalBlueAccent)
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Default.Close, contentDescription = "Close")
                    }
                }
                OmAsyncOrEncodedImage(
                    source = source,
                    contentDescription = title,
                    contentScale = ContentScale.Fit,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 240.dp, max = 460.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(Color.White)
                )
            }
        }
    }
}

@Composable
fun ZoomableQrCodeDialog(
    qrText: String,
    bkashNumber: String = "",
    title: String = "বাংলা QR / পেমেন্ট কোড",
    onDismiss: () -> Unit
) {
    val largeBmp = remember(qrText) { QrCodeUtils.generateQrBitmap(qrText, 640).asImageBitmap() }
    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = CardWhite,
            border = BorderStroke(1.2.dp, SoftGoldBorder)
        ) {
            Column(
                modifier = Modifier.padding(18.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(title, style = MaterialTheme.typography.titleMedium, color = RoyalBlueAccent)
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Default.Close, contentDescription = "Close")
                    }
                }
                Surface(
                    color = Color.White,
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.dp, SoftGoldBorder)
                ) {
                    Image(
                        bitmap = largeBmp,
                        contentDescription = title,
                        contentScale = ContentScale.Fit,
                        modifier = Modifier
                            .size(268.dp)
                            .padding(12.dp)
                    )
                }
                if (bkashNumber.isNotBlank()) {
                    Text(
                        "bKash: $bkashNumber",
                        style = MaterialTheme.typography.titleSmall,
                        color = RoyalBlueAccent,
                        fontWeight = FontWeight.Bold
                    )
                }
                Text(
                    "পেমেন্ট অ্যাপ দিয়ে QR কোডটি স্ক্যান করুন",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary
                )
            }
        }
    }
}
