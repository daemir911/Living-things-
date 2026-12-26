package com.invi.app.parser

import com.invi.app.data.ocr.OcrBlock
import com.invi.app.data.ocr.OcrBounds
import com.invi.app.data.ocr.OcrLine
import com.invi.app.data.ocr.OcrResult
import com.invi.app.data.parser.ConfidenceLevel
import com.invi.app.data.parser.DateRole
import com.invi.app.data.parser.EventCategory
import com.invi.app.data.parser.InvitationParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalTime

class InvitationParserTest {

    private val parser = InvitationParser()
    private val refDate = LocalDate.of(2026, 12, 25)

    @Test
    fun `1 standard invitation with one event date`() {
        val text = """
            Rohan's 25th Birthday Bash
            Join us on 20 February 2027
            8:00 PM
            Venue: Sky Lounge, Koregaon Park, Pune
            Hosted by: Priya Sharma
            Dress code: Smart Casual
        """.trimIndent()

        val result = parser.parseText(text, refDate)

        assertEquals("Rohan's 25th Birthday Bash", result.eventName)
        assertEquals(EventCategory.BIRTHDAY_PARTY, result.category)
        assertEquals(LocalDate.of(2027, 2, 20), result.eventDate)
        assertEquals(LocalTime.of(20, 0), result.startTime)
        assertNull(result.endTime)
        assertTrue(result.endTimeWasDefaulted)
        assertEquals("Sky Lounge, Koregaon Park, Pune", result.venue)
        assertEquals("Priya Sharma", result.organizer)
        assertEquals("Smart Casual", result.dressCode)
        assertEquals(ConfidenceLevel.HIGH, result.dateConfidence)
        assertFalse(result.yearNeedsConfirmation)
    }

    @Test
    fun `2 rsvp deadline is never mistaken for actual event date`() {
        val text = """
            Annual Tech Fest 2027

            Saturday, 16 January 2027

            6 PM onwards

            Venue: Ramdeobaba University, Nagpur.

            Kindly RSVP by 10 January 2027.
        """.trimIndent()

        val result = parser.parseText(text, refDate)

        assertEquals("Annual Tech Fest 2027", result.eventName)
        assertEquals(EventCategory.CONFERENCE_TECH, result.category)
        assertEquals(LocalDate.of(2027, 1, 16), result.eventDate)
        assertEquals("Saturday", result.effectiveDayOfWeek)
        assertEquals(LocalTime.of(18, 0), result.startTime)
        assertEquals("Ramdeobaba University, Nagpur", result.venue)
        assertEquals(LocalDate.of(2027, 1, 10), result.rsvpDeadline)
        assertEquals(ConfidenceLevel.HIGH, result.dateConfidence)
    }

    @Test
    fun `2b inline rsvp before event date still extracts correct event date`() {
        val text = """
            Design Symposium 2027
            Kindly RSVP by 10 January 2027 | Event date: 16 January 2027
            Starts at 10:30 AM
            Location: India Habitat Centre, New Delhi
        """.trimIndent()

        val result = parser.parseText(text, refDate)

        assertEquals(LocalDate.of(2027, 1, 16), result.eventDate)
        assertEquals(LocalDate.of(2027, 1, 10), result.rsvpDeadline)
        assertEquals(LocalTime.of(10, 30), result.startTime)
    }

    @Test
    fun `2c rsvp only invitation does not promote rsvp to event date`() {
        val text = """
            Charity Gala Dinner
            Kindly RSVP by 5 March 2027
            Venue: Taj Mahal Palace, Mumbai
        """.trimIndent()

        val result = parser.parseText(text, refDate)

        assertNull("RSVP date must NEVER be used as event date", result.eventDate)
        assertEquals(LocalDate.of(2027, 3, 5), result.rsvpDeadline)
        assertEquals(ConfidenceLevel.MISSING, result.dateConfidence)
    }

