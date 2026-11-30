import XCTest
@testable import SpokaneNewsAlerts

/// Sections 9p–9w of the pipeline repo's docs/ios-app-changes.md: the morning forecast, usage
/// statistics, sport and weather-alert icons, freeway slowdowns, game day and the school lunch.
final class EntryIconTests: XCTestCase {
    /// 9r: the first word found wins, so softball is not football or baseball.
    func testSportIcons() {
        XCTAssertEqual(EntryIcon.sport("Men's Basketball"), "icon-sport-basketball")
        XCTAssertEqual(EntryIcon.sport("Slowpitch Softball"), "icon-sport-softball")
        XCTAssertEqual(EntryIcon.sport("Flag Football"), "icon-sport-football")
        XCTAssertEqual(EntryIcon.sport("College Football"), "icon-sport-football")
        XCTAssertEqual(EntryIcon.sport("Girls Cross Country"), "icon-sport-cross-country")
        XCTAssertEqual(EntryIcon.sport("Track & Field"), "icon-sport-track")
        XCTAssertEqual(EntryIcon.sport("Boys Swim and Dive"), "icon-sport-swimming")
        XCTAssertNil(EntryIcon.sport("Pro Rodeo"), "no icon: the trophy stays")
        XCTAssertNil(EntryIcon.sport(""))
    }

    /// 9v: matched on the event, in the site's order.
    func testWeatherAlertIcons() {
        XCTAssertEqual(EntryIcon.weatherAlert(event: "Dense Fog Advisory"), "wx-fog")
        XCTAssertEqual(EntryIcon.weatherAlert(event: "Freezing Fog Advisory"), "wx-fog", "fog comes before freezing")
        XCTAssertEqual(EntryIcon.weatherAlert(event: "Wind Chill Warning"), "icon-thermometer", "wind chill is cold, not wind")
        XCTAssertEqual(EntryIcon.weatherAlert(event: "Wind Advisory"), "cond-air")
        XCTAssertEqual(EntryIcon.weatherAlert(event: "Winter Storm Warning"), "wx-snow")
        XCTAssertEqual(EntryIcon.weatherAlert(event: "Red Flag Warning"), "icon-fire")
        XCTAssertEqual(EntryIcon.weatherAlert(event: "Air Quality Alert"), "icon-smoke")
        XCTAssertEqual(EntryIcon.weatherAlert(event: "Flood Watch"), "icon-flood")
        XCTAssertEqual(EntryIcon.weatherAlert(event: "Severe Thunderstorm Warning"), "wx-storm")
        XCTAssertEqual(EntryIcon.weatherAlert(event: "Tornado Warning"), "icon-tornado")
        XCTAssertEqual(EntryIcon.weatherAlert(event: "Heat Advisory"), "wx-clear")
        XCTAssertNil(EntryIcon.weatherAlert(event: "Special Weather Statement"), "keeps the Weather icon")
    }

    func testEveryIconExistsAndDraws() throws {
        let names = ["icon-lightning", "icon-congestion", "icon-lunch", "icon-thermometer", "icon-flood", "icon-smoke",
                     "icon-tornado", "icon-fire", "cond-air", "wx-fog", "wx-storm", "wx-snow", "wx-sleet", "wx-clear", "wx-rain"]
            + ["softball", "football", "basketball", "volleyball", "baseball", "soccer", "hockey", "wrestling", "swimming",
               "cross-country", "track", "tennis", "golf", "gymnastics", "bowling", "cheer"].map { "icon-sport-\($0)" }
        for name in names + AlertCategory.allCases.map(\.iconName) {
            let image = try XCTUnwrap(UIImage(named: name), name)
            XCTAssertTrue(Self.drawsSomething(image), "\(name) is blank")
        }
    }

    /// An icon whose path data is wrong still loads, as an empty picture: check that it has ink.
    private static func drawsSomething(_ image: UIImage) -> Bool {
        let size = CGSize(width: 24, height: 24)
        let format = UIGraphicsImageRendererFormat()
        format.scale = 1
        let drawn = UIGraphicsImageRenderer(size: size, format: format).image { _ in image.draw(in: CGRect(origin: .zero, size: size)) }
        guard let data = drawn.cgImage?.dataProvider?.data, let bytes = CFDataGetBytePtr(data) else { return false }
        return (0..<CFDataGetLength(data)).contains { bytes[$0] != 0 }
    }

