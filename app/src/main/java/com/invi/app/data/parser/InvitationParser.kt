package com.invi.app.data.parser

import com.invi.app.core.DateTimeFormatters
import com.invi.app.data.ocr.OcrBlock
import com.invi.app.data.ocr.OcrLine
import com.invi.app.data.ocr.OcrResult
import java.time.LocalDate
import java.time.LocalTime
import java.time.Month
import java.time.YearMonth
import java.time.format.TextStyle
import java.util.Locale
import java.util.regex.Pattern

/**
 * Local contextual invitation understanding engine.
 *
 * Analyzes the complete OCR text (plus spatial line heights when available from ML Kit)
 * to distinguish actual event dates from RSVP deadlines, registration deadlines, schedule days,
 * and unrelated reference dates (established/founded/published/etc.).
 *
 * Runs 100% locally with zero paid APIs or network calls.
 */
class InvitationParser(
    private val defaultTimeZoneId: String = DateTimeFormatters.DEFAULT_TIMEZONE_ID
) {
    private val monthMap: Map<String, Int> = mapOf(
        "jan" to 1, "january" to 1,
        "feb" to 2, "february" to 2,
        "mar" to 3, "march" to 3,
        "apr" to 4, "april" to 4,
        "may" to 5,
        "jun" to 6, "june" to 6,
        "jul" to 7, "july" to 7,
        "aug" to 8, "august" to 8,
        "sep" to 9, "sept" to 9, "september" to 9,
        "oct" to 10, "october" to 10,
        "nov" to 11, "november" to 11,
        "dec" to 12, "december" to 12
    )

    private val monthPattern =
        "(?:jan(?:uary)?|feb(?:ruary)?|mar(?:ch)?|apr(?:il)?|may|jun(?:e)?|jul(?:y)?|" +
            "aug(?:ust)?|sep(?:t(?:ember)?)?|oct(?:ober)?|nov(?:ember)?|dec(?:ember)?)"

    private val dayOfWeekPattern =
        "(?:monday|tuesday|wednesday|thursday|friday|saturday|sunday|mon|tue|tues|wed|thu|thur|thurs|fri|sat|sun)"

    // 1. Range: "16 - 18 January 2027" or "16th to 18th Jan, 2027"
    private val rangeSameMonthRegex = Pattern.compile(
        "\\b(\\d{1,2})(?:st|nd|rd|th)?\\s*(?:-|–|—|to)\\s*(\\d{1,2})(?:st|nd|rd|th)?\\s+($monthPattern),?\\s+(\\d{4})\\b",
        Pattern.CASE_INSENSITIVE
    )

    // 2. Range: "16 Jan 2027 - 18 Jan 2027" or "16 Jan - 18 Jan 2027"
    private val rangeDiffMonthRegex = Pattern.compile(
        "\\b(\\d{1,2})(?:st|nd|rd|th)?\\s+($monthPattern),?\\s*(\\d{4})?\\s*(?:-|–|—|to)\\s*(\\d{1,2})(?:st|nd|rd|th)?\\s+($monthPattern),?\\s+(\\d{4})\\b",
        Pattern.CASE_INSENSITIVE
    )

    // 3. Range: "Jan 16 - Jan 18, 2027" or "January 16 - 18, 2027"
    private val rangeMonthFirstRegex = Pattern.compile(
        "\\b($monthPattern)\\s+(\\d{1,2})(?:st|nd|rd|th)?\\s*(?:-|–|—|to)\\s*(?:($monthPattern)\\s+)?(\\d{1,2})(?:st|nd|rd|th)?,?\\s+(\\d{4})\\b",
        Pattern.CASE_INSENSITIVE
    )

    // 4. Range numeric: "16/01/2027 - 18/01/2027" or "16-01-2027 to 18-01-2027"
    private val rangeNumericRegex = Pattern.compile(
        "\\b(\\d{1,2})[/.-](\\d{1,2})[/.-](\\d{4})\\s*(?:-|–|—|to)\\s*(\\d{1,2})[/.-](\\d{1,2})[/.-](\\d{4})\\b",
        Pattern.CASE_INSENSITIVE
    )

    // 5. Full DMY: "16 January 2027", "16th Jan, 2027", "16-Jan-2027"
    private val dmyFullRegex = Pattern.compile(
        "\\b(\\d{1,2})(?:st|nd|rd|th)?[\\s-]+($monthPattern),?[\\s-]+(\\d{4})\\b",
        Pattern.CASE_INSENSITIVE
    )

    // 6. Full MDY: "January 16, 2027", "Jan 16th 2027"
    private val mdyFullRegex = Pattern.compile(
        "\\b($monthPattern)[\\s-]+(\\d{1,2})(?:st|nd|rd|th)?,?[\\s-]+(\\d{4})\\b",
        Pattern.CASE_INSENSITIVE
    )

    // 7. ISO: "2027-01-16"
    private val isoDateRegex = Pattern.compile("\\b(\\d{4})-(\\d{1,2})-(\\d{1,2})\\b")

    // 8. Numeric: "16/01/2027", "16-01-2027", "16.01.2027" (and 2-digit year 16/01/27)
    private val numericDateRegex = Pattern.compile(
        "\\b(\\d{1,2})[/.-](\\d{1,2})[/.-](\\d{2,4})\\b"
    )

    // 9a. Missing year range DM: "22-23 October", "22nd - 23rd Oct", "22rd - 23rd October"
    private val rangeSameMonthNoYearRegex = Pattern.compile(
        "\\b(\\d{1,2})(?:st|nd|rd|th)?\\s*(?:-|–|—|to)\\s*(\\d{1,2})(?:st|nd|rd|th)?\\s+($monthPattern)\\b(?!,?\\s*\\d{4})",
        Pattern.CASE_INSENSITIVE
    )

    // 9b. Missing year range MD: "October 22-23", "Oct 22nd to 23rd"
    private val rangeMonthFirstNoYearRegex = Pattern.compile(
        "\\b($monthPattern)\\s+(\\d{1,2})(?:st|nd|rd|th)?\\s*(?:-|–|—|to)\\s*(\\d{1,2})(?:st|nd|rd|th)?\\b(?!,?\\s*\\d{4})",
        Pattern.CASE_INSENSITIVE
    )

    // 9. Missing year DM: "16 January", "16th Jan"
    private val dmNoYearRegex = Pattern.compile(
        "\\b(\\d{1,2})(?:st|nd|rd|th)?\\s+($monthPattern)\\b(?!,?\\s*\\d{4})",
        Pattern.CASE_INSENSITIVE
    )

    // 10. Missing year MD: "January 16", "Jan 16th"
    private val mdNoYearRegex = Pattern.compile(
        "\\b($monthPattern)\\s+(\\d{1,2})(?:st|nd|rd|th)?\\b(?!,?\\s*\\d{4})",
        Pattern.CASE_INSENSITIVE
    )

    // Time patterns
    private val timeRangeRegex = Pattern.compile(
        "\\b(?:from\\s+)?(\\d{1,2})(?:[:.](\\d{2}))?\\s*(a\\.?m\\.?|p\\.?m\\.?)?\\s*(?:-|–|—|to|until|till)\\s*(\\d{1,2})(?:[:.](\\d{2}))?\\s*(a\\.?m\\.?|p\\.?m\\.?|hrs?|hours?)\\b",
        Pattern.CASE_INSENSITIVE
    )

    private val singleTime12Regex = Pattern.compile(
        "\\b(\\d{1,2})(?:[:.](\\d{2}))?\\s*(a\\.?m\\.?|p\\.?m\\.?)\\b(?:\\s*onwards)?",
        Pattern.CASE_INSENSITIVE
    )

    private val singleTime24Regex = Pattern.compile(
        "\\b([01]?\\d|2[0-3]):([0-5]\\d)\\s*(?:hrs?|hours?|ist)?\\b",
        Pattern.CASE_INSENSITIVE
    )

    private val dayScheduleRegex = Pattern.compile(
        "^\\s*(?:•|-|\\*)?\\s*(day\\s*\\d+)\\s*(?:\\(([^)]+)\\)|[:\\-–—])\\s*(.+)$",
        Pattern.CASE_INSENSITIVE
    )

    private val emailRegex = Pattern.compile("[a-zA-Z0-9._%+\\-]+@[a-zA-Z0-9.\\-]+\\.[a-zA-Z]{2,}")
    private val phoneRegex = Pattern.compile("(?:\\+?91[\\s\\-]?)?[6-9]\\d{4}[\\s\\-]?\\d{5}|\\+?\\d{1,3}[\\s\\-]?\\d{3,4}[\\s\\-]?\\d{3,4}[\\s\\-]?\\d{3,4}")
    private val urlRegex = Pattern.compile("(?:https?://|www\\.)[^\\s,)]+", Pattern.CASE_INSENSITIVE)
    private val pinCodeRegex = Pattern.compile("\\b\\d{6}\\b")
    private val weekdayRegex = Pattern.compile("\\b($dayOfWeekPattern)\\b", Pattern.CASE_INSENSITIVE)

    // Boilerplate phrases that should never become the event title
    private val titleBoilerplatePrefixes = listOf(
        "you are cordially invited",
        "you're cordially invited",
        "we cordially invite",
        "cordially invite",
        "you are invited",
        "you're invited",
        "please join us",
        "join us for",
        "join us on",
        "save the date",
        "warm welcome",
        "kindly join",
        "invitation",
        "invite",
        "rsvp",
        "register",
        "venue:",
        "location:",
        "address:",
        "date:",
        "time:",
        "when:",
        "where:",
        "dress code:",
        "organized by",
        "hosted by",
        "presented by",
        "proudly presents",
        "presents",
        "welcome to",
        "contact:",
        "entry:",
        "note:"
    )

    private val venueLabels = listOf("venue", "location", "address", "place", "where", "hall", "at")
    private val organizerLabels = listOf("organized by", "organised by", "hosted by", "presented by", "organizer", "organiser", "host", "by")
    private val dressCodeLabels = listOf("dress code", "attire", "theme")
    private val instructionKeywords = listOf(
        "bring ", "carry ", "id card", "entry pass", "valid id", "parking", "no outside",
        "doors open", "gates open", "seating", "registration desk", "check-in", "checkin",
        "mandatory", "free entry", "limited seats", "prior registration", "ticket"
    )
    private val venueHintKeywords = listOf(
        "auditorium", "university", "college", "institute", "school", "campus",
        "hotel", "resort", "banquet", "convention", "hall", "centre", "center",
        "stadium", "ground", "arena", "complex", "plaza", "tower", "bhavan",
        "palace", "garden", "lawn", "cafe", "club", "temple", "church", "road",
        "rd.", "street", "marg", "nagar", "sector", "avenue", "block"
    )

    fun parse(ocrResult: OcrResult, referenceDate: LocalDate = LocalDate.now()): ParsedInvitation {
        val orderedLines = ocrResult.orderedLines()
        val text = if (orderedLines.isNotEmpty()) {
            orderedLines.joinToString("\n") { it.text }
        } else {
            ocrResult.fullText
        }
        return parseInternal(text, orderedLines, ocrResult.blocks, referenceDate)
    }

    fun parseText(rawText: String, referenceDate: LocalDate = LocalDate.now()): ParsedInvitation {
        return parseInternal(rawText, emptyList(), emptyList(), referenceDate)
    }

    private fun parseInternal(
        rawText: String,
        ocrLines: List<OcrLine>,
        ocrBlocks: List<OcrBlock>,
        referenceDate: LocalDate
    ): ParsedInvitation {
        val normalizedLines = rawText
            .replace("\r\n", "\n")
            .replace('\u00A0', ' ')
            .lines()
            .map { it.replace(Regex("\\s+"), " ").trim() }
            .filter { it.isNotBlank() }

        val warnings = mutableListOf<String>()

        if (normalizedLines.isEmpty()) {
            return ParsedInvitation(
                eventName = "",
                category = EventCategory.GENERAL,
                eventDate = null,
                eventEndDate = null,
                dayOfWeekLabel = null,
                startTime = null,
                endTime = null,
                venue = "",
                address = "",
                organizer = "",
                contactInfo = "",
                description = "",
                rsvpDeadline = null,
                rsvpDeadlineText = "",
                registrationDeadline = null,
                registrationDeadlineText = "",
                dressCode = "",
                additionalInstructions = "",
                scheduleDays = emptyList(),
                otherDetails = "",
                timeZoneId = defaultTimeZoneId,
                summary = "No readable text was detected in this invitation. Please try a clearer image or enter the event details manually.",
                rawOcrText = rawText,
                dateConfidence = ConfidenceLevel.MISSING,
                timeConfidence = ConfidenceLevel.MISSING,
                venueConfidence = ConfidenceLevel.MISSING,
                titleConfidence = ConfidenceLevel.MISSING,
                warnings = listOf("No text could be read from the image. Try a sharper, better-lit photo or enter details manually.")
            )
        }

        // 1. Multi-day schedule extraction (Day 1, Day 2, Day 3...)
        val scheduleDays = extractScheduleDays(normalizedLines)

        // 2. Date extraction & contextual role classification (single-line + multi-line/block stitched)
        val dateAnalysis = extractAndClassifyDates(normalizedLines, ocrBlocks, referenceDate)

        val eventDate = dateAnalysis.primaryDate
        val eventEndDate = dateAnalysis.endDate
        val yearNeedsConfirmation = dateAnalysis.yearNeedsConfirmation
        val missingYearMonthDay = dateAnalysis.missingYearMonthDay
        val suggestedYear = dateAnalysis.suggestedYear

        if (yearNeedsConfirmation && !missingYearMonthDay.isNullOrBlank()) {
            warnings += "Year is missing for \"$missingYearMonthDay\". Please confirm the event year before saving."
        } else if (eventDate == null) {
            warnings += "Event date could not be detected confidently. Please select the date manually."
        } else if (dateAnalysis.dateConfidence == ConfidenceLevel.LOW) {
            warnings += "Multiple possible event dates were found. Please confirm the right event date."
        }

        // Detect weekday mentioned near the event date
        val dayOfWeekLabel = extractDayOfWeekNearEvent(normalizedLines, dateAnalysis.primaryLineIndex, eventDate)

        // 3. Time extraction
        val timeAnalysis = extractTimes(normalizedLines, dateAnalysis.primaryLineIndex)
        val startTime = timeAnalysis.startTime
        val endTime = timeAnalysis.endTime
        val endTimeWasDefaulted = startTime != null && endTime == null

        if (startTime == null) {
            warnings += "Start time was not detected. You can set a time or keep it as an all-day event."
        }

        // 4. Venue & Address extraction
        val locationResult = extractVenueAndAddress(normalizedLines)
        if (locationResult.venue.isBlank() && locationResult.address.isBlank()) {
            warnings += "Venue was not found in the invitation. Add a location if applicable."
        }

        // 5. Event name (title) extraction
        val titleResult = extractEventTitle(normalizedLines, ocrLines)
        if (titleResult.first.isBlank()) {
            warnings += "Event name could not be identified clearly. Please enter a title."
        }

        // 6. Organizer, contact, dress code, instructions, description
        val organizer = extractLabeledValue(normalizedLines, organizerLabels)
            .ifBlank { extractOrganizerAbovePresents(normalizedLines) }
        val contactInfo = extractContactInfo(normalizedLines)
        val dressCode = extractLabeledValue(normalizedLines, dressCodeLabels)
        val additionalInstructions = extractAdditionalInstructions(normalizedLines)
        val otherDetails = extractOtherDetails(normalizedLines, dateAnalysis.rsvpLineText, dateAnalysis.registrationLineText)
        val description = buildDescriptionSnippet(
            normalizedLines,
            titleResult.first,
            locationResult.venue,
            organizer
        )

        // 7. Category classification & human-readable "what it's about"
        val fullJoinedText = normalizedLines.joinToString(" ")
        val category = EventCategoryClassifier.classify(fullJoinedText, titleResult.first)
        val eventTypeHint = EventCategoryClassifier.describeEventType(category, fullJoinedText, titleResult.first)

        // 8. Timezone detection (default Asia/Kolkata for Indian events/context)
        val timeZoneId = detectTimeZone(fullJoinedText)

        // 9. Attach matched dates to schedule days if range aligns
        val enrichedScheduleDays = attachDatesToScheduleDays(scheduleDays, eventDate)

        // 10. Dynamic summary generation
        val summary = SummaryGenerator.generate(
            eventName = titleResult.first,
            eventDate = eventDate,
            eventEndDate = eventEndDate,
            startTime = startTime,
            endTime = endTime,
            venue = locationResult.venue,
            address = locationResult.address,
            organizer = organizer,
            rsvpDeadline = dateAnalysis.rsvpDeadline,
            registrationDeadline = dateAnalysis.registrationDeadline,
            dressCode = dressCode,
            missingYearMonthDay = missingYearMonthDay,
            yearNeedsConfirmation = yearNeedsConfirmation,
            eventTypeHint = eventTypeHint
        )

        return ParsedInvitation(
            eventName = titleResult.first,
            category = category,
            eventDate = eventDate,
            eventEndDate = eventEndDate,
            dayOfWeekLabel = dayOfWeekLabel,
            startTime = startTime,
            endTime = endTime,
            isAllDay = startTime == null && eventDate != null,
            venue = locationResult.venue,
            address = locationResult.address,
            organizer = organizer,
            contactInfo = contactInfo,
            description = description,
            rsvpDeadline = dateAnalysis.rsvpDeadline,
            rsvpDeadlineText = dateAnalysis.rsvpLineText,
            registrationDeadline = dateAnalysis.registrationDeadline,
            registrationDeadlineText = dateAnalysis.registrationLineText,
            dressCode = dressCode,
            additionalInstructions = additionalInstructions,
            scheduleDays = enrichedScheduleDays,
            otherDetails = otherDetails,
            timeZoneId = timeZoneId,
            summary = summary,
            rawOcrText = rawText,
            dateConfidence = dateAnalysis.dateConfidence,
            timeConfidence = timeAnalysis.confidence,
            venueConfidence = locationResult.confidence,
            titleConfidence = titleResult.second,
            yearNeedsConfirmation = yearNeedsConfirmation,
            missingYearMonthDay = missingYearMonthDay,
            suggestedYear = suggestedYear,
            alternativeDates = dateAnalysis.alternatives,
            dateCandidates = dateAnalysis.allCandidates,
            warnings = warnings.distinct(),
            endTimeWasDefaulted = endTimeWasDefaulted,
            reminderMinutesBefore = ParsedInvitation.DEFAULT_REMINDER_MINUTES
        )
    }

    // -------------------------------------------------------------------------
    // Date extraction & contextual role classification
    // -------------------------------------------------------------------------

    private data class DateAnalysis(
        val primaryDate: LocalDate?,
        val endDate: LocalDate?,
        val primaryLineIndex: Int,
        val rsvpDeadline: LocalDate?,
        val rsvpLineText: String,
        val registrationDeadline: LocalDate?,
        val registrationLineText: String,
        val dateConfidence: ConfidenceLevel,
        val yearNeedsConfirmation: Boolean,
        val missingYearMonthDay: String?,
        val suggestedYear: Int?,
        val alternatives: List<ClassifiedDateCandidate>,
        val allCandidates: List<ClassifiedDateCandidate>
    )

    private data class RawDateSpan(
        val start: Int,
        val end: Int,
        val rawText: String,
        val day: Int,
        val month: Int,
        val year: Int?,
        val endDay: Int? = null,
        val endMonth: Int? = null,
        val endYear: Int? = null
    )

    private fun extractAndClassifyDates(
        lines: List<String>,
        ocrBlocks: List<OcrBlock>,
        referenceDate: LocalDate
    ): DateAnalysis {
        val candidates = mutableListOf<ClassifiedDateCandidate>()
        var explicitEndDate: LocalDate? = null
        var rsvpDeadline: LocalDate? = null
        var rsvpLineText = ""
        var registrationDeadline: LocalDate? = null
        var registrationLineText = ""
        val candidateLineMap = mutableMapOf<ClassifiedDateCandidate, Int>()

        fun processLine(line: String, lineIndex: Int, prevLine: String, isStitched: Boolean = false) {
            val spans = findDateSpansInLine(line)
            if (spans.isEmpty()) return

            for (span in spans) {
                val clauseContext = extractLocalClause(line, span.start, span.end, prevLine)
                val (role, rawScore) = classifyDateRole(clauseContext, line, prevLine, span, lineIndex, lines.size)
                // Slight bonus when stitched range explicitly captures multi-day poster badge (e.g. "22-23 OCTOBER")
                val score = if (isStitched && span.endDay != null) (rawScore + 12).coerceAtMost(100) else rawScore

                val resolvedStart = span.year?.let { y -> safeLocalDate(y, span.month, span.day) }
                val resolvedEnd = if (span.endDay != null && span.endMonth != null && span.endYear != null) {
                    safeLocalDate(span.endYear, span.endMonth, span.endDay)
                } else null

                val candidate = ClassifiedDateCandidate(
                    rawText = span.rawText,
                    date = resolvedStart,
                    dayOfMonth = span.day,
                    monthValue = span.month,
                    year = span.year,
                    role = role,
                    score = score,
                    contextSnippet = line.take(120),
                    endDayOfMonth = if (span.endDay != null && (span.endMonth == null || span.endMonth == span.month)) {
                        span.endDay
                    } else null
                )
                candidates += candidate
                candidateLineMap[candidate] = lineIndex

                when (role) {
                    DateRole.RSVP_DEADLINE -> {
                        if (rsvpDeadline == null && resolvedStart != null) {
                            rsvpDeadline = resolvedStart
                        }
                        if (rsvpLineText.isBlank()) rsvpLineText = line
                    }
                    DateRole.REGISTRATION_DEADLINE -> {
                        if (registrationDeadline == null && resolvedStart != null) {
                            registrationDeadline = resolvedStart
                        }
                        if (registrationLineText.isBlank()) registrationLineText = line
                    }
                    DateRole.EVENT_DATE -> {
                        if (resolvedEnd != null && resolvedStart != null && resolvedEnd.isAfter(resolvedStart)) {
                            if (explicitEndDate == null) explicitEndDate = resolvedEnd
                        }
                    }
                    else -> Unit
                }
            }
        }

        // Pass 1: standard single-line scan
        lines.forEachIndexed { lineIndex, line ->
            val prevLine = if (lineIndex > 0) lines[lineIndex - 1] else ""
            processLine(line, lineIndex, prevLine, isStitched = false)
        }

        // Pass 2: multi-line stacked poster date stitching (e.g. "RD RD\n22-23\nOCTOBER", "16\nJAN\n2027")
        val stitchedFromLines = buildStitchedDateLines(lines)
        stitchedFromLines.forEach { (stitched, anchorIdx, prevLine) ->
            processLine(stitched, anchorIdx, prevLine, isStitched = true)
        }

        // Pass 3: OCR-block internal stitching (survives multi-column posters where another column shares the same Y)
        ocrBlocks.forEach { block ->
            val blockLines = block.lines.map { it.text.replace(Regex("\\s+"), " ").trim() }.filter { it.isNotBlank() }
            if (blockLines.size >= 2) {
                buildStitchedDateLines(blockLines).forEach { (stitched, _, prevLine) ->
                    val approxIdx = lines.indexOfFirst { it.equals(blockLines.first(), ignoreCase = true) }
                        .coerceAtLeast(0)
                    processLine(stitched, approxIdx, prevLine, isStitched = true)
                }
            }
        }

        val eventCandidates = candidates.filter { it.role == DateRole.EVENT_DATE || it.role == DateRole.AMBIGUOUS }
        val datedEventCandidates = eventCandidates
            .filter { it.date != null }
            .sortedByDescending { it.score }

        // If we have full dates classified as EVENT_DATE
        if (datedEventCandidates.isNotEmpty()) {
            val best = datedEventCandidates.first()
            val distinctOtherDates = datedEventCandidates
                .filter { it.date != best.date }
                .distinctBy { it.date }

            // Check if a second competing date has nearly equal score (genuine ambiguity)
            val closeCompetitor = distinctOtherDates.firstOrNull { best.score - it.score <= 15 }
            val confidence = when {
                best.role == DateRole.AMBIGUOUS -> ConfidenceLevel.LOW
                closeCompetitor != null -> ConfidenceLevel.LOW
                best.score >= 55 -> ConfidenceLevel.HIGH
                best.score >= 30 -> ConfidenceLevel.MEDIUM
                else -> ConfidenceLevel.LOW
            }

            // Handle schedule-range end date if explicit end date wasn't parsed from a range span
            if (explicitEndDate == null && distinctOtherDates.size == 1) {
                val other = distinctOtherDates.first()
                val sameScheduleContext = lines.any {
                    it.contains("day 1", ignoreCase = true) ||
                        it.contains("day 2", ignoreCase = true) ||
                        it.contains("multi-day", ignoreCase = true) ||
                        it.contains("to ", ignoreCase = true)
                }
                if (sameScheduleContext && other.date != null && best.date != null &&
                    other.date.isAfter(best.date) && other.date.toEpochDay() - best.date.toEpochDay() <= 14 &&
                    other.score >= 40
                ) {
                    explicitEndDate = other.date
                }
            }

            return DateAnalysis(
                primaryDate = best.date,
                endDate = explicitEndDate,
                primaryLineIndex = candidateLineMap[best] ?: -1,
                rsvpDeadline = rsvpDeadline,
                rsvpLineText = rsvpLineText,
                registrationDeadline = registrationDeadline,
                registrationLineText = registrationLineText,
                dateConfidence = confidence,
                yearNeedsConfirmation = false,
                missingYearMonthDay = null,
                suggestedYear = null,
                alternatives = distinctOtherDates.take(4),
                allCandidates = candidates
            )
        }

        // Check for event date missing a year (NEVER silently guess without flagging confirmation!)
        // Prefer range candidates (e.g. "22–23 October") over partial single dates ("23 October").
        val noYearEvent = eventCandidates
            .filter { it.year == null }
            .sortedWith(
                compareByDescending<ClassifiedDateCandidate> { it.endDayOfMonth != null }
                    .thenByDescending { it.score }
            )
            .firstOrNull()

        if (noYearEvent != null) {
            val monthName = Month.of(noYearEvent.monthValue).getDisplayName(TextStyle.FULL, Locale.ENGLISH)
            val mdLabel = if (noYearEvent.endDayOfMonth != null && noYearEvent.endDayOfMonth > noYearEvent.dayOfMonth) {
                "${noYearEvent.dayOfMonth}–${noYearEvent.endDayOfMonth} $monthName"
            } else {
                "${noYearEvent.dayOfMonth} $monthName"
            }
            val tentativeThisYear = safeLocalDate(referenceDate.year, noYearEvent.monthValue, noYearEvent.dayOfMonth)
            val suggested = if (tentativeThisYear != null && !tentativeThisYear.isBefore(referenceDate.minusDays(7))) {
                referenceDate.year
            } else {
                referenceDate.year + 1
            }

            return DateAnalysis(
                primaryDate = null,
                endDate = null,
                primaryLineIndex = candidateLineMap[noYearEvent] ?: -1,
                rsvpDeadline = rsvpDeadline,
                rsvpLineText = rsvpLineText,
                registrationDeadline = registrationDeadline,
                registrationLineText = registrationLineText,
                dateConfidence = ConfidenceLevel.LOW,
                yearNeedsConfirmation = true,
                missingYearMonthDay = mdLabel,
                suggestedYear = suggested,
                alternatives = eventCandidates.filter { it !== noYearEvent }.take(3),
                allCandidates = candidates
            )
        }

        // Fallback: if schedule day had a date and no event date was found
        val scheduleFallback = candidates.firstOrNull { it.role == DateRole.SCHEDULE_DAY && it.date != null }
        if (scheduleFallback != null) {
            val lastSchedule = candidates.lastOrNull { it.role == DateRole.SCHEDULE_DAY && it.date != null }
            val endD = lastSchedule?.date?.takeIf { scheduleFallback.date != null && it.isAfter(scheduleFallback.date) }
            return DateAnalysis(
                primaryDate = scheduleFallback.date,
                endDate = endD,
                primaryLineIndex = candidateLineMap[scheduleFallback] ?: -1,
                rsvpDeadline = rsvpDeadline,
                rsvpLineText = rsvpLineText,
                registrationDeadline = registrationDeadline,
                registrationLineText = registrationLineText,
                dateConfidence = ConfidenceLevel.MEDIUM,
                yearNeedsConfirmation = false,
                missingYearMonthDay = null,
                suggestedYear = null,
                alternatives = candidates.filter { it.role == DateRole.SCHEDULE_DAY && it.date != scheduleFallback.date }.take(3),
                allCandidates = candidates
            )
        }

        // NEVER fall back to RSVP or registration deadlines as the event date!
        return DateAnalysis(
            primaryDate = null,
            endDate = null,
            primaryLineIndex = -1,
            rsvpDeadline = rsvpDeadline,
            rsvpLineText = rsvpLineText,
            registrationDeadline = registrationDeadline,
            registrationLineText = registrationLineText,
            dateConfidence = ConfidenceLevel.MISSING,
            yearNeedsConfirmation = false,
            missingYearMonthDay = null,
            suggestedYear = null,
            alternatives = emptyList(),
            allCandidates = candidates
        )
    }

    private fun repairOcrDateTypos(input: String): String {
        var s = input
        s = s.replace(Regex("\\b0(ct(?:ober)?)\\b", RegexOption.IGNORE_CASE)) { "O${it.groupValues[1]}" }
        s = s.replace(Regex("\\b(fe)8(ruary)?\\b", RegexOption.IGNORE_CASE)) { "${it.groupValues[1]}b${it.groupValues[2]}" }
        s = s.replace(Regex("\\b(janu)4(ry)\\b", RegexOption.IGNORE_CASE)) { "${it.groupValues[1]}a${it.groupValues[2]}" }
        s = s.replace(Regex("\\b(n)0(v(?:ember)?)\\b", RegexOption.IGNORE_CASE)) { "${it.groupValues[1]}o${it.groupValues[2]}" }
        s = s.replace(Regex("\\b2[Oo]2([0-9])\\b")) { "202${it.groupValues[1]}" }
        s = s.replace(Regex("\\b20[Zz]([0-9])\\b")) { "202${it.groupValues[1]}" }
        return s
    }

    private fun findDateSpansInLine(rawLine: String): List<RawDateSpan> {
        val line = repairOcrDateTypos(rawLine)
        val spans = mutableListOf<RawDateSpan>()
        val usedRanges = mutableListOf<IntRange>()

        fun isOverlapping(start: Int, end: Int): Boolean =
            usedRanges.any { start < it.last && end > it.first }

        fun addSpan(span: RawDateSpan) {
            if (!isOverlapping(span.start, span.end) && isValidDayMonth(span.day, span.month)) {
                spans += span
                usedRanges += span.start until span.end
            }
        }

        // Ranges first (highest specificity)
        rangeSameMonthRegex.matcher(line).let { m ->
            while (m.find()) {
                val d1 = m.group(1)!!.toInt()
                val d2 = m.group(2)!!.toInt()
                val mon = parseMonth(m.group(3)!!) ?: continue
                val yr = m.group(4)!!.toInt()
                if (yr in 1900..2100 && isValidDayMonth(d1, mon) && isValidDayMonth(d2, mon)) {
                    addSpan(RawDateSpan(m.start(), m.end(), m.group(0)!!, d1, mon, yr, d2, mon, yr))
                }
            }
        }

        rangeDiffMonthRegex.matcher(line).let { m ->
            while (m.find()) {
                val d1 = m.group(1)!!.toInt()
                val mon1 = parseMonth(m.group(2)!!) ?: continue
                val yr2 = m.group(6)!!.toInt()
                val yr1 = m.group(3)?.toIntOrNull() ?: yr2
                val d2 = m.group(4)!!.toInt()
                val mon2 = parseMonth(m.group(5)!!) ?: continue
                if (yr1 in 1900..2100 && yr2 in 1900..2100) {
                    addSpan(RawDateSpan(m.start(), m.end(), m.group(0)!!, d1, mon1, yr1, d2, mon2, yr2))
                }
            }
        }

        rangeMonthFirstRegex.matcher(line).let { m ->
            while (m.find()) {
                val mon1 = parseMonth(m.group(1)!!) ?: continue
                val d1 = m.group(2)!!.toInt()
                val mon2 = m.group(3)?.let { parseMonth(it) } ?: mon1
                val d2 = m.group(4)!!.toInt()
                val yr = m.group(5)!!.toInt()
                if (yr in 1900..2100) {
                    addSpan(RawDateSpan(m.start(), m.end(), m.group(0)!!, d1, mon1, yr, d2, mon2, yr))
                }
            }
        }

        rangeNumericRegex.matcher(line).let { m ->
            while (m.find()) {
                val a1 = m.group(1)!!.toInt()
                val b1 = m.group(2)!!.toInt()
                val y1 = m.group(3)!!.toInt()
                val a2 = m.group(4)!!.toInt()
                val b2 = m.group(5)!!.toInt()
                val y2 = m.group(6)!!.toInt()
                val (d1, mon1) = resolveNumericDayMonth(a1, b1) ?: continue
                val (d2, mon2) = resolveNumericDayMonth(a2, b2) ?: continue
                if (y1 in 1900..2100 && y2 in 1900..2100) {
                    addSpan(RawDateSpan(m.start(), m.end(), m.group(0)!!, d1, mon1, y1, d2, mon2, y2))
                }
            }
        }

        // Single full dates
        dmyFullRegex.matcher(line).let { m ->
            while (m.find()) {
                val d = m.group(1)!!.toInt()
                val mon = parseMonth(m.group(2)!!) ?: continue
                val y = m.group(3)!!.toInt()
                if (y in 1900..2100) {
                    addSpan(RawDateSpan(m.start(), m.end(), m.group(0)!!, d, mon, y))
                }
            }
        }

        mdyFullRegex.matcher(line).let { m ->
            while (m.find()) {
                val mon = parseMonth(m.group(1)!!) ?: continue
                val d = m.group(2)!!.toInt()
                val y = m.group(3)!!.toInt()
                if (y in 1900..2100) {
                    addSpan(RawDateSpan(m.start(), m.end(), m.group(0)!!, d, mon, y))
                }
            }
        }

        isoDateRegex.matcher(line).let { m ->
            while (m.find()) {
                val y = m.group(1)!!.toInt()
                val mon = m.group(2)!!.toInt()
                val d = m.group(3)!!.toInt()
                if (y in 1900..2100) {
                    addSpan(RawDateSpan(m.start(), m.end(), m.group(0)!!, d, mon, y))
                }
            }
        }

        numericDateRegex.matcher(line).let { m ->
            while (m.find()) {
                val a = m.group(1)!!.toInt()
                val b = m.group(2)!!.toInt()
                val rawY = m.group(3)!!.toInt()
                val y = if (rawY < 100) 2000 + rawY else rawY
                val (d, mon) = resolveNumericDayMonth(a, b) ?: continue
                if (y in 1900..2100) {
                    addSpan(RawDateSpan(m.start(), m.end(), m.group(0)!!, d, mon, y))
                }
            }
        }

        // Missing-year ranges BEFORE single missing-year dates (e.g. "22-23 October", "22rd - 23rd Oct")
        rangeSameMonthNoYearRegex.matcher(line).let { m ->
            while (m.find()) {
                val d1 = m.group(1)!!.toInt()
                val d2 = m.group(2)!!.toInt()
                val mon = parseMonth(m.group(3)!!) ?: continue
                if (isValidDayMonth(d1, mon) && isValidDayMonth(d2, mon) && d2 > d1) {
                    addSpan(RawDateSpan(m.start(), m.end(), m.group(0)!!, d1, mon, null, d2, mon, null))
                }
            }
        }

        rangeMonthFirstNoYearRegex.matcher(line).let { m ->
            while (m.find()) {
                val mon = parseMonth(m.group(1)!!) ?: continue
                val d1 = m.group(2)!!.toInt()
                val d2 = m.group(3)!!.toInt()
                if (isValidDayMonth(d1, mon) && isValidDayMonth(d2, mon) && d2 > d1) {
                    addSpan(RawDateSpan(m.start(), m.end(), m.group(0)!!, d1, mon, null, d2, mon, null))
                }
            }
        }

        // Single dates missing a year
        dmNoYearRegex.matcher(line).let { m ->
            while (m.find()) {
                val d = m.group(1)!!.toInt()
                val mon = parseMonth(m.group(2)!!) ?: continue
                addSpan(RawDateSpan(m.start(), m.end(), m.group(0)!!, d, mon, null))
            }
        }

        mdNoYearRegex.matcher(line).let { m ->
            while (m.find()) {
                val mon = parseMonth(m.group(1)!!) ?: continue
                val d = m.group(2)!!.toInt()
                addSpan(RawDateSpan(m.start(), m.end(), m.group(0)!!, d, mon, null))
            }
        }

        return spans.sortedBy { it.start }
    }

    /**
     * Stitches adjacent poster OCR lines where stylized date badges split across lines, e.g.:
     *   "RD RD" / "22-23" / "OCTOBER"      -> "22-23 OCTOBER"
     *   "22 -" / "23" / "OCT 2027"         -> "22-23 OCT 2027"
     *   "OCTOBER" / "22-23"                -> "OCTOBER 22-23"
     *   "16" / "JANUARY" / "2027"          -> "16 JANUARY 2027"
     *
     * Strictly ignores currency lines (₹, $, Rs), phone numbers, and lines > 36 chars.
     */
    private fun buildStitchedDateLines(lines: List<String>): List<Triple<String, Int, String>> {
        val ordinalNoise = Regex("^(?:st|nd|rd|th)(?:\\s+(?:st|nd|rd|th))*$", RegexOption.IGNORE_CASE)
        val currencyOrPhone = Regex("[₹$€£]|\\b(?:rs\\.?|inr)\\b|\\d{6,}", RegexOption.IGNORE_CASE)
        val dayOrRangeOnly = Regex(
            "^\\d{1,2}(?:st|nd|rd|th)?(?:\\s*[-–—to/]+\\s*(?:\\d{1,2}(?:st|nd|rd|th)?)?)?$",
            RegexOption.IGNORE_CASE
        )
        val monthOnlyOrWithYear = Regex(
            "^($monthPattern)(?:,?\\s+(\\d{4}))?$",
            RegexOption.IGNORE_CASE
        )
        val yearOnly = Regex("^\\d{4}$")

        // Keep original index so context stays tied to real position
        val cleaned = lines.mapIndexedNotNull { idx, raw ->
            val trimmed = raw.trim()
            when {
                trimmed.isEmpty() -> null
                ordinalNoise.matches(trimmed) -> null // drop floating superscripts like "RD RD"
                else -> idx to trimmed
            }
        }

        val results = mutableListOf<Triple<String, Int, String>>()

        fun isSafeFragment(text: String): Boolean =
            text.length <= 36 && !currencyOrPhone.containsMatchIn(text)

        for (i in cleaned.indices) {
            val (origIdx1, l1) = cleaned[i]
            if (!isSafeFragment(l1)) continue
            val prevLine = if (origIdx1 > 0) lines[origIdx1 - 1] else ""

            val l2 = cleaned.getOrNull(i + 1)?.second?.takeIf { isSafeFragment(it) }
            val l3 = cleaned.getOrNull(i + 2)?.second?.takeIf { isSafeFragment(it) }

            // Case 1: "<day or range>" + "<month [year]>"  (e.g. "22-23" + "OCTOBER")
            if (l2 != null && dayOrRangeOnly.matches(l1) && monthOnlyOrWithYear.matches(l2)) {
                val combined = if (l3 != null && yearOnly.matches(l3) && !l2.contains(Regex("\\d{4}"))) {
                    "$l1 $l2 $l3"
                } else {
                    "$l1 $l2"
                }
                results += Triple(combined, origIdx1, prevLine)
                continue
            }

            // Case 2: "<month>" + "<day or range>" [+ "<year>"]  (e.g. "OCTOBER" + "22-23")
            if (l2 != null && monthOnlyOrWithYear.matches(l1) && dayOrRangeOnly.matches(l2)) {
                val combined = if (l3 != null && yearOnly.matches(l3) && !l1.contains(Regex("\\d{4}"))) {
                    "$l1 $l2 $l3"
                } else {
                    "$l1 $l2"
                }
                results += Triple(combined, origIdx1, prevLine)
                continue
            }

            // Case 3: "22 -" + "23" + "OCTOBER"  OR  "22" + "- 23" + "OCTOBER"
            if (l2 != null && l3 != null && monthOnlyOrWithYear.matches(l3)) {
                val pair = "$l1 $l2".replace(Regex("\\s*([-–—])\\s*"), "$1")
                if (Regex("^\\d{1,2}(?:st|nd|rd|th)?[-–—]\\d{1,2}(?:st|nd|rd|th)?$", RegexOption.IGNORE_CASE).matches(pair)) {
                    results += Triple("$pair $l3", origIdx1, prevLine)
                    continue
                }
            }

            // Case 4: "22" + "-" + "23" + "OCTOBER" (4-line split badge)
            val l4 = cleaned.getOrNull(i + 3)?.second?.takeIf { isSafeFragment(it) }
            if (l2 != null && l3 != null && l4 != null &&
                Regex("^[-–—to]+$", RegexOption.IGNORE_CASE).matches(l2) &&
                monthOnlyOrWithYear.matches(l4)
            ) {
                val triple = "$l1-$l3 $l4"
                if (Regex("^\\d{1,2}(?:st|nd|rd|th)?-\\d{1,2}(?:st|nd|rd|th)?\\s+.*$", RegexOption.IGNORE_CASE).matches(triple)) {
                    results += Triple(triple, origIdx1, prevLine)
                }
            }
        }

        return results.distinctBy { it.first.lowercase(Locale.ENGLISH) }
    }

    private fun extractLocalClause(line: String, start: Int, end: Int, prevLine: String): String {
        val delimiters = charArrayOf('|', ';', '•')
        var clauseStart = 0
        for (i in start - 1 downTo 0) {
            if (line[i] in delimiters || (line[i] == '.' && i + 1 < line.length && line[i + 1] == ' ' && !line[i - 1].isDigit())) {
                clauseStart = i + 1
                break
            }
        }
        var clauseEnd = line.length
        for (i in end until line.length) {
            if (line[i] in delimiters) {
                clauseEnd = i
                break
            }
        }
        val segment = line.substring(clauseStart, clauseEnd).trim()
        // Prepend previous line only if current segment is purely a bare date/weekday
        return if (segment.length <= 32 && prevLine.isNotBlank()) {
            "$prevLine | $segment"
        } else {
            segment
        }
    }

    private fun classifyDateRole(
        clause: String,
        fullLine: String,
        prevLine: String,
        span: RawDateSpan,
        lineIndex: Int,
        totalLines: Int
    ): Pair<DateRole, Int> {
        val c = clause.lowercase(Locale.ENGLISH)
        val lineLower = fullLine.lowercase(Locale.ENGLISH)
        val prevLower = prevLine.lowercase(Locale.ENGLISH)

        // 1. Strong RSVP indicators (checked FIRST so RSVP is NEVER mistaken for event date!)
        val rsvpPhrases = listOf(
            "rsvp by", "rsvp before", "rsvp on or before", "kindly rsvp", "please rsvp",
            "r.s.v.p", "rsvp:", "rsvp ", "respond by", "reply by", "confirm by",
            "confirm your attendance by", "confirmation deadline", "regrets only by"
        )
        if (rsvpPhrases.any { c.contains(it) }) {
            return DateRole.RSVP_DEADLINE to 90
        }

        // 2. Registration / application deadline indicators
        val regPhrases = listOf(
            "register before", "register by", "registration deadline", "registration closes",
            "registrations close", "last date to register", "last date to apply", "last date of registration",
            "apply before", "apply by", "application deadline", "applications close",
            "submission deadline", "abstract deadline", "submit by", "early bird ends",
            "early bird till", "early bird until", "last date:", "last date ", "deadline:", "deadline ",
            "closes on", "closing date", "ends on"
        )
        if (regPhrases.any { c.contains(it) }) {
            return DateRole.REGISTRATION_DEADLINE to 90
        }

        // 3. Unrelated reference dates (established, founded, printed, copyright, etc.)
        val unrelatedPhrases = listOf(
            "founded", "established", "est.", "estd", "since ", "copyright", "©",
            "printed on", "issued on", "updated on", "published on", "announced on",
            "terms effective", "valid from", "valid until", "invoice date", "bill date",
            "born ", "in loving memory", "press release", "circular dated", "dated:", "dated ",
            "ref:", "notice dated", "certificate issued"
        )
        if (unrelatedPhrases.any { c.contains(it) }) {
            return DateRole.UNRELATED_REFERENCE to 5
        }

        // 4. Multi-day schedule item ("Day 1:", "Day 2 -")
        if (Regex("\\bday\\s*\\d+\\b", RegexOption.IGNORE_CASE).containsMatchIn(lineLower)) {
            return DateRole.SCHEDULE_DAY to 50
        }

        // 5. Explicit event date scoring
        var score = 40

        val strongEventPhrases = listOf(
            "event date", "join us on", "save the date", "date:", "when:", "takes place on",
            "taking place on", "scheduled for", "scheduled on", "celebrate with us on",
            "celebrating on", "happening on", "mark your calendar", "cordially invite",
            "starts on", "begins on", "held on", "on the occasion"
        )
        if (strongEventPhrases.any { c.contains(it) || lineLower.contains(it) }) {
            score += 35
        }
        if (prevLower.contains("save the date") || prevLower.contains("event date") ||
            prevLower.contains("join us") || prevLower.contains("when:")
        ) {
            score += 18
        }

        // Day of week next to date strongly indicates an actual event date
        if (weekdayRegex.matcher(fullLine).find()) {
            score += 15
        }

        // Range dates (e.g. 16-18 Jan 2027) are usually the main event
        if (span.endDay != null) {
            score += 15
        }

        // Explicit full year boosts confidence over missing year
        if (span.year != null) {
            score += 10
        } else {
            score -= 12
        }

        // Position bias: main event dates rarely sit at the very bottom footer after RSVP
        if (lineIndex < (totalLines * 0.75).toInt().coerceAtLeast(1)) {
            score += 8
        } else if (lineLower.contains("by ") || lineLower.contains("before ")) {
            score -= 18
        }

        // Standalone prominent line with a date and optional weekday
        if (fullLine.length <= 45 && !lineLower.contains("by ") && !lineLower.contains("before ")) {
            score += 8
        }

        // Penalize lines that say "on or before" or "before" even without RSVP keyword
        if (c.contains("on or before") || Regex("\\bbefore\\b").containsMatchIn(c) && !c.contains("before the event")) {
            return DateRole.REGISTRATION_DEADLINE to 65
        }

        return if (score >= 25) {
            DateRole.EVENT_DATE to score.coerceIn(0, 100)
        } else {
            DateRole.AMBIGUOUS to score.coerceIn(0, 100)
        }
    }

    private fun parseMonth(raw: String): Int? = monthMap[raw.lowercase(Locale.ENGLISH)]

    private fun resolveNumericDayMonth(first: Int, second: Int): Pair<Int, Int>? {
        return when {
            first in 1..31 && second in 1..12 -> first to second // Indian DD/MM/YYYY default
            second in 1..31 && first in 1..12 -> second to first // Unambiguous MM/DD/YYYY
            else -> null
        }
    }

    private fun isValidDayMonth(day: Int, month: Int): Boolean {
        if (month !in 1..12 || day !in 1..31) return false
        return day <= YearMonth.of(2024, month).lengthOfMonth() // allow Feb 29
    }

    private fun safeLocalDate(year: Int, month: Int, day: Int): LocalDate? =
        runCatching { LocalDate.of(year, month, day) }.getOrNull()

    private fun extractDayOfWeekNearEvent(
        lines: List<String>,
        primaryLineIndex: Int,
        eventDate: LocalDate?
    ): String? {
        if (eventDate != null) {
            return eventDate.dayOfWeek.getDisplayName(TextStyle.FULL, Locale.ENGLISH)
        }
        val candidates = listOfNotNull(
            lines.getOrNull(primaryLineIndex),
            lines.getOrNull(primaryLineIndex - 1)
        )
        for (line in candidates) {
            val m = weekdayRegex.matcher(line)
            if (m.find()) {
                return m.group(1)!!.replaceFirstChar { it.titlecase(Locale.ENGLISH) }
            }
        }
        return null
    }

    // -------------------------------------------------------------------------
    // Time extraction
    // -------------------------------------------------------------------------

    private data class TimeAnalysis(
        val startTime: LocalTime?,
        val endTime: LocalTime?,
        val confidence: ConfidenceLevel
    )

    private fun extractTimes(lines: List<String>, eventLineIndex: Int): TimeAnalysis {
        data class TimeMatch(val start: LocalTime, val end: LocalTime?, val score: Int)
        val matches = mutableListOf<TimeMatch>()

        lines.forEachIndexed { idx, line ->
            val lower = line.lowercase(Locale.ENGLISH)
            if (lower.contains("rsvp") || lower.contains("register by") || lower.contains("last date")) {
                return@forEachIndexed
            }

            // Skip lines that look purely like phone numbers or addresses with no time keyword
            val hasTimeKeyword = lower.contains("time") || lower.contains("starts") ||
                lower.contains("doors open") || lower.contains("gates open") ||
                lower.contains("onwards") || lower.contains("from ") ||
                lower.contains("am") || lower.contains("pm") || lower.contains("hrs")

            // 1. Time range first
            timeRangeRegex.matcher(line).let { m ->
                while (m.find()) {
                    val h1 = m.group(1)!!.toInt()
                    val min1 = m.group(2)?.toIntOrNull() ?: 0
                    val ap1 = m.group(3)
                    val h2 = m.group(4)!!.toInt()
                    val min2 = m.group(5)?.toIntOrNull() ?: 0
                    val ap2 = m.group(6)

                    val endT = parseTimeComponent(h2, min2, ap2) ?: continue
                    val startAp = ap1 ?: ap2
                    val startT = parseTimeComponent(h1, min1, startAp) ?: continue
                    var score = 80
                    if (lower.contains("event") || lower.contains("time:") || lower.contains("starts")) score += 10
                    if (eventLineIndex >= 0 && kotlin.math.abs(idx - eventLineIndex) <= 2) score += 10
                    matches += TimeMatch(startT, endT, score)
                }
            }

            // 2. Single 12-hour time
            if (matches.none { it.score >= 80 && eventLineIndex >= 0 && kotlin.math.abs(idx - eventLineIndex) <= 1 }) {
                singleTime12Regex.matcher(line).let { m ->
                    while (m.find()) {
                        val h = m.group(1)!!.toInt()
                        val min = m.group(2)?.toIntOrNull() ?: 0
                        val ap = m.group(3)
                        val t = parseTimeComponent(h, min, ap) ?: continue
                        var score = 60
                        if (lower.contains("starts at") || lower.contains("time:") ||
                            lower.contains("onwards") || lower.contains("begins")
                        ) score += 20
                        if (lower.contains("doors open") || lower.contains("gates open")) score += 12
                        if (lower.contains("reporting")) score += 10
                        if (eventLineIndex >= 0 && kotlin.math.abs(idx - eventLineIndex) <= 2) score += 10
                        matches += TimeMatch(t, null, score)
                    }
                }
            }

            // 3. 24-hour time (only if line doesn't look like an unrelated colon string)
            if (hasTimeKeyword) {
                singleTime24Regex.matcher(line).let { m ->
                    while (m.find()) {
                        val full = m.group(0)!!.lowercase(Locale.ENGLISH)
                        // Skip if followed by AM/PM already handled
                        val after = line.substring(m.end()).trimStart().lowercase(Locale.ENGLISH)
                        if (after.startsWith("am") || after.startsWith("pm") || after.startsWith("a.m") || after.startsWith("p.m")) {
                            continue
                        }
                        val h = m.group(1)!!.toInt()
                        val min = m.group(2)!!.toInt()
                        val t = runCatching { LocalTime.of(h, min) }.getOrNull() ?: continue
                        var score = 50
                        if (full.contains("hrs") || full.contains("ist") || lower.contains("time:")) score += 20
                        if (eventLineIndex >= 0 && kotlin.math.abs(idx - eventLineIndex) <= 2) score += 10
                        matches += TimeMatch(t, null, score)
                    }
                }
            }

            // 4. Special words: noon / midnight
            if (lower.contains("12 noon") || Regex("\\bat noon\\b").containsMatchIn(lower)) {
                matches += TimeMatch(LocalTime.NOON, null, 55)
            } else if (lower.contains("midnight")) {
                matches += TimeMatch(LocalTime.MIDNIGHT, null, 50)
            }
        }

        val best = matches.maxByOrNull { it.score }
            ?: return TimeAnalysis(null, null, ConfidenceLevel.MISSING)

        val confidence = if (best.score >= 70) ConfidenceLevel.HIGH else ConfidenceLevel.MEDIUM
        return TimeAnalysis(best.start, best.end, confidence)
    }

    private fun parseTimeComponent(hour: Int, minute: Int, meridiemRaw: String?): LocalTime? {
        if (minute !in 0..59) return null
        val meridiem = meridiemRaw?.lowercase(Locale.ENGLISH)?.replace(".", "")?.trim().orEmpty()
        val resolvedHour = when {
            meridiem.startsWith("pm") -> when {
                hour in 1..11 -> hour + 12
                hour == 12 -> 12
                else -> return null
            }
            meridiem.startsWith("am") -> when {
                hour == 12 -> 0
                hour in 1..11 -> hour
                else -> return null
            }
            meridiem.startsWith("hr") || meridiem.startsWith("hour") || meridiem.isEmpty() -> {
                if (hour in 0..23) hour else return null
            }
            else -> return null
        }
        return runCatching { LocalTime.of(resolvedHour, minute) }.getOrNull()
    }

    // -------------------------------------------------------------------------
    // Venue & Address extraction
    // -------------------------------------------------------------------------

    private data class LocationResult(
        val venue: String,
        val address: String,
        val confidence: ConfidenceLevel
    )

    private fun extractVenueAndAddress(lines: List<String>): LocationResult {
        var venue = ""
        var address = ""
        var confidence = ConfidenceLevel.MISSING

        for (i in lines.indices) {
            val line = lines[i]
            val lower = line.lowercase(Locale.ENGLISH)

            // Explicit label: "Venue: Ramdeobaba University, Nagpur."
            for (label in venueLabels) {
                val regex = Regex("^$label\\s*[:\\-–—]\\s*(.+)$", RegexOption.IGNORE_CASE)
                val match = regex.find(line)
                if (match != null) {
                    val value = match.groupValues[1].trim().trimEnd('.')
                    if (value.isNotBlank()) {
                        if (label == "address") {
                            address = appendContinuationLines(lines, i, value)
                        } else {
                            venue = value
                            // Check if next line is an address continuation (no label, has address hint/pin)
                            val next = lines.getOrNull(i + 1)
                            if (next != null && isAddressContinuationLine(next)) {
                                address = appendContinuationLines(lines, i + 1, next)
                            } else if (venue.contains(",")) {
                                address = venue
                            }
                        }
                        confidence = ConfidenceLevel.HIGH
                        break
                    }
                }
            }
            if (confidence == ConfidenceLevel.HIGH && (venue.isNotBlank() || address.isNotBlank())) {
                // Keep searching only if venue was found without explicit address
                if (venue.isNotBlank() && address.isNotBlank()) break
            }
        }

        // Heuristic fallback when no explicit "Venue:" label is used
        if (venue.isBlank() && address.isBlank()) {
            val candidateIdx = lines.indexOfFirst { line ->
                val lower = line.lowercase(Locale.ENGLISH)
                !isMetadataOrDeadlineLine(lower) &&
                    !lower.startsWith("http") &&
                    (venueHintKeywords.any { lower.contains(it) } || pinCodeRegex.matcher(line).find())
            }
            if (candidateIdx >= 0) {
                val line = lines[candidateIdx].trim().trimEnd('.')
                venue = line
                val next = lines.getOrNull(candidateIdx + 1)
                if (next != null && isAddressContinuationLine(next)) {
                    address = appendContinuationLines(lines, candidateIdx + 1, next)
                }
                confidence = ConfidenceLevel.MEDIUM
            }
        }

        // Check "@ Venue" pattern and online/virtual event platforms
        if (venue.isBlank() && address.isBlank()) {
            val atMatch = lines.firstNotNullOfOrNull { line ->
                Regex("(?:^|\\s)@\\s+([A-Za-z0-9][A-Za-z0-9 .,'&\\-]{2,60})").find(line)
            }
            if (atMatch != null) {
                venue = atMatch.groupValues[1].trim().trimEnd('.')
                confidence = ConfidenceLevel.MEDIUM
            } else {
                val joinedLower = lines.joinToString(" ").lowercase(Locale.ENGLISH)
                val onlinePlatform = when {
                    joinedLower.contains("google meet") || joinedLower.contains("meet.google.com") -> "Online (Google Meet)"
                    joinedLower.contains("zoom.us") || Regex("\\bzoom\\b").containsMatchIn(joinedLower) -> "Online (Zoom)"
                    joinedLower.contains("microsoft teams") || joinedLower.contains("teams.microsoft") -> "Online (MS Teams)"
                    joinedLower.contains("youtube live") -> "Online (YouTube Live)"
                    joinedLower.contains("discord") && joinedLower.contains("online") -> "Online (Discord)"
                    Regex("\\b(online event|virtual event|webinar|live stream|livestream)\\b").containsMatchIn(joinedLower) -> "Online Event"
                    else -> ""
                }
                if (onlinePlatform.isNotBlank()) {
                    venue = onlinePlatform
                    confidence = ConfidenceLevel.MEDIUM
                }
            }
        }

        // Check if "Venue" was found without "Address" but contains comma-separated location
        if (venue.isBlank() && address.isNotBlank()) {
            venue = address.substringBefore(",").trim()
        }

        return LocationResult(venue.trim(), address.trim(), confidence)
    }

    private fun appendContinuationLines(lines: List<String>, startIdx: Int, first: String): String {
        val parts = mutableListOf(first.trim().trimEnd('.'))
        var idx = startIdx + 1
        while (idx < lines.size && parts.size < 3) {
            val next = lines[idx]
            if (isAddressContinuationLine(next)) {
                parts += next.trim().trimEnd('.')
                idx++
            } else {
                break
            }
        }
        return parts.joinToString(", ")
    }

    private fun isAddressContinuationLine(line: String): Boolean {
        val lower = line.lowercase(Locale.ENGLISH)
        if (isMetadataOrDeadlineLine(lower)) return false
        if (line.contains(":") && lower.substringBefore(":").length <= 16) return false
        if (findDateSpansInLine(line).isNotEmpty()) return false
        if (singleTime12Regex.matcher(line).find()) return false
        if (emailRegex.matcher(line).find() || phoneRegex.matcher(line).find()) return false
        val cities = listOf(
            "india", "maharashtra", "karnataka", "tamil nadu", "telangana", "gujarat", "rajasthan",
            "nagpur", "mumbai", "delhi", "new delhi", "noida", "gurugram", "gurgaon", "pune",
            "bengaluru", "bangalore", "hyderabad", "chennai", "kolkata", "ahmedabad", "jaipur",
            "indore", "surat", "lucknow", "bhopal", "chandigarh", "kochi", "goa", "nashik",
            "thane", "vadodara", "coimbatore", "mysuru", "visakhapatnam", "patna"
        )
        return venueHintKeywords.any { lower.contains(it) } ||
            pinCodeRegex.matcher(line).find() ||
            lower.contains(",") ||
            cities.any { lower.contains(it) }
    }

    private fun isMetadataOrDeadlineLine(lower: String): Boolean {
        return lower.startsWith("rsvp") ||
            lower.startsWith("kindly rsvp") ||
            lower.startsWith("register") ||
            lower.startsWith("last date") ||
            lower.startsWith("dress code") ||
            lower.startsWith("contact") ||
            lower.startsWith("organized by") ||
            lower.startsWith("organised by") ||
            lower.startsWith("hosted by") ||
            lower.startsWith("date:") ||
            lower.startsWith("time:") ||
            lower.startsWith("event date") ||
            lower.startsWith("join us") ||
            lower.startsWith("save the date") ||
            lower.startsWith("note:")
    }

    // -------------------------------------------------------------------------
    // Event Name / Title extraction (spatial-aware when OCR lines exist)
    // -------------------------------------------------------------------------

    private fun extractEventTitle(
        lines: List<String>,
        ocrLines: List<OcrLine>
    ): Pair<String, ConfidenceLevel> {
        // Explicit "Event:" label
        for (line in lines) {
            val match = Regex("^(?:event|title|occasion|program)\\s*[:\\-–—]\\s*(.+)$", RegexOption.IGNORE_CASE).find(line)
            if (match != null && match.groupValues[1].isNotBlank()) {
                return match.groupValues[1].trim() to ConfidenceLevel.HIGH
            }
        }

        // Map line text to max bounding box height from ML Kit OCR
        val maxHeight = ocrLines.mapNotNull { it.bounds?.height }.maxOrNull()?.toFloat() ?: 0f

        data class TitleCandidate(val text: String, val score: Int)
        val candidates = mutableListOf<TitleCandidate>()

        lines.forEachIndexed { idx, line ->
            val lower = line.lowercase(Locale.ENGLISH)
            if (line.length < 3 || line.length > 90) return@forEachIndexed
            if (titleBoilerplatePrefixes.any { lower.startsWith(it) }) return@forEachIndexed
            if (isMetadataOrDeadlineLine(lower)) return@forEachIndexed
            if (emailRegex.matcher(line).find() || phoneRegex.matcher(line).find() || urlRegex.matcher(line).find()) return@forEachIndexed
            // Pure date or pure time line is not the title
            val spans = findDateSpansInLine(line)
            if (spans.isNotEmpty() && spans.sumOf { it.rawText.length } >= line.length * 0.5) return@forEachIndexed
            if (singleTime12Regex.matcher(line).find() && line.length <= 28) return@forEachIndexed
            if (venueLabels.any { lower.startsWith("$it:") }) return@forEachIndexed
            if (lower.matches(Regex("^day\\s*\\d+.*"))) return@forEachIndexed
            if (line.count { it.isLetter() } < 3) return@forEachIndexed

            var score = 30
            if (idx == 0) score += 28
            else if (idx == 1) score += 22
            else if (idx == 2) score += 14
            else if (idx <= 4) score += 6

            // Line right after "You are cordially invited to" gets a big boost
            val prevLower = lines.getOrNull(idx - 1)?.lowercase(Locale.ENGLISH).orEmpty()
            if (prevLower.contains("invited to") || prevLower.contains("join us for") ||
                prevLower.contains("presents") || prevLower.contains("proudly presents")
            ) {
                score += 25
            }

            // Spatial boost: larger font height in OCR image usually marks the title
            if (maxHeight > 0f) {
                val matchedOcr = ocrLines.firstOrNull { it.text.equals(line, ignoreCase = true) }
                val h = matchedOcr?.bounds?.height?.toFloat() ?: 0f
                if (h > 0f) {
                    val ratio = h / maxHeight
                    if (ratio >= 0.85f) score += 30
                    else if (ratio >= 0.65f) score += 15
                }
            }

            // Uppercase/Title-case poster headline boost
            val words = line.split(" ").filter { it.isNotBlank() }
            if (words.size in 2..7) score += 10
            if (line == line.uppercase(Locale.ENGLISH) && words.size <= 6) score += 6
            if (line.contains(",")) score -= 8 // addresses often have commas

            candidates += TitleCandidate(line.trim().trimEnd('.', ','), score)
        }

        val best = candidates.maxByOrNull { it.score }
            ?: return "" to ConfidenceLevel.MISSING

        val confidence = when {
            best.score >= 55 -> ConfidenceLevel.HIGH
            best.score >= 38 -> ConfidenceLevel.MEDIUM
            else -> ConfidenceLevel.LOW
        }
        return best.text to confidence
    }

    // -------------------------------------------------------------------------
    // Additional metadata extractors
    // -------------------------------------------------------------------------

    private fun extractLabeledValue(lines: List<String>, labels: List<String>): String {
        for (line in lines) {
            for (label in labels) {
                val regex = Regex("^(?:•|-|\\*)?\\s*$label\\s*[:\\-–—]?\\s+(.+)$", RegexOption.IGNORE_CASE)
                val exactColon = Regex("^(?:•|-|\\*)?\\s*$label\\s*[:\\-–—]\\s*(.+)$", RegexOption.IGNORE_CASE)
                val match = exactColon.find(line) ?: if (label.contains(" ")) regex.find(line) else null
                if (match != null) {
                    val value = match.groupValues[1].trim().trimEnd('.')
                    if (value.length in 2..120) return value
                }
            }
        }
        return ""
    }

    private fun extractContactInfo(lines: List<String>): String {
        val found = mutableListOf<String>()
        for (line in lines) {
            emailRegex.matcher(line).let { m -> while (m.find()) found += m.group(0)!!.trim() }
            phoneRegex.matcher(line).let { m ->
                while (m.find()) {
                    val candidate = m.group(0)!!.trim()
                    val digits = candidate.filter { it.isDigit() }
                    if (digits.length in 10..13) found += candidate
                }
            }
            urlRegex.matcher(line).let { m -> while (m.find()) found += m.group(0)!!.trim().trimEnd('.') }
        }
        return found.distinct().take(4).joinToString(" • ")
    }

    private fun extractAdditionalInstructions(lines: List<String>): String {
        val notes = mutableListOf<String>()
        for (line in lines) {
            val lower = line.lowercase(Locale.ENGLISH)
            if (lower.startsWith("note:") || lower.startsWith("instructions:") || lower.startsWith("important:")) {
                notes += line.substringAfter(":").trim()
            } else if (instructionKeywords.any { lower.contains(it) }) {
                notes += line.trim()
            }
        }
        return notes.distinct().take(4).joinToString("\n")
    }

    private fun extractScheduleDays(lines: List<String>): List<ScheduleDay> {
        val schedule = mutableListOf<ScheduleDay>()
        for (line in lines) {
            val m = dayScheduleRegex.matcher(line)
            if (m.find()) {
                val label = m.group(1)!!.replaceFirstChar { it.titlecase(Locale.ENGLISH) }
                    .replace(Regex("\\s+"), " ")
                val datePart = m.group(2)?.trim()
                val desc = m.group(3)?.trim().orEmpty()
                val parsedDate = datePart?.let { part ->
                    findDateSpansInLine(part).firstOrNull()?.let { span ->
                        span.year?.let { y -> safeLocalDate(y, span.month, span.day) }
                    }
                }
                schedule += ScheduleDay(dayLabel = label, date = parsedDate, description = desc)
            }
        }
        return schedule
    }

    private fun attachDatesToScheduleDays(
        days: List<ScheduleDay>,
        eventStartDate: LocalDate?
    ): List<ScheduleDay> {
        if (days.isEmpty() || eventStartDate == null) return days
        return days.mapIndexed { idx, day ->
            if (day.date != null) day
            else {
                val dayNum = Regex("\\d+").find(day.dayLabel)?.value?.toLongOrNull() ?: (idx + 1).toLong()
                day.copy(date = eventStartDate.plusDays((dayNum - 1).coerceAtLeast(0)))
            }
        }
    }

    private fun extractOrganizerAbovePresents(lines: List<String>): String {
        for (i in 1 until lines.size) {
            val lower = lines[i].lowercase(Locale.ENGLISH).trim()
            if (lower == "presents" || lower == "proudly presents" ||
                lower == "cordially invites you" || lower == "invites you" ||
                lower == "invites you to" || lower == "is hosting"
            ) {
                val candidate = lines[i - 1].trim().trimEnd(',', '.', ':')
                if (candidate.length in 3..70 &&
                    candidate.any { it.isLetter() } &&
                    !emailRegex.matcher(candidate).find() &&
                    !phoneRegex.matcher(candidate).find() &&
                    findDateSpansInLine(candidate).isEmpty()
                ) {
                    return candidate
                }
            }
        }
        return ""
    }

    private fun extractOtherDetails(
        lines: List<String>,
        rsvpLine: String,
        registrationLine: String
    ): String {
        val extras = mutableListOf<String>()
        val prizeOrFeeRegex = Regex("[₹$€£]\\s*\\d[\\d,.]*|\\b(?:rs\\.?|inr)\\s*\\d[\\d,.]*", RegexOption.IGNORE_CASE)
        for (line in lines) {
            val lower = line.lowercase(Locale.ENGLISH)
            if (line == rsvpLine || line == registrationLine) continue
            if (lower.contains("fee") || lower.contains("prize") || lower.contains("refreshment") ||
                lower.contains("lunch") || lower.contains("dinner") || lower.contains("breakfast") ||
                lower.contains("certificate") || lower.contains("open to all") ||
                lower.contains("edition") || prizeOrFeeRegex.containsMatchIn(line)
            ) {
                extras += line
            }
        }
        return extras.distinct().take(5).joinToString(" • ")
    }

    private fun buildDescriptionSnippet(
        lines: List<String>,
        eventName: String,
        venue: String,
        organizer: String
    ): String {
        return lines.filter { line ->
            val lower = line.lowercase(Locale.ENGLISH)
            line != eventName &&
                !line.equals(venue, ignoreCase = true) &&
                !line.equals(organizer, ignoreCase = true) &&
                !isMetadataOrDeadlineLine(lower) &&
                !venueLabels.any { lower.startsWith("$it:") } &&
                !emailRegex.matcher(line).find() &&
                !phoneRegex.matcher(line).find() &&
                line.length >= 25
        }.take(3).joinToString(" ")
    }

    private fun detectTimeZone(fullText: String): String {
        val lower = fullText.lowercase(Locale.ENGLISH)
        return when {
            Regex("\\b(est|edt)\\b").containsMatchIn(lower) -> "America/New_York"
            Regex("\\b(pst|pdt)\\b").containsMatchIn(lower) -> "America/Los_Angeles"
            Regex("\\b(gmt|bst)\\b").containsMatchIn(lower) -> "Europe/London"
            Regex("\\bgst\\b").containsMatchIn(lower) && lower.contains("dubai") -> "Asia/Dubai"
            Regex("\\bsgt\\b").containsMatchIn(lower) && lower.contains("singapore") -> "Asia/Singapore"
            else -> defaultTimeZoneId // Asia/Kolkata default for Indian events
        }
    }
}
