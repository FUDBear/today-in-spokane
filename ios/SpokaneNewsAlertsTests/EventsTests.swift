import XCTest
@testable import SpokaneNewsAlerts

/// The Events tab: reading `meta/events`, which day an event is listed on, and the lines it shows.
final class EventsTests: XCTestCase {
    /// Noon on Thursday, November 19, 2026 in Spokane.
    private let now = SpokaneTime.parseISO("2026-11-19T12:00:00")!

    private func at(_ day: Int, _ hour: Int, _ minute: Int = 0) -> Date {
        let date = SpokaneTime.calendar.date(byAdding: .day, value: day, to: SpokaneTime.startOfDay(for: now))!
        return SpokaneTime.calendar.date(bySettingHour: hour, minute: minute, second: 0, of: date)!
    }

    func testReadsTheDocument() throws {
        let events = LocalEvents(fields: [
            "updatedAt": now,
            "events": [
                ["id": "event-abc", "title": " Chiefs vs. Americans ", "start": at(0, 19, 5), "venue": "Spokane Arena",
                 "address": "720 W Mallon Ave, Spokane", "kind": "sports", "source": "Spokane Arena",
                 "url": "https://www.spokanearena.com/event", "lat": 47.6661, "lng": -117.4202, "price": "$15–$40",
                 "description": "Hockey."],
                // ISO text instead of a timestamp, an unknown kind, an id without the prefix, an end before the start.
                ["id": "xyz", "title": "Winter Market", "start": "2026-11-21T10:00:00-08:00", "end": "2026-11-21T09:00:00-08:00",
                 "kind": "market", "url": "javascript:alert(1)", "allDay": true],
                ["id": "event-untitled", "title": "", "start": at(1, 10)],
                ["id": "event-undated", "title": "No date"],
            ] as [[String: Any]],
        ])
        XCTAssertEqual(events.events.map(\.id), ["event-abc", "event-xyz"])
        XCTAssertEqual(events.updatedAt, now)

        let game = try XCTUnwrap(events.events.first)
        XCTAssertEqual(game.title, "Chiefs vs. Americans")
        XCTAssertEqual(game.kind, .sports)
        XCTAssertEqual(game.placeLine, "Spokane Arena · $15–$40")
        XCTAssertEqual(game.whereLines, ["Spokane Arena", "720 W Mallon Ave, Spokane"])
        XCTAssertEqual(game.location?.latitude, 47.6661)
        XCTAssertEqual(game.details, "Hockey.")
        XCTAssertFalse(game.isAllDay)

        let market = try XCTUnwrap(events.events.last)
        XCTAssertEqual(market.kind, .community, "an unknown kind is Community")
        XCTAssertNil(market.url, "only web addresses open")
        XCTAssertNil(market.end, "an end before the start is ignored")
        XCTAssertTrue(market.isAllDay)
        XCTAssertNil(market.location)
    }

    func testAMissingDocumentIsEmpty() {
        XCTAssertEqual(LocalEvents(fields: [:]), .empty)
    }

    func testEventsAreListedOnTheirDayAndRunningOnesToday() {
        let concert = LocalEvent(id: "event-1", title: "Concert", start: at(0, 20), end: at(0, 23))
        let earlier = LocalEvent(id: "event-2", title: "Lunch talk", start: at(0, 9), end: at(0, 10))          // over by noon
        let dateOnly = LocalEvent(id: "event-3", title: "Art walk", start: at(0, 0), isAllDay: true)
        // A date-only listing's end is its last day (midnight as that day starts).
        let festival = LocalEvent(id: "event-4", title: "Festival", start: at(-1, 0), end: at(1, 0), isAllDay: true)
        let yesterday = LocalEvent(id: "event-5", title: "Gone", start: at(-1, 19))
        let saturday = LocalEvent(id: "event-6", title: "Market", start: at(2, 10), end: at(2, 15))

        let days = LocalEvents.byDay([saturday, yesterday, festival, dateOnly, earlier, concert], now: now)
        XCTAssertEqual(days.map(\.day), [at(0, 0), at(2, 0)])
        // As on the site: an event stays listed through its day; what has a time comes first, then
        // what starts today without one, then what was already running.
        XCTAssertEqual(days.first?.events.map(\.id), ["event-2", "event-1", "event-3", "event-4"])
        XCTAssertEqual(days.last?.events.map(\.id), ["event-6"])

        // A picked day shows what runs through it too, to the festival's last day.
        XCTAssertEqual(LocalEvents.on(at(1, 0), in: [concert, festival, saturday], now: now).map(\.id), ["event-4"])
        XCTAssertEqual(LocalEvents.on(at(2, 0), in: [concert, festival, saturday], now: now).map(\.id), ["event-6"])
        XCTAssertEqual(festival.lastDay, at(1, 0))
        XCTAssertEqual(festival.calendarEnd, at(1, 0))
        XCTAssertEqual(LocalEvents.lastListedDay([concert, festival, saturday], today: at(0, 0)), at(2, 0))
        XCTAssertEqual(LocalEvents.lastListedDay([], today: at(0, 0)), at(0, 0))
    }

