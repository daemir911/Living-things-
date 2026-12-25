package com.invi.app.data.calendar

import com.invi.app.core.AppLogger
import com.invi.app.core.DateTimeFormatters
import com.invi.app.data.parser.ParsedInvitation
import com.invi.app.data.parser.SummaryGenerator
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.IOException
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.concurrent.TimeUnit

/**
 * Direct REST client for the official Google Calendar API v3.
 *
 * Uses OkHttp + kotlinx.serialization for minimal APK footprint, full transparency,
 * exact reminder serialization, and straightforward verification via MockWebServer tests.
 *
 * Official docs: https://developers.google.com/calendar/api/v3/reference
 */
class GoogleCalendarApiClient(
    private val baseUrl: String = DEFAULT_BASE_URL,
    private val client: OkHttpClient = defaultOkHttpClient(),
    private val json: Json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
        explicitNulls = false
    }
) {
    companion object {
        private const val TAG = "CalendarAPI"
        const val DEFAULT_BASE_URL = "https://www.googleapis.com/calendar/v3"
        const val DEFAULT_REMINDER_MINUTES = ParsedInvitation.DEFAULT_REMINDER_MINUTES // 1440 (1 day)
        private val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()

        fun defaultOkHttpClient(): OkHttpClient = OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(25, TimeUnit.SECONDS)
            .writeTimeout(25, TimeUnit.SECONDS)
            .build()

        /**
         * Builds the exact Google Calendar API v3 events.insert request body from a [ParsedInvitation].
         *
         * Reminder rules:
         * - ALWAYS sets useDefault = false
         * - ALWAYS adds a popup override at [reminderMinutes] (default 1440 = 1 day before event)
         * - Never relies on local notifications as a substitute
         */
        fun buildInsertRequest(
            invitation: ParsedInvitation,
            eventFingerprint: String,
            defaultDurationMinutes: Int = ParsedInvitation.DEFAULT_DURATION_MINUTES,
            reminderMinutes: Int = invitation.reminderMinutesBefore
        ): GoogleCalendarEventInsertRequest {
            val startDate = requireNotNull(invitation.eventDate) {
                "Event date is required before creating a Google Calendar event."
            }
            val tz = invitation.timeZoneId.ifBlank { DateTimeFormatters.DEFAULT_TIMEZONE_ID }

            val (startDto, endDto) = if (invitation.isAllDay || invitation.startTime == null) {
                // Google Calendar all-day end date is EXCLUSIVE (+1 day)
                val inclusiveEnd = invitation.eventEndDate?.takeIf { !it.isBefore(startDate) } ?: startDate
                val exclusiveEnd = inclusiveEnd.plusDays(1)
                GoogleEventDateTime(date = DateTimeFormatters.formatIsoDate(startDate)) to
                    GoogleEventDateTime(date = DateTimeFormatters.formatIsoDate(exclusiveEnd))
            } else {
                val startTime = invitation.startTime
                val endDate = invitation.effectiveEndDate(defaultDurationMinutes) ?: startDate
                val endTime = invitation.effectiveEndTime(defaultDurationMinutes) ?: startTime.plusHours(2)
                GoogleEventDateTime(
                    dateTime = DateTimeFormatters.toRfc3339(startDate, startTime, tz),
                    timeZone = tz
                ) to GoogleEventDateTime(
                    dateTime = DateTimeFormatters.toRfc3339(endDate, endTime, tz),
                    timeZone = tz
                )
            }

            val reminders = GoogleEventReminders(
                useDefault = false,
                overrides = listOf(
                    GoogleEventReminderOverride(
                        method = "popup",
                        minutes = reminderMinutes
                    )
                )
            )

            return GoogleCalendarEventInsertRequest(
                summary = invitation.eventName.trim().ifBlank { "Invitation Event" },
                description = SummaryGenerator.buildCalendarDescription(invitation),
                location = invitation.fullLocation.ifBlank { null },
                start = startDto,
                end = endDto,
                reminders = reminders,
                extendedProperties = GoogleEventExtendedProperties(
                    private = mapOf(
                        "inviFingerprint" to eventFingerprint,
                        "inviSource" to "INVI_ANDROID"
                    )
                )
            )
        }
    }

    /**
     * Inserts a new event using Google Calendar API v3 `events.insert`.
     * Endpoint: POST /calendar/v3/calendars/{calendarId}/events
     */
    suspend fun insertEvent(
        accessToken: String,
        calendarId: String = "primary",
        requestPayload: GoogleCalendarEventInsertRequest
    ): CalendarResult<GoogleCalendarEventResponse> = withContext(Dispatchers.IO) {
        val url = "${baseUrl.trimEnd('/')}/calendars/${encodePathSegment(calendarId)}/events"
        val bodyStr = json.encodeToString(requestPayload)

        val request = Request.Builder()
            .url(url)
            .header("Authorization", "Bearer $accessToken")
            .header("Accept", "application/json")
            .post(bodyStr.toRequestBody(JSON_MEDIA_TYPE))
            .build()

        executeForJson<GoogleCalendarEventResponse>(request, "events.insert")
    }

    /**
     * Checks Google Calendar for an existing event matching the INVI fingerprint or same title + start date
     * to prevent accidental duplicates even across reinstalls or multiple shares.
     */
    suspend fun findDuplicateEvent(
        accessToken: String,
        calendarId: String = "primary",
        summary: String,
        startDate: LocalDate,
        eventFingerprint: String,
        timeZoneId: String = DateTimeFormatters.DEFAULT_TIMEZONE_ID
    ): CalendarResult<GoogleCalendarEventResponse?> = withContext(Dispatchers.IO) {
        val dayStart = DateTimeFormatters.toRfc3339(startDate.minusDays(1), LocalTime.MIDNIGHT, timeZoneId)
        val dayEnd = DateTimeFormatters.toRfc3339(startDate.plusDays(2), LocalTime.of(23, 59), timeZoneId)

        val url = "${baseUrl.trimEnd('/')}/calendars/${encodePathSegment(calendarId)}/events".toHttpUrl()
            .newBuilder()
            .addQueryParameter("timeMin", dayStart)
            .addQueryParameter("timeMax", dayEnd)
            .addQueryParameter("singleEvents", "true")
            .addQueryParameter("maxResults", "50")
            .build()

        val request = Request.Builder()
            .url(url)
            .header("Authorization", "Bearer $accessToken")
            .header("Accept", "application/json")
            .get()
            .build()

        when (val result = executeForJson<GoogleEventsListResponse>(request, "events.duplicateCheck")) {
            is CalendarResult.Success -> {
                val normalizedSummary = summary.trim().lowercase()
                val match = result.data.items.firstOrNull { item ->
                    if (item.status.equals("cancelled", ignoreCase = true)) return@firstOrNull false
                    val fp = item.extendedProperties?.private?.get("inviFingerprint")
                    if (!fp.isNullOrBlank() && fp == eventFingerprint) return@firstOrNull true

                    val itemDate = DateTimeFormatters.parseGoogleDateTime(
                        item.start?.dateTime,
                        item.start?.date,
                        timeZoneId
                    ).first
                    itemDate == startDate &&
                        item.summary?.trim()?.lowercase() == normalizedSummary &&
                        normalizedSummary.isNotBlank()
                }
                CalendarResult.Success(match)
            }
            is CalendarResult.Unauthorized -> result
            is CalendarResult.PermissionDenied -> result
            is CalendarResult.NetworkError -> result
            is CalendarResult.ApiError -> result
            is CalendarResult.DuplicateFound -> result
        }
    }

    /**
     * Fetches upcoming events from the selected Google Calendar.
     */
    suspend fun listUpcomingEvents(
        accessToken: String,
        calendarId: String = "primary",
        maxResults: Int = 20,
        timeZoneId: String = DateTimeFormatters.DEFAULT_TIMEZONE_ID,
        timeMinIso: String = DateTimeFormatter.ISO_INSTANT.format(Instant.now().atOffset(ZoneOffset.UTC))
    ): CalendarResult<List<UpcomingCalendarEvent>> = withContext(Dispatchers.IO) {
        val url = "${baseUrl.trimEnd('/')}/calendars/${encodePathSegment(calendarId)}/events".toHttpUrl()
            .newBuilder()
            .addQueryParameter("timeMin", timeMinIso)
            .addQueryParameter("singleEvents", "true")
            .addQueryParameter("orderBy", "startTime")
            .addQueryParameter("maxResults", maxResults.toString())
            .build()

        val request = Request.Builder()
            .url(url)
            .header("Authorization", "Bearer $accessToken")
            .header("Accept", "application/json")
            .get()
            .build()

        when (val result = executeForJson<GoogleEventsListResponse>(request, "events.list")) {
            is CalendarResult.Success -> {
                val calTz = result.data.timeZone ?: timeZoneId
                val upcoming = result.data.items
                    .filter { !it.status.equals("cancelled", ignoreCase = true) && !it.id.isNullOrBlank() }
                    .map { item ->
                        val (sDate, sTime) = DateTimeFormatters.parseGoogleDateTime(
                            item.start?.dateTime,
                            item.start?.date,
                            item.start?.timeZone ?: calTz
                        )
                        val (eDate, eTime) = DateTimeFormatters.parseGoogleDateTime(
                            item.end?.dateTime,
                            item.end?.date,
                            item.end?.timeZone ?: calTz
                        )
                        UpcomingCalendarEvent(
                            id = item.id!!,
                            summary = item.summary.orEmpty().ifBlank { "(Untitled event)" },
                            location = item.location.orEmpty(),
                            description = item.description.orEmpty(),
                            startDate = sDate,
                            startTime = sTime,
                            endDate = eDate,
                            endTime = eTime,
                            isAllDay = item.start?.date != null && item.start.dateTime == null,
                            htmlLink = item.htmlLink,
                            reminderMinutes = item.reminders?.overrides
                                ?.filter { it.method.equals("popup", ignoreCase = true) }
                                ?.map { it.minutes }
                                .orEmpty(),
                            timeZoneId = item.start?.timeZone ?: calTz
                        )
                    }
                CalendarResult.Success(upcoming)
            }
            is CalendarResult.Unauthorized -> result
            is CalendarResult.PermissionDenied -> result
            is CalendarResult.NetworkError -> result
            is CalendarResult.ApiError -> result
            is CalendarResult.DuplicateFound -> result
        }
    }

    /**
     * Fetches a single event by ID (used to verify saved event & reminder state).
     */
    suspend fun getEvent(
        accessToken: String,
        calendarId: String = "primary",
        eventId: String
    ): CalendarResult<GoogleCalendarEventResponse> = withContext(Dispatchers.IO) {
        val url = "${baseUrl.trimEnd('/')}/calendars/${encodePathSegment(calendarId)}/events/${encodePathSegment(eventId)}"
        val request = Request.Builder()
            .url(url)
            .header("Authorization", "Bearer $accessToken")
            .header("Accept", "application/json")
            .get()
            .build()

        executeForJson<GoogleCalendarEventResponse>(request, "events.get")
    }

    /**
     * Lists the user's calendars so they can select Primary or another writable calendar.
     */
    suspend fun listCalendars(accessToken: String): CalendarResult<List<CalendarInfo>> =
        withContext(Dispatchers.IO) {
            val url = "${baseUrl.trimEnd('/')}/users/me/calendarList"
            val request = Request.Builder()
                .url(url)
                .header("Authorization", "Bearer $accessToken")
                .header("Accept", "application/json")
                .get()
                .build()

            when (val result = executeForJson<GoogleCalendarListResponse>(request, "calendarList.list")) {
                is CalendarResult.Success -> {
                    val calendars = result.data.items.map {
                        CalendarInfo(
                            id = it.id,
                            name = it.summary ?: if (it.primary) "Primary" else it.id,
                            isPrimary = it.primary,
                            timeZone = it.timeZone,
                            canWrite = it.accessRole in setOf("owner", "writer")
                        )
                    }.sortedByDescending { it.isPrimary }
                    CalendarResult.Success(calendars)
                }
                is CalendarResult.Unauthorized -> result
                is CalendarResult.PermissionDenied -> result
                is CalendarResult.NetworkError -> result
                is CalendarResult.ApiError -> result
                is CalendarResult.DuplicateFound -> result
            }
        }

    private inline fun <reified T> executeForJson(
        request: Request,
        operation: String
    ): CalendarResult<T> {
        return try {
            client.newCall(request).execute().use { response ->
                val body = response.body?.string().orEmpty()
                AppLogger.i(TAG, "$operation -> HTTP ${response.code}")
                when {
                    response.isSuccessful -> {
                        val decoded = json.decodeFromString<T>(body)
                        CalendarResult.Success(decoded)
                    }
                    response.code == 401 -> CalendarResult.Unauthorized(
                        "Your Google authorization has expired or been revoked. Please reconnect your Google account."
                    )
                    response.code == 403 -> CalendarResult.PermissionDenied(
                        "Google Calendar denied access (403). Verify Calendar API is enabled and permissions were granted."
                    )
                    else -> {
                        val detail = extractErrorMessage(body)
                        AppLogger.w(TAG, "$operation error HTTP ${response.code}: $detail")
                        CalendarResult.ApiError(
                            response.code,
                            detail.ifBlank { "Google Calendar API error (HTTP ${response.code})." }
                        )
                    }
                }
            }
        } catch (e: IOException) {
            AppLogger.e(TAG, "$operation network failure: ${e.message}", e)
            CalendarResult.NetworkError(
                "Could not reach Google Calendar. Please check your internet connection and try again."
            )
        } catch (e: Exception) {
            AppLogger.e(TAG, "$operation unexpected failure: ${e.message}", e)
            CalendarResult.ApiError(-1, e.message ?: "Unexpected error communicating with Google Calendar.")
        }
    }

    private fun extractErrorMessage(body: String): String {
        if (body.isBlank()) return ""
        return runCatching {
            val match = Regex("\"message\"\\s*:\\s*\"([^\"]+)\"").find(body)
            match?.groupValues?.getOrNull(1).orEmpty()
        }.getOrDefault("")
    }

    private fun encodePathSegment(segment: String): String =
        java.net.URLEncoder.encode(segment, "UTF-8").replace("+", "%20")
}
