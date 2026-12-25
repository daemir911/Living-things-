package com.invi.app.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.invi.app.core.DateTimeFormatters
import com.invi.app.data.parser.ParsedInvitation
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "invi_preferences")

enum class ThemeMode(val label: String) {
    DARK("Dark (Default)"),
    AMOLED("Obsidian Dark"),
    LIGHT("Light")
}

data class UserPreferences(
    val connectedAccountEmail: String? = null,
    val selectedCalendarId: String = "primary",
    val selectedCalendarName: String = "Primary calendar",
    val defaultReminderMinutes: Int = ParsedInvitation.DEFAULT_REMINDER_MINUTES,
    val defaultDurationMinutes: Int = ParsedInvitation.DEFAULT_DURATION_MINUTES,
    val defaultTimeZoneId: String = DateTimeFormatters.DEFAULT_TIMEZONE_ID,
    val themeMode: ThemeMode = ThemeMode.DARK
)

/**
 * Stores non-secret user preferences only.
 * OAuth tokens and secrets are NEVER persisted here.
 */
class UserPreferencesDataStore(private val context: Context) {

    private object Keys {
        val ACCOUNT_EMAIL = stringPreferencesKey("connected_account_email")
        val CALENDAR_ID = stringPreferencesKey("selected_calendar_id")
        val CALENDAR_NAME = stringPreferencesKey("selected_calendar_name")
        val REMINDER_MINUTES = intPreferencesKey("default_reminder_minutes")
        val DURATION_MINUTES = intPreferencesKey("default_duration_minutes")
        val TIMEZONE_ID = stringPreferencesKey("default_timezone_id")
        val THEME_MODE = stringPreferencesKey("theme_mode")
    }

    val preferences: Flow<UserPreferences> = context.dataStore.data.map { prefs ->
        UserPreferences(
            connectedAccountEmail = prefs[Keys.ACCOUNT_EMAIL],
            selectedCalendarId = prefs[Keys.CALENDAR_ID] ?: "primary",
            selectedCalendarName = prefs[Keys.CALENDAR_NAME] ?: "Primary calendar",
            defaultReminderMinutes = prefs[Keys.REMINDER_MINUTES] ?: ParsedInvitation.DEFAULT_REMINDER_MINUTES,
            defaultDurationMinutes = prefs[Keys.DURATION_MINUTES] ?: ParsedInvitation.DEFAULT_DURATION_MINUTES,
            defaultTimeZoneId = prefs[Keys.TIMEZONE_ID] ?: DateTimeFormatters.DEFAULT_TIMEZONE_ID,
            themeMode = prefs[Keys.THEME_MODE]?.let {
                runCatching { ThemeMode.valueOf(it) }.getOrNull()
            } ?: ThemeMode.DARK
        )
    }

    suspend fun setConnectedAccount(email: String?) {
        context.dataStore.edit { prefs ->
            if (email.isNullOrBlank()) prefs.remove(Keys.ACCOUNT_EMAIL)
            else prefs[Keys.ACCOUNT_EMAIL] = email
        }
    }

    suspend fun setSelectedCalendar(calendarId: String, calendarName: String) {
        context.dataStore.edit { prefs ->
            prefs[Keys.CALENDAR_ID] = calendarId
            prefs[Keys.CALENDAR_NAME] = calendarName
        }
    }

    suspend fun setDefaultReminderMinutes(minutes: Int) {
        context.dataStore.edit { prefs ->
            prefs[Keys.REMINDER_MINUTES] = minutes
        }
    }

    suspend fun setDefaultDurationMinutes(minutes: Int) {
        context.dataStore.edit { prefs ->
            prefs[Keys.DURATION_MINUTES] = minutes
        }
    }

    suspend fun setDefaultTimeZoneId(timeZoneId: String) {
        context.dataStore.edit { prefs ->
            prefs[Keys.TIMEZONE_ID] = timeZoneId
        }
    }

    suspend fun setThemeMode(mode: ThemeMode) {
        context.dataStore.edit { prefs ->
            prefs[Keys.THEME_MODE] = mode.name
        }
    }
}
