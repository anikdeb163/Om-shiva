package com.example.ui.screens

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.Badge
import androidx.compose.material.icons.filled.Bloodtype
import androidx.compose.material.icons.filled.Cake
import androidx.compose.material.icons.filled.Campaign
import androidx.compose.material.icons.filled.Celebration
import androidx.compose.material.icons.filled.Emergency
import androidx.compose.material.icons.filled.Event
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.MarkEmailRead
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Payments
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material.icons.filled.VolunteerActivism
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.config.SuperAdminConfig
import com.example.data.GitHubUpdateChecker
import com.example.localization.AppLang
import com.example.localization.LocalAppStrings
import com.example.model.collectedAmount
import com.example.model.effectiveFine
import com.example.model.isPaidStatus
import com.example.model.isPendingVerification
import com.example.model.isUnpaidDue
import com.example.model.totalPayable
import com.example.ui.components.EmptyStateView
import com.example.ui.components.OmCard
import com.example.ui.components.OmTopBar
import com.example.ui.components.StatusPill
import com.example.ui.components.formatCurrency
import com.example.ui.components.formatMillis
import com.example.ui.navigation.Routes
import com.example.ui.theme.ErrorCrimson
import com.example.ui.theme.ErrorCrimsonBg
import com.example.ui.theme.IvoryBackground
import com.example.ui.theme.RoyalBlueAccent
import com.example.ui.theme.SacredGold
import com.example.ui.theme.SacredGoldLight
import com.example.ui.theme.SaffronPrimary
import com.example.ui.theme.SuccessGreen
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.WarningAmber
import com.example.ui.theme.WarningAmberBg
import com.example.viewmodel.OmShivaViewModel
import com.example.viewmodel.UiState

