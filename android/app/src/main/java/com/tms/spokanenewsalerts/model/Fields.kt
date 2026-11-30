package com.tms.spokanenewsalerts.model

import java.math.BigDecimal
import java.time.Instant
import java.time.OffsetDateTime
import java.time.format.DateTimeFormatter
import java.time.format.DateTimeFormatterBuilder
import java.util.Date

/**
 * Reading values out of a Firestore document's `Map<String, Any?>`. Timestamps must already be
 * converted (to [Instant] or [Date]) by the data layer, at every depth, so nothing here knows Firebase.
 */
internal object Fields {
    /** A trimmed, non-empty string, or null. */
    fun text(value: Any?): String? = (value as? String)?.trim()?.takeIf { it.isNotEmpty() }

    fun int(value: Any?): Int? = (value as? Number)?.toInt()

    fun double(value: Any?): Double? = (value as? Number)?.toDouble()

    /** IDs arrive as strings ("450") but may be numbers. */
    fun identifier(value: Any?): String? = if (value is Number) numberString(value) else text(value)

    /** 450 and 450.0 both read "450". */
    fun numberString(number: Number): String = when (number) {
        is Double, is Float -> {
            val double = number.toDouble()
            if (double == Math.floor(double) && !double.isInfinite() && Math.abs(double) < 1e18) double.toLong().toString()
            else BigDecimal(double.toString()).toPlainString()
        }
        else -> number.toString()
    }

    /** A time the data layer already converted: [Instant] or [Date]. */
    fun date(value: Any?): Instant? = when (value) {
        is Instant -> value
        is Date -> value.toInstant()
        else -> null
    }

    /**
     * A time in any form the pipeline has used: a converted timestamp, epoch seconds or
     * milliseconds, or an ISO 8601 string with an offset.
     */
    fun anyDate(value: Any?): Instant? = when (value) {
        is Instant -> value
        is Date -> value.toInstant()
        is Number -> {
            val seconds = value.toDouble()
            if (seconds.isNaN() || seconds.isInfinite()) null
            else Instant.ofEpochMilli(Math.round(if (seconds > 100_000_000_000.0) seconds else seconds * 1000))
        }
        is String -> offsetISO(value)
        else -> null
    }

    private val compactOffset: DateTimeFormatter = DateTimeFormatterBuilder()
        .append(DateTimeFormatter.ISO_LOCAL_DATE_TIME).appendOffset("+HHmm", "Z").toFormatter()

    /** "2026-10-14T15:25:05Z", "2026-10-14T08:25:05.123-07:00": a full date and time with its offset. */
    fun offsetISO(string: String): Instant? =
        try {
            OffsetDateTime.parse(string).toInstant()
        } catch (_: Exception) {
            try {
                OffsetDateTime.parse(string, compactOffset).toInstant()
            } catch (_: Exception) {
                null
            }
        }

    /** A map with string keys, or null. */
    @Suppress("UNCHECKED_CAST")
    fun map(value: Any?): Map<String, Any?>? {
        val map = value as? Map<*, *> ?: return null
        return if (map.keys.all { it is String }) map as Map<String, Any?> else null
    }

    /** A list of maps; anything else (or a list holding something else) reads as empty. */
    fun maps(value: Any?): List<Map<String, Any?>> {
        val list = value as? List<*> ?: return emptyList()
        return list.map { map(it) ?: return emptyList() }
    }

    private val scheme = Regex("^([A-Za-z][A-Za-z0-9+.\\-]*):")

    /** Only web links are opened: the string when it is an http or https address. */
    fun webURL(value: Any?, anyCase: Boolean = true): String? {
        val string = text(value) ?: return null
        if (string.any { it.isWhitespace() }) return null
        val found = scheme.find(string)?.groupValues?.get(1) ?: return null
        val name = if (anyCase) found.lowercase() else found
        return if (name == "https" || name == "http") string else null
    }

    /** Seconds since 1970 written as Swift writes a Double ("1791991505.0"), for ids built from a time. */
    fun secondsText(instant: Instant): String {
        val seconds = instant.epochSecond + instant.nano / 1e9
        val plain = BigDecimal(seconds.toString()).toPlainString()
        return if (plain.contains('.')) plain else "$plain.0"
    }

    /** At most `count` characters, never cutting a surrogate pair in half. */
    fun prefix(string: String, count: Int): String =
        if (string.codePointCount(0, string.length) <= count) string
        else string.substring(0, string.offsetByCodePoints(0, count))

    /** Trims spaces and tabs, not line breaks. */
    fun trimSpaces(string: String): String =
        string.trim { it == '\t' || Character.getType(it) == Character.SPACE_SEPARATOR.toInt() }

    /** Rounds half away from zero, as the iOS app does. */
    fun rounded(value: Double): Long =
        if (value < 0) -Math.floor(-value + 0.5).toLong() else Math.floor(value + 0.5).toLong()
}
