package com.tms.spokanenewsalerts.model

import java.time.Instant

/**
 * The National Weather Service alerts active now for Spokane County, from `meta/nws` (written by
 * the PC's nws.py every 5 minutes; an alert disappears when NWS ends it). Shown in the Now
 * timeline as Weather items with an NWS tag and an icon for their event (nwsByDay in data.js). NWS text is public domain and
 * is shown as written.
 */
data class WeatherServiceAlerts(val alerts: List<WeatherServiceAlert>) {
    /** The alerts as timeline entries, by the Spokane day each was sent. */
    fun entriesByDay(now: Instant = Instant.now()): Map<String, List<NewsAlert>> =
        alerts.map { it.timelineEntry(now) }.groupBy { it.day ?: "" }

    companion object {
        val empty = WeatherServiceAlerts(emptyList())

        fun fromFields(fields: Map<String, Any?>): WeatherServiceAlerts =
            WeatherServiceAlerts(Fields.maps(fields["alerts"]).mapNotNull(WeatherServiceAlert::fromFields))
    }
}

data class WeatherServiceAlert(
    val id: String,
    val event: String,
    val severity: String = "",
    val sent: Instant,
    val ends: Instant? = null,
    val area: String = "",
    val description: String = "",
    val instruction: String = "",
) {
    /** "Wind Advisory until 6:00 PM", or "until Wed 6:00 PM" when it ends on another day. */
    fun headline(now: Instant = Instant.now()): String {
        val ends = ends ?: return event
        val day = if (SpokaneTime.isSameDay(ends, now)) "" else "${capitalized(SpokaneTime.weekdayShort(ends))} "
        return "$event until $day${SpokaneTime.clockWithPeriod(ends)}"
    }

    /** The description, then "What to do: …" (the site's detail text). */
    val detail: String
        get() = listOf(description, if (instruction.isEmpty()) "" else "What to do: $instruction")
            .filter { it.isNotEmpty() }.joinToString("\n\n")

    val isSevere: Boolean get() = severity == "Severe" || severity == "Extreme"

    fun timelineEntry(now: Instant = Instant.now()): NewsAlert {
        val place = if (area.length > 90) "${Fields.prefix(area, 87)}…" else area
        return NewsAlert(
            id = id, category = AlertCategory.WEATHER, time = sent, label = AlertCategory.WEATHER.label,
            title = headline(now), summary = detail, source = "National Weather Service",
            isBreaking = isSevere, location = place.ifEmpty { null }, isUpdate = false,
            day = Backend.dayID(sent), tag = NewsAlert.Tag.NWS, icon = NewsAlert.Icon.forWeatherEvent(event),
        )
    }

    companion object {
        /** Null without an event name or a readable `sent` time. */
        fun fromFields(fields: Map<String, Any?>): WeatherServiceAlert? {
            fun text(key: String) = (fields[key] as? String ?: "").trim()
            if (text("event").isEmpty()) return null
            val sent = SpokaneTime.parseISO(text("sent")) ?: return null
            return WeatherServiceAlert(
                id = text("id").ifEmpty { "nws-${Fields.secondsText(sent)}" },
                event = text("event"),
                severity = text("severity"),
                sent = sent,
                ends = SpokaneTime.parseISO(text("ends")),
                area = text("area"),
                description = text("description"),
                instruction = text("instruction"),
            )
        }

        /** "WED" → "Wed" */
        private fun capitalized(word: String): String =
            word.lowercase().replaceFirstChar { it.uppercase() }
    }
}
