package com.invi.app.data.parser

import com.invi.app.core.DateTimeFormatters
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * Dynamically generates a clear, natural-language summary strictly from the extracted fields.
 * Never returns hardcoded or fabricated event details.
 */
object SummaryGenerator {
    private val dateFormatter = DateTimeFormatter.ofPattern("d MMMM yyyy", Locale.ENGLISH)
    private val shortDateFormatter = DateTimeFormatter.ofPattern("d MMM", Locale.ENGLISH)
    private val timeFormatter = DateTimeFormatter.ofPattern("h:mm a", Locale.ENGLISH)

    fun generate(
        eventName: String,
        eventDate: LocalDate?,
        eventEndDate: LocalDate?,
        startTime: LocalTime?,
        endTime: LocalTime?,
        venue: String,
        address: String,
        organizer: String,
        rsvpDeadline: LocalDate?,
        registrationDeadline: LocalDate?,
        dressCode: String,
        missingYearMonthDay: String? = null,
        yearNeedsConfirmation: Boolean = false,
        eventTypeHint: String = ""
    ): String {
        val cleanName = eventName.trim().ifBlank { "this event" }
        val location = when {
            venue.isNotBlank() && address.isNotBlank() && !address.contains(venue, ignoreCase = true) ->
                "$venue, $address"
            venue.isNotBlank() -> venue
            address.isNotBlank() -> address
            else -> ""
        }.trim().trimEnd('.')

        val sentence1 = buildString {
            val typeSuffix = if (
                eventTypeHint.isNotBlank() &&
                !eventTypeHint.equals("Event", ignoreCase = true) &&
                !cleanName.contains(eventTypeHint.substringBefore(" "), ignoreCase = true)
            ) {
                " (${eventTypeHint.lowercase(Locale.ENGLISH)})"
            } else ""

            if (organizer.isNotBlank() && !cleanName.contains(organizer, ignoreCase = true)) {
                append("$organizer invites you to $cleanName$typeSuffix")
            } else {
                append("You are invited to $cleanName$typeSuffix")
            }
            if (location.isNotBlank()) {
                append(" at $location")
            }
            when {
                eventDate != null && eventEndDate != null && eventEndDate.isAfter(eventDate) -> {
                    val startStr = if (eventDate.year == eventEndDate.year && eventDate.month == eventEndDate.month) {
                        eventDate.dayOfMonth.toString()
                    } else if (eventDate.year == eventEndDate.year) {
                        eventDate.format(shortDateFormatter)
                    } else {
                        eventDate.format(dateFormatter)
                    }
                    append(", from $startStr to ${eventEndDate.format(dateFormatter)}")
                }
                eventDate != null -> {
                    append(", on ${eventDate.format(dateFormatter)}")
                }
                yearNeedsConfirmation && !missingYearMonthDay.isNullOrBlank() -> {
                    append(", on $missingYearMonthDay (year needs confirmation)")
                }
            }
            append(".")
        }

        val sentence2 = when {
            startTime != null && endTime != null ->
                "The event runs from ${startTime.format(timeFormatter)} to ${endTime.format(timeFormatter)}."
            startTime != null ->
                "The event begins at ${startTime.format(timeFormatter)}."
            else -> ""
        }

        val extras = mutableListOf<String>()
        if (rsvpDeadline != null) {
            extras += "Kindly RSVP by ${rsvpDeadline.format(dateFormatter)}."
        }
        if (registrationDeadline != null && registrationDeadline != rsvpDeadline) {
            extras += "Registration closes on ${registrationDeadline.format(dateFormatter)}."
        }
        if (dressCode.isNotBlank()) {
            extras += "Dress code: ${dressCode.trimEnd('.')}."
        }

        return listOf(sentence1, sentence2, extras.joinToString(" "))
            .filter { it.isNotBlank() }
            .joinToString(" ")
            .trim()
    }

    /**
     * Generates a rich Calendar API event description combining summary and extracted metadata.
     */
    fun buildCalendarDescription(invitation: ParsedInvitation): String {
        val parts = mutableListOf<String>()
        if (invitation.summary.isNotBlank()) {
            parts += invitation.summary
        }
        if (invitation.description.isNotBlank() &&
            !invitation.summary.contains(invitation.description, ignoreCase = true)
        ) {
            parts += "\nDetails:\n${invitation.description}"
        }
        if (invitation.organizer.isNotBlank()) {
            parts += "Organizer: ${invitation.organizer}"
        }
        if (invitation.rsvpDeadline != null) {
            parts += "RSVP Deadline: ${DateTimeFormatters.formatDisplayDate(invitation.rsvpDeadline)}"
        } else if (invitation.rsvpDeadlineText.isNotBlank()) {
            parts += "RSVP: ${invitation.rsvpDeadlineText}"
        }
        if (invitation.registrationDeadline != null) {
            parts += "Registration Deadline: ${DateTimeFormatters.formatDisplayDate(invitation.registrationDeadline)}"
        }
        if (invitation.dressCode.isNotBlank()) {
            parts += "Dress Code: ${invitation.dressCode}"
        }
        if (invitation.contactInfo.isNotBlank()) {
            parts += "Contact: ${invitation.contactInfo}"
        }
        if (invitation.scheduleDays.isNotEmpty()) {
            val scheduleText = invitation.scheduleDays.joinToString("\n") { day ->
                val datePart = day.date?.let { " (${DateTimeFormatters.formatShortMonthDay(it)})" }.orEmpty()
                "- ${day.dayLabel}$datePart: ${day.description}"
            }
            parts += "\nSchedule:\n$scheduleText"
        }
        if (invitation.additionalInstructions.isNotBlank()) {
            parts += "Notes: ${invitation.additionalInstructions}"
        }
        parts += "\nAdded via INVI"
        return parts.joinToString("\n")
    }
}