@Composable
fun HomeDashboardScreen(
    vm: OmShivaViewModel,
    onNavigate: (String) -> Unit
) {
    val strings = LocalAppStrings.current
    val access by vm.accessContext.collectAsState()
    val stats by vm.dashboardStats.collectAsState()
    val orgInfo by vm.orgInfo.collectAsState()
    val events by vm.events.collectAsState()
    val meetings by vm.meetings.collectAsState()
    val notices by vm.notices.collectAsState()
    val notifications by vm.notifications.collectAsState()
    val chandaList by vm.monthlyChandaList.collectAsState()
    val areaCampaigns by vm.areaCampaigns.collectAsState()
    val versions by vm.appVersions.collectAsState()
    val ghRelease by vm.githubRelease.collectAsState()
    val membersState by vm.membersState.collectAsState()
    val publicDirectoryState by vm.publicDirectoryMembers.collectAsState()
    val allUsers by vm.allUsers.collectAsState()
    val incomeList by vm.incomeList.collectAsState()
    val donations by vm.donations.collectAsState()
    val specialDays by vm.specialDays.collectAsState()
    val lang by vm.language.collectAsState()

    val unreadCount = notifications.count { !it.readByUids.contains(vm.currentUserId) }
    val personalUrgentAlerts = notifications.filter {
        it.targetType == "USER" && it.targetUid == vm.currentUserId && !it.readByUids.contains(vm.currentUserId)
    }
    val myChandas = chandaList.filter { it.memberUid == vm.currentUserId }
    val myPaidTotal = myChandas.filter { it.isPaidStatus() }.sumOf { it.collectedAmount() }
    val myDueTotal = myChandas.filter { it.isUnpaidDue() || it.isPendingVerification() }.sumOf { it.totalPayable() }
    val myFineTotal = myChandas.filter { it.isUnpaidDue() || it.isPendingVerification() }.sumOf { it.effectiveFine() }
    val nowMillis = System.currentTimeMillis()
    val myOverdueCount = myChandas.count {
        it.isUnpaidDue() && (it.status == "OVERDUE" || it.effectiveFine() > 0.0 || (it.dueDateMillis in 1 until nowMillis))
    }

    val effectiveUpdate = GitHubUpdateChecker.resolveEffectiveUpdate(
        firestoreVersions = versions,
        ghRelease = ghRelease,
        currentVersionCode = vm.currentVersionCode,
        currentVersionName = vm.currentVersionName
    )
    val hasUpdate = effectiveUpdate != null

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(IvoryBackground)
    ) {
        OmTopBar(
            title = strings.appName,
            subtitle = strings.orgTagline,
            actions = {
                IconButton(
                    onClick = { onNavigate(Routes.NOTIFICATIONS) },
                    modifier = Modifier.testTag("home_notifications_btn")
                ) {
                    Box {
                        Icon(Icons.Default.Notifications, contentDescription = strings.notificationsTitle, tint = RoyalBlueAccent)
                        if (unreadCount > 0) {
                            Box(
                                modifier = Modifier
                                    .size(9.dp)
                                    .clip(CircleShape)
                                    .background(SaffronPrimary)
                                    .align(Alignment.TopEnd)
                            )
                        }
                    }
                }
                IconButton(
                    onClick = { onNavigate(Routes.PROFILE) },
                    modifier = Modifier.testTag("home_profile_btn")
                ) {
                    Icon(Icons.Default.Person, contentDescription = strings.profileTitle, tint = RoyalBlueAccent)
                }
            }
        )

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Hero Samity Welcome + Personal Chanda Status Card
            item {
                Surface(
                    shape = RoundedCornerShape(22.dp),
                    modifier = Modifier.fillMaxWidth(),
                    border = BorderStroke(1.2.dp, SacredGold.copy(alpha = 0.7f)),
                    shadowElevation = 6.dp,
                    onClick = { onNavigate(Routes.MONTHLY_CHANDA) }
                ) {
                    Box(modifier = Modifier.fillMaxWidth()) {
                        Image(
                            painter = painterResource(id = R.drawable.img_puja_hero_banner),
                            contentDescription = null,
                            contentScale = ContentScale.Crop,
                            alpha = 0.30f,
                            modifier = Modifier.matchParentSize()
                        )
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(
                                    Brush.linearGradient(
                                        listOf(
                                            RoyalBlueAccent.copy(alpha = 0.90f),
                                            Color(0xFF1F4287).copy(alpha = 0.84f),
                                            SaffronPrimary.copy(alpha = 0.86f)
                                        )
                                    )
                                )
                                .padding(20.dp)
                        ) {
                            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Surface(
                                    shape = CircleShape,
                                    border = BorderStroke(2.dp, SacredGold)
                                ) {
                                    Image(
                                        painter = painterResource(id = R.drawable.om_shiva_logo),
                                        contentDescription = "Shiva Sangha Emblem",
                                        modifier = Modifier
                                            .size(60.dp)
                                            .clip(CircleShape)
                                    )
                                }
                                Spacer(Modifier.width(14.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "${strings.welcomeBack}, ${access.userAccount?.displayName?.ifBlank { "Member" } ?: "Member"}",
                                        style = MaterialTheme.typography.titleLarge,
                                        color = Color.White,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Spacer(Modifier.height(4.dp))
                                    val roleTitle = if (lang == AppLang.BN) access.role.titleBn else access.role.titleEn
                                    Surface(
                                        color = Color.White.copy(alpha = 0.2f),
                                        shape = RoundedCornerShape(50)
                                    ) {
                                        Text(
                                            text = roleTitle,
                                            color = SacredGoldLight,
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.Bold,
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                        )
                                    }
                                }
                            }
                            Surface(
                                color = Color.White.copy(alpha = 0.16f),
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column {
                                        Text("আমার মাসিক চাঁদা", style = MaterialTheme.typography.labelSmall, color = Color.White.copy(alpha = 0.85f))
                                        Text(
                                            "জমা: ${formatCurrency(myPaidTotal)} • বকেয়া: ${formatCurrency(myDueTotal)}",
                                            style = MaterialTheme.typography.titleSmall,
                                            color = if (myDueTotal > 0) SacredGoldLight else Color.White,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                    Surface(color = Color.White, shape = RoundedCornerShape(50)) {
                                        Text(
                                            text = if (myDueTotal > 0) "পেমেন্ট করুন" else "হিসাব দেখুন",
                                            color = RoyalBlueAccent,
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.Bold,
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
                }
            }

            // Overdue / Late Fine Alert Card for Current Member
            if (myOverdueCount > 0 || myFineTotal > 0.0) {
                item {
                    Surface(
                        color = ErrorCrimsonBg,
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(1.dp, ErrorCrimson.copy(alpha = 0.4f)),
                        onClick = { onNavigate(Routes.MONTHLY_CHANDA) },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                Text("বকেয়া মাসিক চাঁদা ও জরিমানা সতর্কতা", style = MaterialTheme.typography.titleSmall, color = ErrorCrimson, fontWeight = FontWeight.Bold)
                                StatusPill("OVERDUE", "OVERDUE")
                            }
                            Text(
                                "আপনার $myOverdueCount টি বকেয়া কিস্তি রয়েছে। মোট বকেয়া: ${formatCurrency(myDueTotal)} (জরিমানা: ${formatCurrency(myFineTotal)})। অনুগ্রহ করে bKash বা বাংলা QR-এ পরিশোধ করুন।",
                                style = MaterialTheme.typography.bodySmall,
                                color = ErrorCrimson
                            )
                        }
                    }
                }
            }

            // Personal Urgent Notices targeted to this user
            if (personalUrgentAlerts.isNotEmpty()) {
                item {
                    Text(strings.personalNoticesTitle, style = MaterialTheme.typography.titleMedium, color = ErrorCrimson)
                    Spacer(Modifier.height(6.dp))
                    personalUrgentAlerts.take(3).forEach { alert ->
                        Surface(
                            color = ErrorCrimsonBg,
                            shape = RoundedCornerShape(14.dp),
                            border = BorderStroke(1.dp, ErrorCrimson.copy(alpha = 0.35f)),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 4.dp)
                        ) {
                            Column(modifier = Modifier.padding(14.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(alert.title, style = MaterialTheme.typography.titleMedium, color = ErrorCrimson, modifier = Modifier.weight(1f))
                                    StatusPill("ব্যক্তিগত", "EMERGENCY")
                                }
                                Spacer(Modifier.height(4.dp))
                                Text(alert.body, style = MaterialTheme.typography.bodyMedium)
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                                    TextButton(onClick = { vm.markNotificationRead(alert.id) }) {
                                        Icon(Icons.Default.MarkEmailRead, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text("পড়েছি")
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Super Admin UID setup reminder when empty
            if (SuperAdminConfig.SUPER_ADMIN_UID.isBlank()) {
                item {
                    Surface(
                        color = WarningAmberBg,
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(1.dp, WarningAmber.copy(alpha = 0.4f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(14.dp)) {
                            Text(strings.superAdminNotConfigured, style = MaterialTheme.typography.bodyMedium, color = WarningAmber)
                            TextButton(onClick = { onNavigate(Routes.PROFILE) }) {
                                Text(strings.profileTitle)
                            }
                        }
                    }
                }
            }

            // App Update Banner
            if (hasUpdate && effectiveUpdate != null) {
                item {
                    OmCard(onClick = { onNavigate(Routes.APP_UPDATES) }) {
                        Row(modifier = Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.SystemUpdate, contentDescription = null, tint = SaffronPrimary)
                            Spacer(Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = if (effectiveUpdate.mandatory) strings.mandatoryUpdate else strings.updateAvailable,
                                    style = MaterialTheme.typography.titleMedium,
                                    color = SaffronPrimary
                                )
                                Text(
                                    text = "v${effectiveUpdate.versionName} • ${effectiveUpdate.description}",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = TextSecondary
                                )
                            }
                        }
                    }
                }
            }

            // Advanced Samity Metrics Grid
            item {
                val monthlyCollected = stats?.totalMonthlyChanda ?: 0.0
                val monthlyDue = stats?.totalMonthlyDue ?: 0.0
                val areaTotal = (stats?.totalAreaCollection ?: 0.0).takeIf { it > 0.0 } ?: areaCampaigns.sumOf { it.collectedAmount }
                val totalIncomePlus = (stats?.totalIncome ?: 0.0) + (stats?.totalDonations ?: 0.0) + monthlyCollected + areaTotal
                val totalExpense = stats?.totalExpenses ?: 0.0

                val dirMembers = (publicDirectoryState as? UiState.Success)?.data ?: emptyList()
                val approvedDirCount = dirMembers.count { it.approvalStatus == "APPROVED" }.toLong()
                val activeDirCount = dirMembers.count { it.approvalStatus == "APPROVED" && it.status == "ACTIVE" }.toLong()
                val displayTotalMembers = maxOf(stats?.totalMembers ?: 0L, approvedDirCount)
                val displayActiveMembers = maxOf(stats?.activeMembers ?: 0L, activeDirCount)
                val displayApprovedMembers = maxOf(stats?.approvedMembers ?: 0L, approvedDirCount)

                val pendingRegCount = if (access.isAnyAdmin && allUsers.isNotEmpty()) {
                    allUsers.count { it.registrationCompleted && it.approvalStatus == "PENDING" }.toLong()
                } else {
                    stats?.pendingMembers ?: 0L
                }
                val rejectedRegCount = if (access.isAnyAdmin && allUsers.isNotEmpty()) {
                    allUsers.count { it.approvalStatus == "REJECTED" }.toLong()
                } else {
                    stats?.rejectedMembers ?: 0L
                }
                val livePendingPayments = if (access.isAnyAdmin) {
                    (chandaList.count { it.isPendingVerification() } +
                        incomeList.count { it.approvalStatus == "PENDING" } +
                        donations.count { it.status == "PENDING" }).toLong()
                } else {
                    stats?.pendingPaymentsCount ?: 0L
                }

                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(strings.samityOverviewTitle, style = MaterialTheme.typography.titleMedium, color = RoyalBlueAccent)
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        StatTile(strings.totalMembers, displayTotalMembers.toString(), RoyalBlueAccent, Modifier.weight(1f), onClick = { onNavigate(Routes.MEMBERS) })
                        StatTile(strings.activeMembers, displayActiveMembers.toString(), SaffronPrimary, Modifier.weight(1f), onClick = { onNavigate(Routes.MEMBERS) })
                    }
                    if (access.isAnyAdmin) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            StatTile("অনুমোদিত সদস্য", "$displayApprovedMembers জন", RoyalBlueAccent, Modifier.weight(1f), onClick = { onNavigate(Routes.MEMBERS) })
                            StatTile(
                                "সদস্য ফর্ম (অপেক্ষমাণ / বাতিল)",
                                "$pendingRegCount অপেক্ষমাণ • $rejectedRegCount বাতিল",
                                WarningAmber,
                                Modifier.weight(1f).testTag("home_pending_forms_tile"),
                                onClick = { onNavigate("${Routes.ADMIN_PANEL}/1") }
                            )
                        }
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            StatTile(
                                "যাচাই বাকি পেমেন্ট ও আয়",
                                "$livePendingPayments টি অপেক্ষমাণ",
                                SaffronPrimary,
                                Modifier.weight(1f).testTag("home_pending_payments_tile"),
                                onClick = { onNavigate(Routes.MONTHLY_CHANDA) }
                            )
                            StatTile(strings.totalFunds, formatCurrency(stats?.availableFunds ?: 0.0), SacredGold, Modifier.weight(1f))
                        }
                    } else {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            StatTile("অনুমোদিত সদস্য", "$displayApprovedMembers জন", RoyalBlueAccent, Modifier.weight(1f), onClick = { onNavigate(Routes.MEMBERS) })
                            StatTile(strings.totalFunds, formatCurrency(stats?.availableFunds ?: 0.0), SacredGold, Modifier.weight(1f))
                        }
                    }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        StatTile(strings.totalMonthlyChanda, formatCurrency(monthlyCollected), SuccessGreen, Modifier.weight(1f), onClick = { onNavigate(Routes.MONTHLY_CHANDA) })
                        StatTile(strings.totalMonthlyDue, formatCurrency(monthlyDue), ErrorCrimson, Modifier.weight(1f), onClick = { onNavigate(Routes.MONTHLY_CHANDA) })
                    }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        StatTile("মোট বকেয়া জরিমানা", formatCurrency(stats?.totalFinesDue ?: 0.0), ErrorCrimson, Modifier.weight(1f), onClick = { onNavigate(Routes.MONTHLY_CHANDA) })
                        StatTile(strings.totalAreaCollection, formatCurrency(areaTotal), RoyalBlueAccent, Modifier.weight(1f), onClick = { onNavigate(Routes.AREA_COLLECTION) })
                    }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        StatTile(strings.totalDonations, formatCurrency(stats?.totalDonations ?: 0.0), RoyalBlueAccent, Modifier.weight(1f), onClick = { onNavigate(Routes.DONATIONS) })
                        StatTile(strings.totalExpenses, formatCurrency(totalExpense), ErrorCrimson, Modifier.weight(1f), onClick = { onNavigate(Routes.FINANCE) })
                    }

                    SamityAnalyticsCard(
                        chandaCollected = monthlyCollected,
                        chandaDue = monthlyDue,
                        totalInflow = totalIncomePlus,
                        totalExpense = totalExpense
                    )
                }
            }

            // Quick Actions
            item {
                Text(strings.quickActions, style = MaterialTheme.typography.titleMedium, color = RoyalBlueAccent)
                Spacer(Modifier.height(8.dp))
                LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    item { QuickActionButton(strings.monthlyChandaTitle, Icons.Default.Payments) { onNavigate(Routes.MONTHLY_CHANDA) } }
                    item { QuickActionButton(strings.areaCollectionTitle, Icons.Default.LocationOn) { onNavigate(Routes.AREA_COLLECTION) } }
                    item { QuickActionButton(strings.digitalIdCard, Icons.Default.Badge) { onNavigate(Routes.DIGITAL_CARD) } }
                    item { QuickActionButton(strings.noticesTitle, Icons.Default.Campaign) { onNavigate(Routes.NOTICES) } }
                    item { QuickActionButton(strings.donationsTitle, Icons.Default.VolunteerActivism) { onNavigate(Routes.DONATIONS) } }
                    item { QuickActionButton(strings.bloodDonorsTitle, Icons.Default.Bloodtype) { onNavigate(Routes.BLOOD_DONORS) } }
                    item { QuickActionButton(strings.committeesTitle, Icons.Default.Groups) { onNavigate(Routes.COMMITTEES) } }
                    if (access.isAnyAdmin) {
                        item { QuickActionButton(strings.adminPanelTitle, Icons.Default.AdminPanelSettings) { onNavigate(Routes.ADMIN_PANEL) } }
                    }
                }
            }

            // Important Announcements
            val importantNotices = notices.filter { it.important || it.category == "EMERGENCY" }
            if (importantNotices.isNotEmpty()) {
                item {
                    Text(strings.importantAnnouncements, style = MaterialTheme.typography.titleMedium, color = ErrorCrimson)
                    Spacer(Modifier.height(6.dp))
                    importantNotices.take(3).forEach { notice ->
                        Surface(
                            color = ErrorCrimsonBg,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 4.dp)
                        ) {
                            Column(modifier = Modifier.padding(14.dp)) {
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                    Text(notice.title, style = MaterialTheme.typography.titleMedium, color = ErrorCrimson, modifier = Modifier.weight(1f))
                                    StatusPill(notice.category, notice.category)
                                }
                                Spacer(Modifier.height(4.dp))
                                Text(notice.body, style = MaterialTheme.typography.bodyMedium)
                            }
                        }
                    }
                }
            }

            // Upcoming Religious Events
            item {
                SectionHeader(strings.upcomingEvents) { onNavigate(Routes.EVENTS) }
                val upcomingEv = events.filter { it.eventDateMillis >= System.currentTimeMillis() - 86400000L }
                    .sortedBy { it.eventDateMillis }
                if (upcomingEv.isEmpty()) {
                    EmptyStateView(strings.noDataYet, Icons.Default.Event)
                } else {
                    upcomingEv.take(3).forEach { ev ->
                        OmCard(modifier = Modifier.padding(vertical = 4.dp), onClick = { onNavigate(Routes.EVENTS) }) {
                            Column(modifier = Modifier.padding(14.dp)) {
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                    Text(ev.title, style = MaterialTheme.typography.titleMedium)
                                    StatusPill(ev.pujaType.replace('_', ' '), "GOLD")
                                }
                                Spacer(Modifier.height(4.dp))
                                Text("${formatMillis(ev.eventDateMillis)} • ${ev.location}", style = MaterialTheme.typography.bodyMedium, color = TextSecondary)
                            }
                        }
                    }
                }
            }

            // Upcoming Meetings
            item {
                SectionHeader(strings.upcomingMeetings) { onNavigate(Routes.MEETINGS) }
                val upcomingMtg = meetings.filter { it.status == "SCHEDULED" }.sortedBy { it.dateTimeMillis }
                if (upcomingMtg.isEmpty()) {
                    EmptyStateView(strings.noDataYet)
                } else {
                    upcomingMtg.take(3).forEach { mtg ->
                        OmCard(modifier = Modifier.padding(vertical = 4.dp), onClick = { onNavigate(Routes.MEETINGS) }) {
                            Column(modifier = Modifier.padding(14.dp)) {
                                Text(mtg.title, style = MaterialTheme.typography.titleMedium)
                                Spacer(Modifier.height(4.dp))
                                Text("${formatMillis(mtg.dateTimeMillis)} • ${mtg.location}", style = MaterialTheme.typography.bodyMedium, color = TextSecondary)
                            }
                        }
                    }
                }
            }

            // Recent Notices
            item {
                SectionHeader(strings.recentNotices) { onNavigate(Routes.NOTICES) }
                if (notices.isEmpty()) {
                    EmptyStateView(strings.noDataYet)
                } else {
                    notices.take(3).forEach { notice ->
                        OmCard(modifier = Modifier.padding(vertical = 4.dp), onClick = { onNavigate(Routes.NOTICES) }) {
                            Column(modifier = Modifier.padding(14.dp)) {
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                    Text(notice.title, style = MaterialTheme.typography.titleMedium)
                                    StatusPill(notice.category)
                                }
                                Spacer(Modifier.height(4.dp))
                                Text(notice.body, maxLines = 2, style = MaterialTheme.typography.bodyMedium, color = TextSecondary)
                            }
                        }
                    }
                }
            }

            // Birthday & Special Day Preview
            item {
                val memberList = (membersState as? UiState.Success)?.data ?: emptyList()
                val dirMembers = (publicDirectoryState as? UiState.Success)?.data ?: emptyList()
                val todayMonthDay = java.text.SimpleDateFormat("MM-dd", java.util.Locale.ENGLISH).format(java.util.Date())
                val todayBirthdayNames = buildSet {
                    memberList.filter {
                        it.approvalStatus == "APPROVED" &&
                            com.example.data.CoreOrgRepository.extractBirthMonthDay(it.dateOfBirth) == todayMonthDay
                    }.forEach { add(it.fullName) }
                    dirMembers.filter {
                        it.approvalStatus == "APPROVED" && it.birthMonthDay == todayMonthDay
                    }.forEach { add(it.fullName) }
                }
                val todaySpecialDays = specialDays.filter { it.dateMonthDay == todayMonthDay }
                val totalKnownBirthdays = maxOf(
                    dirMembers.count { it.approvalStatus == "APPROVED" && it.birthMonthDay.isNotBlank() },
                    memberList.count { it.approvalStatus == "APPROVED" && it.dateOfBirth.isNotBlank() }
                )

                val previewSubtitle = when {
                    todayBirthdayNames.isNotEmpty() -> "আজকের শুভ জন্মদিন: ${todayBirthdayNames.joinToString(", ")}! শুভেচ্ছা পাঠান"
                    todaySpecialDays.isNotEmpty() -> "আজকের বিশেষ দিন: ${todaySpecialDays.first().title} • শুভেচ্ছা দেখুন"
                    specialDays.isNotEmpty() || totalKnownBirthdays > 0 -> "সদস্যদের জন্মদিন ($totalKnownBirthdays) ও বিশেষ দিন (${specialDays.size}) ক্যালেন্ডার"
                    else -> "ধর্মীয় উৎসব, বিশেষ দিন ও সদস্যদের জন্মদিন ক্যালেন্ডার দেখুন"
                }

                val isCelebrationToday = todayBirthdayNames.isNotEmpty() || todaySpecialDays.isNotEmpty()
                val pulseTransition = rememberInfiniteTransition(label = "today_wish_pulse")
                val iconScale by pulseTransition.animateFloat(
                    initialValue = 1f,
                    targetValue = if (isCelebrationToday) 1.18f else 1f,
                    animationSpec = infiniteRepeatable(
                        animation = tween(900),
                        repeatMode = RepeatMode.Reverse
                    ),
                    label = "today_wish_icon_scale"
                )

                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = if (isCelebrationToday) Color(0xFFFFF5E4) else Color.White,
                    border = BorderStroke(
                        width = if (isCelebrationToday) 1.5.dp else 1.dp,
                        color = if (isCelebrationToday) SaffronPrimary else Color(0xFFEBDCCB)
                    ),
                    onClick = { onNavigate(Routes.BIRTHDAYS) },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(modifier = Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                        Surface(
                            color = if (isCelebrationToday) SaffronPrimary.copy(alpha = 0.14f) else Color(0xFFFFF4E5),
                            shape = CircleShape,
                            modifier = Modifier.size(44.dp).scale(iconScale)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    if (isCelebrationToday) Icons.Default.Celebration else Icons.Default.Cake,
                                    contentDescription = null,
                                    tint = SaffronPrimary
                                )
                            }
                        }
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text(strings.birthdayReminders, style = MaterialTheme.typography.titleMedium)
                                if (isCelebrationToday) {
                                    StatusPill("আজ বিশেষ দিন!", "GOLD")
                                }
                            }
                            Text(
                                text = previewSubtitle,
                                style = MaterialTheme.typography.bodyMedium,
                                color = if (isCelebrationToday) SaffronPrimary else TextSecondary
                            )
                        }
                    }
                }
            }

            // Emergency Contact Section
            item {
                OmCard {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.Emergency, contentDescription = null, tint = ErrorCrimson)
                            Spacer(Modifier.width(8.dp))
                            Text(strings.emergencyContacts, style = MaterialTheme.typography.titleMedium, color = ErrorCrimson)
                        }
                        Spacer(Modifier.height(8.dp))
                        Text(
                            text = orgInfo?.emergencyPhone?.ifBlank { "Not configured yet (set in Admin Settings)" }
                                ?: "Not configured yet (set in Admin Settings)",
                            style = MaterialTheme.typography.bodyLarge,
                            fontWeight = FontWeight.SemiBold
                        )
                        if (!orgInfo?.emergencyEmail.isNullOrBlank()) {
                            Text(orgInfo?.emergencyEmail.orEmpty(), style = MaterialTheme.typography.bodyMedium, color = TextSecondary)
                        }
                        if (!orgInfo?.officeAddress.isNullOrBlank()) {
                            Text(orgInfo?.officeAddress.orEmpty(), style = MaterialTheme.typography.bodyMedium, color = TextSecondary)
                        }
                        Spacer(Modifier.height(8.dp))
                        Button(
                            onClick = { onNavigate(Routes.BLOOD_DONORS) },
                            colors = ButtonDefaults.buttonColors(containerColor = RoyalBlueAccent)
                        ) {
                            Text(strings.bloodDonorsTitle)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SamityAnalyticsCard(
    chandaCollected: Double,
    chandaDue: Double,
    totalInflow: Double,
    totalExpense: Double
) {
    val chandaTotal = (chandaCollected + chandaDue).coerceAtLeast(1.0)
    val chandaRatio = (chandaCollected / chandaTotal).toFloat().coerceIn(0f, 1f)
    val flowTotal = (totalInflow + totalExpense).coerceAtLeast(1.0)
    val inflowRatio = (totalInflow / flowTotal).toFloat().coerceIn(0f, 1f)

    OmCard {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.AccountBalanceWallet, contentDescription = null, tint = RoyalBlueAccent)
                Spacer(Modifier.width(8.dp))
                Text("সমিতির আর্থিক বিশ্লেষণ", style = MaterialTheme.typography.titleMedium, color = RoyalBlueAccent)
            }
            Text(
                "চাঁদা আদায় বনাম বকেয়া (${(chandaRatio * 100).toInt()}% আদায়)",
                style = MaterialTheme.typography.labelMedium,
                color = TextSecondary
            )
            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(14.dp)
            ) {
                val r = CornerRadius(size.height / 2f, size.height / 2f)
                drawRoundRect(color = Color(0xFFFFE0E0), size = size, cornerRadius = r)
                if (chandaRatio > 0f) {
                    drawRoundRect(
                        color = SuccessGreen,
                        size = Size(size.width * chandaRatio, size.height),
                        cornerRadius = r
                    )
                }
            }
            Text(
                "মোট আয় (${formatCurrency(totalInflow)}) বনাম ব্যয় (${formatCurrency(totalExpense)})",
                style = MaterialTheme.typography.labelMedium,
                color = TextSecondary
            )
            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(14.dp)
            ) {
                val r = CornerRadius(size.height / 2f, size.height / 2f)
                drawRoundRect(color = Color(0xFFFBE9E7), size = size, cornerRadius = r)
                if (inflowRatio > 0f) {
                    drawRoundRect(
                        color = RoyalBlueAccent,
                        topLeft = Offset.Zero,
                        size = Size(size.width * inflowRatio, size.height),
                        cornerRadius = r
                    )
                }
            }
        }
    }
}

@Composable
private fun StatTile(
    title: String,
    value: String,
    accent: Color,
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null
) {
    OmCard(modifier = modifier, onClick = onClick) {
        Column(modifier = Modifier.padding(14.dp)) {
            Text(title, style = MaterialTheme.typography.labelSmall, color = TextSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Spacer(Modifier.height(6.dp))
            Text(
                text = value,
                style = MaterialTheme.typography.titleLarge,
                color = accent,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun QuickActionButton(label: String, icon: ImageVector, onClick: () -> Unit) {
    AssistChip(
        onClick = onClick,
        label = { Text(label) },
        leadingIcon = { Icon(icon, contentDescription = null, tint = SaffronPrimary, modifier = Modifier.size(18.dp)) }
    )
}

@Composable
private fun SectionHeader(title: String, onSeeAll: () -> Unit) {
    val strings = LocalAppStrings.current
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(title, style = MaterialTheme.typography.titleMedium, color = RoyalBlueAccent)
        TextButton(onClick = onSeeAll) { Text(strings.all) }
    }
}
