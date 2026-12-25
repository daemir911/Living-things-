package com.invi.app.data.repository

import com.invi.app.core.AppLogger
import com.invi.app.core.DateTimeFormatters
import com.invi.app.data.calendar.CalendarInfo
import com.invi.app.data.calendar.CalendarResult
import com.invi.app.data.calendar.GoogleCalendarApiClient
import com.invi.app.data.calendar.UpcomingCalendarEvent
import com.invi.app.data.local.ScannedInvitationDao
import com.invi.app.data.local.ScannedInvitationEntity
import com.invi.app.data.local.SyncStatus
import com.invi.app.data.parser.ParsedInvitation
import com.invi.app.data.parser.SummaryGenerator
import kotlinx.coroutines.flow.Flow

sealed class SaveToCalendarOutcome {
    data class Saved(
        val googleEventId: String,
        val htmlLink: String?,
        val reminderMinutes: Int,
        val reminderVerified: Boolean,
        val entity: ScannedInvitationEntity
    ) : SaveToCalendarOutcome()

    data class DuplicateDetected(
        val existingEventId: String,
        val existingSummary: String,
        val existingHtmlLink: String?
    ) : SaveToCalendarOutcome()

    data class NeedsReauthorization(val message: String) : SaveToCalendarOutcome()
    data class Failed(val message: String) : SaveToCalendarOutcome()
}

/**
 * Coordinates local Room persistence and official Google Calendar API v3 synchronization,
 * enforcing duplicate prevention and 1-day-before (1440-minute) reminder verification.
 */