    @Test
    fun `3 multiple day event with range and day schedule`() {
        val text = """
            Central India Innovation Summit 2027
            16 - 18 January 2027
            9:00 AM to 5:30 PM
            Venue: Persistent Auditorium, Nagpur
            Day 1: Opening Keynote & AI Showcase
            Day 2: Startup Pitch Battles
            Day 3: Awards & Closing Ceremony
            Register before 8 January 2027
        """.trimIndent()

        val result = parser.parseText(text, refDate)

        assertEquals(LocalDate.of(2027, 1, 16), result.eventDate)
        assertEquals(LocalDate.of(2027, 1, 18), result.eventEndDate)
        assertEquals(LocalTime.of(9, 0), result.startTime)
        assertEquals(LocalTime.of(17, 30), result.endTime)
        assertEquals(LocalDate.of(2027, 1, 8), result.registrationDeadline)
        assertEquals(3, result.scheduleDays.size)
        assertEquals("Day 1", result.scheduleDays[0].dayLabel)
        assertEquals(LocalDate.of(2027, 1, 16), result.scheduleDays[0].date)
        assertEquals(LocalDate.of(2027, 1, 18), result.scheduleDays[2].date)
    }

    @Test
    fun `4 invitation with missing year asks user to confirm year`() {
        val text = """
            Winter Alumni Meet
            Saturday, 16 January
            5:30 PM onwards
            Venue: College Main Lawn, Nagpur
        """.trimIndent()

        val result = parser.parseText(text, refDate)

        assertNull("Parser must not silently guess missing year", result.eventDate)
        assertTrue(result.yearNeedsConfirmation)
        assertEquals("16 January", result.missingYearMonthDay)
        assertNotNull(result.suggestedYear)
        assertEquals(ConfidenceLevel.LOW, result.dateConfidence)
        assertTrue(result.warnings.any { it.contains("year", ignoreCase = true) })
    }

    @Test
    fun `5 invitation with no venue flags missing venue`() {
        val text = """
            Virtual Product Launch
            Save the date: 25 February 2027
            4:00 PM - 5:00 PM
            Contact: hello@acme.in
        """.trimIndent()

        val result = parser.parseText(text, refDate)

        assertEquals(LocalDate.of(2027, 2, 25), result.eventDate)
        assertEquals("", result.venue)
        assertEquals(ConfidenceLevel.MISSING, result.venueConfidence)
        assertTrue(result.warnings.any { it.contains("venue", ignoreCase = true) })
    }

    @Test
    fun `6 invitation with unrelated reference dates picks actual event date`() {
        val text = """
            Established 14 August 1998
            Notice dated 1 December 2026
            Annual Science Exhibition 2027
            Join us on 22 January 2027
            10:00 AM - 4:00 PM
            Venue: Science Auditorium, Bengaluru
            Last date to apply: 12 January 2027
            Copyright 2026 Science Society
        """.trimIndent()

        val result = parser.parseText(text, refDate)

        assertEquals(LocalDate.of(2027, 1, 22), result.eventDate)
        assertEquals(LocalDate.of(2027, 1, 12), result.registrationDeadline)
        assertTrue(result.dateCandidates.any { it.role == DateRole.UNRELATED_REFERENCE })
    }

    @Test
    fun `7 different indian and international date formats`() {
        val dmyNumeric = parser.parseText("Workshop\nDate: 16/01/2027\n10:00 AM", refDate)
        assertEquals(LocalDate.of(2027, 1, 16), dmyNumeric.eventDate)

        val dmyDash = parser.parseText("Seminar\nDate: 05-03-2027\n11:00 AM", refDate)
        assertEquals(LocalDate.of(2027, 3, 5), dmyDash.eventDate)

        val mdyUs = parser.parseText("Town Hall\nJoin us on January 16, 2027\n2:30 PM", refDate)
        assertEquals(LocalDate.of(2027, 1, 16), mdyUs.eventDate)

        val iso = parser.parseText("Dev Meet\nEvent Date: 2027-04-12\n18:00 hrs", refDate)
        assertEquals(LocalDate.of(2027, 4, 12), iso.eventDate)
        assertEquals(LocalTime.of(18, 0), iso.startTime)

        val ordinal = parser.parseText("Music Night\n16th Jan, 2027\n7.30 pm", refDate)
        assertEquals(LocalDate.of(2027, 1, 16), ordinal.eventDate)
        assertEquals(LocalTime.of(19, 30), ordinal.startTime)
    }

    @Test
    fun `8 invitation with explicit start and end time`() {
        val text = """
            Cloud Native Bootcamp
            Event date: 14 February 2027
            From 10:00 AM to 4:30 PM
            Venue: Tech Park Hall B, Hyderabad
            Note: Bring your laptop and valid ID card
        """.trimIndent()

        val result = parser.parseText(text, refDate)

        assertEquals(LocalTime.of(10, 0), result.startTime)
        assertEquals(LocalTime.of(16, 30), result.endTime)
        assertFalse(result.endTimeWasDefaulted)
        assertTrue(result.additionalInstructions.contains("laptop", ignoreCase = true))
    }