    /// 9r, 9s, 9v: the entries carry their icon; the category's is the fallback.
    func testEntriesCarryTheirIcon() {
        let now = Date.now
        XCTAssertEqual(ScannerReport(id: "scanner-1", time: now, type: "lines_down", text: "Lines down").timelineEntry.iconName, "icon-lightning")
        XCTAssertEqual(ScannerReport(id: "scanner-2", time: now, type: "hazmat", text: "Gas leak").timelineEntry.iconName, "icon-fire")
        XCTAssertEqual(WeatherServiceAlert(id: "nws-1", event: "Wind Advisory", sent: now).timelineEntry().iconName, "cond-air")
        XCTAssertEqual(WeatherServiceAlert(id: "nws-2", event: "Special Weather Statement", sent: now).timelineEntry().iconName, "icon-weather")
        XCTAssertEqual(FinalScore(id: "1", sport: "Men's Basketball", ended: now, headline: "Gonzaga wins").timelineEntry.iconName,
                       "icon-sport-basketball")
        XCTAssertEqual(FinalScore(id: "2", sport: "Pro Soccer", ended: now, headline: "Velocity win").timelineEntry.iconName, "icon-sport-soccer")
        let game = SchoolEvent(id: "g", title: "Ferris vs. LC", start: now, kind: .game, sport: "Volleyball")
        XCTAssertEqual(SchoolTimeline.entry(for: game, schoolID: 1, school: "Ferris")?.iconName, "icon-sport-volleyball")
        let dance = SchoolEvent(id: "d", title: "Dance", start: now, kind: .event)
        XCTAssertEqual(SchoolTimeline.entry(for: dance, schoolID: 1, school: "Ferris")?.iconName, "icon-schools")
    }
}

/// 9p: `meta/forecast`.
final class DayForecastTests: XCTestCase {
    private let fields: [String: Any] = [
        "day": "2026-11-09", "postedAt": SpokaneTime.parseISO("2026-11-09T06:00:00-08:00")!,
        "headline": "Rain likely; high 47°", "short": "Rain likely", "summary": "Rain likely, mainly after 2pm.",
        "tonight": "Rain likely before 11pm.", "high": 47, "low": 33, "icon": "skyRain", "precipKind": "Rain",
        "precipChance": 70, "wind": "S 5–10 mph", "sunrise": "6:53 AM", "sunset": "4:16 PM",
        "parts": [["label": "Morning", "tempF": 36, "precipChance": 10, "icon": "skyCloudy"],
                  ["label": "Afternoon", "tempF": 46, "precipChance": 70, "icon": "skyRain"]],
        "url": "https://forecast.weather.gov/MapClick.php?lat=47.6588&lon=-117.4260", "sender": "National Weather Service",
    ]

    func testReadsTheDocument() throws {
        let forecast = try XCTUnwrap(DayForecast(fields: fields))
        XCTAssertEqual(forecast.id, "forecast-2026-11-09")
        XCTAssertEqual(forecast.high, 47)
        XCTAssertEqual(forecast.low, 33)
        XCTAssertEqual(forecast.parts.map(\.label), ["Morning", "Afternoon"])
        XCTAssertEqual(forecast.url?.host, "forecast.weather.gov")
        XCTAssertEqual(forecast.chips, ["47° / 33°", "RAIN 70%", "WIND S 5–10"])
        XCTAssertEqual(forecast.facts.map(\.label), ["RAIN", "WIND", "SUNRISE", "SUNSET"])
        XCTAssertEqual(forecast.facts.first?.value, "70% chance")
    }

    func testChipsLeaveOutALowChanceAndAMissingLow() throws {
        var fields = fields
        fields["precipChance"] = 10
        fields["low"] = nil
        fields["wind"] = nil
        let forecast = try XCTUnwrap(DayForecast(fields: fields))
        XCTAssertEqual(forecast.chips, ["HIGH 47°"])
        XCTAssertEqual(forecast.facts.first?.value, "10% chance")
        fields["precipChance"] = 5
        XCTAssertEqual(DayForecast(fields: fields)?.facts.first?.value, "None expected")
    }

    func testNeedsADayAndAHeadline() {
        XCTAssertNil(DayForecast(fields: ["headline": "Sunny"]))
        XCTAssertNil(DayForecast(fields: ["day": "2026-11-09"]))
        XCTAssertNil(DayForecast(fields: [:]))
    }

