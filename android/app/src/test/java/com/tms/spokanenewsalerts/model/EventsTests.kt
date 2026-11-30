package com.tms.spokanenewsalerts.model

import java.time.Instant
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** The Events tab: reading `meta/events`, which day an event is listed on, and the lines it shows (the iOS EventsTests). */
class EventsTests {
    /** Noon on Thursday, November 19, 2026 in Spokane. */
    private val now: Instant = SpokaneTime.parseISO("2026-11-19T12:00:00")!!
    private val today: LocalDate = SpokaneTime.localDate(now)

    private fun at(day: Int, hour: Int, minute: Int = 0): Instant = SpokaneTime.at(hour, SpokaneTime.addingDays(day, now)).plusSeconds(minute * 60L)
    private fun day(offset: Long): LocalDate = today.plusDays(offset)

    @Test fun readsTheDocument() {
        val events = LocalEvents.fromFields(mapOf(
            "updatedAt" to now,
            "events" to listOf(
                mapOf(
                    "id" to "event-abc", "title" to " Chiefs vs. Americans ", "start" to at(0, 19, 5), "venue" to "Spokane Arena",
                    "address" to "720 W Mallon Ave, Spokane", "kind" to "sports", "source" to "Spokane Arena",
                    "url" to "https://www.spokanearena.com/event", "lat" to 47.6661, "lng" to -117.4202, "price" to "$15–$40", "description" to "Hockey.",
                ),
                // ISO text instead of a timestamp, an unknown kind, an id without the prefix, an end before the start.
                mapOf(
                    "id" to "xyz", "title" to "Winter Market", "start" to "2026-11-21T10:00:00-08:00", "end" to "2026-11-21T09:00:00-08:00",
                    "kind" to "market", "url" to "javascript:alert(1)", "allDay" to true,
                ),
                mapOf("id" to "event-untitled", "title" to "", "start" to at(1, 10)),
                mapOf("id" to "event-undated", "title" to "No date"),
            ),
        ))
        assertEquals(listOf("event-abc", "event-xyz"), events.events.map { it.id })
        assertEquals(now, events.updatedAt)

        val game = events.events.first()
        assertEquals("Chiefs vs. Americans", game.title)
        assertEquals(EventKind.SPORTS, game.kind)
        assertEquals("Spokane Arena · $15–$40", game.placeLine)
        assertEquals(listOf("Spokane Arena", "720 W Mallon Ave, Spokane"), game.whereLines)
        assertEquals(47.6661, game.location!!.latitude, 0.0)
        assertEquals("Hockey.", game.details)
        assertFalse(game.isAllDay)

        val market = events.events.last()
        assertEquals("an unknown kind is Community", EventKind.COMMUNITY, market.kind)
        assertNull("only web addresses open", market.url)
        assertNull("an end before the start is ignored", market.end)
        assertTrue(market.isAllDay)
        assertNull(market.location)
    }

    @Test fun aMissingDocumentIsEmpty() {
        assertEquals(LocalEvents.empty, LocalEvents.fromFields(emptyMap()))
    }

    @Test fun eventsAreListedOnTheirDayAndRunningOnesToday() {
        val concert = LocalEvent("event-1", "Concert", at(0, 20), end = at(0, 23))
        val earlier = LocalEvent("event-2", "Lunch talk", at(0, 9), end = at(0, 10))          // over by noon
        val dateOnly = LocalEvent("event-3", "Art walk", at(0, 0), isAllDay = true)
        // A date-only listing's end is its last day (midnight as that day starts).
        val festival = LocalEvent("event-4", "Festival", at(-1, 0), end = at(1, 0), isAllDay = true)
        val yesterday = LocalEvent("event-5", "Gone", at(-1, 19))
        val saturday = LocalEvent("event-6", "Market", at(2, 10), end = at(2, 15))

        val days = LocalEvents.byDay(listOf(saturday, yesterday, festival, dateOnly, earlier, concert), now)
        assertEquals(listOf(day(0), day(2)), days.map { it.day })
        // As on the site: an event stays listed through its day; what has a time comes first, then
        // what starts today without one, then what was already running.
        assertEquals(listOf("event-2", "event-1", "event-3", "event-4"), days.first().events.map { it.id })
        assertEquals(listOf("event-6"), days.last().events.map { it.id })

        // A picked day shows what runs through it too, to the festival's last day.
        assertEquals(listOf("event-4"), LocalEvents.on(day(1), listOf(concert, festival, saturday), now).map { it.id })
        assertEquals(listOf("event-6"), LocalEvents.on(day(2), listOf(concert, festival, saturday), now).map { it.id })
        assertEquals(day(1), festival.lastDay)
        assertEquals(at(1, 0), festival.calendarEnd)
        // An answer to a question about the weekend lists a running festival under its first asked day.
        assertEquals(listOf(day(1)), LocalEvents.byDay(listOf(festival), now, from = day(1)).map { it.day })
    }