    @Test
    fun `9 poor quality noisy OCR text still extracts cleanly and uses spatial title height`() {
        val ocrResult = OcrResult(
            fullText = "You are cordially invited\nDIWALI NIGHT 2027\nSat,   06  Nov  2027\n7.30pm   -   11.00pm\nVenue:  Grand  Ballroom,  Nagpur\nRSVP by 01 Nov 2027",
            blocks = listOf(
                OcrBlock(
                    text = "You are cordially invited\nDIWALI NIGHT 2027",
                    lines = listOf(
                        OcrLine("You are cordially invited", OcrBounds(100, 50, 900, 80)),
                        OcrLine("DIWALI NIGHT 2027", OcrBounds(100, 100, 950, 200))
                    )
                ),
                OcrBlock(
                    text = "Sat,   06  Nov  2027\n7.30pm   -   11.00pm",
                    lines = listOf(
                        OcrLine("Sat,   06  Nov  2027", OcrBounds(100, 260, 700, 300)),
                        OcrLine("7.30pm   -   11.00pm", OcrBounds(100, 320, 700, 360))
                    )
                ),
                OcrBlock(
                    text = "Venue:  Grand  Ballroom,  Nagpur\nRSVP by 01 Nov 2027",
                    lines = listOf(
                        OcrLine("Venue:  Grand  Ballroom,  Nagpur", OcrBounds(100, 420, 850, 460)),
                        OcrLine("RSVP by 01 Nov 2027", OcrBounds(100, 520, 700, 555))
                    )
                )
            ),
            imageWidth = 1080,
            imageHeight = 1350,
            durationMs = 142
        )

        val result = parser.parse(ocrResult, refDate)

        assertEquals("DIWALI NIGHT 2027", result.eventName)
        assertEquals(EventCategory.CULTURAL_FESTIVAL, result.category)
        assertEquals(LocalDate.of(2027, 11, 6), result.eventDate)
        assertEquals(LocalDate.of(2027, 11, 1), result.rsvpDeadline)
        assertEquals(LocalTime.of(19, 30), result.startTime)
        assertEquals(LocalTime.of(23, 0), result.endTime)
        assertEquals("Grand Ballroom, Nagpur", result.venue)
    }

    @Test
    fun `empty ocr text produces honest missing warnings with no fabricated data`() {
        val result = parser.parseText("   \n  ", refDate)
        assertEquals("", result.eventName)
        assertNull(result.eventDate)
        assertEquals(ConfidenceLevel.MISSING, result.dateConfidence)
        assertEquals(ConfidenceLevel.MISSING, result.titleConfidence)
        assertTrue(result.summary.contains("No readable text", ignoreCase = true))
    }

    @Test
    fun `default timezone stays Asia Kolkata even when words like guest or fest appear`() {
        val text = """
            Annual Cultural Fest 2027
            Special guest lecture
            Event date: 19 March 2027
            Venue: City Hall, Nagpur
        """.trimIndent()

        val result = parser.parseText(text, refDate)
        assertEquals("Asia/Kolkata", result.timeZoneId)
    }

    @Test
    fun `fizzbuzz poster with stacked superscripts and missing year range extracts 22-23 October`() {
        val text = """
            THE CODEBREAKERS CLUB
            PRESENTS
            III EDITION
            FIZZBUZZ
            REGISTER NOW
            ₹ 8000
            RD RD
            22-23
            OCTOBER
            WELCOME TO LIBERTY CITY
            7276841650 SAEE JOSHI
            SIDDHARTH DWIVEDI 8700027952
        """.trimIndent()

        val result = parser.parseText(text, refDate)

        assertNull("Year is missing so parser must ask user to confirm", result.eventDate)
        assertTrue(result.yearNeedsConfirmation)
        assertEquals("22–23 October", result.missingYearMonthDay)
        assertEquals(ConfidenceLevel.LOW, result.dateConfidence)

        // Confirming the year populates BOTH start and end dates
        val (start, end) = com.invi.app.data.parser.ParsedInvitation.resolveMissingYearLabel(
            result.missingYearMonthDay!!,
            2027
        )
        assertEquals(LocalDate.of(2027, 10, 22), start)
        assertEquals(LocalDate.of(2027, 10, 23), end)
        assertTrue(result.contactInfo.contains("7276841650"))
        assertTrue(result.contactInfo.contains("8700027952"))
    }