class InvitationRepository(
    private val dao: ScannedInvitationDao,
    private val calendarApi: GoogleCalendarApiClient
) {
    companion object {
        private const val TAG = "InvitationRepo"
    }

    fun observeAllScans(): Flow<List<ScannedInvitationEntity>> = dao.observeAll()

    fun observeRecentScans(limit: Int = 10): Flow<List<ScannedInvitationEntity>> = dao.observeRecent(limit)

    fun observeScanById(id: Long): Flow<ScannedInvitationEntity?> = dao.observeById(id)

    suspend fun getScanById(id: Long): ScannedInvitationEntity? = dao.getById(id)

    suspend fun deleteScan(id: Long) = dao.deleteById(id)

    suspend fun clearHistory() = dao.clearAll()

    suspend fun updateInvitationDraft(
        existing: ScannedInvitationEntity,
        updated: ParsedInvitation
    ): ScannedInvitationEntity {
        val recomputedSummary = SummaryGenerator.generate(
            eventName = updated.eventName,
            eventDate = updated.eventDate,
            eventEndDate = updated.eventEndDate,
            startTime = updated.startTime,
            endTime = updated.endTime,
            venue = updated.venue,
            address = updated.address,
            organizer = updated.organizer,
            rsvpDeadline = updated.rsvpDeadline,
            registrationDeadline = updated.registrationDeadline,
            dressCode = updated.dressCode,
            missingYearMonthDay = updated.missingYearMonthDay,
            yearNeedsConfirmation = updated.yearNeedsConfirmation
        )
        val finalParsed = updated.copy(
            summary = if (updated.summary.isBlank() || updated.summary == existing.summary) recomputedSummary else updated.summary
        )
        val fingerprint = ScanPipeline.computeEventFingerprint(finalParsed)
        val merged = existing.copy(
            eventFingerprint = fingerprint,
            eventName = finalParsed.eventName,
            category = finalParsed.category.name,
            eventDateIso = DateTimeFormatters.formatIsoDate(finalParsed.eventDate).ifBlank { null },
            eventEndDateIso = DateTimeFormatters.formatIsoDate(finalParsed.eventEndDate).ifBlank { null },
            dayOfWeekLabel = finalParsed.effectiveDayOfWeek,
            startTimeIso = DateTimeFormatters.formatIsoTime(finalParsed.startTime).ifBlank { null },
            endTimeIso = DateTimeFormatters.formatIsoTime(finalParsed.endTime).ifBlank { null },
            isAllDay = finalParsed.isAllDay,
            venue = finalParsed.venue,
            address = finalParsed.address,
            organizer = finalParsed.organizer,
            contactInfo = finalParsed.contactInfo,
            description = finalParsed.description,
            rsvpDeadlineIso = DateTimeFormatters.formatIsoDate(finalParsed.rsvpDeadline).ifBlank { null },
            rsvpDeadlineText = finalParsed.rsvpDeadlineText,
            registrationDeadlineIso = DateTimeFormatters.formatIsoDate(finalParsed.registrationDeadline).ifBlank { null },
            registrationDeadlineText = finalParsed.registrationDeadlineText,
            dressCode = finalParsed.dressCode,
            additionalInstructions = finalParsed.additionalInstructions,
            scheduleDaysJson = ScannedInvitationEntity.encodeSchedule(finalParsed.scheduleDays),
            otherDetails = finalParsed.otherDetails,
            timeZoneId = finalParsed.timeZoneId,
            summary = finalParsed.summary,
            dateConfidence = finalParsed.dateConfidence.name,
            timeConfidence = finalParsed.timeConfidence.name,
            venueConfidence = finalParsed.venueConfidence.name,
            titleConfidence = finalParsed.titleConfidence.name,
            yearNeedsConfirmation = finalParsed.yearNeedsConfirmation,
            missingYearMonthDay = finalParsed.missingYearMonthDay,
            suggestedYear = finalParsed.suggestedYear,
            endTimeWasDefaulted = finalParsed.endTimeWasDefaulted,
            reminderMinutesBefore = finalParsed.reminderMinutesBefore
        )
        dao.update(merged)
        return merged
    }

    /**
     * Saves the reviewed invitation directly into the user's Google Calendar via `events.insert`.
     *
     * Performs BOTH local Room duplicate checking AND live Google Calendar duplicate checking
     * unless [allowDuplicate] is explicitly true.
     * Strictly verifies the saved reminder matches [ParsedInvitation.reminderMinutesBefore].
     */
    suspend fun saveToGoogleCalendar(
        accessToken: String,
        calendarId: String,
        existingEntity: ScannedInvitationEntity,
        editedInvitation: ParsedInvitation,
        defaultDurationMinutes: Int = ParsedInvitation.DEFAULT_DURATION_MINUTES,
        allowDuplicate: Boolean = false
    ): SaveToCalendarOutcome {
        val eventDate = editedInvitation.eventDate
            ?: return SaveToCalendarOutcome.Failed("Please confirm the event date before saving to Google Calendar.")
        if (editedInvitation.yearNeedsConfirmation) {
            return SaveToCalendarOutcome.Failed("Please confirm the event year before saving to Google Calendar.")
        }
        if (editedInvitation.eventName.isBlank()) {
            return SaveToCalendarOutcome.Failed("Please enter an event name before saving.")
        }

        val savedDraft = updateInvitationDraft(existingEntity, editedInvitation)
        val fingerprint = savedDraft.eventFingerprint

        // 1. Check local Room history for already-synced identical event
        if (!allowDuplicate) {
            val localDup = dao.findSyncedByFingerprint(fingerprint)
            if (localDup != null && !localDup.googleEventId.isNullOrBlank()) {
                AppLogger.i(TAG, "Prevented duplicate event using local DB match googleId=${localDup.googleEventId}")
                return SaveToCalendarOutcome.DuplicateDetected(
                    existingEventId = localDup.googleEventId,
                    existingSummary = localDup.eventName,
                    existingHtmlLink = localDup.googleHtmlLink
                )
            }

            // 2. Check live Google Calendar for matching event
            when (
                val dupCheck = calendarApi.findDuplicateEvent(
                    accessToken = accessToken,
                    calendarId = calendarId,
                    summary = editedInvitation.eventName,
                    startDate = eventDate,
                    eventFingerprint = fingerprint,
                    timeZoneId = editedInvitation.timeZoneId
                )
            ) {
                is CalendarResult.Success -> {
                    val remoteMatch = dupCheck.data
                    if (remoteMatch != null && !remoteMatch.id.isNullOrBlank()) {
                        AppLogger.i(TAG, "Prevented duplicate event using remote Google Calendar match id=${remoteMatch.id}")
                        return SaveToCalendarOutcome.DuplicateDetected(
                            existingEventId = remoteMatch.id,
                            existingSummary = remoteMatch.summary ?: editedInvitation.eventName,
                            existingHtmlLink = remoteMatch.htmlLink
                        )
                    }
                }
                is CalendarResult.Unauthorized -> {
                    dao.updateSyncStatus(savedDraft.id, SyncStatus.FAILED.name, dupCheck.message)
                    return SaveToCalendarOutcome.NeedsReauthorization(dupCheck.message)
                }
                is CalendarResult.PermissionDenied -> {
                    dao.updateSyncStatus(savedDraft.id, SyncStatus.FAILED.name, dupCheck.message)
                    return SaveToCalendarOutcome.NeedsReauthorization(dupCheck.message)
                }
                is CalendarResult.NetworkError -> {
                    dao.updateSyncStatus(savedDraft.id, SyncStatus.FAILED.name, dupCheck.message)
                    return SaveToCalendarOutcome.Failed(dupCheck.message)
                }
                is CalendarResult.ApiError -> {
                    // Log warning and fail explicitly instead of silently ignoring calendar API errors
                    dao.updateSyncStatus(savedDraft.id, SyncStatus.FAILED.name, dupCheck.message)
                    return SaveToCalendarOutcome.Failed(dupCheck.message)
                }
                is CalendarResult.DuplicateFound -> Unit
            }
        }

        // 3. Mark syncing and execute official Google Calendar API events.insert
        dao.updateSyncStatus(savedDraft.id, SyncStatus.SYNCING.name, null)

        val reminderMinutes = editedInvitation.reminderMinutesBefore
        val payload = GoogleCalendarApiClient.buildInsertRequest(
            invitation = editedInvitation,
            eventFingerprint = fingerprint,
            defaultDurationMinutes = defaultDurationMinutes,
            reminderMinutes = reminderMinutes
        )

        return when (val insertRes = calendarApi.insertEvent(accessToken, calendarId, payload)) {
            is CalendarResult.Success -> {
                val created = insertRes.data
                val googleId = created.id
                if (googleId.isNullOrBlank()) {
                    val msg = "Google Calendar did not return an event ID. Please check your calendar before retrying."
                    dao.updateSyncStatus(savedDraft.id, SyncStatus.FAILED.name, msg)
                    return SaveToCalendarOutcome.Failed(msg)
                }

                // Strictly verify the created event contains the requested popup reminder
                var reminderVerified = created.hasVerifiedReminder(reminderMinutes)
                if (!reminderVerified) {
                    // Follow up with events.get to confirm server-persisted reminder config
                    val verifiedFetch = calendarApi.getEvent(accessToken, calendarId, googleId)
                    if (verifiedFetch is CalendarResult.Success) {
                        reminderVerified = verifiedFetch.data.hasVerifiedReminder(reminderMinutes)
                    }
                }

                val now = System.currentTimeMillis()
                dao.markSynced(
                    id = savedDraft.id,
                    googleEventId = googleId,
                    googleCalendarId = calendarId,
                    htmlLink = created.htmlLink,
                    syncStatus = SyncStatus.SYNCED.name,
                    reminderVerified = reminderVerified,
                    syncedAtEpochMs = now
                )

                val syncedEntity = savedDraft.copy(
                    googleEventId = googleId,
                    googleCalendarId = calendarId,
                    googleHtmlLink = created.htmlLink,
                    syncStatus = SyncStatus.SYNCED.name,
                    syncError = null,
                    reminderVerified = reminderVerified,
                    syncedAtEpochMs = now
                )

                AppLogger.i(TAG, "Created Google Calendar event id=$googleId reminderVerified=$reminderVerified")
                SaveToCalendarOutcome.Saved(
                    googleEventId = googleId,
                    htmlLink = created.htmlLink,
                    reminderMinutes = reminderMinutes,
                    reminderVerified = reminderVerified,
                    entity = syncedEntity
                )
            }
            is CalendarResult.Unauthorized -> {
                dao.updateSyncStatus(savedDraft.id, SyncStatus.FAILED.name, insertRes.message)
                SaveToCalendarOutcome.NeedsReauthorization(insertRes.message)
            }
            is CalendarResult.PermissionDenied -> {
                dao.updateSyncStatus(savedDraft.id, SyncStatus.FAILED.name, insertRes.message)
                SaveToCalendarOutcome.NeedsReauthorization(insertRes.message)
            }
            is CalendarResult.NetworkError -> {
                dao.updateSyncStatus(savedDraft.id, SyncStatus.FAILED.name, insertRes.message)
                SaveToCalendarOutcome.Failed(insertRes.message)
            }
            is CalendarResult.ApiError -> {
                dao.updateSyncStatus(savedDraft.id, SyncStatus.FAILED.name, insertRes.message)
                SaveToCalendarOutcome.Failed(insertRes.message)
            }
            is CalendarResult.DuplicateFound -> SaveToCalendarOutcome.DuplicateDetected(
                existingEventId = insertRes.existingEventId,
                existingSummary = insertRes.existingSummary,
                existingHtmlLink = insertRes.existingHtmlLink
            )
        }
    }

    suspend fun fetchUpcomingEvents(
        accessToken: String,
        calendarId: String,
        timeZoneId: String
    ): CalendarResult<List<UpcomingCalendarEvent>> =
        calendarApi.listUpcomingEvents(
            accessToken = accessToken,
            calendarId = calendarId,
            timeZoneId = timeZoneId
        )

    suspend fun fetchCalendars(accessToken: String): CalendarResult<List<CalendarInfo>> =
        calendarApi.listCalendars(accessToken)
}