    @Test fun aShowThatRunsPastMidnightBelongsToTheDayItStarts() {
        val late = LocalEvent("event-1", "Late show", at(0, 21), end = at(1, 1))
        assertFalse(late.isMultiDay)
        assertFalse(late.covers(day(1)))
        assertEquals("9:00 PM–1:00 AM · COMMUNITY", late.metaLine)
        assertEquals("Thursday, November 19 · 9:00 PM to 1:00 AM", late.whenLine)
    }

    @Test fun theLinesAnEventShows() {
        val concert = LocalEvent("event-1", "Concert", at(0, 20), venue = "Knitting Factory", kind = EventKind.MUSIC)
        assertEquals("8:00 PM · MUSIC", concert.metaLine)
        assertEquals("Thursday, November 19 · 8:00 PM", concert.whenLine)
        assertEquals("Knitting Factory", concert.placeLine)
        assertEquals("two hours when the listing gives no end", at(0, 22), concert.calendarEnd)
        assertFalse(concert.timesAreOnItsPage)
        assertNull("nothing to look up without a spot or a street address", concert.mapsQuery)

        // A date-only listing gives no time, so none is shown: its page has them.
        val dateOnly = LocalEvent("event-2", "Open house", at(1, 0), isAllDay = true, kind = EventKind.COMMUNITY, url = "https://example.com/open-house")
        assertEquals("COMMUNITY", dateOnly.metaLine)
        assertEquals("Friday, November 20", dateOnly.whenLine)
        assertTrue(dateOnly.timesAreOnItsPage)

        val festival = LocalEvent("event-3", "Festival", at(0, 0), end = at(3, 0), isAllDay = true, kind = EventKind.ARTS)
        assertEquals("THROUGH NOV 22 · ARTS & THEATER", festival.metaLine)
        assertEquals("Thursday, November 19 to Sunday, November 22", festival.whenLine)
        assertFalse("no page to send the reader to", festival.timesAreOnItsPage)

        // The street address shows under the venue; a stray line without a number is left out.
        val park = LocalEvent("event-4", "Walk", at(0, 17), venue = "Manito Park", address = "1702 S Grand Blvd", location = RoadAlert.Location(47.6367, -117.4113))
        assertEquals(listOf("Manito Park", "1702 S Grand Blvd"), park.whereLines)
        assertEquals("Manito Park", park.mapsQuery)
        val region = LocalEvent("event-5", "Fair", at(0, 17), venue = "Fairgrounds", address = "Spokane Valley")
        assertEquals(listOf("Fairgrounds"), region.whereLines)
        assertNull(region.mapsQuery)
        val street = LocalEvent("event-6", "Talk", at(0, 17), venue = "Library", address = "906 W Main Ave")
        assertEquals("Library 906 W Main Ave", street.mapsQuery)
    }

    @Test fun aRepeatingListingsDatesAreToldApart() {
        // One id for all its dates, as the PC writes a weekly show.
        val events = LocalEvents(listOf(
            LocalEvent("event-jazz", "Jazz night", at(7, 19)),
            LocalEvent("event-jazz", "Jazz night", at(0, 19)),
            LocalEvent("event-game", "Game", at(0, 18)),
        ))
        assertEquals(listOf("event-game", "event-jazz@2026-11-19", "event-jazz@2026-11-26"), events.events.map { it.id })
        assertEquals(setOf("event-game", "event-jazz"), events.events.map { it.listingID }.toSet())

        // Each date opens its own screen; a link without the day opens the first.
        assertEquals(at(7, 19), events.event("event-jazz@2026-11-26")?.start)
        assertEquals(at(0, 19), events.event("event-jazz")?.start)
        assertEquals("a day on a listing with one date still finds it", "Game", events.event("event-game@2026-11-19")?.title)
        assertNull(events.event("event-jazz@2026-12-25"))
        assertNull(events.event("event-other"))

        // Share sends the event on the website, by the same key the site uses.
        assertEquals("https://todayinspokane.com/?event=event-jazz@2026-11-26", events.events.last().siteURL)
    }

    @Test fun headingsAndCounts() {
        assertEquals("TODAY", LocalEvents.heading(day(0), today))
        assertEquals("TOMORROW", LocalEvents.heading(day(1), today))
        assertEquals("SATURDAY, NOVEMBER 21", LocalEvents.heading(day(2), today))
        assertEquals("1 EVENT", LocalEvents.plural(1))
        assertEquals("12 EVENTS", LocalEvents.plural(12))
        assertEquals(LocalEvents.nearDays, LocalEvents.stripDays(today).size)
        assertEquals(today, LocalEvents.stripDays(today).first())
    }

