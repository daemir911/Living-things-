package com.invi.app.ui.screens

import android.app.DatePickerDialog
import android.app.TimePickerDialog
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.Checkroom
import androidx.compose.material.icons.rounded.DocumentScanner
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.invi.app.core.DateTimeFormatters
import com.invi.app.data.local.ScannedInvitationEntity
import com.invi.app.data.local.UserPreferences
import com.invi.app.data.parser.ConfidenceLevel
import com.invi.app.data.parser.EventCategory
import com.invi.app.data.parser.ParsedInvitation
import com.invi.app.data.parser.ReminderOption
import com.invi.app.data.parser.SummaryGenerator
import com.invi.app.ui.CalendarUiState
import com.invi.app.ui.SaveState
import com.invi.app.ui.components.ConfidenceBadge
import com.invi.app.ui.components.InfoBanner
import com.invi.app.ui.components.InviCard
import com.invi.app.ui.theme.InviAmber
import com.invi.app.ui.theme.InviAmberContainer
import com.invi.app.ui.theme.InviBlue
import com.invi.app.ui.theme.InviBlueContainer
import com.invi.app.ui.theme.InviLavender
import com.invi.app.ui.theme.InviRose
import com.invi.app.ui.theme.InviRoseContainer
import com.invi.app.ui.theme.InviViolet
import java.io.File
import java.time.LocalDate
import java.time.LocalTime
import java.time.Month
import java.time.format.TextStyle
import java.util.Locale

