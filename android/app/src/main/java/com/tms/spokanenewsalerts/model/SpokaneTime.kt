package com.tms.spokanenewsalerts.model

import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * Dates are always shown in Spokane's time zone: the timeline is about Spokane's day, wherever
 * the phone happens to be.
 */
object SpokaneTime {
    val zone: ZoneId = ZoneId.of("America/Los_Angeles")

    /** The Spokane calendar day containing `date`. */
    fun localDate(date: Instant): LocalDate = date.atZone(zone).toLocalDate()

    fun startOfDay(date: Instant): Instant = localDate(date).atStartOfDay(zone).toInstant()

    fun isSameDay(a: Instant, b: Instant): Boolean = localDate(a) == localDate(b)

    /** The start of the Spokane day `days` after (negative: before) the day containing `date`. */
    fun addingDays(days: Int, date: Instant): Instant =
        localDate(date).plusDays(days.toLong()).atStartOfDay(zone).toInstant()

    /** "9:35" */
    fun clock(date: Instant): String = clockFormatter.format(date)

    /** "9:35 PM", where the day part matters (reports span two days; school events, any hour). */
    fun clockWithPeriod(date: Instant): String = clockPeriodFormatter.format(date)

    /** "7 AM" */
    fun hour(date: Instant): String = hourFormatter.format(date)

    /** "THURSDAY, OCTOBER 8" */
    fun mastheadDate(date: Instant): String = mastheadFormatter.format(date).uppercase(Locale.US)

    /** "Thursday, November 5" */
    fun weekdayDate(date: Instant): String = mastheadFormatter.format(date)

    /** 6:00 AM (or any hour) on the Spokane day of `date`. */
    fun at(hour: Int, on: Instant): Instant =
        try {
            localDate(on).atTime(hour, 0).atZone(zone).toInstant()
        } catch (_: Exception) {
            startOfDay(on)
        }

    /** "OCT 8" */
    fun shortDate(date: Instant): String = shortDateFormatter.format(date).uppercase(Locale.US)

    /** "TUE" */
    fun weekdayShort(date: Instant): String = weekdayShortFormatter.format(date).uppercase(Locale.US)

    /** "THURSDAY" */
    fun weekday(date: Instant): String = weekdayFormatter.format(date).uppercase(Locale.US)

    /**
     * Parses the pipeline's ISO strings: with or without an offset (no offset means Spokane time),
     * with or without fractional seconds, or a bare date (taken as noon that day).
     */
    fun parseISO(string: String): Instant? {
        Fields.offsetISO(string)?.let { return it }
        try {
            return LocalDateTime.parse(string).atZone(zone).toInstant()
        } catch (_: Exception) {
        }
        return try {
            LocalDate.parse(string).atTime(12, 0).atZone(zone).toInstant()
        } catch (_: Exception) {
            null
        }
    }

    private val clockFormatter = formatter("h:mm")
    private val clockPeriodFormatter = formatter("h:mm a")
    private val hourFormatter = formatter("h a")
    private val mastheadFormatter = formatter("EEEE, MMMM d")
    private val shortDateFormatter = formatter("MMM d")
    private val weekdayShortFormatter = formatter("EEE")
    private val weekdayFormatter = formatter("EEEE")

    private fun formatter(pattern: String): DateTimeFormatter =
        DateTimeFormatter.ofPattern(pattern, Locale.US).withZone(zone)
}
