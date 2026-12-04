package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.Badge
import androidx.compose.material.icons.filled.Bloodtype
import androidx.compose.material.icons.filled.Cake
import androidx.compose.material.icons.filled.Campaign
import androidx.compose.material.icons.filled.Emergency
import androidx.compose.material.icons.filled.Event
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.Notifications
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.config.SuperAdminConfig
import com.example.localization.AppLang
import com.example.localization.LocalAppStrings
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
import com.example.ui.theme.RoyalBlueLight
import com.example.ui.theme.SacredGold
import com.example.ui.theme.SacredGoldLight
import com.example.ui.theme.SaffronContainer
import com.example.ui.theme.SaffronPrimary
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
    val versions by vm.appVersions.collectAsState()
    val membersState by vm.membersState.collectAsState()
    val lang by vm.language.collectAsState()

    val unreadCount = notifications.count { !it.readByUids.contains(vm.currentUserId) }
    val latestVersion = versions.maxByOrNull { it.versionCode }
    val hasUpdate = latestVersion != null && latestVersion.versionCode > vm.currentVersionCode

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
            // Hero Welcome Card
            item {
                Surface(
                    shape = RoundedCornerShape(22.dp),
                    modifier = Modifier.fillMaxWidth(),
                    shadowElevation = 4.dp
                ) {
                    Box(
                        modifier = Modifier
                            .background(
                                Brush.linearGradient(listOf(RoyalBlueAccent, Color(0xFF214E9A), SaffronPrimary))
                            )
                            .padding(20.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Surface(
                                shape = CircleShape,
                                border = BorderStroke(2.dp, SacredGold)
                            ) {
                                Image(
                                    painter = painterResource(id = R.drawable.om_shiva_logo),
                                    contentDescription = "Om Shiva Emblem",
                                    modifier = Modifier
                                        .size(64.dp)
                                        .clip(CircleShape)
                                )
                            }
                            Spacer(Modifier.width(14.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "${strings.welcomeBack}, ${access.userAccount?.displayName?.ifBlank { "Devotee" } ?: "Devotee"}",
                                    style = MaterialTheme.typography.titleLarge,
                                    color = Color.White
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
                            Text(
                                text = strings.superAdminNotConfigured,
                                style = MaterialTheme.typography.bodyMedium,
                                color = WarningAmber
                            )
                            TextButton(onClick = { onNavigate(Routes.PROFILE) }) {
                                Text(strings.profileTitle)
                            }
                        }
                    }
                }
            }

            // App Update Banner
            if (hasUpdate && latestVersion != null) {
                item {
                    OmCard(onClick = { onNavigate(Routes.APP_UPDATES) }) {
                        Row(
                            modifier = Modifier.padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Default.SystemUpdate, contentDescription = null, tint = SaffronPrimary)
                            Spacer(Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = if (latestVersion.mandatory) strings.mandatoryUpdate else strings.updateAvailable,
                                    style = MaterialTheme.typography.titleMedium,
                                    color = SaffronPrimary
                                )
                                Text(
                                    text = "v${latestVersion.versionName} • ${latestVersion.description}",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = TextSecondary
                                )
                            }
                        }
                    }
                }
            }

            // Dynamic Organizational Metrics
            item {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        StatTile(
                            title = strings.totalMembers,
                            value = (stats?.totalMembers ?: 0L).toString(),
                            accent = RoyalBlueAccent,
                            modifier = Modifier.weight(1f)
                        )
                        StatTile(
                            title = strings.activeMembers,
                            value = (stats?.activeMembers ?: 0L).toString(),
                            accent = SaffronPrimary,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        StatTile(
                            title = strings.totalFunds,
                            value = formatCurrency(stats?.availableFunds ?: 0.0),
                            accent = SacredGold,
                            modifier = Modifier.weight(1f)
                        )
                        StatTile(
                            title = strings.totalDonations,
                            value = formatCurrency(stats?.totalDonations ?: 0.0),
                            accent = RoyalBlueAccent,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    StatTile(
                        title = strings.totalExpenses,
                        value = formatCurrency(stats?.totalExpenses ?: 0.0),
                        accent = ErrorCrimson,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }

            // Quick Actions
            item {
                Text(strings.quickActions, style = MaterialTheme.typography.titleMedium, color = RoyalBlueAccent)
                Spacer(Modifier.height(8.dp))
                LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    item {
                        QuickActionButton(strings.digitalIdCard, Icons.Default.Badge) { onNavigate(Routes.DIGITAL_CARD) }
                    }
                    item {
                        QuickActionButton(strings.donationsTitle, Icons.Default.VolunteerActivism) { onNavigate(Routes.DONATIONS) }
                    }
                    item {
                        QuickActionButton(strings.bloodDonorsTitle, Icons.Default.Bloodtype) { onNavigate(Routes.BLOOD_DONORS) }
                    }
                    item {
                        QuickActionButton(strings.committeesTitle, Icons.Default.Groups) { onNavigate(Routes.COMMITTEES) }
                    }
                    item {
                        QuickActionButton(strings.noticesTitle, Icons.Default.Campaign) { onNavigate(Routes.NOTICES) }
                    }
                    if (access.isAnyAdmin) {
                        item {
                            QuickActionButton(strings.adminPanelTitle, Icons.Default.AdminPanelSettings) { onNavigate(Routes.ADMIN_PANEL) }
                        }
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
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(notice.title, style = MaterialTheme.typography.titleMedium, color = ErrorCrimson)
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
                        OmCard(
                            modifier = Modifier.padding(vertical = 4.dp),
                            onClick = { onNavigate(Routes.EVENTS) }
                        ) {
                            Column(modifier = Modifier.padding(14.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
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
                        OmCard(
                            modifier = Modifier.padding(vertical = 4.dp),
                            onClick = { onNavigate(Routes.MEETINGS) }
                        ) {
                            Column(modifier = Modifier.padding(14.dp)) {
                                Text(mtg.title, style = MaterialTheme.typography.titleMedium)
                                Spacer(Modifier.height(4.dp))
                                Text("${formatMillis(mtg.dateTimeMillis)} • ${mtg.location}", style = MaterialTheme.typography.bodyMedium, color = TextSecondary)
                            }
                        }
                    }
                }
            }

            // Recent Notices & Activities
            item {
                SectionHeader(strings.recentNotices) { onNavigate(Routes.NOTICES) }
                if (notices.isEmpty()) {
                    EmptyStateView(strings.noDataYet)
                } else {
                    notices.take(3).forEach { notice ->
                        OmCard(
                            modifier = Modifier.padding(vertical = 4.dp),
                            onClick = { onNavigate(Routes.NOTICES) }
                        ) {
                            Column(modifier = Modifier.padding(14.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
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
                OmCard(onClick = { onNavigate(Routes.BIRTHDAYS) }) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Default.Cake, contentDescription = null, tint = SaffronPrimary)
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(strings.birthdayReminders, style = MaterialTheme.typography.titleMedium)
                            Text(
                                text = "Recorded DOB profiles: ${memberList.count { it.dateOfBirth.isNotBlank() }}",
                                style = MaterialTheme.typography.bodyMedium,
                                color = TextSecondary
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
private fun StatTile(
    title: String,
    value: String,
    accent: Color,
    modifier: Modifier = Modifier
) {
    OmCard(modifier = modifier) {
        Column(modifier = Modifier.padding(14.dp)) {
            Text(title, style = MaterialTheme.typography.labelSmall, color = TextSecondary)
            Spacer(Modifier.height(6.dp))
            Text(
                text = value,
                style = MaterialTheme.typography.headlineSmall,
                color = accent,
                fontWeight = FontWeight.Bold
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
