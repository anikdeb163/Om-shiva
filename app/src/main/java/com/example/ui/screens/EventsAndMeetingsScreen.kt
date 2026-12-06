package com.example.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Event
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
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
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import com.example.localization.LocalAppStrings
import com.example.model.Meeting
import com.example.model.MeetingMinute
import com.example.model.OrgPermission
import com.example.model.ReligiousEvent
import com.example.ui.components.ConfirmActionDialog
import com.example.ui.components.EmptyStateView
import com.example.ui.components.OmAsyncOrEncodedImage
import com.example.ui.components.OmCard
import com.example.ui.components.OmTopBar
import com.example.ui.components.StatusPill
import com.example.ui.components.formatCurrency
import com.example.ui.components.formatMillis
import com.example.ui.theme.IvoryBackground
import com.example.ui.theme.RoyalBlueAccent
import com.example.ui.theme.SaffronPrimary
import com.example.ui.theme.TextSecondary
import com.example.viewmodel.OmShivaViewModel

@Composable
fun EventsAndMeetingsScreen(
    vm: OmShivaViewModel,
    initialTab: Int = 0
) {
    val strings = LocalAppStrings.current
    val access by vm.accessContext.collectAsState()
    val events by vm.events.collectAsState()
    val meetings by vm.meetings.collectAsState()

    var selectedTab by remember { mutableIntStateOf(initialTab) }
    var selectedPujaFilter by remember { mutableStateOf("ALL") }
    var showEventDialog by remember { mutableStateOf(false) }
    var showMeetingDialog by remember { mutableStateOf(false) }
    var activeMeetingForMinutes by remember { mutableStateOf<Meeting?>(null) }
    var eventToDelete by remember { mutableStateOf<ReligiousEvent?>(null) }

    val canManageEvents = access.has(OrgPermission.MANAGE_EVENTS)
    val canManageMeetings = access.has(OrgPermission.MANAGE_MEETINGS)

    Scaffold(
        containerColor = IvoryBackground,
        topBar = {
            OmTopBar(title = if (selectedTab == 0) strings.eventsTitle else strings.meetingsTitle)
        },
        floatingActionButton = {
            if (selectedTab == 0 && canManageEvents) {
                FloatingActionButton(onClick = { showEventDialog = true }, containerColor = SaffronPrimary, contentColor = Color.White) {
                    Icon(Icons.Default.Add, contentDescription = "Add Event")
                }
            } else if (selectedTab == 1 && canManageMeetings) {
                FloatingActionButton(onClick = { showMeetingDialog = true }, containerColor = SaffronPrimary, contentColor = Color.White) {
                    Icon(Icons.Default.Add, contentDescription = "Schedule Meeting")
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
                Tab(selected = selectedTab == 0, onClick = { selectedTab = 0 }, text = { Text(strings.eventsTitle) })
                Tab(selected = selectedTab == 1, onClick = { selectedTab = 1 }, text = { Text(strings.meetingsTitle) })
            }

            if (selectedTab == 0) {
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(listOf("ALL", "DURGA_PUJA", "KALI_PUJA", "SARASWATI_PUJA", "LAKSHMI_PUJA", "SHIVA_PUJA", "OTHER")) { type ->
                        FilterChip(
                            selected = selectedPujaFilter == type,
                            onClick = { selectedPujaFilter = type },
                            label = { Text(type.replace('_', ' ')) }
                        )
                    }
                }
                val filteredEvents = events
                    .filter { selectedPujaFilter == "ALL" || it.pujaType == selectedPujaFilter }
                    .sortedBy { it.eventDateMillis }

                if (filteredEvents.isEmpty()) {
                    EmptyStateView(strings.noDataYet, Icons.Default.Event)
                } else {
                    LazyColumn(
                        contentPadding = PaddingValues(16.dp, 4.dp, 16.dp, 88.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        items(filteredEvents, key = { it.id }) { ev ->
                            OmCard {
                                Column(modifier = Modifier.padding(14.dp)) {
                                    if (ev.photoUrl.isNotBlank()) {
                                        OmAsyncOrEncodedImage(
                                            source = ev.photoUrl,
                                            contentDescription = ev.title,
                                            contentScale = ContentScale.Crop,
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .height(150.dp)
                                                .clip(RoundedCornerShape(12.dp))
                                        )
                                        Spacer(Modifier.height(10.dp))
                                    }
                                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                        Text(ev.title, style = MaterialTheme.typography.titleMedium)
                                        StatusPill(ev.pujaType.replace('_', ' '), "GOLD")
                                    }
                                    Text("${formatMillis(ev.eventDateMillis)} • ${ev.location}", style = MaterialTheme.typography.bodyMedium, color = RoyalBlueAccent)
                                    Spacer(Modifier.height(4.dp))
                                    Text(ev.description, style = MaterialTheme.typography.bodyMedium, color = TextSecondary)
                                    Spacer(Modifier.height(6.dp))
                                    Text(
                                        "Organizer: ${ev.organizer} • Budget: ${formatCurrency(ev.budget)} • Participants: ${ev.participantCount}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = TextSecondary
                                    )
                                    if (ev.announcement.isNotBlank()) {
                                        Spacer(Modifier.height(6.dp))
                                        Text("Announcement: ${ev.announcement}", style = MaterialTheme.typography.bodyMedium, color = SaffronPrimary)
                                    }
                                    if (canManageEvents) {
                                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                                            IconButton(onClick = { eventToDelete = ev }) {
                                                Icon(Icons.Default.Delete, contentDescription = strings.delete)
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            } else {
                val sortedMeetings = meetings.sortedByDescending { it.dateTimeMillis }
                if (sortedMeetings.isEmpty()) {
                    EmptyStateView(strings.noDataYet)
                } else {
                    LazyColumn(
                        contentPadding = PaddingValues(16.dp, 12.dp, 16.dp, 88.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        items(sortedMeetings, key = { it.id }) { mtg ->
                            OmCard {
                                Column(modifier = Modifier.padding(14.dp)) {
                                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                        Text(mtg.title, style = MaterialTheme.typography.titleMedium)
                                        StatusPill(mtg.status, mtg.status)
                                    }
                                    Text("${formatMillis(mtg.dateTimeMillis)} • ${mtg.location}", style = MaterialTheme.typography.bodyMedium, color = RoyalBlueAccent)
                                    Spacer(Modifier.height(4.dp))
                                    Text("Agenda: ${mtg.agenda}", style = MaterialTheme.typography.bodyMedium, color = TextSecondary)
                                    Spacer(Modifier.height(8.dp))
                                    OutlinedButton(onClick = { activeMeetingForMinutes = mtg }) {
                                        Icon(Icons.Default.Description, contentDescription = null)
                                        Spacer(Modifier.width(6.dp))
                                        Text("Minutes & Attendance")
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showEventDialog) {
        var title by remember { mutableStateOf("") }
        var pujaType by remember { mutableStateOf("SHIVA_PUJA") }
        var location by remember { mutableStateOf("") }
        var organizer by remember { mutableStateOf(access.userAccount?.displayName ?: "") }
        var budget by remember { mutableStateOf("0") }
        var desc by remember { mutableStateOf("") }
        var announcement by remember { mutableStateOf("") }
        var daysAhead by remember { mutableStateOf("7") }
        var pickedPhoto by remember { mutableStateOf<Uri?>(null) }

        val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
            if (uri != null) pickedPhoto = uri
        }

        AlertDialog(
            onDismissRequest = { showEventDialog = false },
            title = { Text("Create Puja / Religious Event") },
            text = {
                Column(modifier = Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(title, { title = it }, label = { Text("Event Title *") }, singleLine = true)
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(listOf("DURGA_PUJA", "KALI_PUJA", "SARASWATI_PUJA", "LAKSHMI_PUJA", "SHIVA_PUJA", "OTHER")) { t ->
                            FilterChip(selected = pujaType == t, onClick = { pujaType = t }, label = { Text(t.replace('_', ' ')) })
                        }
                    }
                    OutlinedTextField(location, { location = it }, label = { Text("Location *") }, singleLine = true)
                    OutlinedTextField(organizer, { organizer = it }, label = { Text("Organizer *") }, singleLine = true)
                    OutlinedTextField(budget, { budget = it }, label = { Text("Budget") }, singleLine = true)
                    OutlinedTextField(daysAhead, { daysAhead = it }, label = { Text("Days from today") }, singleLine = true)
                    OutlinedTextField(desc, { desc = it }, label = { Text("Description *") })
                    OutlinedTextField(announcement, { announcement = it }, label = { Text("Announcement") })
                    OutlinedButton(onClick = { picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }) {
                        Icon(Icons.Default.PhotoCamera, contentDescription = null)
                        Spacer(Modifier.width(6.dp))
                        Text(if (pickedPhoto != null) "Photo Attached" else "Attach Event Photo")
                    }
                }
            },
            confirmButton = {
                Button(
                    enabled = title.trim().length >= 2 && location.trim().length >= 2 && desc.trim().length >= 2,
                    onClick = {
                        val days = daysAhead.toLongOrNull() ?: 7L
                        vm.saveEvent(
                            ReligiousEvent(
                                title = title,
                                pujaType = pujaType,
                                eventDateMillis = System.currentTimeMillis() + days * 86400000L,
                                location = location,
                                description = desc,
                                organizer = organizer.ifBlank { "Shiva Sangha Committee" },
                                budget = budget.toDoubleOrNull() ?: 0.0,
                                announcement = announcement
                            ),
                            pickedPhoto
                        )
                        showEventDialog = false
                    }
                ) { Text(strings.save) }
            },
            dismissButton = { TextButton(onClick = { showEventDialog = false }) { Text(strings.cancel) } }
        )
    }

    if (showMeetingDialog) {
        var title by remember { mutableStateOf("") }
        var location by remember { mutableStateOf("") }
        var agenda by remember { mutableStateOf("") }
        var daysAhead by remember { mutableStateOf("3") }
        AlertDialog(
            onDismissRequest = { showMeetingDialog = false },
            title = { Text("Schedule Meeting") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(title, { title = it }, label = { Text("Meeting Title *") }, singleLine = true)
                    OutlinedTextField(location, { location = it }, label = { Text("Location *") }, singleLine = true)
                    OutlinedTextField(daysAhead, { daysAhead = it }, label = { Text("Days from today") }, singleLine = true)
                    OutlinedTextField(agenda, { agenda = it }, label = { Text("Agenda *") })
                }
            },
            confirmButton = {
                Button(
                    enabled = title.trim().length >= 2 && location.trim().length >= 2 && agenda.trim().length >= 2,
                    onClick = {
                        val days = daysAhead.toLongOrNull() ?: 3L
                        vm.saveMeeting(
                            Meeting(
                                title = title,
                                dateTimeMillis = System.currentTimeMillis() + days * 86400000L,
                                location = location,
                                agenda = agenda,
                                status = "SCHEDULED"
                            )
                        )
                        showMeetingDialog = false
                    }
                ) { Text(strings.save) }
            },
            dismissButton = { TextButton(onClick = { showMeetingDialog = false }) { Text(strings.cancel) } }
        )
    }

    if (activeMeetingForMinutes != null) {
        val mtg = activeMeetingForMinutes!!
        val existingMin by vm.observeMeetingMinutes(mtg.id).collectAsState(initial = null)
        var attendeesText by remember(existingMin) { mutableStateOf(existingMin?.attendees?.joinToString(", ") ?: "") }
        var minutesText by remember(existingMin) { mutableStateOf(existingMin?.minutesText ?: "") }
        var decisions by remember(existingMin) { mutableStateOf(existingMin?.decisions ?: "") }
        var responsibilities by remember(existingMin) { mutableStateOf(existingMin?.responsibilities ?: "") }

        AlertDialog(
            onDismissRequest = { activeMeetingForMinutes = null },
            title = { Text("Minutes: ${mtg.title}") },
            text = {
                Column(modifier = Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(attendeesText, { attendeesText = it }, label = { Text("Attendees (comma-separated)") }, enabled = canManageMeetings)
                    OutlinedTextField(minutesText, { minutesText = it }, label = { Text("Minutes") }, enabled = canManageMeetings)
                    OutlinedTextField(decisions, { decisions = it }, label = { Text("Key Decisions") }, enabled = canManageMeetings)
                    OutlinedTextField(responsibilities, { responsibilities = it }, label = { Text("Assigned Responsibilities") }, enabled = canManageMeetings)
                }
            },
            confirmButton = {
                if (canManageMeetings) {
                    Button(onClick = {
                        vm.saveMeetingMinutes(
                            MeetingMinute(
                                meetingId = mtg.id,
                                attendees = attendeesText.split(",").map { it.trim() }.filter { it.isNotBlank() },
                                minutesText = minutesText,
                                decisions = decisions,
                                responsibilities = responsibilities
                            )
                        )
                        activeMeetingForMinutes = null
                    }) { Text(strings.save) }
                }
            },
            dismissButton = { TextButton(onClick = { activeMeetingForMinutes = null }) { Text(strings.cancel) } }
        )
    }

    if (eventToDelete != null) {
        ConfirmActionDialog(
            title = "Delete Event",
            message = "Delete ${eventToDelete!!.title}?",
            confirmLabel = strings.delete,
            isDestructive = true,
            onConfirm = {
                vm.deleteEvent(eventToDelete!!.id)
                eventToDelete = null
            },
            onDismiss = { eventToDelete = null }
        )
    }
}