    func testTimelineEntry() throws {
        let forecast = try XCTUnwrap(DayForecast(fields: fields))
        let entry = forecast.timelineEntry(today: "2026-11-09")
        XCTAssertEqual(entry.id, "forecast-2026-11-09")
        XCTAssertEqual(entry.category, .weather)
        XCTAssertEqual(entry.tag, .forecast)
        XCTAssertEqual(entry.day, "2026-11-09")
        XCTAssertEqual(entry.metaLine(), "6:00 AM · TODAY’S FORECAST")
        XCTAssertEqual(entry.iconName, "wx-rain")
        XCTAssertEqual(entry.title, "Rain likely; high 47°")
        XCTAssertFalse(entry.canReportError, "it is the Weather Service's text")
        XCTAssertEqual(forecast.timelineEntry(today: "2026-11-10").metaLine(), "6:00 AM · FORECAST")
    }

    /// Without `postedAt` the row sits at 6:00 AM on its day.
    func testFallsBackToSixAM() throws {
        var fields = fields
        fields["postedAt"] = nil
        let forecast = try XCTUnwrap(DayForecast(fields: fields))
        XCTAssertEqual(forecast.time, SpokaneTime.parseISO("2026-11-09T06:00:00-08:00"))
    }
}

/// 9t: `meta/traffic`.
final class TrafficSlowdownsTests: XCTestCase {
    func testOngoingStretch() throws {
        let slowdowns = TrafficSlowdowns(fields: ["events": [[
            "id": "flow-090-eb-202611111651", "text": "Stop-and-go traffic on I-90 eastbound from Monroe Street to Division Street",
            "road": "I-90", "direction": "eastbound", "level": "stop_and_go", "worst": "stop_and_go",
            "lat": NSNull(), "lng": NSNull(), "line": ["wbzaHzevkUW_n@K_\\C{a@"],
            "started": "2026-11-11T16:51:00-08:00", "ended": "",
        ]]])
        let event = try XCTUnwrap(slowdowns.events.first)
        XCTAssertNil(event.ended)
        XCTAssertEqual(event.status, "Still stop-and-go as of the latest reading. Slow since 4:51 PM.")
        let entry = event.timelineEntry
        XCTAssertEqual(entry.category, .traffic)
        XCTAssertEqual(entry.tag, .flow)
        XCTAssertEqual(entry.iconName, "icon-congestion")
        XCTAssertEqual(entry.location, "I-90 eastbound")
        XCTAssertEqual(entry.source, "WSDOT road sensors")
        XCTAssertEqual(entry.preview, event.status, "the row shows the status, not the sensor note")
        XCTAssertTrue(entry.showsStreet)
        XCTAssertFalse(entry.showsMap)
        XCTAssertEqual(slowdowns.entriesByDay.keys.sorted(), ["2026-11-11"])
    }

    func testClearedAtOneSensor() throws {
        let event = try XCTUnwrap(TrafficSlowdown(fields: [
            "id": "flow-090-wb-1", "text": "Heavy traffic on I-90 westbound near Argonne Road", "road": "I-90",
            "direction": "westbound", "level": "heavy", "worst": "stop_and_go", "lat": 47.67366, "lng": -117.282, "line": [],
            "started": "2026-11-11T16:51:00-08:00", "ended": "2026-11-11T17:40:00-08:00",
        ]))
        XCTAssertEqual(event.status, "Cleared about 5:40 PM. Traffic was stop-and-go at its worst.")
        XCTAssertTrue(event.timelineEntry.showsMap)
        XCTAssertFalse(event.timelineEntry.showsStreet)
    }

    func testSkipsEventsWithoutTextOrStart() {
        XCTAssertNil(TrafficSlowdown(fields: ["text": "Heavy traffic"]))
        XCTAssertNil(TrafficSlowdown(fields: ["started": "2026-11-11T16:51:00-08:00"]))
        XCTAssertTrue(TrafficSlowdowns(fields: [:]).events.isEmpty)
    }
}

