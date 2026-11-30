package com.tms.spokanenewsalerts.model

import java.time.Instant
import java.time.LocalDate
import java.util.Locale

/**
 * Things to do in Spokane (`meta/events`, written by the PC from venues' and organizers' own public
 * listings): concerts, games, shows, markets and festivals for the coming weeks. Each one links to
 * its page on the site it was listed on, which is its credit. (iOS `LocalEvents`; website
 * checklist 9z.)
 */
class LocalEvents(events: List<LocalEvent>, val updatedAt: Instant? = null) {
    /** Earliest first, each date of a repeating listing with an id of its own. */
    val events: List<LocalEvent> = keyed(events.sortedWith(LocalEvent.order))

    /** The event an id names: a listing's id, with or without its day (findEvent on the site). */
    fun event(id: String): LocalEvent? {
        val parts = id.split("@", limit = 2)
        val listing = parts.first()
        val day = parts.getOrNull(1)
        return events.firstOrNull { it.listingID == listing && (day == null || Backend.dayID(it.start) == day) }
    }

    override fun equals(other: Any?): Boolean = other is LocalEvents && other.events == events && other.updatedAt == updatedAt

    override fun hashCode(): Int = 31 * events.hashCode() + (updatedAt?.hashCode() ?: 0)

    override fun toString(): String = "LocalEvents(events=$events, updatedAt=$updatedAt)"

    companion object {
        val empty = LocalEvents(emptyList())

        /** Ids are "event-<hash>": how the app tells an event's screen from a story's. */
        const val idPrefix = "event-"

        /** How many days ahead the list shows before "Show later events". */
        const val nearDays = 14

        /**
         * A listing that repeats (a weekly show) comes with one id for all its dates. Each date gets
         * an `id` of its own, "<listing id>@2026-11-21" (`key` on the site); a listing with one date
         * keeps its id.
         */
        fun keyed(events: List<LocalEvent>): List<LocalEvent> {
            val uses = events.groupingBy { it.listingID }.eachCount()
            val seen = mutableSetOf<String>()
            return events.mapNotNull { event ->
                val repeats = (uses[event.listingID] ?: 0) > 1
                val keyed = event.copy(id = if (repeats) "${event.listingID}@${Backend.dayID(event.start)}" else event.listingID)
                if (seen.add(keyed.id)) keyed else null
            }
        }

        /** Firestore timestamps must already be converted. */
        fun fromFields(fields: Map<String, Any?>): LocalEvents =
            LocalEvents(Fields.maps(fields["events"]).mapNotNull(LocalEvent::fromFields), Fields.date(fields["updatedAt"]))

        /**
         * The events still listed, each on the Spokane day it starts, or today when it is already
         * running (a festival's second day). Earliest day first; days with nothing are left out.
         * [from] moves "today" later: the first day a question asked about.
         */
        fun byDay(events: List<LocalEvent>, now: Instant, from: LocalDate? = null): List<EventDay> {
            val today = maxOf(SpokaneTime.localDate(now), from ?: LocalDate.MIN)
            return events.filter { it.isCurrent(now) }
                .groupBy { maxOf(it.startDay, today) }
                .map { (day, list) -> EventDay(day, sorted(list, day)) }
                .sortedBy { it.day }
        }

        /** The events happening on one Spokane day, including ones that started before it and run through it. */
        fun on(day: LocalDate, events: List<LocalEvent>, now: Instant): List<LocalEvent> =
            sorted(events.filter { it.isCurrent(now) && it.covers(day) }, day)

        /**
         * One day's order (onDay on the site): what starts then at a set time, by time; then what
         * starts then without one; then the long ones already running.
         */
        fun sorted(events: List<LocalEvent>, day: LocalDate): List<LocalEvent> {
            fun rank(event: LocalEvent) = if (event.startDay != day) 2 else if (event.isAllDay) 1 else 0
            return events.sortedWith(compareBy<LocalEvent> { rank(it) }.then(LocalEvent.order))
        }

        /** The strip's days: today and the next thirteen. */
        fun stripDays(today: LocalDate): List<LocalDate> = (0 until nearDays).map { today.plusDays(it.toLong()) }

        /** "TODAY", "TOMORROW", then "SATURDAY, NOVEMBER 21". */
        fun heading(day: LocalDate, today: LocalDate): String = when (day) {
            today -> "TODAY"
            today.plusDays(1) -> "TOMORROW"
            else -> SpokaneTime.mastheadDate(day.atStartOfDay(SpokaneTime.zone).toInstant())
        }

        /** "1 EVENT", "12 EVENTS" */
        fun plural(count: Int): String = "$count ${if (count == 1) "EVENT" else "EVENTS"}"
    }
}