    @Test
    fun `fizzbuzz poster OCR typo 22rd-23rd October and block-level stitching work cleanly`() {
        val ocrResult = OcrResult(
            fullText = "THE CODEBREAKERS CLUB\nPRESENTS\nFIZZBUZZ\nWELCOME TO LIBERTY CITY\n22RD-23RD\nOCTOBER",
            blocks = listOf(
                OcrBlock(
                    text = "THE CODEBREAKERS CLUB\nPRESENTS",
                    lines = listOf(
                        OcrLine("THE CODEBREAKERS CLUB", OcrBounds(150, 80, 680, 120)),
                        OcrLine("PRESENTS", OcrBounds(320, 130, 500, 160))
                    )
                ),
                OcrBlock(
                    text = "FIZZBUZZ",
                    lines = listOf(
                        OcrLine("FIZZBUZZ", OcrBounds(50, 260, 770, 440))
                    )
                ),
                // Separate column block so "WELCOME TO LIBERTY CITY" does not break stitching
                OcrBlock(
                    text = "₹ 8000\nRD RD\n22RD-23RD\nOCTOBER",
                    lines = listOf(
                        OcrLine("₹ 8000", OcrBounds(620, 740, 800, 790)),
                        OcrLine("RD RD", OcrBounds(640, 805, 790, 825)),
                        OcrLine("22RD-23RD", OcrBounds(630, 825, 800, 875)),
                        OcrLine("OCTOBER", OcrBounds(625, 880, 805, 920))
                    )
                ),
                OcrBlock(
                    text = "WELCOME TO LIBERTY CITY",
                    lines = listOf(
                        OcrLine("WELCOME TO LIBERTY CITY", OcrBounds(300, 880, 600, 920))
                    )
                )
            ),
            imageWidth = 819,
            imageHeight = 1024,
            durationMs = 120
        )

        val result = parser.parse(ocrResult, refDate)

        assertEquals("FIZZBUZZ", result.eventName)
        assertTrue(result.yearNeedsConfirmation)
        assertEquals("22–23 October", result.missingYearMonthDay)
    }

    @Test
    fun `stacked three-line full date with year parses cleanly`() {
        val text = """
            Annual Tech Fest
            16
            JANUARY
            2027
            Venue: Auditorium, Nagpur
        """.trimIndent()

        val result = parser.parseText(text, refDate)
        assertEquals(LocalDate.of(2027, 1, 16), result.eventDate)
        assertFalse(result.yearNeedsConfirmation)
    }

    @Test
    fun `detects organizer above PRESENTS prize pool and coding competition context`() {
        val text = """
            THE CODEBREAKERS CLUB
            PRESENTS
            FIZZBUZZ
            III EDITION
            ₹ 8000
            22
            -
            23
            OCTOBER
        """.trimIndent()

        val result = parser.parseText(text, refDate)
        assertEquals("THE CODEBREAKERS CLUB", result.organizer)
        assertEquals("FIZZBUZZ", result.eventName)
        assertEquals("22–23 October", result.missingYearMonthDay)
        assertTrue(result.summary.contains("coding competition", ignoreCase = true))
        assertTrue(result.otherDetails.contains("8000"))
    }

    @Test
    fun `repairs common OCR typos inside date and year tokens`() {
        val text = """
            Design Conclave
            Event date: 18 0CTOBER 2O27
            6:00 PM
            Live on Zoom
        """.trimIndent()

        val result = parser.parseText(text, refDate)
        assertEquals(LocalDate.of(2027, 10, 18), result.eventDate)
        assertEquals("Online (Zoom)", result.venue)
    }

    @Test
    fun `multi-pass OCR block merger recovers new lines without duplicating existing ones`() {
        val primary = listOf(
            OcrBlock("FIZZBUZZ", listOf(OcrLine("FIZZBUZZ")))
        )
        val secondary = listOf(
            OcrBlock("FIZZBUZZ\n22-23\nOCTOBER", listOf(OcrLine("fizzbuzz!"), OcrLine("22-23"), OcrLine("OCTOBER")))
        )
        val (merged, added) = com.invi.app.data.ocr.MlKitTextRecognizerEngine.mergeBlocks(primary, secondary)
        assertEquals(2, added)
        val lines = merged.flatMap { it.lines }.map { it.text }
        assertEquals(listOf("FIZZBUZZ", "22-23", "OCTOBER"), lines)
    }
}