/// 9w: `meta/lunch`.
final class SchoolLunchTests: XCTestCase {
    private let fields: [String: Any] = [
        "day": "2026-11-13", "url": "https://www.spokaneschools.org/page/menus",
        "postedAt": SpokaneTime.parseISO("2026-11-13T06:30:00-08:00")!,
        "levels": [
            "elementary": ["featured": ["Chicken and Waffles"], "alternate": ["Parfait Choice Lunch", "Cheddar Crackers"],
                           "also": ["Fresh Green Peppers", "Raisins"], "everyday": false],
            "middle": ["featured": ["Cheesy Beef Nachos", "Soft Taco"], "alternate": ["Pizza Cheese", "Pizza Pepperoni"],
                       "also": ["Garden Salad"], "everyday": true],
            "high": ["featured": [], "alternate": ["Cheeseburger"], "also": [], "everyday": true],
        ],
    ]

    func testElementaryEntry() throws {
        let lunch = try XCTUnwrap(SchoolLunch(fields: fields))
        let entry = try XCTUnwrap(lunch.timelineEntry(for: .elementary))
        XCTAssertEqual(entry.id, "lunch-2026-11-13-elementary", "one entry per level")
        XCTAssertEqual(entry.category, .schools)
        XCTAssertEqual(entry.tag, .lunch)
        XCTAssertEqual(entry.title, "Chicken and Waffles")
        XCTAssertEqual(entry.summary, "Or Parfait Choice Lunch, Cheddar Crackers\n\nAlso: Fresh Green Peppers, Raisins")
        XCTAssertEqual(entry.preview, "Or Parfait Choice Lunch, Cheddar Crackers")
        XCTAssertEqual(entry.metaLine(), "6:30 AM · ELEMENTARY LUNCH")
        XCTAssertEqual(entry.iconName, "icon-lunch")
        XCTAssertEqual(entry.sourceURL?.host, "www.spokaneschools.org")
        XCTAssertFalse(entry.canReportError)
    }

    /// Middle and high school: the alternate is the same line every day.
    func testEverydayAlternate() throws {
        let entry = try XCTUnwrap(SchoolLunch(fields: fields)?.timelineEntry(for: .middle))
        XCTAssertEqual(entry.title, "Cheesy Beef Nachos, Soft Taco")
        XCTAssertEqual(entry.summary, "Every day: Pizza Cheese, Pizza Pepperoni\n\nAlso: Garden Salad")
        XCTAssertEqual(entry.metaLine(), "6:30 AM · MIDDLE SCHOOL LUNCH")
    }

    func testNoEntryWithoutAFeaturedLunch() {
        XCTAssertNil(SchoolLunch(fields: fields)?.timelineEntry(for: .high))
        XCTAssertNil(SchoolLunch(fields: ["levels": [:]]), "no day")
    }

    func testLevelTopics() {
        XCTAssertEqual(SchoolLunch.Level.allCases.map(\.topic), ["lunch_elementary", "lunch_middle", "lunch_high"])
    }

    /// Whose lunch follows the picked schools: an elementary and a high school means both menus.
    func testLevelsComeFromThePickedSchools() {
        let schools = [School(id: 1, name: "Moran Prairie Elementary", level: .elementary),
                       School(id: 2, name: "Ferris High School", level: .high),
                       School(id: 3, name: "Peperzak Middle School", level: .middle),
                       School(id: 4, name: "Hutton Elementary", level: .elementary),
                       School(id: 5, name: "The Community School", level: .other)]
        XCTAssertEqual(SchoolLunch.levels(picked: [2, 1, 3], schools: schools), [.elementary, .middle, .high], "elementary first")
        XCTAssertEqual(SchoolLunch.levels(picked: [1, 4], schools: schools), [.elementary], "each level once")
        XCTAssertEqual(SchoolLunch.levels(picked: [2], schools: schools), [.high])
        XCTAssertEqual(SchoolLunch.levels(picked: [5], schools: schools), [], "no menu for a school that is none of the three")
        XCTAssertEqual(SchoolLunch.levels(picked: [], schools: schools), [], "no schools picked, no lunch")
        XCTAssertEqual(SchoolLunch.levels(picked: [99], schools: schools), [])
    }

    func testEntryIDs() {
        XCTAssertEqual(SchoolLunch.entryID(day: "2026-11-13", level: .high), "lunch-2026-11-13-high")
        XCTAssertEqual(SchoolLunch.level(fromID: "lunch-2026-11-13-high"), .high)
        XCTAssertNil(SchoolLunch.level(fromID: "lunch-2026-11-13"), "the notification's own id names no level")
    }

