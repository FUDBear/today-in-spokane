package com.tms.spokanenewsalerts.model

import java.time.Instant

/**
 * What the Now timeline shows. Alerts that arrive while the reader is scrolled down are held
 * back and counted for the "N new alerts" pill instead of shifting the content they're reading.
 * Immutable: [receive] and [showPending] return the next feed.
 */
data class TimelineFeed(
    val visible: List<NewsAlert> = emptyList(),
    private val held: List<NewsAlert>? = null,
) {
    val pendingCount: Int get() = held?.let { it.size - visible.size } ?: 0

    fun receive(latest: List<NewsAlert>, holdNewArrivals: Boolean): TimelineFeed {
        val known = visible.map { it.id }.toSet()
        val stillVisible = latest.filter { it.id in known }
        return if (holdNewArrivals && stillVisible.isNotEmpty() && stillVisible.size < latest.size) {
            // Edits and removals to rows already on screen still apply right away.
            TimelineFeed(stillVisible, latest)
        } else {
            TimelineFeed(latest, null)
        }
    }

    fun showPending(): TimelineFeed = held?.let { TimelineFeed(it, null) } ?: this

    companion object {
        /** "7 ALERTS SINCE 7 AM", counted from the hour of the day's first alert; "0 ALERTS TODAY". */
        fun countLabel(alerts: List<NewsAlert>): String {
            val earliest = alerts.minOfOrNull { it.time } ?: return "${plural(0)} TODAY"
            return "${plural(alerts.size)} SINCE ${SpokaneTime.hour(earliest)}"
        }

        /** "1 ALERT", "3 ALERTS" */
        fun plural(count: Int): String = "$count ${if (count == 1) "ALERT" else "ALERTS"}"

        /** The pill over the timeline: "1 new alert", "3 new alerts". */
        fun pendingLabel(count: Int): String = if (count == 1) "1 new alert" else "$count new alerts"

        /** An earlier day's heading: "YESTERDAY", then "MONDAY, OCTOBER 12" for older days. */
        fun heading(date: Instant, today: Instant): String =
            if (SpokaneTime.isSameDay(date, SpokaneTime.addingDays(-1, today))) "YESTERDAY" else SpokaneTime.mastheadDate(date)
    }
}

/**
 * The days of the timeline, as plain functions over what the repositories read: one `days/{id}`
 * document per Spokane day, with scanner reports, NWS alerts, school events and final scores
 * mixed into each day's stories (as on the site).
 */
object DayAlerts {
    /**
     * A `days/{dayID}` document's alerts, newest first, each stamped with its day. An entry without
     * an id gets "<dayID>-<index>"; a repeated id keeps its first entry. A document that doesn't
     * exist yet (nothing posted that day) decodes as empty. Timestamps must already be converted.
     */
    fun decode(data: Map<String, Any?>?, dayID: String): List<NewsAlert> =
        Fields.maps(data?.get(Backend.dayAlertsField))
            .mapIndexedNotNull { index, entry -> NewsAlert.fromFields(entry, fallbackID = "$dayID-$index")?.copy(day = dayID) }
            .distinctBy { it.id }
            .sortedByDescending { it.time }

    /**
     * Each loaded day's stories with that day's extras (reports, NWS alerts, school entries,
     * finals), newest first. A day stays missing (loading) until its stories have arrived.
     */
    fun merged(storiesByDay: Map<String, List<NewsAlert>>, vararg extras: Map<String, List<NewsAlert>>): Map<String, List<NewsAlert>> =
        storiesByDay.mapValues { (day, stories) ->
            (stories + extras.flatMap { it[day] ?: emptyList() }).sortedByDescending { it.time }
        }

    /** Yesterday, then any earlier days opened with "Show an earlier day" (`extraDays` of them), as day starts. */
    fun earlierDays(day: Instant, extraDays: Int): List<Instant> =
        (1..(1 + extraDays)).map { SpokaneTime.addingDays(-it, day) }
}
