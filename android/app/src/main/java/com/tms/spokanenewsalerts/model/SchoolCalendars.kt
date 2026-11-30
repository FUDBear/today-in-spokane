package com.tms.spokanenewsalerts.model

import java.time.Instant
import java.util.Locale

/**
 * Spokane Public Schools calendars (schools.py on the PC): the list of schools in `meta/schools`
 * and each school's events in `schools/{id}`. Titles, times and places only.
 */
data class School(val id: Int, val name: String, val level: Level) {
    enum class Level(val rawValue: String) {
        HIGH("High"), MIDDLE("Middle"), ELEMENTARY("Elementary"), OTHER("Other");

        companion object {
            fun fromRaw(rawValue: String?): Level? = entries.firstOrNull { it.rawValue == rawValue }
        }
    }

    /** "Ferris" for "Ferris High School" (shortSchool in App.jsx). */
    val shortName: String get() = name.replace(schoolSuffix, "")

    companion object {
        private val schoolSuffix = Regex(" (Elementary|Middle|High) School$| Elementary$")

        /** Null without a numeric id or a name. */
        fun fromFields(fields: Map<String, Any?>): School? {
            val id = Fields.int(fields["id"]) ?: return null
            val name = (fields["name"] as? String)?.let(Fields::trimSpaces)?.takeIf { it.isNotEmpty() } ?: return null
            return School(id, name, Level.fromRaw(fields["level"] as? String) ?: Level.OTHER)
        }

        /** `meta/schools`. */
        fun list(fields: Map<String, Any?>): List<School> = Fields.maps(fields["schools"]).mapNotNull(::fromFields)
    }
}

data class SchoolEvent(
    val id: String,
    val title: String,
    val start: Instant,
    val end: Instant? = null,
    val allDay: Boolean = false,
    val place: String = "",
    val kind: Kind,
    val sport: String = "",
    /** Filled in when events from several schools are listed together. */
    val school: String = "",
) {
    enum class Kind(val rawValue: String) {
        GAME("game"), PRACTICE("practice"), SCHEDULE("schedule"), EVENT("event");

        companion object {
            fun fromRaw(rawValue: String?): Kind? = entries.firstOrNull { it.rawValue == rawValue }
        }
    }

    /** Not over yet as of the start of `today` (the site keeps events ending today or later). */
    fun isCurrent(today: Instant): Boolean =
        SpokaneTime.startOfDay(end ?: start) >= SpokaneTime.startOfDay(today)

    /** `needle` is already lowercased. */
    fun matches(needle: String): Boolean =
        needle.isEmpty() || "$title $school $place".lowercase().contains(needle)

    /** "ALL DAY" or "4:15 PM" */
    val timeText: String get() = if (allDay) "ALL DAY" else SpokaneTime.clockWithPeriod(start)

    /** "THURSDAY · 4:15 PM · FERRIS · SOFTBALL" on Scores. */
    val gameLine: String
        get() = listOfNotNull(
            SpokaneTime.weekday(start), timeText,
            if (school.isEmpty()) null else School(0, school, School.Level.OTHER).shortName.uppercase(Locale.US),
            if (sport.isEmpty()) null else sport.uppercase(Locale.US),
        ).joinToString(" · ")

    companion object {
        /** Null without a title or a readable `start` (an ISO string). */
        fun fromFields(fields: Map<String, Any?>): SchoolEvent? {
            val title = (fields["title"] as? String)?.let(Fields::trimSpaces)?.takeIf { it.isNotEmpty() } ?: return null
            val start = (fields["start"] as? String)?.let(SpokaneTime::parseISO) ?: return null
            return SchoolEvent(
                id = fields["id"] as? String ?: "${Fields.secondsText(start)}-$title",
                title = title,
                start = start,
                end = (fields["end"] as? String)?.let(SpokaneTime::parseISO),
                allDay = fields["allDay"] as? Boolean ?: false,
                place = fields["place"] as? String ?: "",
                kind = Kind.fromRaw(fields["kind"] as? String) ?: Kind.EVENT,
                sport = fields["sport"] as? String ?: "",
            )
        }

        /** `schools/{id}`. */
        fun list(fields: Map<String, Any?>): List<SchoolEvent> = Fields.maps(fields["events"]).mapNotNull(::fromFields)

        /**
         * The picked schools' current events, each tagged with its school's name, earliest first.
         * `events` holds each loaded school's calendar by school id; `names` maps ids to names.
         */
        fun upcoming(picked: List<Int>, events: Map<Int, List<SchoolEvent>>, names: Map<Int, String>, today: Instant): List<SchoolEvent> =
            picked.flatMap { id -> (events[id] ?: emptyList()).map { it.copy(school = names[id] ?: "") } }
                .filter { it.isCurrent(today) }
                .sortedBy { it.start }
    }
}