    @Test fun searchAndTheKindFilter() {
        val concert = LocalEvent("event-1", "Concert", at(0, 20), venue = "Knitting Factory", kind = EventKind.MUSIC)
        val game = LocalEvent("event-2", "Chiefs game", at(0, 19), venue = "Spokane Arena", kind = EventKind.SPORTS)
        var browse = BrowseState()
        assertTrue(browse.matches(concert) && browse.matches(game))
        browse = browse.copy(eventKind = EventKind.MUSIC.rawValue)
        assertTrue(browse.matches(concert))
        assertFalse(browse.matches(game))
        browse = browse.copy(eventKind = BrowseState.all, query = "  ARENA ")
        assertEquals(listOf("event-2"), listOf(concert, game).filter(browse::matches).map { it.id })
    }

    // --- Ask: events in the answer (the iOS AskTests' events)

    private val listed: List<LocalEvent> = listOf(
        LocalEvent("event-skate", "Skate Ribbon opening", at(0, 0), end = at(2, 0), isAllDay = true, venue = "Riverfront Park", kind = EventKind.FAMILY),
        LocalEvent("event-story", "Story time", at(1, 11), venue = "Auntie’s Bookstore", kind = EventKind.FAMILY, price = "Free"),
        LocalEvent("event-build", "Family build day", at(3, 10), venue = "Mobius Discovery Center", kind = EventKind.FAMILY, price = "$12"),
        LocalEvent("event-zags", "Gonzaga vs. Saint Mary’s", at(2, 18), venue = "McCarthey Athletic Center", kind = EventKind.SPORTS),
        LocalEvent("event-jazz", "Jazz night", at(0, 19), venue = "Zola", kind = EventKind.MUSIC, price = "Free"),
        LocalEvent("event-matinee", "Lunch concert", at(0, 12), venue = "The Fox", kind = EventKind.MUSIC, price = "Free"),
        LocalEvent("event-gone", "Last week’s fair", at(-3, 10), kind = EventKind.FAMILY),
    )
    private val eventsOnly = listOf(AskPlan.Topic.EVENTS)

    private fun ask(plan: AskPlan, alerts: List<NewsAlert> = emptyList()) = AskSearch.results(plan, alerts, emptyList(), now, events = listed)

    @Test fun eventsForKidsThisWeekend() {
        val crime = NewsAlert(id = "1", category = AlertCategory.CRIME, time = now.minusSeconds(3600), label = "Crime", title = "Arrest downtown")
        val results = ask(AskPlan.of(eventsOnly, AskPlan.When.THIS_WEEKEND, listOf(EventKind.FAMILY)), listOf(crime))
        // The ribbon started Thursday and runs through Saturday; story time is Friday.
        assertEquals(listOf("event-skate", "event-build"), results.events.map { it.id })
        assertTrue("only what the question is about", results.stories.isEmpty() && results.roads.isEmpty())
        assertFalse(results.eventsMissedWords)
        assertEquals(2, results.count)
    }

    @Test fun eventsTonightFreeAndByName() {
        val tonight = ask(AskPlan.of(eventsOnly, AskPlan.When.TONIGHT, listOf(EventKind.MUSIC), freeOnly = true))
        assertEquals("the lunch concert is not tonight", listOf("event-jazz"), tonight.events.map { it.id })

        // A name narrows the list when a listing has it.
        val zags = ask(AskPlan.of(eventsOnly, AskPlan.When.THIS_WEEK, listOf(EventKind.SPORTS), keywords = listOf("gonzaga")))
        assertEquals(listOf("event-zags"), zags.events.map { it.id })

        // When no listing has it, the rest of the question still answers, and the screen says so.
        val chiefs = ask(AskPlan.of(eventsOnly, AskPlan.When.THIS_WEEK, listOf(EventKind.SPORTS), keywords = listOf("chiefs")))
        assertEquals(listOf("event-zags"), chiefs.events.map { it.id })
        assertTrue(chiefs.eventsMissedWords)

        // A name alone that nothing has finds nothing.
        assertTrue(ask(AskPlan.of(eventsOnly, keywords = listOf("lollapalooza"))).isEmpty)
    }

    @Test fun eventsTabSitsBetweenRoadsAndSaved() {
        assertEquals(listOf("music", "sports", "arts", "family", "food", "community"), EventKind.entries.map { it.rawValue })
        assertEquals(EventKind.ARTS, EventKind.fromRaw("arts"))
        assertNull(EventKind.fromRaw("market"))
    }
}
