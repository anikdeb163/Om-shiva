package com.example.ui.screens

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Campaign
import androidx.compose.material.icons.filled.DoneAll
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.OpenInNew
import androidx.compose.material.icons.filled.PhotoLibrary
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
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.example.localization.LocalAppStrings
import com.example.model.OrgPermission
import com.example.ui.components.EmptyStateView
import com.example.ui.components.OmAsyncOrEncodedImage
import com.example.ui.components.OmCard
import com.example.ui.components.OmTopBar
import com.example.ui.components.StatusPill
import com.example.ui.theme.IvoryBackground
import com.example.ui.theme.RoyalBlueAccent
import com.example.ui.theme.SaffronPrimary
import com.example.ui.theme.TextSecondary
import com.example.viewmodel.OmShivaViewModel
import com.example.viewmodel.UiState

@Composable
fun NoticesAndNotificationsScreen(
    vm: OmShivaViewModel,
    initialTab: Int = 0,
    onBack: () -> Unit
) {
    val strings = LocalAppStrings.current
    val context = LocalContext.current
    val access by vm.accessContext.collectAsState()
    val notices by vm.notices.collectAsState()
    val notifications by vm.notifications.collectAsState()
    val membersState by vm.membersState.collectAsState()
    val allUsers by vm.allUsers.collectAsState()

    val memberPickerChoices = remember(membersState, allUsers) {
        val mList = (membersState as? UiState.Success)?.data ?: emptyList()
        val fromMembers = mList.filter { it.userId.isNotBlank() }.map {
            Triple(it.userId, "${it.fullName} (${it.membershipNumber})", it.phone)
        }
        val fromUsers = allUsers.filter { it.userId.isNotBlank() }.map {
            Triple(it.userId, it.displayName.ifBlank { it.email }, it.email)
        }
        (fromMembers + fromUsers).distinctBy { it.first }
    }

    var selectedTab by remember { mutableIntStateOf(initialTab) }
    var categoryFilter by remember { mutableStateOf("ALL") }
    var showNoticeDialog by remember { mutableStateOf(false) }
    var showNotifDialog by remember { mutableStateOf(false) }

    val canPublishNotice = access.has(OrgPermission.MANAGE_NOTICES)
    val canSendNotif = access.has(OrgPermission.MANAGE_NOTIFICATIONS) || access.has(OrgPermission.MANAGE_NOTICES)
    val unreadCount = remember(notifications, vm.currentUserId) {
        notifications.count { !it.readByUids.contains(vm.currentUserId) }
    }

    val notifPermLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        vm.setNotificationsEnabled(granted)
    }

    Scaffold(
        containerColor = IvoryBackground,
        topBar = {
            OmTopBar(
                title = if (selectedTab == 0) strings.noticesTitle else strings.notificationsTitle,
                onBack = onBack,
                actions = {
                    if (selectedTab == 1 && unreadCount > 0) {
                        IconButton(
                            onClick = { vm.markAllNotificationsRead() },
                            modifier = Modifier.testTag("topbar_mark_all_read_btn")
                        ) {
                            Icon(Icons.Default.DoneAll, contentDescription = "সব পড়েছি", tint = RoyalBlueAccent)
                        }
                    }
                }
            )
        },
        floatingActionButton = {
            if (selectedTab == 0 && canPublishNotice) {
                FloatingActionButton(onClick = { showNoticeDialog = true }, containerColor = SaffronPrimary, contentColor = Color.White) {
                    Icon(Icons.Default.Add, contentDescription = "Publish Notice")
                }
            } else if (selectedTab == 1 && canSendNotif) {
                FloatingActionButton(onClick = { showNotifDialog = true }, containerColor = SaffronPrimary, contentColor = Color.White) {
                    Icon(Icons.Default.Add, contentDescription = "Send Notification")
                }
            }
        }
    ) { padding ->
        Column(modifier = Modifier.fillMaxSize().padding(padding)) {
            TabRow(selectedTabIndex = selectedTab) {
                Tab(selected = selectedTab == 0, onClick = { selectedTab = 0 }, text = { Text(strings.noticesTitle) })
                Tab(selected = selectedTab == 1, onClick = { selectedTab = 1 }, text = { Text(strings.notificationsTitle) })
            }

            if (selectedTab == 0) {
                LazyRow(contentPadding = PaddingValues(16.dp, 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(listOf("ALL", "IMPORTANT", "EMERGENCY", "FESTIVAL", "MEETING", "GENERAL")) { cat ->
                        FilterChip(selected = categoryFilter == cat, onClick = { categoryFilter = cat }, label = { Text(cat) })
                    }
                }
                val filtered = notices.filter { categoryFilter == "ALL" || it.category == categoryFilter }
                if (filtered.isEmpty()) {
                    EmptyStateView(strings.noDataYet, Icons.Default.Campaign)
                } else {
                    LazyColumn(contentPadding = PaddingValues(16.dp, 4.dp, 16.dp, 88.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        items(filtered, key = { it.id }) { n ->
                            OmCard {
                                Column(modifier = Modifier.padding(14.dp)) {
                                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                        Text(n.title, style = MaterialTheme.typography.titleMedium)
                                        StatusPill(n.category, n.category)
                                    }
                                    Spacer(Modifier.height(6.dp))
                                    Text(n.body, style = MaterialTheme.typography.bodyMedium, color = TextSecondary)
                                    if (n.publishedByName.isNotBlank()) {
                                        Spacer(Modifier.height(6.dp))
                                        Text("Published by: ${n.publishedByName}", style = MaterialTheme.typography.labelSmall, color = RoyalBlueAccent)
                                    }
                                }
                            }
                        }
                    }
                }
            } else {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                    ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
                ) {
                    OmCard(modifier = Modifier.padding(16.dp)) {
                        Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.NotificationsActive, contentDescription = null, tint = SaffronPrimary)
                            Spacer(Modifier.width(10.dp))
                            Text("Enable system push notifications to receive Puja & emergency alerts.", modifier = Modifier.weight(1f))
                            TextButton(onClick = { notifPermLauncher.launch(Manifest.permission.POST_NOTIFICATIONS) }) {
                                Text("Enable")
                            }
                        }
                    }
                }
                if (notifications.isEmpty()) {
                    EmptyStateView(strings.noDataYet)
                } else {
                    if (unreadCount > 0) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 8.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                "অপঠিত নোটিফিকেশন: $unreadCount টি",
                                style = MaterialTheme.typography.labelLarge,
                                color = SaffronPrimary
                            )
                            OutlinedButton(
                                onClick = { vm.markAllNotificationsRead() },
                                modifier = Modifier.testTag("mark_all_notifications_read_btn")
                            ) {
                                Icon(Icons.Default.DoneAll, contentDescription = null, tint = RoyalBlueAccent)
                                Spacer(Modifier.width(6.dp))
                                Text("সব পড়েছি")
                            }
                        }
                    }
                    LazyColumn(contentPadding = PaddingValues(16.dp, 8.dp, 16.dp, 88.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        items(notifications, key = { it.id }) { notif ->
                            val isRead = notif.readByUids.contains(vm.currentUserId)
                            OmCard(onClick = { if (!isRead) vm.markNotificationRead(notif.id) }) {
                                Column(modifier = Modifier.padding(14.dp)) {
                                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                        Text(notif.title, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                            if (notif.targetType == "USER") {
                                                StatusPill("ব্যক্তিগত", "EMERGENCY")
                                            }
                                            StatusPill(if (isRead) "READ" else "UNREAD", if (isRead) "COMPLETED" else "GOLD")
                                        }
                                    }
                                    Spacer(Modifier.height(4.dp))
                                    Text(notif.body, style = MaterialTheme.typography.bodyMedium, color = TextSecondary)
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showNoticeDialog) {
        var title by remember { mutableStateOf("") }
        var body by remember { mutableStateOf("") }
        var cat by remember { mutableStateOf("EMERGENCY") }
        var important by remember { mutableStateOf(true) }
        var targetScope by remember { mutableStateOf("ALL") } // ALL or USER
        var memberSearch by remember { mutableStateOf("") }
        var selectedUid by remember { mutableStateOf("") }

        AlertDialog(
            onDismissRequest = { showNoticeDialog = false },
            title = { Text("জরুরি / সাধারণ নোটিশ পাঠান") },
            text = {
                Column(modifier = Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("প্রাপক নির্বাচন করুন", style = MaterialTheme.typography.labelSmall)
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        item {
                            FilterChip(selected = targetScope == "ALL", onClick = { targetScope = "ALL" }, label = { Text("সকলের জন্য (All)") })
                        }
                        item {
                            FilterChip(selected = targetScope == "USER", onClick = { targetScope = "USER" }, label = { Text("নির্দিষ্ট সদস্য (Individual)") })
                        }
                    }
                    if (targetScope == "USER") {
                        OutlinedTextField(
                            value = memberSearch,
                            onValueChange = { memberSearch = it },
                            label = { Text("সদস্য খুঁজুন (নাম / ফোন)") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        val matching = memberPickerChoices.filter { (_, label, sub) ->
                            memberSearch.isBlank() || label.contains(memberSearch, ignoreCase = true) || sub.contains(memberSearch, ignoreCase = true)
                        }.take(8)
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            items(matching) { (uid, label, _) ->
                                FilterChip(
                                    selected = selectedUid == uid,
                                    onClick = { selectedUid = uid },
                                    label = { Text(label) }
                                )
                            }
                        }
                        if (selectedUid.isBlank()) {
                            OutlinedTextField(
                                value = selectedUid,
                                onValueChange = { selectedUid = it },
                                label = { Text("অথবা Firebase UID দিন") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }
                    OutlinedTextField(title, { title = it }, label = { Text("শিরোনাম *") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(body, { body = it }, label = { Text("বিস্তারিত বার্তা *") }, modifier = Modifier.fillMaxWidth())
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(listOf("EMERGENCY", "IMPORTANT", "FESTIVAL", "MEETING", "GENERAL")) { c ->
                            FilterChip(selected = cat == c, onClick = { cat = c }, label = { Text(c) })
                        }
                    }
                    if (targetScope == "ALL") {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Checkbox(checked = important, onCheckedChange = { important = it })
                            Text("গুরুত্বপূর্ণ ঘোষণা হিসেবে পিন করুন")
                        }
                    }
                }
            },
            confirmButton = {
                val canSubmit = title.trim().length >= 2 && body.trim().length >= 2 && (targetScope == "ALL" || selectedUid.isNotBlank())
                Button(enabled = canSubmit, onClick = {
                    if (targetScope == "ALL") {
                        vm.publishNotice(title, body, cat, important, System.currentTimeMillis() + 30L * 86400000L)
                    } else {
                        vm.sendNotification(title, body, cat, "USER", selectedUid, "")
                    }
                    showNoticeDialog = false
                }) { Text("পাঠান") }
            },
            dismissButton = { TextButton(onClick = { showNoticeDialog = false }) { Text(strings.cancel) } }
        )
    }

    if (showNotifDialog) {
        var title by remember { mutableStateOf("") }
        var body by remember { mutableStateOf("") }
        var cat by remember { mutableStateOf("EMERGENCY") }
        var targetType by remember { mutableStateOf("ALL") }
        var targetUidOrRole by remember { mutableStateOf("") }
        var memberSearch by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showNotifDialog = false },
            title = { Text("বিজ্ঞপ্তি / ব্যক্তিগত নোটিশ পাঠান") },
            text = {
                Column(modifier = Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(title, { title = it }, label = { Text("শিরোনাম *") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(body, { body = it }, label = { Text("বার্তা *") }, modifier = Modifier.fillMaxWidth())
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(listOf("EMERGENCY", "IMPORTANT", "GENERAL")) { c ->
                            FilterChip(selected = cat == c, onClick = { cat = c }, label = { Text(c) })
                        }
                    }
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(listOf("ALL", "USER", "ROLE")) { t ->
                            FilterChip(selected = targetType == t, onClick = {
                                targetType = t
                                targetUidOrRole = ""
                            }, label = { Text(if (t == "USER") "নির্দিষ্ট সদস্য" else if (t == "ALL") "সকলে (ALL)" else t) })
                        }
                    }
                    if (targetType == "USER") {
                        OutlinedTextField(memberSearch, { memberSearch = it }, label = { Text("সদস্য খুঁজুন") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                        val matching = memberPickerChoices.filter { (_, label, sub) ->
                            memberSearch.isBlank() || label.contains(memberSearch, ignoreCase = true) || sub.contains(memberSearch, ignoreCase = true)
                        }.take(8)
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            items(matching) { (uid, label, _) ->
                                FilterChip(selected = targetUidOrRole == uid, onClick = { targetUidOrRole = uid }, label = { Text(label) })
                            }
                        }
                        OutlinedTextField(targetUidOrRole, { targetUidOrRole = it }, label = { Text("নির্বাচিত UID") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    } else if (targetType == "ROLE") {
                        OutlinedTextField(targetUidOrRole, { targetUidOrRole = it }, label = { Text("Role Code") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    }
                }
            },
            confirmButton = {
                Button(
                    enabled = title.trim().length >= 2 && body.trim().length >= 2 && (targetType == "ALL" || targetUidOrRole.isNotBlank()),
                    onClick = {
                        vm.sendNotification(
                            title, body, cat, targetType,
                            if (targetType == "USER") targetUidOrRole else "",
                            if (targetType == "ROLE") targetUidOrRole else ""
                        )
                        showNotifDialog = false
                    }
                ) { Text("পাঠান") }
            },
            dismissButton = { TextButton(onClick = { showNotifDialog = false }) { Text(strings.cancel) } }
        )
    }
}

@Composable
fun GalleryScreen(
    vm: OmShivaViewModel,
    onBack: () -> Unit
) {
    val strings = LocalAppStrings.current
    val context = LocalContext.current
    val access by vm.accessContext.collectAsState()
    val albums by vm.albums.collectAsState()
    val media by vm.galleryMedia.collectAsState()

    var selectedCategory by remember { mutableStateOf("ALL") }
    var showAlbumDialog by remember { mutableStateOf(false) }
    var showMediaDialog by remember { mutableStateOf(false) }

    val canManageGallery = access.has(OrgPermission.MANAGE_GALLERY)

    Scaffold(
        containerColor = IvoryBackground,
        topBar = { OmTopBar(title = strings.galleryTitle, onBack = onBack) },
        floatingActionButton = {
            if (canManageGallery) {
                FloatingActionButton(onClick = { showMediaDialog = true }, containerColor = SaffronPrimary, contentColor = Color.White) {
                    Icon(Icons.Default.Add, contentDescription = "Upload Media")
                }
            }
        }
    ) { padding ->
        Column(modifier = Modifier.fillMaxSize().padding(padding)) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                LazyRow(modifier = Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(listOf("ALL", "FESTIVAL", "EVENT", "WELFARE", "GENERAL")) { cat ->
                        FilterChip(selected = selectedCategory == cat, onClick = { selectedCategory = cat }, label = { Text(cat) })
                    }
                }
                if (canManageGallery) {
                    TextButton(onClick = { showAlbumDialog = true }) { Text("+ Album") }
                }
            }

            val filteredMedia = media.filter { selectedCategory == "ALL" || it.category == selectedCategory }
            if (filteredMedia.isEmpty() && albums.isEmpty()) {
                EmptyStateView(strings.noDataYet, Icons.Default.PhotoLibrary)
            } else {
                LazyColumn(contentPadding = PaddingValues(16.dp, 8.dp, 16.dp, 88.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    if (albums.isNotEmpty()) {
                        item {
                            Text("Albums (${albums.size})", style = MaterialTheme.typography.titleMedium, color = RoyalBlueAccent)
                            Spacer(Modifier.height(6.dp))
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                items(albums, key = { it.id }) { alb ->
                                    OmCard(modifier = Modifier.width(210.dp)) {
                                        Column(modifier = Modifier.padding(12.dp)) {
                                            Text(alb.title, style = MaterialTheme.typography.titleSmall)
                                            Text(alb.category, style = MaterialTheme.typography.labelSmall, color = SaffronPrimary)
                                            Text(alb.description, maxLines = 2, style = MaterialTheme.typography.bodyMedium, color = TextSecondary)
                                        }
                                    }
                                }
                            }
                        }
                    }
                    items(filteredMedia, key = { it.id }) { item ->
                        OmCard {
                            Column(modifier = Modifier.padding(12.dp)) {
                                if (item.mediaType == "IMAGE") {
                                    OmAsyncOrEncodedImage(
                                        source = item.mediaUrl,
                                        contentDescription = item.title,
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(180.dp)
                                            .clip(RoundedCornerShape(12.dp))
                                    )
                                    Spacer(Modifier.height(8.dp))
                                }
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(item.title, style = MaterialTheme.typography.titleMedium)
                                        Text("${item.category} • ${item.mediaType}", style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                                    }
                                    if (item.mediaType == "VIDEO_LINK") {
                                        OutlinedButton(onClick = {
                                            runCatching {
                                                context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(item.mediaUrl)))
                                            }
                                        }) {
                                            Icon(Icons.Default.OpenInNew, contentDescription = null)
                                            Spacer(Modifier.width(4.dp))
                                            Text("Open")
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

    if (showAlbumDialog) {
        var title by remember { mutableStateOf("") }
        var cat by remember { mutableStateOf("FESTIVAL") }
        var desc by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showAlbumDialog = false },
            title = { Text("Create Album") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(title, { title = it }, label = { Text("Album Title *") }, singleLine = true)
                    OutlinedTextField(cat, { cat = it }, label = { Text("Category") }, singleLine = true)
                    OutlinedTextField(desc, { desc = it }, label = { Text("Description") })
                }
            },
            confirmButton = {
                Button(enabled = title.trim().length >= 2, onClick = {
                    vm.createAlbum(title, cat, desc)
                    showAlbumDialog = false
                }) { Text(strings.save) }
            },
            dismissButton = { TextButton(onClick = { showAlbumDialog = false }) { Text(strings.cancel) } }
        )
    }

    if (showMediaDialog) {
        var title by remember { mutableStateOf("") }
        var cat by remember { mutableStateOf("FESTIVAL") }
        var videoUrl by remember { mutableStateOf("") }
        var pickedUri by remember { mutableStateOf<Uri?>(null) }
        val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
            if (uri != null) pickedUri = uri
        }
        val albumId = albums.firstOrNull()?.id ?: "default_album"

        AlertDialog(
            onDismissRequest = { showMediaDialog = false },
            title = { Text("Add Photo or Video Link") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(title, { title = it }, label = { Text("Title *") }, singleLine = true)
                    OutlinedTextField(cat, { cat = it }, label = { Text("Category") }, singleLine = true)
                    OutlinedButton(onClick = { picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }) {
                        Text(if (pickedUri != null) "Photo Selected" else "Pick Photo from Gallery")
                    }
                    OutlinedTextField(videoUrl, { videoUrl = it }, label = { Text("Or Video URL (https://...)") }, singleLine = true)
                }
            },
            confirmButton = {
                Button(
                    enabled = title.trim().length >= 2 && (pickedUri != null || videoUrl.startsWith("http")),
                    onClick = {
                        if (pickedUri != null) {
                            vm.uploadGalleryImage(albumId, title, cat, pickedUri!!)
                        } else {
                            vm.addGalleryVideoLink(albumId, title, cat, videoUrl)
                        }
                        showMediaDialog = false
                    }
                ) { Text(strings.save) }
            },
            dismissButton = { TextButton(onClick = { showMediaDialog = false }) { Text(strings.cancel) } }
        )
    }
}
