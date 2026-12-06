package com.example.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Cake
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Celebration
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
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
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.CoreOrgRepository
import com.example.localization.LocalAppStrings
import com.example.model.OrgPermission
import com.example.model.SpecialDayGreeting
import com.example.ui.components.ConfirmActionDialog
import com.example.ui.components.EmptyStateView
import com.example.ui.components.OmCard
import com.example.ui.components.OmTopBar
import com.example.ui.components.StatusPill
import com.example.ui.components.formatDateOnly
import com.example.ui.components.toBengaliDigits
import com.example.ui.theme.ErrorCrimson
import com.example.ui.theme.IvoryBackground
import com.example.ui.theme.RoyalBlueAccent
import com.example.ui.theme.SacredGold
import com.example.ui.theme.SaffronPrimary
import com.example.ui.theme.SoftGoldBorder
import com.example.ui.theme.TextSecondary
import com.example.viewmodel.OmShivaViewModel
import com.example.viewmodel.UiState
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

private data class BirthdayMemberDisplay(
    val id: String,
    val fullName: String,
    val membershipNumber: String,
    val monthDay: String,
    val daysUntil: Int
)

private fun daysUntilNextOccurrence(monthDay: String): Int {
    val parts = monthDay.split('-')
    if (parts.size != 2) return 999
    val month = parts[0].toIntOrNull() ?: return 999
    val day = parts[1].toIntOrNull() ?: return 999
    if (month !in 1..12 || day !in 1..31) return 999

    val today = Calendar.getInstance().apply {
        set(Calendar.HOUR_OF_DAY, 0)
        set(Calendar.MINUTE, 0)
        set(Calendar.SECOND, 0)
        set(Calendar.MILLISECOND, 0)
    }
    val next = Calendar.getInstance().apply {
        set(Calendar.YEAR, today.get(Calendar.YEAR))
        set(Calendar.MONTH, month - 1)
        set(Calendar.DAY_OF_MONTH, day.coerceAtMost(getActualMaximum(Calendar.DAY_OF_MONTH)))
        set(Calendar.HOUR_OF_DAY, 0)
        set(Calendar.MINUTE, 0)
        set(Calendar.SECOND, 0)
        set(Calendar.MILLISECOND, 0)
    }
    if (next.before(today)) {
        next.add(Calendar.YEAR, 1)
        next.set(Calendar.MONTH, month - 1)
        next.set(Calendar.DAY_OF_MONTH, day.coerceAtMost(next.getActualMaximum(Calendar.DAY_OF_MONTH)))
    }
    val diffMillis = next.timeInMillis - today.timeInMillis
    return (diffMillis / 86_400_000L).toInt().coerceAtLeast(0)
}

private val bnMonthsShort = arrayOf(
    "জানুয়ারি", "ফেব্রুয়ারি", "মার্চ", "এপ্রিল", "মে", "জুন",
    "জুলাই", "আগস্ট", "সেপ্টেম্বর", "অক্টোবর", "নভেম্বর", "ডিসেম্বর"
)

private fun formatMonthDayBn(monthDay: String): String {
    val parts = monthDay.split('-')
    if (parts.size != 2) return monthDay
    val month = parts[0].toIntOrNull() ?: return monthDay
    val day = parts[1].toIntOrNull() ?: return monthDay
    if (month !in 1..12) return monthDay
    return "${toBengaliDigits(day.toString())} ${bnMonthsShort[month - 1]}"
}

private fun themeGradient(style: String): List<Color> = when (style) {
    "ROYAL_LOTUS" -> listOf(Color(0xFF132D61), Color(0xFF2B529E), Color(0xFF4F46E5))
    "FESTIVE_ROSE" -> listOf(Color(0xFF9F1239), Color(0xFFBE185D), Color(0xFFD97706))
    "EMERALD_BLESSING" -> listOf(Color(0xFF065F46), Color(0xFF047857), Color(0xFF0D9488))
    else -> listOf(Color(0xFFB43B0B), Color(0xFFD9531E), Color(0xFFC2820A))
}

private fun themeLabel(style: String): String = when (style) {
    "ROYAL_LOTUS" -> "রয়্যাল লোটাস"
    "FESTIVE_ROSE" -> "উৎসব রোজ"
    "EMERALD_BLESSING" -> "সবুজ আশীর্বাদ"
    else -> "গেরুয়া স্বর্ণ"
}