    /// The lunch notification's alertId is the same for every level; its `level` picks the entry.
    func testNotificationOpensItsLevel() {
        XCTAssertEqual(PushManager.storyID("lunch-2026-11-13", type: "lunch", day: "2026-11-13", level: "middle"),
                       "lunch-2026-11-13-middle")
        XCTAssertEqual(PushManager.storyID("lunch-2026-11-13", type: "lunch", day: "2026-11-13", level: nil), "lunch-2026-11-13")
        XCTAssertEqual(PushManager.storyID("forecast-2026-11-13", type: "forecast", day: "2026-11-13", level: nil), "forecast-2026-11-13")
        XCTAssertEqual(PushManager.storyID("abc", type: nil, day: nil, level: "high"), "abc", "only the lunch is by level")
    }

    /// The app no longer has a lunch level of its own, and leaves the website's (`prefs.lunch`) alone.
    func testTheSitesLunchSettingIsLeftAlone() throws {
        XCTAssertNil(DisplayPrefs(fields: ["lunch": "high"]).fields["lunch"], "not written back, so the site's choice stays")
        let stored = Data(#"{"categories":{"fire":false},"schools":[3],"theme":"dark","lunch":"middle"}"#.utf8)
        XCTAssertEqual(try JSONDecoder().decode(DisplayPrefs.self, from: stored).schools, [3], "settings saved by the last build still load")
    }
}

/// 9p, 9u, 9w: the notification topics.
final class NewPushTopicsTests: XCTestCase {
    func testTopics() {
        let off = PushTopics.wanted(categories: [], summaries: false, nearMe: NearMeSettings())
        XCTAssertTrue(off.isEmpty)
        let all = PushTopics.wanted(categories: [], summaries: false, nearMe: NearMeSettings(), forecast: true,
                                    gameDay: [.gonzaga, .ewu], lunch: [.elementary, .high])
        XCTAssertEqual(all, ["forecast", "gameday_gonzaga", "gameday_ewu", "lunch_elementary", "lunch_high"],
                       "a topic per team picked, and one per level of the picked schools")
    }

    /// Anything managed and not wanted is unfollowed, so every new topic must be in `fixed`.
    func testFixedCoversTheNewTopics() {
        XCTAssertTrue(PushTopics.fixed.isSuperset(of: ["forecast", "gameday_gonzaga", "gameday_wsu", "gameday_ewu",
                                                       "lunch_elementary", "lunch_middle", "lunch_high"]))
        XCTAssertTrue(PushTopics.fixed.contains("gameday"), "the one-switch topic of an earlier test build is unfollowed")
    }

    @MainActor
    func testDefaultsAndSwitches() throws {
        let defaults = try XCTUnwrap(UserDefaults(suiteName: "NewPushTopicsTests"))
        defaults.removePersistentDomain(forName: "NewPushTopicsTests")
        let preferences = AlertPreferences(defaults: defaults)
        XCTAssertTrue(preferences.topics.isSuperset(of: ["forecast", "gameday_gonzaga", "gameday_wsu", "gameday_ewu"]),
                      "the forecast and every team on by default")
        XCTAssertFalse(preferences.topics.contains("gameday"), "no shared game day topic")
        XCTAssertTrue(preferences.topics.filter { $0.hasPrefix("lunch_") }.isEmpty, "school lunch is off until turned on")

        preferences.setForecast(on: false)
        preferences.set(.wsu, on: false)
        preferences.set(.ewu, on: false)
        XCTAssertFalse(preferences.topics.contains("forecast"))
        XCTAssertEqual(preferences.topics.filter { $0.hasPrefix("gameday") }, ["gameday_gonzaga"], "only the team left on")

        // Lunch on, but no schools picked yet: nothing to follow.
        preferences.setLunch(on: true)
        XCTAssertTrue(preferences.topics.filter { $0.hasPrefix("lunch_") }.isEmpty)
        // An elementary and a high school picked: both levels' notifications.
        XCTAssertTrue(preferences.setLunchLevels([.elementary, .high]))
        XCTAssertFalse(preferences.setLunchLevels([.elementary, .high]), "unchanged")
        XCTAssertEqual(Set(preferences.topics.filter { $0.hasPrefix("lunch_") }), ["lunch_elementary", "lunch_high"])
        // The switch off: none, whatever is picked.
        preferences.setLunch(on: false)
        XCTAssertTrue(preferences.topics.filter { $0.hasPrefix("lunch_") }.isEmpty)
        preferences.setLunch(on: true)

        // The choices are kept.
        let reloaded = AlertPreferences(defaults: defaults)
        XCTAssertFalse(reloaded.forecastOn)
        XCTAssertTrue(reloaded.isOn(.gonzaga))
        XCTAssertFalse(reloaded.isOn(.wsu))
        XCTAssertTrue(reloaded.lunchOn)
        XCTAssertEqual(reloaded.lunchLevels, [.elementary, .high], "kept, so the topics are right before the school list loads")
        defaults.removePersistentDomain(forName: "NewPushTopicsTests")
    }

