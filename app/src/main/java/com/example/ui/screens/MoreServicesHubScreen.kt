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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.Badge
import androidx.compose.material.icons.filled.Bloodtype
import androidx.compose.material.icons.filled.Cake
import androidx.compose.material.icons.filled.Campaign
import androidx.compose.material.icons.filled.Feedback
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.HowToVote
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.MeetingRoom
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Payments
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material.icons.filled.VolunteerActivism
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.localization.LocalAppStrings
import com.example.ui.components.OmCard
import com.example.ui.components.OmTopBar
import com.example.ui.navigation.Routes
import com.example.ui.theme.IvoryBackground
import com.example.ui.theme.RoyalBlueAccent
import com.example.ui.theme.RoyalBlueLight
import com.example.ui.theme.SacredGold
import com.example.ui.theme.SacredGoldLight
import com.example.ui.theme.SaffronContainer
import com.example.ui.theme.SaffronPrimary
import com.example.ui.theme.TextSecondary
import com.example.viewmodel.OmShivaViewModel

private data class ServiceHubItem(
    val title: String,
    val subtitle: String,
    val route: String,
    val icon: ImageVector,
    val tint: Color,
    val badgeBg: Color,
    val tag: String
)

@Composable
fun MoreServicesHubScreen(
    vm: OmShivaViewModel,
    onNavigate: (String) -> Unit
) {
    val strings = LocalAppStrings.current
    val access by vm.accessContext.collectAsState()
    val unreadCount = vm.notifications.collectAsState().value.count { !it.readByUids.contains(vm.currentUserId) }

    val itemsList = buildList {
        add(ServiceHubItem(strings.monthlyChandaTitle, "ব্যাংক, QR, ব্যক্তিগত হিসাব ও বকেয়া", Routes.MONTHLY_CHANDA, Icons.Default.Payments, SaffronPrimary, SaffronContainer, "hub_monthly_chanda"))
        add(ServiceHubItem(strings.areaCollectionTitle, "কাস্টম এলাকা, PDF ও Excel রিপোর্ট", Routes.AREA_COLLECTION, Icons.Default.LocationOn, RoyalBlueAccent, RoyalBlueLight, "hub_area_collection"))
        add(ServiceHubItem(strings.digitalIdCard, strings.scanQr, Routes.DIGITAL_CARD, Icons.Default.Badge, SaffronPrimary, SaffronContainer, "hub_digital_card"))
        add(ServiceHubItem(strings.donationsTitle, strings.donateNow, Routes.DONATIONS, Icons.Default.VolunteerActivism, RoyalBlueAccent, RoyalBlueLight, "hub_donations"))
        add(ServiceHubItem(strings.committeesTitle, "Executive & Puja Committees", Routes.COMMITTEES, Icons.Default.Groups, SacredGold, SacredGoldLight, "hub_committees"))
        add(ServiceHubItem(strings.meetingsTitle, "Schedule & Minutes", Routes.MEETINGS, Icons.Default.MeetingRoom, RoyalBlueAccent, RoyalBlueLight, "hub_meetings"))
        add(ServiceHubItem(strings.noticesTitle, strings.importantAnnouncements, Routes.NOTICES, Icons.Default.Campaign, SaffronPrimary, SaffronContainer, "hub_notices"))
        add(
            ServiceHubItem(
                strings.notificationsTitle,
                if (unreadCount > 0) "$unreadCount unread" else "Alerts & Broadcasts",
                Routes.NOTIFICATIONS,
                Icons.Default.Notifications,
                RoyalBlueAccent,
                RoyalBlueLight,
                "hub_notifications"
            )
        )
        add(ServiceHubItem(strings.galleryTitle, "Festival Photos & Videos", Routes.GALLERY, Icons.Default.PhotoLibrary, SaffronPrimary, SaffronContainer, "hub_gallery"))
        add(ServiceHubItem(strings.welfareTitle, "Medical & Charity Aid", Routes.WELFARE, Icons.Default.VolunteerActivism, SacredGold, SacredGoldLight, "hub_welfare"))
        add(ServiceHubItem(strings.bloodDonorsTitle, "Emergency Blood Network", Routes.BLOOD_DONORS, Icons.Default.Bloodtype, Color(0xFFC62828), Color(0xFFFDECEA), "hub_blood"))
        add(ServiceHubItem(strings.birthdayReminders, "Member Wishes & Calendar", Routes.BIRTHDAYS, Icons.Default.Cake, SaffronPrimary, SaffronContainer, "hub_birthdays"))
        add(ServiceHubItem(strings.pollsTitle, strings.voteNow, Routes.POLLS, Icons.Default.HowToVote, RoyalBlueAccent, RoyalBlueLight, "hub_polls"))
        add(ServiceHubItem(strings.complaintsTitle, "Feedback & Support", Routes.COMPLAINTS, Icons.Default.Feedback, SacredGold, SacredGoldLight, "hub_complaints"))
        add(ServiceHubItem(strings.profileTitle, "${strings.languageLabel} • UID", Routes.PROFILE, Icons.Default.Person, RoyalBlueAccent, RoyalBlueLight, "hub_profile"))
        add(ServiceHubItem(strings.appUpdatesTitle, "v${vm.currentVersionName}", Routes.APP_UPDATES, Icons.Default.SystemUpdate, SaffronPrimary, SaffronContainer, "hub_updates"))
        if (access.isAnyAdmin) {
            add(ServiceHubItem(strings.adminPanelTitle, "Roles • Logs • Backups", Routes.ADMIN_PANEL, Icons.Default.AdminPanelSettings, RoyalBlueAccent, RoyalBlueLight, "hub_admin"))
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(IvoryBackground)
    ) {
        OmTopBar(title = strings.navMore, subtitle = strings.appName)

        LazyVerticalGrid(
            columns = GridCells.Adaptive(minSize = 165.dp),
            contentPadding = PaddingValues(16.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.fillMaxSize()
        ) {
            items(itemsList, key = { it.route }) { item ->
                OmCard(
                    onClick = { onNavigate(item.route) },
                    modifier = Modifier.testTag(item.tag)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp)
                    ) {
                        Surface(
                            color = item.badgeBg,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.size(44.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxSize(),
                                horizontalArrangement = Arrangement.Center,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(item.icon, contentDescription = item.title, tint = item.tint, modifier = Modifier.size(24.dp))
                            }
                        }
                        Spacer(Modifier.height(10.dp))
                        Text(
                            text = item.title,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = item.subtitle,
                            style = MaterialTheme.typography.labelSmall,
                            color = TextSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
}