/** One day's events in the list. */
data class EventDay(val day: LocalDate, val events: List<LocalEvent>)

data class LocalEvent(
    /** The listing's id in `meta/events`: what statistics carry. A listing that repeats has one for all its dates. */
    val listingID: String,
    val title: String,
    val start: Instant,
    /** null when the listing gives no end. */
    val end: Instant? = null,
    /**
     * The listing gives a day but no time ("date-only": its own page has the times). Its `end`,
     * when it has one, is its last day.
     */
    val isAllDay: Boolean = false,
    /** "Knitting Factory" */
    val venue: String = "",
    /** "919 W Sprague Ave, Spokane" */
    val address: String? = null,
    val kind: EventKind = EventKind.COMMUNITY,
    /** The site it was listed on, by name: "Visit Spokane". */
    val source: String = "",
    /** The event's own page on that site. */
    val url: String? = null,
    val location: RoadAlert.Location? = null,
    /** The start of the listing's own description, when it has one. */
    val details: String = "",
    /** "Free", "$25", "$15–$40" */
    val price: String? = null,
    /** Tells this date from the listing's other dates (see [LocalEvents.keyed]); the listing's id when it has only one. */
    val id: String = listingID,
) {
    /** The Spokane day it starts on. */
    val startDay: LocalDate get() = SpokaneTime.localDate(start)

    /**
     * The last Spokane day it is listed on (`endDay` on the site). Only a date-only listing runs
     * past its first day; a late show that ends after midnight still belongs to the day it starts.
     */
    val lastDay: LocalDate
        get() = if (isAllDay && end != null) maxOf(SpokaneTime.localDate(end), startDay) else startDay

    /** Runs on more than one Spokane day. */
    val isMultiDay: Boolean get() = lastDay > startDay

    fun covers(day: LocalDate): Boolean = startDay <= day && day <= lastDay

    /** Still listed: through its last day, as on the site (tonight's concert stays on today's list all day). */
    fun isCurrent(now: Instant): Boolean = lastDay >= SpokaneTime.localDate(now)

    /**
     * The mono line over the title (eventWhen on the site): "7:00 PM–9:00 PM · MUSIC",
     * "THROUGH NOV 22 · ARTS & THEATER", and just "COMMUNITY" for a date-only listing of one day.
     */
    val metaLine: String get() = listOf(timeLabel, kind.label.uppercase(Locale.US)).filter { it.isNotEmpty() }.joinToString(" · ")

    /** Empty for a date-only listing of one day: it gives no time, so none is shown. */
    val timeLabel: String
        get() = when {
            isAllDay -> if (isMultiDay) "THROUGH ${SpokaneTime.shortDate(lastDayStart)}" else ""
            end == null -> SpokaneTime.clockWithPeriod(start)
            else -> "${SpokaneTime.clockWithPeriod(start)}–${SpokaneTime.clockWithPeriod(end)}"
        }

    /** The line under the title: "Knitting Factory · $25". */
    val placeLine: String get() = listOf(venue, price ?: "").filter { it.isNotEmpty() }.joinToString(" · ")

    /** The event's screen: "Saturday, November 21 · 7:00 PM to 10:00 PM", "Friday, November 20 to Sunday, November 22". */
    val whenLine: String
        get() {
            val day = SpokaneTime.weekdayDate(start)
            return when {
                isAllDay -> if (isMultiDay) "$day to ${SpokaneTime.weekdayDate(lastDayStart)}" else day
                end == null -> "$day · ${SpokaneTime.clockWithPeriod(start)}"
                else -> "$day · ${SpokaneTime.clockWithPeriod(start)} to ${SpokaneTime.clockWithPeriod(end)}"
            }
        }

    /** A date-only listing with a page of its own: the times are there. */
    val timesAreOnItsPage: Boolean get() = isAllDay && url != null

    /** A street address, not a listing's stray line: one with a number in it (plainAddress on the site). */
    val streetAddress: String? get() = address?.takeIf { text -> text.any { it.isDigit() } }

    /** The venue, then its street address: two lines on the event's screen, one in a calendar entry. */
    val whereLines: List<String> get() = listOf(venue, streetAddress ?: "").filter { it.isNotEmpty() }

    /** Search: the title, place, kind and description. `needle` is already lowercased. */
    fun matches(needle: String): Boolean =
        needle.isEmpty() || "$title $venue ${address ?: ""} ${kind.label} $details".lowercase(Locale.US).contains(needle)

    /**
     * When the phone's calendar entry ends: the listing's end (its last day when it is date-only),
     * or two hours in when it gives none.
     */
    val calendarEnd: Instant get() = if (isAllDay) lastDayStart else end ?: start.plusSeconds(2 * 3600)

    /**
     * What to look up in a maps app: the venue (or the title) at the spot when the listing has one,
     * else the venue and its street address. Null when it has neither (mapsQuery on the site).
     */
    val mapsQuery: String?
        get() = when {
            location != null -> venue.ifEmpty { title }
            streetAddress != null -> listOf(venue, streetAddress ?: "").filter { it.isNotEmpty() }.joinToString(" ")
            else -> null
        }

    /** The event on the website, which is what Share sends (as a story's Share does). */
    val siteURL: String get() = "${Backend.siteURL}?event=$id"

    private val lastDayStart: Instant get() = lastDay.atStartOfDay(SpokaneTime.zone).toInstant()

    companion object {
        /** Earliest first; on the same day, all-day events after the timed ones. */
        val order: Comparator<LocalEvent> = compareBy<LocalEvent> { it.startDay }
            .thenBy { it.isAllDay }
            .thenBy { it.start }
            .thenBy(String.CASE_INSENSITIVE_ORDER) { it.title }

        /** Firestore timestamps must already be converted. Null without a title, an id or a start. */
        fun fromFields(fields: Map<String, Any?>): LocalEvent? {
            fun text(key: String) = Fields.text(fields[key]) ?: ""
            fun date(key: String) = Fields.date(fields[key]) ?: SpokaneTime.parseISO(text(key))
            val title = text("title")
            val id = text("id")
            val start = date("start") ?: return null
            if (title.isEmpty() || id.isEmpty()) return null
            return LocalEvent(
                listingID = if (id.startsWith(LocalEvents.idPrefix)) id else LocalEvents.idPrefix + id,
                title = title,
                start = start,
                // An end before the start is a bad listing: read it as having none.
                end = date("end")?.takeIf { it > start },
                isAllDay = fields["allDay"] as? Boolean ?: false,
                venue = text("venue"),
                address = text("address").ifEmpty { null },
                kind = EventKind.fromRaw(text("kind").lowercase(Locale.US)) ?: EventKind.COMMUNITY,
                source = text("source"),
                // Only web addresses open: the link goes straight to the browser.
                url = Fields.webURL(fields["url"]),
                location = RoadAlert.Location.of(Fields.double(fields["lat"]), Fields.double(fields["lng"])),
                details = text("description"),
                price = text("price").ifEmpty { null },
            )
        }
    }
}

/** What kind of event it is (`kind` in `meta/events`). Anything unrecognized is Community. */
enum class EventKind(val rawValue: String, val label: String) {
    MUSIC("music", "Music"), SPORTS("sports", "Sports"), ARTS("arts", "Arts & theater"),
    FAMILY("family", "Family"), FOOD("food", "Food & drink"), COMMUNITY("community", "Community");

    companion object {
        fun fromRaw(rawValue: String?): EventKind? = entries.firstOrNull { it.rawValue == rawValue }
    }
}