    func testAShowThatRunsPastMidnightBelongsToTheDayItStarts() {
        let late = LocalEvent(id: "event-1", title: "Late show", start: at(0, 21), end: at(1, 1))
        XCTAssertFalse(late.isMultiDay)
        XCTAssertFalse(late.covers(at(1, 0)))
        XCTAssertEqual(late.metaLine, "9:00 PM–1:00 AM · COMMUNITY")
        XCTAssertEqual(late.whenLine, "Thursday, November 19 · 9:00 PM to 1:00 AM")
    }

    func testTheLinesAnEventShows() throws {
        let concert = LocalEvent(id: "event-1", title: "Concert", start: at(0, 20), venue: "Knitting Factory", kind: .music)
        XCTAssertEqual(concert.metaLine, "8:00 PM · MUSIC")
        XCTAssertEqual(concert.whenLine, "Thursday, November 19 · 8:00 PM")
        XCTAssertEqual(concert.placeLine, "Knitting Factory")
        XCTAssertEqual(concert.calendarEnd, at(0, 22), "two hours when the listing gives no end")
        XCTAssertFalse(concert.timesAreOnItsPage)
        XCTAssertNil(concert.mapsURL, "nothing to look up without a spot or a street address")

        // A date-only listing gives no time, so none is shown: its page has them.
        let dateOnly = LocalEvent(id: "event-2", title: "Open house", start: at(1, 0), isAllDay: true, kind: .community,
                                  url: URL(string: "https://example.com/open-house"))
        XCTAssertEqual(dateOnly.metaLine, "COMMUNITY")
        XCTAssertEqual(dateOnly.whenLine, "Friday, November 20")
        XCTAssertTrue(dateOnly.timesAreOnItsPage)

        let festival = LocalEvent(id: "event-3", title: "Festival", start: at(0, 0), end: at(3, 0), isAllDay: true, kind: .arts)
        XCTAssertEqual(festival.metaLine, "THROUGH NOV 22 · ARTS & THEATER")
        XCTAssertEqual(festival.whenLine, "Thursday, November 19 to Sunday, November 22")
        XCTAssertFalse(festival.timesAreOnItsPage, "no page to send the reader to")

        // The street address shows under the venue; a stray line without a number is left out.
        let park = LocalEvent(id: "event-4", title: "Walk", start: at(0, 17), venue: "Manito Park", address: "1702 S Grand Blvd",
                              location: .init(latitude: 47.6367, longitude: -117.4113))
        XCTAssertEqual(park.whereLines, ["Manito Park", "1702 S Grand Blvd"])
        let query = try XCTUnwrap(park.mapsURL?.query())
        XCTAssertTrue(query.contains("ll=47.6367,-117.4113") && query.contains("q=Manito%20Park"), query)
        let region = LocalEvent(id: "event-5", title: "Fair", start: at(0, 17), venue: "Fairgrounds", address: "Spokane Valley")
        XCTAssertEqual(region.whereLines, ["Fairgrounds"])
        XCTAssertNil(region.mapsURL)
        let street = LocalEvent(id: "event-6", title: "Talk", start: at(0, 17), venue: "Library", address: "906 W Main Ave")
        XCTAssertEqual(street.mapsURL?.query(), "q=Library%20906%20W%20Main%20Ave")
    }

    func testARepeatingListingsDatesAreToldApart() throws {
        // One id for all its dates, as the PC writes a weekly show.
        let events = LocalEvents(events: [
            LocalEvent(id: "event-jazz", title: "Jazz night", start: at(7, 19)),
            LocalEvent(id: "event-jazz", title: "Jazz night", start: at(0, 19)),
            LocalEvent(id: "event-game", title: "Game", start: at(0, 18)),
        ])
        XCTAssertEqual(events.events.map(\.id), ["event-game", "event-jazz@2026-11-19", "event-jazz@2026-11-26"])
        XCTAssertEqual(Set(events.events.map(\.listingID)), ["event-game", "event-jazz"])

        // Each date opens its own screen; a link without the day opens the first.
        XCTAssertEqual(events.event(withID: "event-jazz@2026-11-26")?.start, at(7, 19))
        XCTAssertEqual(events.event(withID: "event-jazz")?.start, at(0, 19))
        XCTAssertEqual(events.event(withID: "event-game@2026-11-19")?.title, "Game", "a day on a listing with one date still finds it")
        XCTAssertNil(events.event(withID: "event-jazz@2026-12-25"))
        XCTAssertNil(events.event(withID: "event-other"))

        // Share sends the event on the website, by the same key the site uses.
        let later = try XCTUnwrap(events.events.last)
        XCTAssertEqual(later.siteURL.absoluteString, "https://todayinspokane.com/?event=event-jazz@2026-11-26")
        // Statistics carry the listing's id, as the site's do.
        XCTAssertEqual(ReaderAnalytics.eventParameters(later)["event_id"] as? String, "event-jazz")
        XCTAssertEqual(ReaderAnalytics.eventParameters(later)["event_day"] as? String, "2026-11-26")
    }