/**
 * The picked schools' events as Now timeline entries (schoolsByDay in the site's data.js). Each is
 * posted at 6 AM Spokane time on its day, or at its start if that is earlier, and appears only
 * once that time has come, so tonight's dance shows up this morning. Practices are left out.
 */
object SchoolTimeline {
    const val idPrefix = "school-"

    /** Posted at 6 AM, before school starts. */
    const val postingHour = 6

    /**
     * Entries by Spokane day ID, for the schools in `picked` whose calendars have loaded.
     * `names` maps a school id to its name (`meta/schools`).
     */
    fun entriesByDay(
        picked: List<Int>, events: Map<Int, List<SchoolEvent>>, names: Map<Int, String>, now: Instant = Instant.now(),
    ): Map<String, List<NewsAlert>> {
        val byDay = LinkedHashMap<String, MutableList<NewsAlert>>()
        for (id in picked) {
            val school = names[id] ?: ""
            for (event in events[id] ?: emptyList()) {
                val entry = entry(event, id, school) ?: continue
                if (entry.time > now) continue
                byDay.getOrPut(entry.day ?: Backend.dayID(entry.time)) { mutableListOf() }.add(entry)
            }
        }
        return byDay
    }

    /** Null for practices. */
    fun entry(event: SchoolEvent, schoolID: Int, school: String): NewsAlert? {
        val label = when (event.kind) {
            SchoolEvent.Kind.PRACTICE -> return null
            SchoolEvent.Kind.GAME -> if (event.sport.isEmpty()) "GAME" else event.sport.uppercase(Locale.US)
            SchoolEvent.Kind.SCHEDULE -> "SCHEDULE"
            SchoolEvent.Kind.EVENT -> "SCHOOL EVENT"
        }
        val start = event.start
        val posted = SpokaneTime.at(postingHour, start)
        val time = if (!event.allDay && start < posted) start else posted
        // All-day events end at the next midnight; several days long, say through which day.
        val lastDay = if (event.allDay) event.end?.minusSeconds(1) else null
        val runsLonger = lastDay?.let { !SpokaneTime.isSameDay(it, start) } ?: false
        var whenText = "ALL DAY"
        if (!event.allDay) {
            whenText = SpokaneTime.clockWithPeriod(start)
            val end = event.end
            if (end != null && end > start && SpokaneTime.isSameDay(end, start)) {
                whenText += " TO ${SpokaneTime.clockWithPeriod(end)}"
            }
        }
        val summary = listOfNotNull(
            school.ifEmpty { null },
            if (runsLonger) "Through ${SpokaneTime.weekdayDate(lastDay)}" else null,
        ).joinToString(" · ")
        return NewsAlert(
            id = "$idPrefix$schoolID-${event.id}", category = AlertCategory.SCHOOLS, time = time,
            label = AlertCategory.SCHOOLS.label, title = event.title, summary = summary, isBreaking = false,
            location = event.place.ifEmpty { null }, isUpdate = false, day = Backend.dayID(start),
            tag = NewsAlert.Tag.SCHOOL, ownMeta = "$whenText · $label",
            // A game shows its sport's icon on the Schools colour.
            icon = if (event.kind == SchoolEvent.Kind.GAME) NewsAlert.Icon.forSport(event.sport) else null,
        )
    }
}