private fun occasionLabelBn(type: String): String = when (type) {
    "BIRTHDAY_WISH" -> "জন্মদিন শুভেচ্ছা"
    "PUJA_FESTIVAL" -> "ধর্মীয় উৎসব"
    "SAMITY_ANNIVERSARY" -> "প্রতিষ্ঠা বার্ষিকী"
    "CONGRATULATIONS" -> "অভিনন্দন"
    "MEMORIAL" -> "স্মরণ"
    else -> "বিশেষ দিন"
}

@Composable
private fun TodayCelebrationSparkleOverlay(modifier: Modifier = Modifier) {
    val transition = rememberInfiniteTransition(label = "celebration_sparkle")
    val phase by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 3600, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "sparkle_phase"
    )
    Canvas(modifier = modifier) {
        val particles = listOf(
            Triple(0.12f, 0.18f, Color(0xFFFFD54F)),
            Triple(0.28f, 0.72f, Color(0xFFFF8A80)),
            Triple(0.45f, 0.25f, Color(0xFFFFFFFF)),
            Triple(0.62f, 0.68f, Color(0xFFFFE082)),
            Triple(0.78f, 0.20f, Color(0xFFA7F3D0)),
            Triple(0.88f, 0.58f, Color(0xFFFFCDD2)),
            Triple(0.94f, 0.85f, Color(0xFFFFD54F))
        )
        particles.forEachIndexed { idx, (fx, fy, col) ->
            val driftY = ((fy + phase + idx * 0.13f) % 1f) * size.height
            val driftX = (fx * size.width) + kotlin.math.sin((phase * 6.28f) + idx) * 14f
            val alpha = 0.25f + 0.45f * kotlin.math.abs(kotlin.math.sin((phase * 3.14f) + idx))
            drawCircle(
                color = col.copy(alpha = alpha),
                radius = 5f + (idx % 3) * 2.5f,
                center = Offset(driftX, driftY)
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BirthdaysAndSpecialDaysScreen(vm: OmShivaViewModel, onBack: () -> Unit) {
    val strings = LocalAppStrings.current
    val context = LocalContext.current
    val access by vm.accessContext.collectAsState()
    val directoryState by vm.publicDirectoryMembers.collectAsState()
    val membersState by vm.membersState.collectAsState()
    val events by vm.events.collectAsState()
    val specialDays by vm.specialDays.collectAsState()

    val canManageSpecialDays = access.isSuperAdmin ||
        access.has(OrgPermission.MANAGE_NOTICES) ||
        access.has(OrgPermission.MANAGE_EVENTS) ||
        access.has(OrgPermission.MANAGE_NOTIFICATIONS)

    var selectedTab by remember { mutableIntStateOf(0) }
    var editingSpecialDay by remember { mutableStateOf<SpecialDayGreeting?>(null) }
    var deletingSpecialDay by remember { mutableStateOf<SpecialDayGreeting?>(null) }

    val dirMembers = (directoryState as? UiState.Success)?.data ?: emptyList()
    val privMembers = (membersState as? UiState.Success)?.data ?: emptyList()

    val birthdayMembers = remember(dirMembers, privMembers) {
        val byKey = linkedMapOf<String, BirthdayMemberDisplay>()
        privMembers.forEach { m ->
            val md = CoreOrgRepository.extractBirthMonthDay(m.dateOfBirth)
            if (md.isNotBlank() && m.approvalStatus == "APPROVED") {
                val key = m.userId.ifBlank { m.id }
                byKey[key] = BirthdayMemberDisplay(
                    id = key,
                    fullName = m.fullName,
                    membershipNumber = m.membershipNumber,
                    monthDay = md,
                    daysUntil = daysUntilNextOccurrence(md)
                )
            }
        }
        dirMembers.forEach { d ->
            if (d.birthMonthDay.isNotBlank() && d.approvalStatus == "APPROVED") {
                val key = d.userId.ifBlank { d.id }
                if (!byKey.containsKey(key)) {
                    byKey[key] = BirthdayMemberDisplay(
                        id = key,
                        fullName = d.fullName,
                        membershipNumber = d.membershipNumber,
                        monthDay = d.birthMonthDay,
                        daysUntil = daysUntilNextOccurrence(d.birthMonthDay)
                    )
                }
            }
        }
        byKey.values.sortedWith(compareBy<BirthdayMemberDisplay> { it.daysUntil }.thenBy { it.fullName })
    }

    val todaysBirthdays = remember(birthdayMembers) { birthdayMembers.filter { it.daysUntil == 0 } }
    val todayMonthDay = remember { SimpleDateFormat("MM-dd", Locale.ENGLISH).format(Date()) }

    val shareText: (String) -> Unit = { text ->
        val sendIntent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, text)
        }
        context.startActivity(Intent.createChooser(sendIntent, "শুভেচ্ছা শেয়ার করুন"))
    }
    val copyWish: (String) -> Unit = { text ->
        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        cm.setPrimaryClip(ClipData.newPlainText("শিব সংঘ শুভেচ্ছা", text))
        vm.showMessage("শুভেচ্ছা বার্তা কপি করা হয়েছে")
    }

    Scaffold(
        containerColor = IvoryBackground,
        topBar = { OmTopBar(title = strings.birthdayReminders, onBack = onBack) },
        floatingActionButton = {
            if (selectedTab == 1 && canManageSpecialDays) {
                FloatingActionButton(
                    onClick = { editingSpecialDay = SpecialDayGreeting() },
                    containerColor = SaffronPrimary,
                    contentColor = Color.White,
                    modifier = Modifier.testTag("add_special_day_fab")
                ) {
                    Icon(Icons.Default.Add, contentDescription = "নতুন বিশেষ দিন যোগ করুন")
                }
            }
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
        ) {
            TabRow(selectedTabIndex = selectedTab) {
                Tab(
                    selected = selectedTab == 0,
                    onClick = { selectedTab = 0 },
                    text = { Text("জন্মদিন (${toBengaliDigits(birthdayMembers.size.toString())})", maxLines = 1) }
                )
                Tab(
                    selected = selectedTab == 1,
                    onClick = { selectedTab = 1 },
                    text = { Text("বিশেষ দিন ও শুভেচ্ছা", maxLines = 1) }
                )
            }

            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(16.dp, 16.dp, 16.dp, 88.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                if (selectedTab == 0) {
                    if (todaysBirthdays.isNotEmpty()) {
                        item {
                            Text("আজকের শুভ জন্মদিন", style = MaterialTheme.typography.titleMedium, color = SaffronPrimary)
                        }
                        items(todaysBirthdays, key = { "today_${it.id}" }) { bday ->
                            val wish = "শুভ জন্মদিন ${bday.fullName}! শিব সংঘ পরিবারের পক্ষ থেকে আপনাকে আন্তরিক শুভেচ্ছা, সুস্বাস্থ্য ও দীর্ঘায়ু কামনা করছি।"
                            val badgePulse = rememberInfiniteTransition(label = "bday_pulse_${bday.id}")
                            val pulseScale by badgePulse.animateFloat(
                                initialValue = 1f,
                                targetValue = 1.1f,
                                animationSpec = infiniteRepeatable(tween(900), RepeatMode.Reverse),
                                label = "bday_scale_${bday.id}"
                            )
                            Surface(
                                shape = RoundedCornerShape(18.dp),
                                border = BorderStroke(1.2.dp, SacredGold),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .background(Brush.linearGradient(themeGradient("SAFFRON_GOLD")))
                                ) {
                                    TodayCelebrationSparkleOverlay(modifier = Modifier.matchParentSize())
                                    Column(
                                        modifier = Modifier.padding(16.dp),
                                        verticalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Surface(
                                                color = Color.White.copy(alpha = 0.22f),
                                                shape = CircleShape,
                                                modifier = Modifier.scale(pulseScale)
                                            ) {
                                                Icon(
                                                    Icons.Default.Cake,
                                                    contentDescription = null,
                                                    tint = Color.White,
                                                    modifier = Modifier.padding(10.dp).size(26.dp)
                                                )
                                            }
                                            Spacer(Modifier.width(12.dp))
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text("আজকের জন্মদিন!", style = MaterialTheme.typography.labelMedium, color = Color(0xFFFFF0C4))
                                                Text(bday.fullName, style = MaterialTheme.typography.titleLarge, color = Color.White, fontWeight = FontWeight.Bold)
                                                Text("${bday.membershipNumber} • ${formatMonthDayBn(bday.monthDay)}", style = MaterialTheme.typography.bodySmall, color = Color.White.copy(alpha = 0.9f))
                                            }
                                        }
                                        Text(wish, style = MaterialTheme.typography.bodyMedium, color = Color.White)
                                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                            OutlinedButton(
                                                onClick = { copyWish(wish) },
                                                colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.White),
                                                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.7f)),
                                                modifier = Modifier.heightIn(min = 48.dp)
                                            ) {
                                                Icon(Icons.Default.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                                                Spacer(Modifier.width(6.dp))
                                                Text("কপি")
                                            }
                                            Button(
                                                onClick = { shareText(wish) },
                                                colors = ButtonDefaults.buttonColors(containerColor = Color.White, contentColor = SaffronPrimary),
                                                modifier = Modifier.heightIn(min = 48.dp)
                                            ) {
                                                Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                                                Spacer(Modifier.width(6.dp))
                                                Text("শুভেচ্ছা পাঠান")
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    item {
                        Text("আসন্ন সদস্য জন্মদিন তালিকা", style = MaterialTheme.typography.titleMedium, color = RoyalBlueAccent)
                    }
                    if (birthdayMembers.isEmpty()) {
                        item {
                            EmptyStateView("সদস্যদের জন্মদিনের তারিখ এখনো সংরক্ষিত হয়নি।", Icons.Default.Cake)
                        }
                    } else {
                        items(birthdayMembers, key = { it.id }) { m ->
                            val wish = "আগাম জন্মদিনের শুভেচ্ছা ${m.fullName}! শিব সংঘ পরিবারের পক্ষ থেকে শুভকামনা।"
                            OmCard {
                                Row(
                                    modifier = Modifier.padding(14.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Surface(
                                        color = if (m.daysUntil == 0) SaffronPrimary.copy(alpha = 0.14f) else RoyalBlueAccent.copy(alpha = 0.1f),
                                        shape = CircleShape,
                                        modifier = Modifier.size(46.dp)
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Icon(
                                                Icons.Default.Cake,
                                                contentDescription = null,
                                                tint = if (m.daysUntil == 0) SaffronPrimary else RoyalBlueAccent
                                            )
                                        }
                                    }
                                    Spacer(Modifier.width(12.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(m.fullName, style = MaterialTheme.typography.titleMedium)
                                        Text(
                                            "${formatMonthDayBn(m.monthDay)} • ${m.membershipNumber}",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = TextSecondary
                                        )
                                        val countdownText = when {
                                            m.daysUntil == 0 -> "আজকের জন্মদিন"
                                            m.daysUntil <= 7 -> "${toBengaliDigits(m.daysUntil.toString())} দিন পর (খুব শীঘ্রই)"
                                            else -> "${toBengaliDigits(m.daysUntil.toString())} দিন পর"
                                        }
                                        Text(
                                            countdownText,
                                            style = MaterialTheme.typography.labelMedium,
                                            color = if (m.daysUntil <= 7) SaffronPrimary else RoyalBlueAccent,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                    }
                                    IconButton(onClick = { shareText(wish) }) {
                                        Icon(Icons.Default.Share, contentDescription = "শুভেচ্ছা পাঠান", tint = SaffronPrimary)
                                    }
                                }
                            }
                        }
                    }
                } else {
                    if (specialDays.isEmpty()) {
                        item {
                            EmptyStateView(
                                message = "এখনো কোনো বিশেষ দিন বা শুভেচ্ছা বার্তা যোগ করা হয়নি।",
                                icon = Icons.Default.Celebration,
                                actionLabel = if (canManageSpecialDays) "+ বিশেষ দিন যোগ করুন" else null,
                                onAction = if (canManageSpecialDays) { { editingSpecialDay = SpecialDayGreeting() } } else null
                            )
                        }
                    } else {
                        val sortedDays = specialDays.sortedWith(
                            compareByDescending<SpecialDayGreeting> { it.dateMonthDay == todayMonthDay }
                                .thenBy { daysUntilNextOccurrence(it.dateMonthDay) }
                        )
                        items(sortedDays, key = { it.id }) { day ->
                            val isToday = day.dateMonthDay == todayMonthDay
                            val fullWish = buildString {
                                append(day.title)
                                if (day.honoreeName.isNotBlank()) append(" — ${day.honoreeName}")
                                append("\n")
                                append(day.greetingMessage)
                                append("\n— শিব সংঘ পরিবার")
                            }
                            Surface(
                                shape = RoundedCornerShape(18.dp),
                                border = BorderStroke(1.2.dp, if (isToday) SacredGold else SoftGoldBorder),
                                shadowElevation = 4.dp,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .background(Brush.linearGradient(themeGradient(day.themeStyle)))
                                ) {
                                    if (isToday) {
                                        TodayCelebrationSparkleOverlay(modifier = Modifier.matchParentSize())
                                    }
                                    Column(
                                        modifier = Modifier.padding(16.dp),
                                        verticalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Row(
                                            Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            StatusPill(
                                                text = if (isToday) "আজকের বিশেষ দিন!" else occasionLabelBn(day.occasionType),
                                                statusType = if (isToday) "GOLD" else "ACTIVE"
                                            )
                                            if (day.dateMonthDay.isNotBlank()) {
                                                Text(
                                                    text = formatMonthDayBn(day.dateMonthDay),
                                                    style = MaterialTheme.typography.labelLarge,
                                                    color = Color(0xFFFFF0C4),
                                                    fontWeight = FontWeight.Bold
                                                )
                                            }
                                        }
                                        Text(
                                            text = day.title,
                                            style = MaterialTheme.typography.titleLarge,
                                            color = Color.White,
                                            fontWeight = FontWeight.Bold
                                        )
                                        if (day.honoreeName.isNotBlank()) {
                                            Text(
                                                text = "শুভেচ্ছাপ্রাপ্ত: ${day.honoreeName}",
                                                style = MaterialTheme.typography.labelLarge,
                                                color = Color(0xFFFFF0C4)
                                            )
                                        }
                                        Text(
                                            text = day.greetingMessage,
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = Color.White.copy(alpha = 0.95f)
                                        )
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                                IconButton(onClick = { copyWish(fullWish) }) {
                                                    Icon(Icons.Default.ContentCopy, contentDescription = "কপি করুন", tint = Color.White)
                                                }
                                                IconButton(onClick = { shareText(fullWish) }) {
                                                    Icon(Icons.Default.Share, contentDescription = "শেয়ার করুন", tint = Color.White)
                                                }
                                            }
                                            if (canManageSpecialDays) {
                                                Row {
                                                    IconButton(onClick = { editingSpecialDay = day }) {
                                                        Icon(Icons.Default.Edit, contentDescription = strings.edit, tint = Color.White)
                                                    }
                                                    IconButton(onClick = { deletingSpecialDay = day }) {
                                                        Icon(Icons.Default.Delete, contentDescription = strings.delete, tint = Color(0xFFFFCDD2))
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    if (events.isNotEmpty()) {
                        item {
                            Spacer(Modifier.height(6.dp))
                            Text("আসন্ন ধর্মীয় অনুষ্ঠানসমূহ", style = MaterialTheme.typography.titleMedium, color = RoyalBlueAccent)
                        }
                        items(events.sortedBy { it.eventDateMillis }, key = { "ev_${it.id}" }) { ev ->
                            OmCard {
                                Column(modifier = Modifier.padding(14.dp)) {
                                    Text(ev.title, style = MaterialTheme.typography.titleMedium)
                                    Text("${formatDateOnly(ev.eventDateMillis)} • ${ev.pujaType.replace('_', ' ')}", style = MaterialTheme.typography.bodyMedium, color = SaffronPrimary)
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (editingSpecialDay != null) {
        val initial = editingSpecialDay!!
        var title by remember { mutableStateOf(initial.title) }
        var occasionType by remember { mutableStateOf(initial.occasionType.ifBlank { "SPECIAL_DAY" }) }
        var honoreeName by remember { mutableStateOf(initial.honoreeName) }
        var greetingMsg by remember { mutableStateOf(initial.greetingMessage) }
        var themeStyle by remember { mutableStateOf(initial.themeStyle.ifBlank { "SAFFRON_GOLD" }) }
        var recurringYearly by remember { mutableStateOf(initial.recurringYearly) }
        var selectedMillis by remember {
            mutableStateOf(if (initial.dateMillis > 0L) initial.dateMillis else System.currentTimeMillis())
        }
        var fullDate by remember {
            mutableStateOf(
                initial.fullDate.ifBlank {
                    SimpleDateFormat("yyyy-MM-dd", Locale.ENGLISH).format(Date(selectedMillis))
                }
            )
        }
        var monthDay by remember {
            mutableStateOf(
                initial.dateMonthDay.ifBlank {
                    SimpleDateFormat("MM-dd", Locale.ENGLISH).format(Date(selectedMillis))
                }
            )
        }
        var showDatePicker by remember { mutableStateOf(false) }

        AlertDialog(
            onDismissRequest = { editingSpecialDay = null },
            title = { Text(if (initial.id.isBlank()) "নতুন বিশেষ দিন ও শুভেচ্ছা" else "বিশেষ দিন এডিট") },
            text = {
                Column(modifier = Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = title,
                        onValueChange = { title = it },
                        label = { Text("শিরোনাম (যেমন: মহাশিবরাত্রি শুভেচ্ছা) *") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Text("উপলক্ষ্যের ধরণ", style = MaterialTheme.typography.labelSmall)
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(listOf("SPECIAL_DAY", "PUJA_FESTIVAL", "BIRTHDAY_WISH", "SAMITY_ANNIVERSARY", "CONGRATULATIONS", "MEMORIAL")) { oc ->
                            FilterChip(
                                selected = occasionType == oc,
                                onClick = { occasionType = oc },
                                label = { Text(occasionLabelBn(oc)) }
                            )
                        }
                    }
                    OutlinedButton(
                        onClick = { showDatePicker = true },
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                    ) {
                        Icon(Icons.Default.CalendarMonth, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text("তারিখ: ${formatMonthDayBn(monthDay)} ($fullDate)")
                    }
                    OutlinedTextField(
                        value = honoreeName,
                        onValueChange = { honoreeName = it },
                        label = { Text("যাঁকে / যাঁদের শুভেচ্ছা (ঐচ্ছিক)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = greetingMsg,
                        onValueChange = { greetingMsg = it },
                        label = { Text("শুভেচ্ছা বার্তা *") },
                        minLines = 3,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Text("কার্ডের থিম কালার", style = MaterialTheme.typography.labelSmall)
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(listOf("SAFFRON_GOLD", "ROYAL_LOTUS", "FESTIVE_ROSE", "EMERALD_BLESSING")) { st ->
                            FilterChip(
                                selected = themeStyle == st,
                                onClick = { themeStyle = st },
                                leadingIcon = {
                                    Box(
                                        modifier = Modifier
                                            .size(14.dp)
                                            .clip(CircleShape)
                                            .background(themeGradient(st).first())
                                    )
                                },
                                label = { Text(themeLabel(st)) }
                            )
                        }
                    }
                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("প্রতি বছর পুনরাবৃত্তি (Recurring)", style = MaterialTheme.typography.bodyMedium)
                        Switch(checked = recurringYearly, onCheckedChange = { recurringYearly = it })
                    }
                }
            },
            confirmButton = {
                Button(
                    enabled = title.trim().length >= 2 && greetingMsg.trim().length >= 4 && monthDay.isNotBlank(),
                    onClick = {
                        vm.saveSpecialDay(
                            initial.copy(
                                title = title,
                                occasionType = occasionType,
                                fullDate = fullDate,
                                dateMonthDay = monthDay,
                                dateMillis = selectedMillis,
                                honoreeName = honoreeName,
                                greetingMessage = greetingMsg,
                                themeStyle = themeStyle,
                                recurringYearly = recurringYearly
                            )
                        )
                        editingSpecialDay = null
                    }
                ) { Text(strings.save) }
            },
            dismissButton = { TextButton(onClick = { editingSpecialDay = null }) { Text(strings.cancel) } }
        )

        if (showDatePicker) {
            val pickerState = rememberDatePickerState(initialSelectedDateMillis = selectedMillis)
            DatePickerDialog(
                onDismissRequest = { showDatePicker = false },
                confirmButton = {
                    TextButton(onClick = {
                        val ms = pickerState.selectedDateMillis ?: selectedMillis
                        selectedMillis = ms
                        fullDate = SimpleDateFormat("yyyy-MM-dd", Locale.ENGLISH).format(Date(ms))
                        monthDay = SimpleDateFormat("MM-dd", Locale.ENGLISH).format(Date(ms))
                        showDatePicker = false
                    }) { Text("নির্বাচন করুন") }
                },
                dismissButton = {
                    TextButton(onClick = { showDatePicker = false }) { Text(strings.cancel) }
                }
            ) {
                DatePicker(state = pickerState)
            }
        }
    }

    if (deletingSpecialDay != null) {
        ConfirmActionDialog(
            title = "বিশেষ দিন মুছুন",
            message = "\"${deletingSpecialDay!!.title}\" মুছে ফেলতে চান?",
            confirmLabel = strings.delete,
            isDestructive = true,
            onConfirm = {
                vm.deleteSpecialDay(deletingSpecialDay!!.id)
                deletingSpecialDay = null
            },
            onDismiss = { deletingSpecialDay = null }
        )
    }
}