    /// A tester who turned the single Game day switch off keeps every team off until they pick one.
    @MainActor
    func testOldGameDaySwitchCarriesOver() throws {
        let defaults = try XCTUnwrap(UserDefaults(suiteName: "OldGameDayTests"))
        defaults.removePersistentDomain(forName: "OldGameDayTests")
        defaults.set(false, forKey: "pushGameDay")
        let preferences = AlertPreferences(defaults: defaults)
        XCTAssertTrue(preferences.topics.filter { $0.hasPrefix("gameday") }.isEmpty)
        preferences.set(.gonzaga, on: true)
        XCTAssertEqual(preferences.topics.filter { $0.hasPrefix("gameday") }, ["gameday_gonzaga"])
        defaults.removePersistentDomain(forName: "OldGameDayTests")
    }

    func testTeamLabels() {
        XCTAssertEqual(GameDayTeam.allCases.map(\.label), ["Gonzaga men’s basketball", "WSU football", "EWU football"])
    }
}

/// The new entries in the timeline and the saved list.
final class NewTimelineEntriesTests: XCTestCase {
    @MainActor
    func testForecastSlowdownsAndLunchJoinToday() throws {
        let today = Backend.dayID(for: .now)
        let forecast = try XCTUnwrap(DayForecast(fields: ["day": today, "headline": "Sunny; high 60°", "high": 60]))
        let lunch = SchoolLunch(day: today, levels: [
            .elementary: .init(featured: ["Pizza"], alternate: [], also: [], everyday: false),
            .high: .init(featured: ["Tacos"], alternate: [], also: [], everyday: true),
        ])
        let traffic = TrafficSlowdowns(events: [
            TrafficSlowdown(id: "flow-1", text: "Heavy traffic on I-90", road: "I-90", direction: "eastbound", level: "heavy",
                            worst: "heavy", started: .now.addingTimeInterval(-60)),
        ])
        let store = AlertsStore(source: .fixed([], nil, traffic: traffic, forecast: forecast, lunch: lunch))
        store.start()
        XCTAssertEqual(Set(store.alerts.map(\.id)), ["forecast-\(today)", "flow-1"], "no schools picked: no lunch")

        // An elementary and a high school picked: both menus, each its own entry.
        store.setLunchLevels([.elementary, .high])
        XCTAssertEqual(Set(store.alerts.filter { $0.tag == .lunch }.map(\.id)), ["lunch-\(today)-elementary", "lunch-\(today)-high"])
        XCTAssertEqual(Set(store.alerts.filter { $0.tag == .lunch }.map(\.title)), ["Pizza", "Tacos"])
        // A middle school has no menu that day: nothing for it.
        store.setLunchLevels([.middle])
        XCTAssertNil(store.alerts.first { $0.tag == .lunch })
    }

    /// An old forecast or lunch stays on its own day, not today.
    @MainActor
    func testYesterdaysForecastIsNotTodays() throws {
        let yesterday = Backend.dayID(for: .now.addingTimeInterval(-86_400))
        let forecast = try XCTUnwrap(DayForecast(fields: ["day": yesterday, "headline": "Rain; high 47°", "high": 47]))
        let store = AlertsStore(source: .fixed([], nil, forecast: forecast))
        store.start()
        XCTAssertTrue(store.alerts.isEmpty)
        XCTAssertEqual(store.alerts(on: .now.addingTimeInterval(-86_400))?.map(\.id), ["forecast-\(yesterday)"])
    }

