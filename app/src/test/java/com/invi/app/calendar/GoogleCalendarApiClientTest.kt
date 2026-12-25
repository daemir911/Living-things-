package com.invi.app.calendar

import com.invi.app.data.calendar.CalendarResult
import com.invi.app.data.calendar.GoogleCalendarApiClient
import com.invi.app.data.parser.ConfidenceLevel
import com.invi.app.data.parser.EventCategory
import com.invi.app.data.parser.ParsedInvitation
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.boolean
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.time.LocalDate
import java.time.LocalTime

class GoogleCalendarApiClientTest {

    private lateinit var server: MockWebServer
    private lateinit var apiClient: GoogleCalendarApiClient

    private val sampleInvitation = ParsedInvitation(
        eventName = "Annual Tech Fest 2027",
        category = EventCategory.CONFERENCE_TECH,
        eventDate = LocalDate.of(2027, 1, 16),
        eventEndDate = null,
        dayOfWeekLabel = "Saturday",
        startTime = LocalTime.of(18, 0),
        endTime = LocalTime.of(21, 0),
        venue = "Ramdeobaba University, Nagpur",
        address = "",
        organizer = "RBU Tech Club",
        contactInfo = "",
        description = "Annual festival",
        rsvpDeadline = LocalDate.of(2027, 1, 10),
        rsvpDeadlineText = "Kindly RSVP by 10 January 2027.",
        registrationDeadline = null,
        registrationDeadlineText = "",
        dressCode = "",
        additionalInstructions = "",
        scheduleDays = emptyList(),
        otherDetails = "",
        timeZoneId = "Asia/Kolkata",
        summary = "You are invited to Annual Tech Fest 2027 at Ramdeobaba University, Nagpur, on 16 January 2027. The event begins at 6:00 PM.",
        rawOcrText = "",
        dateConfidence = ConfidenceLevel.HIGH,
        timeConfidence = ConfidenceLevel.HIGH,
        venueConfidence = ConfidenceLevel.HIGH,
        titleConfidence = ConfidenceLevel.HIGH,
        reminderMinutesBefore = 1440
    )

    @Before
    fun setUp() {
        server = MockWebServer()
        server.start()
        apiClient = GoogleCalendarApiClient(baseUrl = server.url("/calendar/v3").toString())
    }

    @After
    fun tearDown() {
        server.shutdown()
    }

    @Test
    fun `13 and 14 events insert sends exact 1 day popup reminder with useDefault false`() = runTest {
        server.enqueue(
            MockResponse()
                .setResponseCode(200)
                .setHeader("Content-Type", "application/json")
                .setBody(
                    """
                    {
                      "id": "evt_12345",
                      "status": "confirmed",
                      "htmlLink": "https://www.google.com/calendar/event?eid=evt_12345",
                      "summary": "Annual Tech Fest 2027",
                      "location": "Ramdeobaba University, Nagpur",
                      "reminders": {
                        "useDefault": false,
                        "overrides": [
                          { "method": "popup", "minutes": 1440 }
                        ]
                      }
                    }
                    """.trimIndent()
                )
        )

        val payload = GoogleCalendarApiClient.buildInsertRequest(sampleInvitation, "fp_abc123")
        val result = apiClient.insertEvent("test_access_token", "primary", payload)

        // Verify HTTP request
        val recorded = server.takeRequest()
        assertEquals("POST", recorded.method)
        assertEquals("/calendar/v3/calendars/primary/events", recorded.path)
        assertEquals("Bearer test_access_token", recorded.getHeader("Authorization"))

        // Verify JSON body structure & EXACT reminder config
        val jsonBody = Json.parseToJsonElement(recorded.body.readUtf8()).jsonObject
        assertEquals("Annual Tech Fest 2027", jsonBody["summary"]?.jsonPrimitive?.content)
        assertEquals("Ramdeobaba University, Nagpur", jsonBody["location"]?.jsonPrimitive?.content)
        assertEquals("Asia/Kolkata", jsonBody["start"]?.jsonObject?.get("timeZone")?.jsonPrimitive?.content)
        assertTrue(jsonBody["start"]?.jsonObject?.get("dateTime")?.jsonPrimitive?.content!!.startsWith("2027-01-16T18:00:00"))

        val reminders = jsonBody["reminders"]!!.jsonObject
        assertFalse("useDefault MUST be false", reminders["useDefault"]!!.jsonPrimitive.boolean)
        val overrides = reminders["overrides"]!!.jsonArray
        assertEquals(1, overrides.size)
        assertEquals("popup", overrides[0].jsonObject["method"]!!.jsonPrimitive.content)
        assertEquals(1440, overrides[0].jsonObject["minutes"]!!.jsonPrimitive.int)

        // Verify response parsing & reminder verification helper
        assertTrue(result is CalendarResult.Success)
        val created = (result as CalendarResult.Success).data
        assertEquals("evt_12345", created.id)
        assertTrue(created.hasVerifiedReminder(1440))
        assertFalse(created.hasVerifiedReminder(60))
    }

