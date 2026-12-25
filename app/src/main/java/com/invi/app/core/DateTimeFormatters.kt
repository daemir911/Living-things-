package com.invi.app.core

import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale

object DateTimeFormatters {
    const val DEFAULT_TIMEZONE_ID = "Asia/Kolkata"

    private val displayDate: DateTimeFormatter =
        DateTimeFormatter.ofPattern("EEE, d MMM yyyy", Locale.ENGLISH)

    private val longDate: DateTimeFormatter =
        DateTimeFormatter.ofPattern("EEEE, d MMMM yyyy", Locale.ENGLISH)

    private val displayTime: DateTimeFormatter =
        DateTimeFormatter.ofPattern("h:mm a", Locale.ENGLISH)

    private val isoDate: DateTimeFormatter = DateTimeFormatter.ISO_LOCAL_DATE

    private val isoTime: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm", Locale.ENGLISH)

    private val monthDay: DateTimeFormatter =
        DateTimeFormatter.ofPattern("d MMM", Locale.ENGLISH)

    fun formatDisplayDate(date: LocalDate?): String = date?.format(displayDate) ?: "Date needed"

    fun formatLongDate(date: LocalDate?): String = date?.format(longDate) ?: "Date not detected"

    fun formatDisplayTime(time: LocalTime?): String = time?.format(displayTime) ?: "Time not set"

    fun formatShortMonthDay(date: LocalDate): String = date.format(monthDay)

    fun formatIsoDate(date: LocalDate?): String = date?.format(isoDate).orEmpty()

    fun parseIsoDate(raw: String?): LocalDate? =
        raw?.takeIf { it.isNotBlank() }?.let { runCatching { LocalDate.parse(it, isoDate) }.getOrNull() }

    fun formatIsoTime(time: LocalTime?): String = time?.format(isoTime).orEmpty()

    fun parseIsoTime(raw: String?): LocalTime? =
        raw?.takeIf { it.isNotBlank() }?.let { runCatching { LocalTime.parse(it, isoTime) }.getOrNull() }

    fun toRfc3339(date: LocalDate, time: LocalTime, timeZoneId: String): String {
        val zone = runCatching { ZoneId.of(timeZoneId) }.getOrElse { ZoneId.of(DEFAULT_TIMEZONE_ID) }
        return ZonedDateTime.of(LocalDateTime.of(date, time), zone)
            .format(DateTimeFormatter.ISO_OFFSET_DATE_TIME)
    }

    fun formatInstant(epochMillis: Long, timeZoneId: String = DEFAULT_TIMEZONE_ID): String {
        val zone = runCatching { ZoneId.of(timeZoneId) }.getOrElse { ZoneId.of(DEFAULT_TIMEZONE_ID) }
        val zdt = Instant.ofEpochMilli(epochMillis).atZone(zone)
        return "${zdt.format(displayDate)} at ${zdt.format(displayTime)}"
    }

    fun parseGoogleDateTime(dateTimeStr: String?, dateStr: String?, fallbackZone: String): Pair<LocalDate?, LocalTime?> {
        if (!dateTimeStr.isNullOrBlank()) {
            val zone = runCatching { ZoneId.of(fallbackZone) }.getOrElse { ZoneId.systemDefault() }
            val zoned = runCatching { ZonedDateTime.parse(dateTimeStr).withZoneSameInstant(zone) }.getOrNull()
            if (zoned != null) return zoned.toLocalDate() to zoned.toLocalTime()
            val ldt = runCatching { LocalDateTime.parse(dateTimeStr) }.getOrNull()
            if (ldt != null) return ldt.toLocalDate() to ldt.toLocalTime()
        }
        if (!dateStr.isNullOrBlank()) {
            return parseIsoDate(dateStr) to null
        }
        return null to null
    }
}
