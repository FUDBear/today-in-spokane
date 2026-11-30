import XCTest
@testable import SpokaneNewsAlerts

@MainActor
final class BrowseTests: XCTestCase {
    private func alert(_ id: String, _ category: AlertCategory, title: String, location: String? = nil) -> NewsAlert {
        NewsAlert(id: id, category: category, time: .now, label: category.label, title: title, pushText: nil,
                  summary: "", source: "", sourceNote: nil, sourceURL: nil, isBreaking: false, imageURL: nil,
                  location: location)
    }

    func testCategoryAndSearchFilterAlerts() {
        let browse = BrowseState()
        let fire = alert("1", .fire, title: "Brush fire near Indian Canyon")
        let crash = alert("2", .traffic, title: "I-90 blocked", location: "Division Street, Spokane")

        XCTAssertTrue(browse.matches(fire) && browse.matches(crash))
        XCTAssertFalse(browse.isFilteringAlerts)

        browse.category = AlertCategory.traffic.rawValue
        XCTAssertFalse(browse.matches(fire))
        XCTAssertTrue(browse.matches(crash))
        XCTAssertEqual(browse.categorySuffix, " · TRAFFIC")

        browse.category = BrowseState.all
        browse.query = "  DIVISION "
        XCTAssertFalse(browse.matches(fire))
        XCTAssertTrue(browse.matches(crash), "search covers the place")
        XCTAssertTrue(browse.isFilteringAlerts)

        browse.endSearch()
        XCTAssertEqual(browse.query, "")
        XCTAssertFalse(browse.isSearching)
    }

    func testCategoryFilterCounts() {
        let items = FilterItem.categories(counting: [
            alert("1", .fire, title: "a"), alert("2", .fire, title: "b"), alert("3", .crime, title: "c"),
        ])
        XCTAssertEqual(items.map(\.key), AlertCategory.allCases.map(\.rawValue))
        XCTAssertEqual(items.first { $0.key == "fire" }?.count, 2)
        XCTAssertEqual(items.first { $0.key == "crime" }?.count, 1)
        XCTAssertEqual(items.first { $0.key == "weather" }?.count, 0)
    }

    func testRoadSearchCoversRoadNames() {
        let road = RoadAlert(id: "1", source: .wsdot, text: "Lane closed near Fairchild.", impact: .medium, roads: ["US 2"])
        XCTAssertTrue(road.matches("us 2"))
        XCTAssertTrue(road.matches("fairchild"))
        XCTAssertFalse(road.matches("i-90"))
        XCTAssertTrue(road.matches(""))
    }

    func testScoresFilterBySportAndSearch() {
        let day = ScoreDay(sections: [
            ScoreSection(level: "High School", sport: "Volleyball", games: [ScoreGame(result: "Cheney def. Mead")]),
            ScoreSection(level: "High School", sport: "Girls Soccer", games: [
                ScoreGame(result: "Central Valley at Shadle Park", venue: "at ONE Spokane Stadium"),
                ScoreGame(result: "Gonzaga Prep 2, Lewis and Clark 1"),
            ]),
        ], sourceName: nil)

        XCTAssertEqual(day.filtered(sport: "Volleyball", needle: "").sections.map(\.sport), ["Volleyball"])
        let searched = day.filtered(sport: nil, needle: "stadium")
        XCTAssertEqual(searched.sections.flatMap(\.games).map(\.result), ["Central Valley at Shadle Park"])
        XCTAssertEqual(day.filtered(sport: nil, needle: "soccer").sections.flatMap(\.games).count, 2, "search covers the sport")
        XCTAssertTrue(day.filtered(sport: "Football", needle: "").sections.isEmpty)
    }

    func testConditionsGoStaleAfterThreeHours() {
        let now = Date.now
        XCTAssertTrue(Conditions(tempF: 54, aqi: 40, updatedAt: now.addingTimeInterval(-2 * 3600)).isFresh(now: now))
        XCTAssertFalse(Conditions(tempF: 54, aqi: 40, updatedAt: now.addingTimeInterval(-4 * 3600)).isFresh(now: now))
        XCTAssertFalse(Conditions(tempF: 54, aqi: 40).isFresh(now: now), "no timestamp means not shown, as on the site")
    }

    func testConditionsReadSkyAndLow() throws {
        let conditions = try XCTUnwrap(Conditions(fields: [
            "tempF": 54, "aqi": 45, "aqiLabel": "Good", "sky": "Mostly clear", "lowNote": "Low 38° tonight", "updatedAt": Date.now,
        ]))
        XCTAssertEqual(conditions.temperature, "54°")
        XCTAssertEqual(conditions.sky, "Mostly clear")
        XCTAssertEqual(conditions.lowNote, "Low 38° tonight")
    }

    func testEarlierDayHeadings() {
        let today = SpokaneTime.startOfDay(for: Date(timeIntervalSince1970: 1_791_991_505)) // Oct 14 2026
        let yesterday = SpokaneTime.calendar.date(byAdding: .day, value: -1, to: today)!
        let twoDaysAgo = SpokaneTime.calendar.date(byAdding: .day, value: -2, to: today)!
        XCTAssertEqual(NowView.heading(for: yesterday, today: today), "YESTERDAY")
        XCTAssertEqual(NowView.heading(for: twoDaysAgo, today: today), "MONDAY, OCTOBER 12")
    }

    func testSportColorIsStable() {
        XCTAssertEqual(Palette.sport("Volleyball"), Palette.sport("Volleyball"))
    }
}
