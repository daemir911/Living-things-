package com.invi.app.data.parser

import com.invi.app.core.DateTimeFormatters
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.TextStyle
import java.util.Locale

enum class EventCategory(val displayName: String) {
    CONFERENCE_TECH("Tech & Conference"),
    WEDDING("Wedding & Engagement"),
    BIRTHDAY_PARTY("Birthday & Party"),
    CULTURAL_FESTIVAL("Cultural & Festival"),
    WORKSHOP_SEMINAR("Workshop & Seminar"),
    ACADEMIC("Academic & Campus"),
    CORPORATE("Corporate & Networking"),
    RELIGIOUS("Religious & Ceremony"),
    SPORTS("Sports & Fitness"),
    CONCERT_MUSIC("Music & Entertainment"),
    GENERAL("Event")
}

enum class ConfidenceLevel {
    HIGH,
    MEDIUM,
    LOW,
    MISSING
}

enum class DateRole {
    EVENT_DATE,
    EVENT_END_DATE,
    RSVP_DEADLINE,
    REGISTRATION_DEADLINE,
    SCHEDULE_DAY,
    UNRELATED_REFERENCE,
    AMBIGUOUS
}

data class ClassifiedDateCandidate(
    val rawText: String,
    val date: LocalDate?,
    val dayOfMonth: Int,
    val monthValue: Int,
    val year: Int?,
    val role: DateRole,
    val score: Int,
    val contextSnippet: String,
    val endDayOfMonth: Int? = null
)

data class ScheduleDay(
    val dayLabel: String,
    val date: LocalDate? = null,
    val description: String
)

data class ParsedInvitation(
    val eventName: String,
    val category: EventCategory,
    val eventDate: LocalDate?,
    val eventEndDate: LocalDate?,
    val dayOfWeekLabel: String?,
    val startTime: LocalTime?,
    val endTime: LocalTime?,
    val isAllDay: Boolean = false,
    val venue: String,
    val address: String,
    val organizer: String,
    val contactInfo: String,
    val description: String,
    val rsvpDeadline: LocalDate?,
    val rsvpDeadlineText: String,
    val registrationDeadline: LocalDate?,
    val registrationDeadlineText: String,
    val dressCode: String,
    val additionalInstructions: String,
    val scheduleDays: List<ScheduleDay>,
    val otherDetails: String,
    val timeZoneId: String = DateTimeFormatters.DEFAULT_TIMEZONE_ID,
    val summary: String,
    val rawOcrText: String,
    val dateConfidence: ConfidenceLevel,
    val timeConfidence: ConfidenceLevel,
    val venueConfidence: ConfidenceLevel,
    val titleConfidence: ConfidenceLevel,
    val yearNeedsConfirmation: Boolean = false,
    val missingYearMonthDay: String? = null,
    val suggestedYear: Int? = null,
    val alternativeDates: List<ClassifiedDateCandidate> = emptyList(),
    val dateCandidates: List<ClassifiedDateCandidate> = emptyList(),
    val warnings: List<String> = emptyList(),
    val endTimeWasDefaulted: Boolean = false,
    val reminderMinutesBefore: Int = DEFAULT_REMINDER_MINUTES
) {
    companion object {
        const val DEFAULT_REMINDER_MINUTES = 1440 // Exactly 1 day before event
        const val DEFAULT_DURATION_MINUTES = 120

        /**
         * Parses a missing-year label such as "16 January" or "22–23 October" with a confirmed [year]
         * into (startDate, optionalEndDate).
         */
        fun resolveMissingYearLabel(label: String, year: Int): Pair<LocalDate?, LocalDate?> {
            val cleaned = label.trim()
            val rangeMatch = Regex("^(\\d{1,2})\\s*[–—\\-to]+\\s*(\\d{1,2})\\s+([A-Za-z]+)$", RegexOption.IGNORE_CASE)
                .find(cleaned)
            if (rangeMatch != null) {
                val d1 = rangeMatch.groupValues[1].toIntOrNull() ?: return null to null
                val d2 = rangeMatch.groupValues[2].toIntOrNull() ?: return null to null
                val month = parseMonthName(rangeMatch.groupValues[3]) ?: return null to null
                val start = runCatching { LocalDate.of(year, month, d1) }.getOrNull()
                val end = runCatching { LocalDate.of(year, month, d2) }.getOrNull()
                    ?.takeIf { start != null && it.isAfter(start) }
                return start to end
            }

            val singleMatch = Regex("^(\\d{1,2})\\s+([A-Za-z]+)$", RegexOption.IGNORE_CASE).find(cleaned)
            if (singleMatch != null) {
                val d = singleMatch.groupValues[1].toIntOrNull() ?: return null to null
                val month = parseMonthName(singleMatch.groupValues[2]) ?: return null to null
                return runCatching { LocalDate.of(year, month, d) }.getOrNull() to null
            }
            return null to null
        }

        private fun parseMonthName(name: String): java.time.Month? =
            java.time.Month.entries.firstOrNull {
                it.getDisplayName(TextStyle.FULL, Locale.ENGLISH).equals(name, ignoreCase = true) ||
                    it.getDisplayName(TextStyle.SHORT, Locale.ENGLISH).equals(name, ignoreCase = true)
            }
    }

    val effectiveDayOfWeek: String?
        get() = eventDate?.dayOfWeek?.getDisplayName(TextStyle.FULL, Locale.ENGLISH) ?: dayOfWeekLabel

    val fullLocation: String
        get() = listOf(venue.trim(), address.trim())
            .filter { it.isNotEmpty() }
            .distinctBy { it.lowercase(Locale.ENGLISH) }
            .let { parts ->
                if (parts.size == 2 && parts[1].contains(parts[0], ignoreCase = true)) {
                    parts[1]
                } else {
                    parts.joinToString(", ")
                }
            }

    val hasUncertainFields: Boolean
        get() = yearNeedsConfirmation ||
            dateConfidence == ConfidenceLevel.LOW ||
            dateConfidence == ConfidenceLevel.MISSING ||
            titleConfidence == ConfidenceLevel.LOW ||
            titleConfidence == ConfidenceLevel.MISSING ||
            warnings.isNotEmpty()

    fun effectiveEndDate(defaultDurationMinutes: Int = DEFAULT_DURATION_MINUTES): LocalDate? {
        val start = eventDate ?: return null
        if (eventEndDate != null && !eventEndDate.isBefore(start)) return eventEndDate
        if (startTime != null && endTime != null) {
            return if (endTime.isBefore(startTime)) start.plusDays(1) else start
        }
        if (startTime != null) {
            val endDateTime = start.atTime(startTime).plusMinutes(defaultDurationMinutes.toLong())
            return endDateTime.toLocalDate()
        }
        return start
    }

    fun effectiveEndTime(defaultDurationMinutes: Int = DEFAULT_DURATION_MINUTES): LocalTime? {
        if (endTime != null) return endTime
        return startTime?.plusMinutes(defaultDurationMinutes.toLong())
    }
}

enum class ReminderOption(val minutesBefore: Int, val label: String) {
    ONE_DAY(1440, "1 day before (default)"),
    TWO_DAYS(2880, "2 days before"),
    TWELVE_HOURS(720, "12 hours before"),
    THREE_HOURS(180, "3 hours before"),
    ONE_HOUR(60, "1 hour before"),
    THIRTY_MINUTES(30, "30 minutes before");

    companion object {
        fun fromMinutes(minutes: Int): ReminderOption =
            entries.find { it.minutesBefore == minutes } ?: ONE_DAY
    }
}
