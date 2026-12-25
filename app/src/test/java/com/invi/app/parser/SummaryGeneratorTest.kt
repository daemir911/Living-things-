package com.invi.app.parser

import com.invi.app.data.parser.InvitationParser
import com.invi.app.data.parser.SummaryGenerator
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalTime

class SummaryGeneratorTest {

    @Test
    fun `generates dynamic summary matching actual extracted fields`() {
        val summary = SummaryGenerator.generate(
            eventName = "Annual Tech Fest 2027",
            eventDate = LocalDate.of(2027, 1, 16),
            eventEndDate = null,
            startTime = LocalTime.of(18, 0),
            endTime = null,
            venue = "Ramdeobaba University, Nagpur",
            address = "",
            organizer = "",
            rsvpDeadline = LocalDate.of(2027, 1, 10),
            registrationDeadline = null,
            dressCode = ""
        )

        assertTrue(summary.contains("Annual Tech Fest 2027"))
        assertTrue(summary.contains("Ramdeobaba University, Nagpur"))
        assertTrue(summary.contains("16 January 2027"))
        assertTrue(summary.contains("6:00 PM"))
        assertTrue(summary.contains("10 January 2027"))
    }

    @Test
    fun `different invitation produces completely different summary`() {
        val summary = SummaryGenerator.generate(
            eventName = "Aarav & Meera Reception",
            eventDate = LocalDate.of(2027, 4, 24),
            eventEndDate = null,
            startTime = LocalTime.of(19, 30),
            endTime = LocalTime.of(23, 0),
            venue = "The Leela Palace",
            address = "Bengaluru",
            organizer = "Patel Family",
            rsvpDeadline = null,
            registrationDeadline = null,
            dressCode = "Traditional Formal"
        )

        assertTrue(summary.contains("Patel Family invites you to Aarav & Meera Reception"))
        assertTrue(summary.contains("The Leela Palace, Bengaluru"))
        assertTrue(summary.contains("7:30 PM to 11:00 PM"))
        assertTrue(summary.contains("Traditional Formal"))
        assertFalse(summary.contains("Tech Fest"))
    }

    @Test
    fun `calendar description includes organizer rsvp and added via INVI`() {
        val parsed = InvitationParser().parseText(
            """
            AI Workshop 2027
            Event date: 10 February 2027
            10:00 AM - 1:00 PM
            Venue: VNIT Auditorium, Nagpur
            Organized by: ACM Chapter
            Kindly RSVP by 5 February 2027
            Contact: acm@vnit.example
            """.trimIndent(),
            LocalDate.of(2026, 12, 25)
        )

        val desc = SummaryGenerator.buildCalendarDescription(parsed)
        assertTrue(desc.contains("Organizer: ACM Chapter"))
        assertTrue(desc.contains("RSVP Deadline"))
        assertTrue(desc.contains("acm@vnit.example"))
        assertTrue(desc.contains("Added via INVI"))
    }
}
