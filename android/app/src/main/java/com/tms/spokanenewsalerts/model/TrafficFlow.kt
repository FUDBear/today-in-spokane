package com.tms.spokanenewsalerts.model

import java.time.Instant

/**
 * Freeway slowdowns from WSDOT's road sensors on I-90, US 195 and the North Spokane Corridor, from
 * `meta/traffic` (written by the PC's traffic_flow.py every 3 minutes). An event's text and stretch
 * change while it lasts, and it stays listed for 36 hours after it clears. Shown in the Now
 * timeline as Traffic entries with a speedometer icon (trafficByDay in data.js).
 */
data class TrafficFlow(val events: List<TrafficSlowdown>) {
    /** The slowdowns as timeline entries, by the Spokane day each started. */
    val entriesByDay: Map<String, List<NewsAlert>>
        get() = events.map { it.timelineEntry }.groupBy { it.day ?: "" }

    companion object {
        val empty = TrafficFlow(emptyList())

        /** Shown when a slowdown is opened (FLOW_NOTE in data.js). */
        const val note = "From WSDOT's road sensors, which rate traffic every few minutes as wide open, moderate, heavy " +
            "or stop-and-go. This entry follows the slowdown while it lasts."

        /** Credited on the story screen. */
        const val source = "WSDOT road sensors"

        /** Saved slowdowns are recognized by their ID. */
        const val idPrefix = "flow-"

        fun fromFields(fields: Map<String, Any?>): TrafficFlow =
            TrafficFlow(Fields.maps(fields["events"]).mapNotNull(TrafficSlowdown::fromFields))
    }
}

data class TrafficSlowdown(
    val id: String,
    /** "Stop-and-go traffic on I-90 eastbound from Monroe Street to Division Street" */
    val text: String,
    val road: String = "",
    val direction: String = "",
    /** `heavy` or `stop_and_go`: how it is now. */
    val level: String = "",
    /** `heavy` or `stop_and_go`: the worst it has been. */
    val worst: String = "",
    val started: Instant,
    /** Null while it lasts. */
    val ended: Instant? = null,
    /** The one sensor, when the slowdown is at a single spot. */
    val location: RoadAlert.Location? = null,
    /** The slow stretch as encoded polylines (see [StreetLine]). */
    val line: List<String> = emptyList(),
) {
    /** How it stands: the first line of the story text and the row's preview. */
    val status: String
        get() = ended?.let { "Cleared about ${SpokaneTime.clockWithPeriod(it)}. Traffic was ${how(worst)} at its worst." }
            ?: "Still ${how(level)} as of the latest reading. Slow since ${SpokaneTime.clockWithPeriod(started)}."

    val timelineEntry: NewsAlert
        get() = NewsAlert(
            id = id, category = AlertCategory.TRAFFIC, time = started, label = AlertCategory.TRAFFIC.label, title = text,
            summary = "$status\n\n${TrafficFlow.note}", source = TrafficFlow.source, isBreaking = false,
            location = "$road $direction".trim().ifEmpty { null }, isUpdate = false, day = Backend.dayID(started),
            tag = NewsAlert.Tag.FLOW, coordinate = location,
            streetLine = if (location == null && line.isNotEmpty()) line else null,
            icon = NewsAlert.Icon.CONGESTION,
        )

    companion object {
        private fun how(level: String) = if (level == "stop_and_go") "stop-and-go" else "heavy"

        /** `started` and `ended` are ISO strings; `ended` is "" while it lasts. Null without text or a start. */
        fun fromFields(fields: Map<String, Any?>): TrafficSlowdown? {
            fun text(key: String) = (fields[key] as? String ?: "").trim()
            fun time(key: String) = (fields[key] as? String)?.let(SpokaneTime::parseISO) ?: Fields.date(fields[key])
            if (text("text").isEmpty()) return null
            val started = time("started") ?: return null
            return TrafficSlowdown(
                id = text("id").ifEmpty { "${TrafficFlow.idPrefix}${Fields.secondsText(started)}" },
                text = text("text"),
                road = text("road"),
                direction = text("direction"),
                level = text("level"),
                worst = text("worst"),
                started = started,
                ended = time("ended"),
                location = RoadAlert.Location.of(Fields.double(fields["lat"]), Fields.double(fields["lng"])),
                line = (fields["line"] as? List<*> ?: emptyList<Any?>()).filterIsInstance<String>().filter { it.isNotEmpty() },
            )
        }
    }
}
