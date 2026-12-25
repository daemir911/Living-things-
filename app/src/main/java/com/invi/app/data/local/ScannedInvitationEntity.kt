package com.invi.app.data.local

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import com.invi.app.core.DateTimeFormatters
import com.invi.app.data.parser.ConfidenceLevel
import com.invi.app.data.parser.EventCategory
import com.invi.app.data.parser.ParsedInvitation
import com.invi.app.data.parser.ScheduleDay
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

enum class SyncStatus {
    NOT_SYNCED,
    SYNCING,
    SYNCED,
    FAILED
}

@Serializable
data class ScheduleDayDto(
    val dayLabel: String,
    val dateIso: String? = null,
    val description: String
)

@Entity(
    tableName = "scanned_invitations",
    indices = [
        Index(value = ["imageHash"]),
        Index(value = ["eventFingerprint"]),
        Index(value = ["googleEventId"])
    ]
)
data class ScannedInvitationEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val imagePath: String,
    val imageHash: String,
    val eventFingerprint: String,
    val eventName: String,
    val category: String,
    val eventDateIso: String?,
    val eventEndDateIso: String?,
    val dayOfWeekLabel: String?,
    val startTimeIso: String?,
    val endTimeIso: String?,
    val isAllDay: Boolean,
    val venue: String,
    val address: String,
    val organizer: String,
    val contactInfo: String,
    val description: String,
    val rsvpDeadlineIso: String?,
    val rsvpDeadlineText: String,
    val registrationDeadlineIso: String?,
    val registrationDeadlineText: String,
    val dressCode: String,
    val additionalInstructions: String,
    val scheduleDaysJson: String,
    val otherDetails: String,
    val timeZoneId: String,
    val summary: String,
    val rawOcrText: String,
    val dateConfidence: String,
    val timeConfidence: String,
    val venueConfidence: String,
    val titleConfidence: String,
    val yearNeedsConfirmation: Boolean,
    val missingYearMonthDay: String?,
    val suggestedYear: Int?,
    val endTimeWasDefaulted: Boolean,
    val reminderMinutesBefore: Int,
    val googleEventId: String?,
    val googleCalendarId: String?,
    val googleHtmlLink: String?,
    val syncStatus: String,
    val syncError: String?,
    val reminderVerified: Boolean,
    val scannedAtEpochMs: Long,
    val syncedAtEpochMs: Long?
) {
    fun toParsedInvitation(): ParsedInvitation {
        val scheduleDtos = runCatching {
            Json.decodeFromString<List<ScheduleDayDto>>(scheduleDaysJson)
        }.getOrDefault(emptyList())

        val categoryEnum = runCatching { EventCategory.valueOf(category) }.getOrDefault(EventCategory.GENERAL)
        val dateConf = runCatching { ConfidenceLevel.valueOf(dateConfidence) }.getOrDefault(ConfidenceLevel.MISSING)
        val timeConf = runCatching { ConfidenceLevel.valueOf(timeConfidence) }.getOrDefault(ConfidenceLevel.MISSING)
        val venueConf = runCatching { ConfidenceLevel.valueOf(venueConfidence) }.getOrDefault(ConfidenceLevel.MISSING)
        val titleConf = runCatching { ConfidenceLevel.valueOf(titleConfidence) }.getOrDefault(ConfidenceLevel.MISSING)

        return ParsedInvitation(
            eventName = eventName,
            category = categoryEnum,
            eventDate = DateTimeFormatters.parseIsoDate(eventDateIso),
            eventEndDate = DateTimeFormatters.parseIsoDate(eventEndDateIso),
            dayOfWeekLabel = dayOfWeekLabel,
            startTime = DateTimeFormatters.parseIsoTime(startTimeIso),
            endTime = DateTimeFormatters.parseIsoTime(endTimeIso),
            isAllDay = isAllDay,
            venue = venue,
            address = address,
            organizer = organizer,
            contactInfo = contactInfo,
            description = description,
            rsvpDeadline = DateTimeFormatters.parseIsoDate(rsvpDeadlineIso),
            rsvpDeadlineText = rsvpDeadlineText,
            registrationDeadline = DateTimeFormatters.parseIsoDate(registrationDeadlineIso),
            registrationDeadlineText = registrationDeadlineText,
            dressCode = dressCode,
            additionalInstructions = additionalInstructions,
            scheduleDays = scheduleDtos.map {
                ScheduleDay(it.dayLabel, DateTimeFormatters.parseIsoDate(it.dateIso), it.description)
            },
            otherDetails = otherDetails,
            timeZoneId = timeZoneId.ifBlank { DateTimeFormatters.DEFAULT_TIMEZONE_ID },
            summary = summary,
            rawOcrText = rawOcrText,
            dateConfidence = dateConf,
            timeConfidence = timeConf,
            venueConfidence = venueConf,
            titleConfidence = titleConf,
            yearNeedsConfirmation = yearNeedsConfirmation,
            missingYearMonthDay = missingYearMonthDay,
            suggestedYear = suggestedYear,
            endTimeWasDefaulted = endTimeWasDefaulted,
            reminderMinutesBefore = reminderMinutesBefore
        )
    }

    val syncStatusEnum: SyncStatus
        get() = runCatching { SyncStatus.valueOf(syncStatus) }.getOrDefault(SyncStatus.NOT_SYNCED)

    companion object {
        fun encodeSchedule(days: List<ScheduleDay>): String {
            val dtos = days.map {
                ScheduleDayDto(
                    dayLabel = it.dayLabel,
                    dateIso = DateTimeFormatters.formatIsoDate(it.date).ifBlank { null },
                    description = it.description
                )
            }
            return Json.encodeToString(dtos)
        }

        fun fromParsed(
            parsed: ParsedInvitation,
            imagePath: String,
            imageHash: String,
            eventFingerprint: String,
            existingId: Long = 0,
            scannedAtEpochMs: Long = System.currentTimeMillis()
        ): ScannedInvitationEntity = ScannedInvitationEntity(
            id = existingId,
            imagePath = imagePath,
            imageHash = imageHash,
            eventFingerprint = eventFingerprint,
            eventName = parsed.eventName,
            category = parsed.category.name,
            eventDateIso = DateTimeFormatters.formatIsoDate(parsed.eventDate).ifBlank { null },
            eventEndDateIso = DateTimeFormatters.formatIsoDate(parsed.eventEndDate).ifBlank { null },
            dayOfWeekLabel = parsed.dayOfWeekLabel,
            startTimeIso = DateTimeFormatters.formatIsoTime(parsed.startTime).ifBlank { null },
            endTimeIso = DateTimeFormatters.formatIsoTime(parsed.endTime).ifBlank { null },
            isAllDay = parsed.isAllDay,
            venue = parsed.venue,
            address = parsed.address,
            organizer = parsed.organizer,
            contactInfo = parsed.contactInfo,
            description = parsed.description,
            rsvpDeadlineIso = DateTimeFormatters.formatIsoDate(parsed.rsvpDeadline).ifBlank { null },
            rsvpDeadlineText = parsed.rsvpDeadlineText,
            registrationDeadlineIso = DateTimeFormatters.formatIsoDate(parsed.registrationDeadline).ifBlank { null },
            registrationDeadlineText = parsed.registrationDeadlineText,
            dressCode = parsed.dressCode,
            additionalInstructions = parsed.additionalInstructions,
            scheduleDaysJson = encodeSchedule(parsed.scheduleDays),
            otherDetails = parsed.otherDetails,
            timeZoneId = parsed.timeZoneId,
            summary = parsed.summary,
            rawOcrText = parsed.rawOcrText,
            dateConfidence = parsed.dateConfidence.name,
            timeConfidence = parsed.timeConfidence.name,
            venueConfidence = parsed.venueConfidence.name,
            titleConfidence = parsed.titleConfidence.name,
            yearNeedsConfirmation = parsed.yearNeedsConfirmation,
            missingYearMonthDay = parsed.missingYearMonthDay,
            suggestedYear = parsed.suggestedYear,
            endTimeWasDefaulted = parsed.endTimeWasDefaulted,
            reminderMinutesBefore = parsed.reminderMinutesBefore,
            googleEventId = null,
            googleCalendarId = null,
            googleHtmlLink = null,
            syncStatus = SyncStatus.NOT_SYNCED.name,
            syncError = null,
            reminderVerified = false,
            scannedAtEpochMs = scannedAtEpochMs,
            syncedAtEpochMs = null
        )
    }
}