    /// Saved copies are recognized by their ids (the saved list keeps only a few fields).
    func testSavedCopies() throws {
        func saved(_ id: String) throws -> NewsAlert {
            try XCTUnwrap(NewsAlert(savedFields: ["id": id, "headline": "Headline", "time": Date.now, "category": "community"]))
        }
        let forecast = try saved("forecast-2026-11-09")
        XCTAssertEqual(forecast.category, .weather)
        XCTAssertEqual(forecast.tag, .forecast)
        XCTAssertNil(forecast.forecast, "a saved forecast reads as a story")
        let lunch = try saved("lunch-2026-11-13-high")
        XCTAssertEqual(lunch.category, .schools)
        XCTAssertEqual(lunch.iconName, "icon-lunch")
        let flow = try saved("flow-090-eb-202611111651")
        XCTAssertEqual(flow.category, .traffic)
        XCTAssertEqual(flow.iconName, "icon-congestion")
        XCTAssertTrue(flow.canReportError)
    }
}

/// 9q: the events carry the website's names and parameters.
final class ReaderAnalyticsTests: XCTestCase {
    /// cleanSearch on the site: nothing that could identify a person.
    func testSearchTerms() {
        XCTAssertEqual(ReaderAnalytics.searchTerm("  North   Division  "), "north division")
        XCTAssertNil(ReaderAnalytics.searchTerm("ab"), "under 3 characters")
        XCTAssertNil(ReaderAnalytics.searchTerm("jim@example.com"))
        XCTAssertNil(ReaderAnalytics.searchTerm("5095551234"))
        XCTAssertNil(ReaderAnalytics.searchTerm("1234 n division"), "a house number")
        XCTAssertEqual(ReaderAnalytics.searchTerm("i-90"), "i-90")
        XCTAssertEqual(ReaderAnalytics.searchTerm(String(repeating: "a", count: 80))?.count, 60)
    }

    func testStoryParameters() throws {
        let now = Date.now
        let scanner = ScannerReport(id: "scanner-1", time: now, type: "hazmat", text: "Gas leak").timelineEntry
        XCTAssertEqual(ReaderAnalytics.storyType(scanner), "scanner")
        XCTAssertEqual(ReaderAnalytics.storyType(WeatherServiceAlert(id: "nws-1", event: "Wind Advisory", sent: now).timelineEntry()), "weather_alert")
        XCTAssertEqual(ReaderAnalytics.storyType(FinalScore(id: "1", sport: "Hockey", ended: now, headline: "Chiefs win").timelineEntry), "final_score")
        let flow = TrafficSlowdown(id: "flow-1", text: "Heavy traffic", road: "I-90", direction: "eastbound", level: "heavy",
                                   worst: "heavy", started: now).timelineEntry
        XCTAssertEqual(ReaderAnalytics.storyType(flow), "traffic_flow")
        let forecast = try XCTUnwrap(DayForecast(fields: ["day": "2026-11-09", "headline": "Sunny"])).timelineEntry(today: "2026-11-09")
        XCTAssertEqual(ReaderAnalytics.storyType(forecast), "forecast")

        let parameters = ReaderAnalytics.storyParameters(scanner)
        XCTAssertEqual(parameters["story_id"] as? String, "scanner-1")
        XCTAssertEqual(parameters["story_category"] as? String, "fire")
        XCTAssertEqual(parameters["story_headline"] as? String, "Gas leak")
        XCTAssertEqual(parameters["story_day"] as? String, Backend.dayID(for: now))
        XCTAssertEqual(parameters["breaking"] as? String, "no")
        XCTAssertEqual(parameters["update"] as? String, "no")
    }

    /// Analytics keeps 100 characters of a value; empty ones are left out.
    func testCleaning() {
        let cleaned = ReaderAnalytics.clean(["long": String(repeating: "x", count: 150), "empty": "", "count": 3])
        XCTAssertEqual((cleaned["long"] as? String)?.count, 100)
        XCTAssertNil(cleaned["empty"])
        XCTAssertEqual(cleaned["count"] as? Int, 3)
    }

    func testReaderProperties() {
        let reader = ReaderAnalytics.Reader(signedIn: true, theme: "dark", morningForecast: false, hiddenCategories: 2,
                                            schoolsPicked: 3, schoolLunch: "off", notifications: true, nearMe: false)
        XCTAssertEqual(reader.properties, [
            "signed_in": "yes", "theme": "dark", "morning_forecast": "off", "hidden_categories": "2", "schools_picked": "3",
            "school_lunch": "off", "notifications": "on", "near_me": "off",
        ])
    }
}
