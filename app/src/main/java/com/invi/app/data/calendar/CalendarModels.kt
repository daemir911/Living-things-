package com.invi.app.data.calendar

import kotlinx.serialization.Serializable
import java.time.LocalDate
import java.time.LocalTime

@Serializable
data class GoogleEventDateTime(
    val dateTime: String? = null,
    val date: String? = null,
    val timeZone: String? = null
)

@Serializable
data class GoogleEventReminderOverride(
    val method: String = "popup",
    val minutes: Int
)

@Serializable
data class GoogleEventReminders(
    val useDefault: Boolean = false,
    val overrides: List<GoogleEventReminderOverride> = emptyList()
)

@Serializable
data class GoogleEventExtendedProperties(
    val private: Map<String, String> = emptyMap()
)

/**
 * Payload sent to Google Calendar API v3 events.insert endpoint.
 * Reminders explicitly set useDefault = false with a popup override (1440 min = 1 day before).
 */
@Serializable
data class GoogleCalendarEventInsertRequest(
    val summary: String,
    val description: String? = null,
    val location: String? = null,
    val start: GoogleEventDateTime,
    val end: GoogleEventDateTime,
    val reminders: GoogleEventReminders,
    val extendedProperties: GoogleEventExtendedProperties? = null
)

@Serializable
data class GoogleCalendarEventResponse(
    val id: String? = null,
    val status: String? = null,
    val htmlLink: String? = null,
    val summary: String? = null,
    val description: String? = null,
    val location: String? = null,
    val start: GoogleEventDateTime? = null,
    val end: GoogleEventDateTime? = null,
    val reminders: GoogleEventReminders? = null,
    val extendedProperties: GoogleEventExtendedProperties? = null
) {
    /**
     * Strictly verifies that Google Calendar stored the exact requested popup reminder override
     * with useDefault = false.
     */
    fun hasVerifiedReminder(expectedMinutes: Int): Boolean {
        val rem = reminders ?: return false
        if (rem.useDefault) return false
        return rem.overrides.any {
            it.method.equals("popup", ignoreCase = true) && it.minutes == expectedMinutes
        }
    }
}

@Serializable
data class GoogleEventsListResponse(
    val items: List<GoogleCalendarEventResponse> = emptyList(),
    val timeZone: String? = null
)

@Serializable
data class GoogleCalendarListEntry(
    val id: String,
    val summary: String? = null,
    val primary: Boolean = false,
    val accessRole: String? = null,
    val timeZone: String? = null
)

@Serializable
data class GoogleCalendarListResponse(
    val items: List<GoogleCalendarListEntry> = emptyList()
)

data class CalendarInfo(
    val id: String,
    val name: String,
    val isPrimary: Boolean,
    val timeZone: String?,
    val canWrite: Boolean
)

data class UpcomingCalendarEvent(
    val id: String,
    val summary: String,
    val location: String,
    val description: String,
    val startDate: LocalDate?,
    val startTime: LocalTime?,
    val endDate: LocalDate?,
    val endTime: LocalTime?,
    val isAllDay: Boolean,
    val htmlLink: String?,
    val reminderMinutes: List<Int>,
    val timeZoneId: String
)

sealed class CalendarResult<out T> {
    data class Success<T>(val data: T) : CalendarResult<T>()
    data class DuplicateFound(
        val existingEventId: String,
        val existingSummary: String,
        val existingHtmlLink: String?
    ) : CalendarResult<Nothing>()
    data class Unauthorized(val message: String) : CalendarResult<Nothing>()
    data class PermissionDenied(val message: String) : CalendarResult<Nothing>()
    data class NetworkError(val message: String) : CalendarResult<Nothing>()
    data class ApiError(val statusCode: Int, val message: String) : CalendarResult<Nothing>()
}