@Composable
fun ReviewScreen(
    entity: ScannedInvitationEntity?,
    preferences: UserPreferences,
    calendarState: CalendarUiState,
    saveState: SaveState,
    duplicateScanWarning: String?,
    onDismissDuplicateWarning: () -> Unit,
    onBack: () -> Unit,
    onSaveDraft: (ScannedInvitationEntity, ParsedInvitation) -> Unit,
    onSaveToGoogleCalendar: (ScannedInvitationEntity, ParsedInvitation, Boolean) -> Unit,
    onClearSaveState: () -> Unit,
    onConnectGoogle: () -> Unit,
    onScanAnother: () -> Unit
) {
    if (entity == null) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background),
            contentAlignment = Alignment.Center
        ) {
            CircularProgressIndicator(color = InviLavender)
        }
        return
    }

    val context = LocalContext.current
    var draft by remember(entity.id) { mutableStateOf(entity.toParsedInvitation()) }
    var showRawOcr by remember { mutableStateOf(false) }
    var showMoreFields by remember { mutableStateOf(false) }

    // Keep summary dynamically synced as user edits core fields
    LaunchedEffect(
        draft.eventName, draft.eventDate, draft.eventEndDate, draft.startTime,
        draft.endTime, draft.venue, draft.address, draft.organizer,
        draft.rsvpDeadline, draft.registrationDeadline, draft.dressCode
    ) {
        val dynamic = SummaryGenerator.generate(
            eventName = draft.eventName,
            eventDate = draft.eventDate,
            eventEndDate = draft.eventEndDate,
            startTime = draft.startTime,
            endTime = draft.endTime,
            venue = draft.venue,
            address = draft.address,
            organizer = draft.organizer,
            rsvpDeadline = draft.rsvpDeadline,
            registrationDeadline = draft.registrationDeadline,
            dressCode = draft.dressCode,
            missingYearMonthDay = draft.missingYearMonthDay,
            yearNeedsConfirmation = draft.yearNeedsConfirmation
        )
        draft = draft.copy(summary = dynamic)
    }

    // Duplicate event confirmation dialog
    if (saveState.duplicateEventId != null) {
        AlertDialog(
            onDismissRequest = onClearSaveState,
            icon = { Icon(Icons.Rounded.WarningAmber, contentDescription = null, tint = InviAmber) },
            title = { Text("Event already in calendar") },
            text = {
                Text(
                    "\"${saveState.duplicateEventSummary ?: draft.eventName}\" already appears to be saved in your Google Calendar. " +
                        "Save a duplicate copy anyway?"
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        onClearSaveState()
                        onSaveToGoogleCalendar(entity, draft, true)
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = InviViolet)
                ) {
                    Text("Save Anyway")
                }
            },
            dismissButton = {
                TextButton(onClick = onClearSaveState) { Text("Cancel") }
            }
        )
    }

    val openDatePicker: (LocalDate?, (LocalDate) -> Unit) -> Unit = { initial, onPick ->
        val seed = initial ?: LocalDate.now()
        DatePickerDialog(
            context,
            { _, year, month, day -> onPick(LocalDate.of(year, month + 1, day)) },
            seed.year,
            seed.monthValue - 1,
            seed.dayOfMonth
        ).show()
    }

    val openTimePicker: (LocalTime?, (LocalTime) -> Unit) -> Unit = { initial, onPick ->
        val seed = initial ?: LocalTime.of(18, 0)
        TimePickerDialog(
            context,
            { _, hour, minute -> onPick(LocalTime.of(hour, minute)) },
            seed.hour,
            seed.minute,
            false
        ).show()
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = { Text("Review Invitation") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    IconButton(onClick = onScanAnother) {
                        Icon(Icons.Rounded.DocumentScanner, contentDescription = "Scan another")
                    }
                    TextButton(onClick = { onSaveDraft(entity, draft) }) {
                        Text("Save Draft", color = InviLavender)
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background
                )
            )
        },
        bottomBar = {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(MaterialTheme.colorScheme.surface)
                    .padding(horizontal = 20.dp, vertical = 14.dp)
            ) {
                Button(
                    onClick = { onSaveToGoogleCalendar(entity, draft, false) },
                    enabled = !saveState.isSaving && !draft.yearNeedsConfirmation && draft.eventDate != null && draft.eventName.isNotBlank(),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(54.dp),
                    shape = RoundedCornerShape(16.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = InviViolet)
                ) {
                    if (saveState.isSaving) {
                        CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.5.dp, color = Color.White)
                        Spacer(modifier = Modifier.width(10.dp))
                        Text("Saving to Google Calendar...")
                    } else {
                        Icon(Icons.Rounded.Save, contentDescription = null, modifier = Modifier.size(20.dp))
                        Spacer(modifier = Modifier.width(10.dp))
                        Text(
                            text = if (calendarState.isAuthorized) "Save to Google Calendar" else "Connect & Save to Google Calendar",
                            style = MaterialTheme.typography.labelLarge
                        )
                    }
                }
            }
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentPadding = PaddingValues(horizontal = 20.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Save Error Banner
            if (!saveState.errorMessage.isNullOrBlank()) {
                item {
                    InfoBanner(
                        title = "Could not save to Google Calendar",
                        message = saveState.errorMessage,
                        icon = Icons.Rounded.ErrorOutline,
                        tint = InviRose,
                        containerColor = InviRoseContainer,
                        action = {
                            if (!calendarState.isAuthorized) {
                                OutlinedButton(onClick = onConnectGoogle) {
                                    Text("Reconnect Google")
                                }
                            }
                        }
                    )
                }
            }

            // Duplicate Scan Warning
            if (!duplicateScanWarning.isNullOrBlank()) {
                item {
                    InfoBanner(
                        title = "Possible duplicate invitation",
                        message = duplicateScanWarning,
                        icon = Icons.Rounded.WarningAmber,
                        tint = InviAmber,
                        containerColor = InviAmberContainer,
                        action = {
                            TextButton(onClick = onDismissDuplicateWarning) {
                                Text("Dismiss", color = InviAmber)
                            }
                        }
                    )
                }
            }

            // Generated Summary Card + Thumbnail
            item {
                InviCard(
                    modifier = Modifier.fillMaxWidth(),
                    containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f),
                    borderColor = InviLavender.copy(alpha = 0.4f)
                ) {
                    Row(verticalAlignment = Alignment.Top) {
                        Column(modifier = Modifier.weight(1f)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    Icons.Rounded.AutoAwesome,
                                    contentDescription = null,
                                    tint = InviLavender,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = "Invitation Summary",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = InviLavender
                                )
                            }
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = draft.summary,
                                style = MaterialTheme.typography.bodyLarge,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                        val imgFile = File(entity.imagePath)
                        if (imgFile.exists()) {
                            Spacer(modifier = Modifier.width(12.dp))
                            AsyncImage(
                                model = imgFile,
                                contentDescription = "Invitation preview",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .size(64.dp)
                                    .clip(RoundedCornerShape(12.dp))
                            )
                        }
                    }
                }
            }

            // Missing Year Confirmation Prompt (mandatory before guessing!)
            if (draft.yearNeedsConfirmation && !draft.missingYearMonthDay.isNullOrBlank()) {
                item {
                    val baseYear = draft.suggestedYear ?: LocalDate.now().year
                    val dayMonth = draft.missingYearMonthDay!!
                    InfoBanner(
                        title = "Confirm the event year",
                        message = "The invitation says \"$dayMonth\" without a year. Tap the correct year to continue:",
                        icon = Icons.Rounded.WarningAmber,
                        tint = InviAmber,
                        containerColor = InviAmberContainer,
                        action = {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                listOf(baseYear, baseYear + 1, baseYear + 2).forEach { yr ->
                                    Button(
                                        onClick = {
                                            val (start, end) = ParsedInvitation.resolveMissingYearLabel(dayMonth, yr)
                                            draft = draft.copy(
                                                eventDate = start,
                                                eventEndDate = end ?: draft.eventEndDate,
                                                yearNeedsConfirmation = false,
                                                dateConfidence = if (start != null) ConfidenceLevel.HIGH else draft.dateConfidence
                                            )
                                        },
                                        shape = RoundedCornerShape(10.dp),
                                        colors = ButtonDefaults.buttonColors(containerColor = InviViolet)
                                    ) {
                                        Text("$yr")
                                    }
                                }
                            }
                        }
                    )
                }
            }

            // Core Event Info Card
            item {
                InviCard(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text("Event Name", style = MaterialTheme.typography.titleMedium)
                        ConfidenceBadge(draft.titleConfidence)
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    OutlinedTextField(
                        value = draft.eventName,
                        onValueChange = {
                            draft = draft.copy(
                                eventName = it,
                                titleConfidence = if (it.isNotBlank()) ConfidenceLevel.HIGH else ConfidenceLevel.MISSING
                            )
                        },
                        modifier = Modifier.fillMaxWidth(),
                        placeholder = { Text("Enter event name") },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp)
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    Text(
                        text = "Category",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        EventCategory.entries.forEach { cat ->
                            FilterChip(
                                selected = draft.category == cat,
                                onClick = { draft = draft.copy(category = cat) },
                                label = { Text(cat.displayName) }
                            )
                        }
                    }
                }
            }

            // Date & Time Card
            item {
                InviCard(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text("Date & Time", style = MaterialTheme.typography.titleMedium)
                        ConfidenceBadge(draft.dateConfidence)
                    }
                    Spacer(modifier = Modifier.height(10.dp))

                    // Event Start Date
                    PickerFieldRow(
                        label = "Event Date",
                        value = when {
                            draft.eventDate != null -> DateTimeFormatters.formatLongDate(draft.eventDate)
                            draft.yearNeedsConfirmation && !draft.missingYearMonthDay.isNullOrBlank() ->
                                "${draft.missingYearMonthDay} — confirm year below"
                            else -> "Tap to select event date"
                        },
                        icon = Icons.Rounded.CalendarMonth,
                        isMissing = draft.eventDate == null,
                        onClick = {
                            openDatePicker(draft.eventDate) { picked ->
                                draft = draft.copy(
                                    eventDate = picked,
                                    yearNeedsConfirmation = false,
                                    dateConfidence = ConfidenceLevel.HIGH
                                )
                            }
                        }
                    )

                    if (draft.yearNeedsConfirmation && !draft.missingYearMonthDay.isNullOrBlank()) {
                        val baseYear = draft.suggestedYear ?: LocalDate.now().year
                        val dayMonth = draft.missingYearMonthDay!!
                        Spacer(modifier = Modifier.height(8.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf(baseYear, baseYear + 1, baseYear + 2).forEach { yr ->
                                FilterChip(
                                    selected = false,
                                    onClick = {
                                        val (start, end) = ParsedInvitation.resolveMissingYearLabel(dayMonth, yr)
                                        draft = draft.copy(
                                            eventDate = start,
                                            eventEndDate = end ?: draft.eventEndDate,
                                            yearNeedsConfirmation = false,
                                            dateConfidence = if (start != null) ConfidenceLevel.HIGH else draft.dateConfidence
                                        )
                                    },
                                    label = { Text("Use $yr") }
                                )
                            }
                        }
                    } else if (draft.eventDate == null) {
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "Not detected clearly — tap above to pick manually, or expand Extracted OCR Text below.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    Spacer(modifier = Modifier.height(8.dp))

                    // End Date (optional for multi-day events)
                    PickerFieldRow(
                        label = "End Date (optional)",
                        value = draft.eventEndDate?.let { DateTimeFormatters.formatDisplayDate(it) } ?: "Same day",
                        icon = Icons.Rounded.CalendarMonth,
                        isMissing = false,
                        onClick = {
                            openDatePicker(draft.eventEndDate ?: draft.eventDate) { picked ->
                                draft = draft.copy(eventEndDate = picked)
                            }
                        }
                    )

                    Spacer(modifier = Modifier.height(10.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "All-day event",
                            style = MaterialTheme.typography.bodyLarge
                        )
                        Switch(
                            checked = draft.isAllDay,
                            onCheckedChange = { checked ->
                                draft = draft.copy(isAllDay = checked)
                            }
                        )
                    }

                    if (!draft.isAllDay) {
                        Spacer(modifier = Modifier.height(8.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            Box(modifier = Modifier.weight(1f)) {
                                PickerFieldRow(
                                    label = "Start Time",
                                    value = DateTimeFormatters.formatDisplayTime(draft.startTime),
                                    icon = Icons.Rounded.Schedule,
                                    isMissing = draft.startTime == null,
                                    onClick = {
                                        openTimePicker(draft.startTime) { picked ->
                                            draft = draft.copy(
                                                startTime = picked,
                                                timeConfidence = ConfidenceLevel.HIGH,
                                                isAllDay = false
                                            )
                                        }
                                    }
                                )
                            }
                            Box(modifier = Modifier.weight(1f)) {
                                val effectiveEnd = draft.effectiveEndTime(preferences.defaultDurationMinutes)
                                PickerFieldRow(
                                    label = if (draft.endTime == null && draft.startTime != null) "End (default)" else "End Time",
                                    value = DateTimeFormatters.formatDisplayTime(effectiveEnd),
                                    icon = Icons.Rounded.Schedule,
                                    isMissing = false,
                                    onClick = {
                                        openTimePicker(effectiveEnd) { picked ->
                                            draft = draft.copy(
                                                endTime = picked,
                                                endTimeWasDefaulted = false
                                            )
                                        }
                                    }
                                )
                            }
                        }

                        if (draft.startTime != null && draft.endTime == null) {
                            Spacer(modifier = Modifier.height(8.dp))
                            InfoBanner(
                                title = "Default duration applied",
                                message = "No end time was found on the invitation. INVI will use your default ${preferences.defaultDurationMinutes}-minute duration unless you tap End Time to change it.",
                                icon = Icons.Rounded.Schedule,
                                tint = InviBlue,
                                containerColor = InviBlueContainer
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))
                    OutlinedTextField(
                        value = draft.timeZoneId,
                        onValueChange = { draft = draft.copy(timeZoneId = it.trim()) },
                        modifier = Modifier.fillMaxWidth(),
                        label = { Text("Time zone") },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp)
                    )
                }
            }

            // Venue & Location Card
            item {
                InviCard(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text("Location", style = MaterialTheme.typography.titleMedium)
                        ConfidenceBadge(draft.venueConfidence)
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    OutlinedTextField(
                        value = draft.venue,
                        onValueChange = {
                            draft = draft.copy(
                                venue = it,
                                venueConfidence = if (it.isNotBlank()) ConfidenceLevel.HIGH else ConfidenceLevel.MISSING
                            )
                        },
                        modifier = Modifier.fillMaxWidth(),
                        label = { Text("Venue") },
                        leadingIcon = { Icon(Icons.Rounded.LocationOn, contentDescription = null, tint = InviBlue) },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp)
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    OutlinedTextField(
                        value = draft.address,
                        onValueChange = { draft = draft.copy(address = it) },
                        modifier = Modifier.fillMaxWidth(),
                        label = { Text("Complete Address (optional)") },
                        shape = RoundedCornerShape(14.dp)
                    )
                }
            }

            // Google Calendar Reminder Card (Defaults to 1440 min = 1 day before)
            item {
                InviCard(modifier = Modifier.fillMaxWidth()) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.NotificationsActive, contentDescription = null, tint = InviLavender)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Google Calendar Reminder", style = MaterialTheme.typography.titleMedium)
                    }
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "Managed by Google Calendar (useDefault = false, popup notification). Actual delivery depends on Google Calendar and device notification settings.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        ReminderOption.entries.forEach { option ->
                            FilterChip(
                                selected = draft.reminderMinutesBefore == option.minutesBefore,
                                onClick = { draft = draft.copy(reminderMinutesBefore = option.minutesBefore) },
                                label = { Text(option.label) }
                            )
                        }
                    }
                }
            }

            // RSVP / Organizer / Extra Details Card
            item {
                InviCard(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { showMoreFields = !showMoreFields },
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text("Organizer, RSVP & Details", style = MaterialTheme.typography.titleMedium)
                        Icon(
                            if (showMoreFields) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                            contentDescription = null
                        )
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    // Always surface RSVP clearly if detected
                    PickerFieldRow(
                        label = "RSVP Deadline (kept separate from event date)",
                        value = draft.rsvpDeadline?.let { DateTimeFormatters.formatDisplayDate(it) }
                            ?: draft.rsvpDeadlineText.ifBlank { "Not specified" },
                        icon = Icons.Rounded.CalendarMonth,
                        isMissing = false,
                        onClick = {
                            openDatePicker(draft.rsvpDeadline ?: draft.eventDate) { picked ->
                                draft = draft.copy(rsvpDeadline = picked)
                            }
                        }
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    OutlinedTextField(
                        value = draft.organizer,
                        onValueChange = { draft = draft.copy(organizer = it) },
                        modifier = Modifier.fillMaxWidth(),
                        label = { Text("Organizer / Host") },
                        leadingIcon = { Icon(Icons.Rounded.Person, contentDescription = null) },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp)
                    )

                    AnimatedVisibility(visible = showMoreFields || draft.dressCode.isNotBlank() || draft.contactInfo.isNotBlank()) {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 8.dp)) {
                            OutlinedTextField(
                                value = draft.contactInfo,
                                onValueChange = { draft = draft.copy(contactInfo = it) },
                                modifier = Modifier.fillMaxWidth(),
                                label = { Text("Contact Info") },
                                singleLine = true,
                                shape = RoundedCornerShape(14.dp)
                            )
                            OutlinedTextField(
                                value = draft.dressCode,
                                onValueChange = { draft = draft.copy(dressCode = it) },
                                modifier = Modifier.fillMaxWidth(),
                                label = { Text("Dress Code") },
                                leadingIcon = { Icon(Icons.Rounded.Checkroom, contentDescription = null) },
                                singleLine = true,
                                shape = RoundedCornerShape(14.dp)
                            )
                            PickerFieldRow(
                                label = "Registration Deadline",
                                value = draft.registrationDeadline?.let { DateTimeFormatters.formatDisplayDate(it) }
                                    ?: draft.registrationDeadlineText.ifBlank { "Not specified" },
                                icon = Icons.Rounded.CalendarMonth,
                                isMissing = false,
                                onClick = {
                                    openDatePicker(draft.registrationDeadline ?: draft.eventDate) { picked ->
                                        draft = draft.copy(registrationDeadline = picked)
                                    }
                                }
                            )
                            OutlinedTextField(
                                value = draft.description,
                                onValueChange = { draft = draft.copy(description = it) },
                                modifier = Modifier.fillMaxWidth(),
                                label = { Text("Description") },
                                minLines = 2,
                                shape = RoundedCornerShape(14.dp)
                            )
                            OutlinedTextField(
                                value = draft.additionalInstructions,
                                onValueChange = { draft = draft.copy(additionalInstructions = it) },
                                modifier = Modifier.fillMaxWidth(),
                                label = { Text("Additional Instructions") },
                                minLines = 2,
                                shape = RoundedCornerShape(14.dp)
                            )
                            OutlinedTextField(
                                value = draft.otherDetails,
                                onValueChange = { draft = draft.copy(otherDetails = it) },
                                modifier = Modifier.fillMaxWidth(),
                                label = { Text("Other Details") },
                                shape = RoundedCornerShape(14.dp)
                            )
                        }
                    }

                    if (draft.scheduleDays.isNotEmpty()) {
                        Spacer(modifier = Modifier.height(10.dp))
                        Text("Multi-Day Schedule", style = MaterialTheme.typography.labelLarge, color = InviLavender)
                        Spacer(modifier = Modifier.height(4.dp))
                        draft.scheduleDays.forEach { day ->
                            Text(
                                text = "• ${day.dayLabel}${day.date?.let { " (${DateTimeFormatters.formatShortMonthDay(it)})" }.orEmpty()}: ${day.description}",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                }
            }

            // Expandable Raw OCR Text (transparency so user sees exact extracted text)
            item {
                InviCard(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { showRawOcr = !showRawOcr },
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text("Extracted OCR Text", style = MaterialTheme.typography.titleMedium)
                        Icon(
                            if (showRawOcr) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                            contentDescription = null
                        )
                    }
                    AnimatedVisibility(visible = showRawOcr) {
                        Text(
                            text = draft.rawOcrText.ifBlank { "(No text extracted)" },
                            style = MaterialTheme.typography.bodyMedium.copy(fontFamily = FontFamily.Monospace),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(top = 10.dp)
                        )
                    }
                }
            }

            item { Spacer(modifier = Modifier.height(16.dp)) }
        }
    }
}

@Composable
private fun PickerFieldRow(
    label: String,
    value: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    isMissing: Boolean,
    onClick: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(
                if (isMissing) InviRoseContainer.copy(alpha = 0.55f)
                else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f)
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 12.dp)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = if (isMissing) InviRose else MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(modifier = Modifier.height(4.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (isMissing) InviRose else InviLavender,
                modifier = Modifier.size(18.dp)
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = value,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.onSurface
            )
        }
    }
}
