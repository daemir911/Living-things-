package com.invi.app.ui.screens

import android.content.Intent
import android.net.Uri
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.invi.app.core.DateTimeFormatters
import com.invi.app.data.local.ScannedInvitationEntity
import com.invi.app.data.local.SyncStatus
import com.invi.app.ui.components.InfoBanner
import com.invi.app.ui.components.InviCard
import com.invi.app.ui.components.StatusPill
import com.invi.app.ui.components.SyncStatusBadge
import com.invi.app.ui.theme.InviBlue
import com.invi.app.ui.theme.InviEmerald
import com.invi.app.ui.theme.InviEmeraldContainer
import com.invi.app.ui.theme.InviLavender
import com.invi.app.ui.theme.InviRose
import com.invi.app.ui.theme.InviViolet
import java.io.File

@Composable
fun EventDetailsScreen(
    entity: ScannedInvitationEntity?,
    hasNextQueuedShare: Boolean,
    onBack: () -> Unit,
    onEditReview: (Long) -> Unit,
    onDelete: (Long) -> Unit,
    onScanNext: () -> Unit,
    onGoHome: () -> Unit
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
    val parsed = entity.toParsedInvitation()

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = { Text("Event Details") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    IconButton(onClick = { onEditReview(entity.id) }) {
                        Icon(Icons.Rounded.Edit, contentDescription = "Edit")
                    }
                    IconButton(onClick = { onDelete(entity.id) }) {
                        Icon(Icons.Rounded.DeleteOutline, contentDescription = "Delete", tint = InviRose)
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background)
            )
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentPadding = PaddingValues(horizontal = 20.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item {
                val imgFile = File(entity.imagePath)
                if (imgFile.exists()) {
                    AsyncImage(
                        model = imgFile,
                        contentDescription = entity.eventName,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(200.dp)
                            .clip(RoundedCornerShape(22.dp))
                    )
                }
            }

            item {
                InviCard(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        SyncStatusBadge(status = entity.syncStatusEnum)
                        if (entity.reminderVerified) {
                            StatusPill(
                                label = "Reminder Verified",
                                containerColor = InviEmeraldContainer,
                                contentColor = InviEmerald,
                                icon = Icons.Rounded.NotificationsActive
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                    Text(
                        text = entity.eventName.ifBlank { "Untitled Event" },
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = parsed.category.displayName,
                        style = MaterialTheme.typography.labelMedium,
                        color = InviLavender
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    Text(
                        text = entity.summary,
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            if (entity.syncStatusEnum == SyncStatus.SYNCED) {
                item {
                    InfoBanner(
                        title = "Saved to Google Calendar",
                        message = buildString {
                            append("Google Calendar Event ID: ${entity.googleEventId ?: "Unknown"}")
                            append("\nReminder configured: ${entity.reminderMinutesBefore / 60} hour(s) before event")
                            if (entity.reminderVerified) append(" (verified via API response).")
                            else append(".")
                            append("\nNote: Notification delivery depends on your Google Calendar and device settings.")
                        },
                        icon = Icons.Rounded.CheckCircle,
                        tint = InviEmerald,
                        containerColor = InviEmeraldContainer
                    )
                }
            }

            item {
                InviCard(modifier = Modifier.fillMaxWidth()) {
                    DetailRow(
                        icon = Icons.Rounded.CalendarMonth,
                        label = "Event Date",
                        value = DateTimeFormatters.formatLongDate(parsed.eventDate)
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    DetailRow(
                        icon = Icons.Rounded.Schedule,
                        label = "Time (${parsed.timeZoneId})",
                        value = if (parsed.isAllDay) {
                            "All-day event"
                        } else {
                            "${DateTimeFormatters.formatDisplayTime(parsed.startTime)} – ${DateTimeFormatters.formatDisplayTime(parsed.effectiveEndTime())}"
                        }
                    )
                    if (parsed.fullLocation.isNotBlank()) {
                        Spacer(modifier = Modifier.height(12.dp))
                        DetailRow(
                            icon = Icons.Rounded.LocationOn,
                            label = "Location",
                            value = parsed.fullLocation
                        )
                    }
                    if (parsed.organizer.isNotBlank()) {
                        Spacer(modifier = Modifier.height(12.dp))
                        DetailRow(
                            icon = Icons.Rounded.Person,
                            label = "Organizer",
                            value = parsed.organizer
                        )
                    }
                    if (parsed.rsvpDeadline != null) {
                        Spacer(modifier = Modifier.height(12.dp))
                        DetailRow(
                            icon = Icons.Rounded.CalendarMonth,
                            label = "RSVP Deadline",
                            value = DateTimeFormatters.formatDisplayDate(parsed.rsvpDeadline)
                        )
                    }
                }
            }

            // Open in Google Calendar button
            if (!entity.googleHtmlLink.isNullOrBlank()) {
                item {
                    Button(
                        onClick = {
                            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(entity.googleHtmlLink))
                            runCatching { context.startActivity(intent) }
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(52.dp),
                        shape = RoundedCornerShape(16.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = InviViolet)
                    ) {
                        Icon(Icons.AutoMirrored.Rounded.OpenInNew, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Open in Google Calendar")
                    }
                }
            }

            if (hasNextQueuedShare) {
                item {
                    Button(
                        onClick = onScanNext,
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = InviBlue)
                    ) {
                        Text("Scan Next Shared Invitation")
                    }
                }
            }

            item {
                OutlinedButton(
                    onClick = onGoHome,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Text("Back to Home")
                }
            }
        }
    }
}

@Composable
private fun DetailRow(
    icon: ImageVector,
    label: String,
    value: String
) {
    Row(verticalAlignment = Alignment.Top) {
        Icon(icon, contentDescription = null, tint = InviLavender, modifier = Modifier.size(20.dp))
        Spacer(modifier = Modifier.width(12.dp))
        Column {
            Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(value, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurface)
        }
    }
}
