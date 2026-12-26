package com.invi.app.ui.screens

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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.DocumentScanner
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Event
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.invi.app.core.DateTimeFormatters
import com.invi.app.data.calendar.UpcomingCalendarEvent
import com.invi.app.data.local.ScannedInvitationEntity
import com.invi.app.data.local.UserPreferences
import com.invi.app.ui.CalendarUiState
import com.invi.app.ui.components.InfoBanner
import com.invi.app.ui.components.InviCard
import com.invi.app.ui.components.SectionHeader
import com.invi.app.ui.components.StatusPill
import com.invi.app.ui.components.SyncStatusBadge
import com.invi.app.ui.theme.InviBlue
import com.invi.app.ui.theme.InviEmerald
import com.invi.app.ui.theme.InviEmeraldContainer
import com.invi.app.ui.theme.InviLavender
import com.invi.app.ui.theme.InviRose
import com.invi.app.ui.theme.InviRoseContainer
import com.invi.app.ui.theme.InviViolet
import java.io.File

@Composable
fun HomeScreen(
    preferences: UserPreferences,
    calendarState: CalendarUiState,
    recentScans: List<ScannedInvitationEntity>,
    onCameraScanClick: () -> Unit,
    onScanClick: () -> Unit,
    onBrowseFilesClick: () -> Unit,
    onConnectGoogle: () -> Unit,
    onAlternateSignIn: () -> Unit,
    onRefreshCalendar: () -> Unit,
    onOpenScan: (ScannedInvitationEntity) -> Unit,
    onSeeAllHistory: () -> Unit
) {
    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 18.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp)
    ) {
        // Welcome Header
        item {
            Column(modifier = Modifier.fillMaxWidth()) {
                Text(
                    text = "INVI",
                    style = MaterialTheme.typography.labelLarge,
                    color = InviLavender
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "Your invitations,\nremembered.",
                    style = MaterialTheme.typography.headlineMedium,
                    color = MaterialTheme.colorScheme.onBackground,
                    fontWeight = FontWeight.Bold
                )
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = "Share from WhatsApp or pick an image to extract details and save directly to Google Calendar.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        // Primary Scan CTA Card
        item {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(24.dp))
                    .background(
                        Brush.linearGradient(
                            colors = listOf(
                                InviViolet.copy(alpha = 0.85f),
                                Color(0xFF4F46E5),
                                InviBlue.copy(alpha = 0.65f)
                            )
                        )
                    )
                    .padding(20.dp)
            ) {
                Column {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .size(44.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .background(Color.White.copy(alpha = 0.16f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.DocumentScanner,
                                contentDescription = null,
                                tint = Color.White,
                                modifier = Modifier.size(24.dp)
                            )
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Scan an invitation",
                                style = MaterialTheme.typography.titleLarge,
                                color = Color.White
                            )
                            Text(
                                text = "JPG, JPEG, PNG or WebP • On-device OCR",
                                style = MaterialTheme.typography.bodyMedium,
                                color = Color.White.copy(alpha = 0.82f)
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(16.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Button(
                            onClick = onCameraScanClick,
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(14.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = Color.White,
                                contentColor = Color(0xFF1E1B4B)
                            )
                        ) {
                            Icon(Icons.Rounded.CameraAlt, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Scan Card")
                        }
                        OutlinedButton(
                            onClick = onScanClick,
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(14.dp),
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.White),
                            border = androidx.compose.foundation.BorderStroke(1.dp, Color.White.copy(alpha = 0.5f))
                        ) {
                            Icon(Icons.Rounded.PhotoLibrary, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Photos")
                        }
                        OutlinedButton(
                            onClick = onBrowseFilesClick,
                            shape = RoundedCornerShape(14.dp),
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.White),
                            border = androidx.compose.foundation.BorderStroke(1.dp, Color.White.copy(alpha = 0.45f))
                        ) {
                            Icon(Icons.Rounded.FolderOpen, contentDescription = "Browse files", modifier = Modifier.size(18.dp))
                        }
                    }
                }
            }
        }

        // Google Calendar Connection Status Card
        item {
            InviCard(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                            .background(
                                if (calendarState.isAuthorized) InviEmeraldContainer
                                else MaterialTheme.colorScheme.surfaceVariant
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = if (calendarState.isAuthorized) Icons.Rounded.CheckCircle else Icons.Rounded.CloudOff,
                            contentDescription = null,
                            tint = if (calendarState.isAuthorized) InviEmerald else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (calendarState.isAuthorized) "Google Calendar Connected" else "Google Calendar Not Connected",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = when {
                                calendarState.isAuthorized ->
                                    calendarState.accountEmail ?: preferences.selectedCalendarName
                                !preferences.connectedAccountEmail.isNullOrBlank() ->
                                    "Tap Connect to refresh access for ${preferences.connectedAccountEmail}"
                                else -> "Connect to sync events and save invitations."
                            },
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    if (calendarState.isAuthorized) {
                        IconButton(onClick = onRefreshCalendar, enabled = !calendarState.isLoadingEvents) {
                            if (calendarState.isLoadingEvents) {
                                CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                            } else {
                                Icon(Icons.Rounded.Refresh, contentDescription = "Refresh calendar", tint = InviLavender)
                            }
                        }
                    } else {
                        Button(
                            onClick = onConnectGoogle,
                            enabled = !calendarState.isAuthorizing,
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = InviViolet)
                        ) {
                            if (calendarState.isAuthorizing) {
                                CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = Color.White)
                            } else {
                                Text("Connect")
                            }
                        }
                    }
                }
                if (!calendarState.authError.isNullOrBlank()) {
                    val clipboard = androidx.compose.ui.platform.LocalClipboardManager.current
                    Spacer(modifier = Modifier.height(10.dp))
                    InfoBanner(
                        title = "Authorization Notice",
                        message = calendarState.authError,
                        icon = Icons.Rounded.ErrorOutline,
                        tint = InviRose,
                        containerColor = InviRoseContainer,
                        action = {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Button(
                                    onClick = onAlternateSignIn,
                                    shape = RoundedCornerShape(10.dp),
                                    colors = ButtonDefaults.buttonColors(containerColor = InviViolet)
                                ) {
                                    Text("Try Alternate Sign-In")
                                }
                                if (calendarState.appSigningSha1.isNotBlank() && calendarState.appSigningSha1 != "Unavailable") {
                                    OutlinedButton(
                                        onClick = {
                                            clipboard.setText(androidx.compose.ui.text.AnnotatedString(calendarState.appSigningSha1))
                                        },
                                        shape = RoundedCornerShape(10.dp)
                                    ) {
                                        Text("Copy SHA-1", color = InviRose)
                                    }
                                }
                            }
                        }
                    )
                }
            }
        }

        // Upcoming Events (real Google Calendar API data only!)
        item {
            SectionHeader(title = "Upcoming Google Calendar Events")
        }

        when {
            !calendarState.isAuthorized -> {
                item {
                    InviCard(modifier = Modifier.fillMaxWidth()) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Rounded.CalendarMonth,
                                contentDescription = null,
                                tint = InviBlue,
                                modifier = Modifier.size(22.dp)
                            )
                            Spacer(modifier = Modifier.width(12.dp))
                            Text(
                                text = "Connect your Google account to view your real upcoming calendar events.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
            calendarState.eventsError != null -> {
                item {
                    InfoBanner(
                        title = "Could not load upcoming events",
                        message = calendarState.eventsError,
                        icon = Icons.Rounded.ErrorOutline,
                        tint = InviRose,
                        containerColor = InviRoseContainer,
                        action = {
                            OutlinedButton(onClick = onRefreshCalendar) {
                                Text("Retry")
                            }
                        }
                    )
                }
            }
            calendarState.isLoadingEvents && calendarState.upcomingEvents.isEmpty() -> {
                item {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 20.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        CircularProgressIndicator(color = InviLavender, modifier = Modifier.size(28.dp))
                    }
                }
            }
            calendarState.upcomingEvents.isEmpty() -> {
                item {
                    InviCard(modifier = Modifier.fillMaxWidth()) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 8.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Event,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(32.dp)
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(
                                text = "No upcoming events found",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "Scan an invitation to add your next event directly to Google Calendar.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
            else -> {
                items(calendarState.upcomingEvents.take(5), key = { it.id }) { event ->
                    UpcomingEventCard(event = event)
                }
            }
        }

        // Recently Scanned Invitations (Room DB)
        item {
            SectionHeader(
                title = "Recently Scanned",
                actionText = if (recentScans.isNotEmpty()) "See all" else null,
                onActionClick = onSeeAllHistory
            )
        }

        if (recentScans.isEmpty()) {
            item {
                InviCard(modifier = Modifier.fillMaxWidth()) {
                    Text(
                        text = "No invitations scanned yet. Share an image from WhatsApp or tap Choose Photo above.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        } else {
            items(recentScans.take(5), key = { it.id }) { scan ->
                RecentScanRow(entity = scan, onClick = { onOpenScan(scan) })
            }
        }

        item { Spacer(modifier = Modifier.height(12.dp)) }
    }
}

@Composable
private fun UpcomingEventCard(event: UpcomingCalendarEvent) {
    InviCard(modifier = Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(MaterialTheme.colorScheme.primaryContainer),
                contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = event.startDate?.dayOfMonth?.toString() ?: "--",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = InviLavender
                    )
                    Text(
                        text = event.startDate?.month?.name?.take(3) ?: "",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                }
            }
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = event.summary,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = if (event.isAllDay) {
                        "${DateTimeFormatters.formatDisplayDate(event.startDate)} • All day"
                    } else {
                        "${DateTimeFormatters.formatDisplayDate(event.startDate)} • ${DateTimeFormatters.formatDisplayTime(event.startTime)}"
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (event.location.isNotBlank()) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            Icons.Rounded.LocationOn,
                            contentDescription = null,
                            tint = InviBlue,
                            modifier = Modifier.size(13.dp)
                        )
                        Spacer(modifier = Modifier.width(3.dp))
                        Text(
                            text = event.location,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
            if (event.reminderMinutes.contains(1440)) {
                StatusPill(
                    label = "1d",
                    containerColor = InviEmeraldContainer,
                    contentColor = InviEmerald,
                    icon = Icons.Rounded.NotificationsActive
                )
            }
        }
    }
}

@Composable
fun RecentScanRow(
    entity: ScannedInvitationEntity,
    onClick: () -> Unit
) {
    InviCard(
        modifier = Modifier.fillMaxWidth(),
        onClick = onClick
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            val imageFile = File(entity.imagePath)
            if (imageFile.exists()) {
                AsyncImage(
                    model = imageFile,
                    contentDescription = entity.eventName,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .size(56.dp)
                        .clip(RoundedCornerShape(14.dp))
                )
            } else {
                Box(
                    modifier = Modifier
                        .size(56.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        Icons.Rounded.Event,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = entity.eventName.ifBlank { "Untitled invitation" },
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(2.dp))
                val parsedDate = DateTimeFormatters.parseIsoDate(entity.eventDateIso)
                Text(
                    text = when {
                        entity.yearNeedsConfirmation -> "Year needed (${entity.missingYearMonthDay.orEmpty()})"
                        parsedDate != null -> DateTimeFormatters.formatDisplayDate(parsedDate)
                        else -> "Date needs review"
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(6.dp))
                SyncStatusBadge(status = entity.syncStatusEnum)
            }
            Icon(
                Icons.Rounded.ChevronRight,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}