    func testTheCalendarsWeeks() {
        // November 2026 starts on a Sunday and has 30 days: five full weeks, the last padded.
        let november = SpokaneTime.startOfMonth(for: now)
        XCTAssertEqual(november, at(-18, 0))
        let weeks = EventMonth.weeks(of: november)
        XCTAssertEqual(weeks.count, 5)
        XCTAssertTrue(weeks.allSatisfy { $0.count == 7 })
        XCTAssertEqual(weeks[0][0], november)
        XCTAssertEqual(weeks[4].compactMap { $0 }.count, 2, "the 29th and 30th")
        // December 2026 starts on a Tuesday.
        let december = SpokaneTime.startOfMonth(for: now, shiftedBy: 1)
        XCTAssertEqual(SpokaneTime.monthYear(december), "December 2026")
        XCTAssertEqual(EventMonth.weeks(of: december)[0].prefix(2), [nil, nil])
        XCTAssertEqual(EventMonth.weeks(of: december)[0][2], december)
        XCTAssertEqual(EventMonth.weeks(of: december).flatMap { $0 }.compactMap { $0 }.count, 31)
    }

    func testHeadingsAndCounts() {
        let today = SpokaneTime.startOfDay(for: now)
        XCTAssertEqual(LocalEvents.heading(for: at(0, 0), today: today), "TODAY")
        XCTAssertEqual(LocalEvents.heading(for: at(1, 0), today: today), "TOMORROW")
        XCTAssertEqual(LocalEvents.heading(for: at(2, 0), today: today), "SATURDAY, NOVEMBER 21")
        XCTAssertEqual(LocalEvents.plural(1), "1 EVENT")
        XCTAssertEqual(LocalEvents.plural(12), "12 EVENTS")
        XCTAssertEqual(DayStrip.days(from: today).count, LocalEvents.nearDays)
        XCTAssertEqual(DayStrip.days(from: today).first, today)
    }

    @MainActor
    func testSearchAndTheKindFilter() {
        let browse = BrowseState()
        let concert = LocalEvent(id: "event-1", title: "Concert", start: at(0, 20), venue: "Knitting Factory", kind: .music)
        let game = LocalEvent(id: "event-2", title: "Chiefs game", start: at(0, 19), venue: "Spokane Arena", kind: .sports)
        XCTAssertTrue(browse.matches(concert) && browse.matches(game))
        browse.eventKind = EventKind.music.rawValue
        XCTAssertTrue(browse.matches(concert))
        XCTAssertFalse(browse.matches(game))
        browse.eventKind = BrowseState.all
        browse.query = "  ARENA "
        XCTAssertEqual([concert, game].filter(browse.matches).map(\.id), ["event-2"])
    }

    func testEveryKindHasAnIconThatExists() throws {
        for kind in EventKind.allCases {
            XCTAssertNotNil(UIImage(named: kind.iconName), kind.iconName)
        }
        for name in ["tab-events", "tab-events-bold"] {
            XCTAssertNotNil(UIImage(named: name), name)
        }
    }

    func testEventsTabSitsBetweenRoadsAndSaved() {
        XCTAssertEqual(AppTab.bar.filter { $0 != .scores }, [.now, .roads, .events, .saved])
        XCTAssertEqual(AppTab.events.iconName, "tab-events")
        XCTAssertEqual(AppTab.events.selectedIconName, "tab-events-bold")
    }

    @MainActor
    func testTheStoreServesFixedEventsOnceStarted() {
        let event = LocalEvent(id: "event-1", title: "Concert", start: at(0, 20))
        let store = EventsStore(source: .fixed(LocalEvents(events: [event])))
        XCTAssertNil(store.events)
        store.start()
        XCTAssertEqual(store.event(withID: "event-1"), event)
        XCTAssertNil(store.event(withID: "event-2"))
    }

    func testEventStatisticsCarryNoPersonalDetails() {
        let event = LocalEvent(id: "event-1", title: "Concert", start: at(0, 20), kind: .music, source: "Knitting Factory")
        let parameters = ReaderAnalytics.eventParameters(event)
        XCTAssertEqual(parameters["event_id"] as? String, "event-1")
        XCTAssertEqual(parameters["event_kind"] as? String, "music")
        XCTAssertEqual(parameters["event_day"] as? String, "2026-11-19")
        XCTAssertEqual(Set(parameters.keys), ["event_id", "event_title", "event_kind", "event_day", "event_source"])
    }
}
