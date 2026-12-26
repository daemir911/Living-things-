package com.invi.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccountCircle
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.PrivacyTip
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.invi.app.BuildConfig
import com.invi.app.data.calendar.CalendarInfo
import com.invi.app.data.local.ThemeMode
import com.invi.app.data.local.UserPreferences
import com.invi.app.data.parser.ReminderOption
import com.invi.app.ui.CalendarUiState
import com.invi.app.ui.components.InviCard
import com.invi.app.ui.theme.InviEmerald
import com.invi.app.ui.theme.InviLavender
import com.invi.app.ui.theme.InviRose
import com.invi.app.ui.theme.InviViolet

@Composable
fun SettingsScreen(
    preferences: UserPreferences,
    calendarState: CalendarUiState,
    onConnectGoogle: () -> Unit,
    onAlternateSignIn: () -> Unit,
    onDisconnectGoogle: () -> Unit,
    onRefreshCalendars: () -> Unit,
    onSelectCalendar: (CalendarInfo) -> Unit,
    onReminderChange: (Int) -> Unit,
    onDurationChange: (Int) -> Unit,
    onTimeZoneChange: (String) -> Unit,
    onThemeChange: (ThemeMode) -> Unit
) {
    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item {
            Text(
                text = "Settings",
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onBackground
            )
        }

        // Google Account
        item {
            InviCard(modifier = Modifier.fillMaxWidth()) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.AccountCircle, contentDescription = null, tint = InviLavender, modifier = Modifier.size(26.dp))
                    Spacer(modifier = Modifier.width(10.dp))
                    Text("Google Account", style = MaterialTheme.typography.titleMedium)
                }
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = when {
                        calendarState.isAuthorized ->
                            "Connected: ${calendarState.accountEmail ?: preferences.connectedAccountEmail ?: "Authorized account"}"
                        !preferences.connectedAccountEmail.isNullOrBlank() ->
                            "Reconnect required for ${preferences.connectedAccountEmail}"
                        else -> "No Google account connected."
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                val clipboard = androidx.compose.ui.platform.LocalClipboardManager.current
                Spacer(modifier = Modifier.height(12.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    if (calendarState.isAuthorized) {
                        OutlinedButton(
                            onClick = onDisconnectGoogle,
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Text("Disconnect", color = InviRose)
                        }
                    } else {
                        Button(
                            onClick = onConnectGoogle,
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = InviViolet)
                        ) {
                            Text("Connect Google")
                        }
                    }
                    if (calendarState.appSigningSha1.isNotBlank() && calendarState.appSigningSha1 != "Unavailable") {
                        OutlinedButton(
                            onClick = {
                                clipboard.setText(androidx.compose.ui.text.AnnotatedString(calendarState.appSigningSha1))
                            },
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Text("Copy SHA-1", color = InviLavender)
                        }
                    }
                }
                if (!calendarState.isAuthorized) {
                    Spacer(modifier = Modifier.height(8.dp))
                    OutlinedButton(
                        onClick = onAlternateSignIn,
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Text("Alternate Sign-In (Pick Any Google Account)", color = InviLavender)
                    }
                }
                if (calendarState.appSigningSha1.isNotBlank()) {
                    Spacer(modifier = Modifier.height(10.dp))
                    Text(
                        text = "OAuth setup • Package: ${BuildConfig.APPLICATION_ID}\nSHA-1: ${calendarState.appSigningSha1}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        // Calendar Selection
        item {
            InviCard(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.CalendarMonth, contentDescription = null, tint = InviLavender)
                        Spacer(modifier = Modifier.width(10.dp))
                        Text("Target Calendar", style = MaterialTheme.typography.titleMedium)
                    }
                    if (calendarState.isAuthorized) {
                        IconButton(onClick = onRefreshCalendars) {
                            Icon(Icons.Rounded.Refresh, contentDescription = "Refresh calendars", tint = InviLavender)
                        }
                    }
                }
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "Current: ${preferences.selectedCalendarName} (${preferences.selectedCalendarId})",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (calendarState.calendars.isNotEmpty()) {
                    Spacer(modifier = Modifier.height(8.dp))
                    calendarState.calendars.forEach { cal ->
                        val selected = cal.id == preferences.selectedCalendarId
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onSelectCalendar(cal) }
                                .padding(vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = if (cal.isPrimary) "${cal.name} (Primary)" else cal.name,
                                    style = MaterialTheme.typography.bodyLarge,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = cal.timeZone ?: "Default timezone",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            if (selected) {
                                Icon(Icons.Rounded.Check, contentDescription = "Selected", tint = InviEmerald)
                            }
                        }
                    }
                }
            }
        }

        // Default Reminder
        item {
            InviCard(modifier = Modifier.fillMaxWidth()) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.NotificationsActive, contentDescription = null, tint = InviLavender)
                    Spacer(modifier = Modifier.width(10.dp))
                    Text("Default Google Calendar Reminder", style = MaterialTheme.typography.titleMedium)
                }
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "Every event created by INVI sets useDefault = false and configures a popup reminder inside Google Calendar. Default is 1 day before (1440 min).",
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
                            selected = preferences.defaultReminderMinutes == option.minutesBefore,
                            onClick = { onReminderChange(option.minutesBefore) },
                            label = { Text(option.label) }
                        )
                    }
                }
            }
        }

        // Default Event Duration & Time Zone
        item {
            InviCard(modifier = Modifier.fillMaxWidth()) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.Schedule, contentDescription = null, tint = InviLavender)
                    Spacer(modifier = Modifier.width(10.dp))
                    Text("Default Duration & Time Zone", style = MaterialTheme.typography.titleMedium)
                }
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = "Used only when an invitation does not specify an end time.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(60, 90, 120, 180).forEach { mins ->
                        FilterChip(
                            selected = preferences.defaultDurationMinutes == mins,
                            onClick = { onDurationChange(mins) },
                            label = { Text("${mins / 60.0}".removeSuffix(".0") + " hr") }
                        )
                    }
                }
                Spacer(modifier = Modifier.height(10.dp))
                OutlinedTextField(
                    value = preferences.defaultTimeZoneId,
                    onValueChange = onTimeZoneChange,
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("Default Time Zone") },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp)
                )
            }
        }

        // Theme Settings
        item {
            InviCard(modifier = Modifier.fillMaxWidth()) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.Palette, contentDescription = null, tint = InviLavender)
                    Spacer(modifier = Modifier.width(10.dp))
                    Text("Appearance", style = MaterialTheme.typography.titleMedium)
                }
                Spacer(modifier = Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ThemeMode.entries.forEach { mode ->
                        FilterChip(
                            selected = preferences.themeMode == mode,
                            onClick = { onThemeChange(mode) },
                            label = { Text(mode.label) }
                        )
                    }
                }
            }
        }

        // Privacy Information
        item {
            InviCard(modifier = Modifier.fillMaxWidth()) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.PrivacyTip, contentDescription = null, tint = InviLavender)
                    Spacer(modifier = Modifier.width(10.dp))
                    Text("Privacy & Reminders Notice", style = MaterialTheme.typography.titleMedium)
                }
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = "All invitation image loading, ML Kit OCR, and event extraction run strictly on-device. " +
                        "INVI never collects your Google password and does not persist OAuth tokens to disk. " +
                        "Notification delivery for saved events is controlled by Google Calendar notification settings and your Android device settings.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        // App Information
        item {
            InviCard(modifier = Modifier.fillMaxWidth()) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.Info, contentDescription = null, tint = InviLavender)
                    Spacer(modifier = Modifier.width(10.dp))
                    Text("About INVI", style = MaterialTheme.typography.titleMedium)
                }
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = "INVI v${BuildConfig.VERSION_NAME}\nYour invitations, remembered.\nPackage: ${BuildConfig.APPLICATION_ID}",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        item { Spacer(modifier = Modifier.height(20.dp)) }
    }
}
