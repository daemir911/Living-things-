package com.invi.app.data

import com.invi.app.data.local.ScannedInvitationEntity
import com.invi.app.data.parser.InvitationParser
import com.invi.app.data.repository.ScanPipeline
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test
import java.time.LocalDate

class DuplicatePreventionAndMappingTest {

    private val parser = InvitationParser()
    private val ref = LocalDate.of(2026, 12, 25)

    @Test
    fun `identical event produces identical fingerprint regardless of casing or extra spaces`() {
        val a = parser.parseText("Annual Tech Fest 2027\n16 Jan 2027\n6 PM\nVenue: Ramdeobaba University", ref)
        val b = parser.parseText("annual  tech fest 2027\nSaturday, 16 January 2027\n6:00 PM\nVenue: ramdeobaba university", ref)

        assertEquals(ScanPipeline.computeEventFingerprint(a), ScanPipeline.computeEventFingerprint(b))
    }

    @Test
    fun `different date produces different fingerprint`() {
        val a = parser.parseText("Annual Tech Fest 2027\n16 Jan 2027\n6 PM\nVenue: Nagpur", ref)
        val b = parser.parseText("Annual Tech Fest 2027\n17 Jan 2027\n6 PM\nVenue: Nagpur", ref)

        assertNotEquals(ScanPipeline.computeEventFingerprint(a), ScanPipeline.computeEventFingerprint(b))
    }

    @Test
    fun `entity roundtrip preserves parsed fields and 1440 reminder`() {
        val parsed = parser.parseText(
            """
            Central Summit 2027
            16 - 18 January 2027
            9:00 AM to 5:00 PM
            Venue: City Center, Nagpur
            Day 1: Keynote
            Day 2: Workshops
            Kindly RSVP by 10 January 2027
            """.trimIndent(),
            ref
        )

        val entity = ScannedInvitationEntity.fromParsed(
            parsed = parsed,
            imagePath = "/data/user/0/com.invi.app/files/scans/abc.jpg",
            imageHash = "abc",
            eventFingerprint = ScanPipeline.computeEventFingerprint(parsed)
        )

        val roundTrip = entity.toParsedInvitation()
        assertEquals(parsed.eventName, roundTrip.eventName)
        assertEquals(parsed.eventDate, roundTrip.eventDate)
        assertEquals(parsed.eventEndDate, roundTrip.eventEndDate)
        assertEquals(parsed.startTime, roundTrip.startTime)
        assertEquals(parsed.endTime, roundTrip.endTime)
        assertEquals(parsed.rsvpDeadline, roundTrip.rsvpDeadline)
        assertEquals(2, roundTrip.scheduleDays.size)
        assertEquals(1440, roundTrip.reminderMinutesBefore)
    }
}