    @Test
    fun `12 unauthorized 401 maps to Unauthorized result`() = runTest {
        server.enqueue(
            MockResponse()
                .setResponseCode(401)
                .setBody("""{"error":{"code":401,"message":"Invalid Credentials"}}""")
        )

        val payload = GoogleCalendarApiClient.buildInsertRequest(sampleInvitation, "fp_1")
        val result = apiClient.insertEvent("expired_token", "primary", payload)

        assertTrue(result is CalendarResult.Unauthorized)
    }

    @Test
    fun `permission denied 403 maps to PermissionDenied result`() = runTest {
        server.enqueue(
            MockResponse()
                .setResponseCode(403)
                .setBody("""{"error":{"code":403,"message":"Insufficient Permission"}}""")
        )

        val payload = GoogleCalendarApiClient.buildInsertRequest(sampleInvitation, "fp_1")
        val result = apiClient.insertEvent("limited_token", "primary", payload)

        assertTrue(result is CalendarResult.PermissionDenied)
    }

    @Test
    fun `15 network failure maps cleanly to NetworkError`() = runTest {
        server.shutdown() // force immediate IOException

        val payload = GoogleCalendarApiClient.buildInsertRequest(sampleInvitation, "fp_1")
        val result = apiClient.insertEvent("token", "primary", payload)

        assertTrue(result is CalendarResult.NetworkError)
    }

    @Test
    fun `16 duplicate detection finds existing event by fingerprint or title and date`() = runTest {
        server.enqueue(
            MockResponse()
                .setResponseCode(200)
                .setBody(
                    """
                    {
                      "items": [
                        {
                          "id": "existing_evt_99",
                          "status": "confirmed",
                          "summary": "Annual Tech Fest 2027",
                          "start": { "dateTime": "2027-01-16T18:00:00+05:30", "timeZone": "Asia/Kolkata" },
                          "extendedProperties": {
                            "private": { "inviFingerprint": "fp_exact_match" }
                          }
                        }
                      ]
                    }
                    """.trimIndent()
                )
        )

        val result = apiClient.findDuplicateEvent(
            accessToken = "token",
            calendarId = "primary",
            summary = "Annual Tech Fest 2027",
            startDate = LocalDate.of(2027, 1, 16),
            eventFingerprint = "fp_exact_match"
        )

        assertTrue(result is CalendarResult.Success)
        val found = (result as CalendarResult.Success).data
        assertNotNull(found)
        assertEquals("existing_evt_99", found!!.id)
    }

    @Test
    fun `listUpcomingEvents parses events and reminder overrides`() = runTest {
        server.enqueue(
            MockResponse()
                .setResponseCode(200)
                .setBody(
                    """
                    {
                      "timeZone": "Asia/Kolkata",
                      "items": [
                        {
                          "id": "u1",
                          "status": "confirmed",
                          "summary": "Tech Fest",
                          "location": "Nagpur",
                          "start": { "dateTime": "2027-01-16T18:00:00+05:30", "timeZone": "Asia/Kolkata" },
                          "end": { "dateTime": "2027-01-16T20:00:00+05:30", "timeZone": "Asia/Kolkata" },
                          "reminders": { "useDefault": false, "overrides": [{ "method": "popup", "minutes": 1440 }] }
                        }
                      ]
                    }
                    """.trimIndent()
                )
        )

        val res = apiClient.listUpcomingEvents("token", "primary")
        assertTrue(res is CalendarResult.Success)
        val events = (res as CalendarResult.Success).data
        assertEquals(1, events.size)
        assertEquals("Tech Fest", events[0].summary)
        assertEquals(listOf(1440), events[0].reminderMinutes)
    }

    @Test
    fun `listCalendars filters writable status and sorts primary first`() = runTest {
        server.enqueue(
            MockResponse()
                .setResponseCode(200)
                .setBody(
                    """
                    {
                      "items": [
                        { "id": "holidays", "summary": "Holidays", "primary": false, "accessRole": "reader" },
                        { "id": "primary", "summary": "My Calendar", "primary": true, "accessRole": "owner", "timeZone": "Asia/Kolkata" }
                      ]
                    }
                    """.trimIndent()
                )
        )

        val res = apiClient.listCalendars("token")
        assertTrue(res is CalendarResult.Success)
        val cals = (res as CalendarResult.Success).data
        assertEquals("primary", cals[0].id)
        assertTrue(cals[0].canWrite)
        assertFalse(cals[1].canWrite)
    }
}
