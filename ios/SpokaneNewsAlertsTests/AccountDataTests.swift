import XCTest
@testable import SpokaneNewsAlerts

final class AccountDataTests: XCTestCase {
    private func alert(_ category: AlertCategory, breaking: Bool = false, update: Bool = false) -> NewsAlert {
        NewsAlert(id: "450", category: category, time: Date(timeIntervalSince1970: 1_791_991_505), label: category.label,
                  title: "Construction closes Pines Road", pushText: "Pines Road is closed.", summary: "Use the new alignment.",
                  source: "", sourceNote: nil, sourceURL: nil, isBreaking: breaking, imageURL: nil,
                  location: "North Pines Road, Spokane Valley", isUpdate: update, day: "2026-10-14")
    }

    // MARK: Display preferences (usePrefs in site/src/data.js)

    func testDefaultsShowEverything() {
        let prefs = DisplayPrefs.default
        XCTAssertTrue(prefs.wants(alert(.fire)))
        XCTAssertTrue(prefs.wants(alert(.community, update: true)))
        XCTAssertEqual(prefs.shownCategoryCount, AlertCategory.allCases.count)
    }

    func testPrefsFilterLikeTheSite() {
        var prefs = DisplayPrefs.default
        prefs.categories["community"] = false
        XCTAssertFalse(prefs.wants(alert(.community)))
        XCTAssertTrue(prefs.wants(alert(.traffic)))
        // The feed filters by category only, as the site now does: updates and routine alerts all show.
        XCTAssertTrue(prefs.wants(alert(.traffic, update: true)))
        XCTAssertTrue(prefs.wants(alert(.traffic, breaking: false)))
    }

    func testPrefsRoundTripThroughTheSiteShape() {
        var prefs = DisplayPrefs.default
        prefs.categories["crime"] = false
        let fields = prefs.fields
        XCTAssertEqual((fields["categories"] as? [String: Bool])?.count, 8, "every category is written, as on the site")
        XCTAssertEqual(Set(fields.keys), ["categories", "schools", "theme"], "retired settings are not written back")
        XCTAssertEqual(DisplayPrefs(fields: fields), prefs.normalized)
        // Missing values fall back to the defaults.
        XCTAssertEqual(DisplayPrefs(fields: [:]), .default)
    }

    /// prefs.theme, shared with the site: "system" unless it's "light" or "dark".
    func testThemeFollowsTheSite() {
        XCTAssertEqual(DisplayPrefs(fields: ["theme": "dark"]).appTheme, .dark)
        XCTAssertEqual(DisplayPrefs(fields: ["theme": "light"]).appTheme, .light)
        XCTAssertEqual(DisplayPrefs(fields: ["theme": "sepia"]).appTheme, .system)
        XCTAssertEqual(DisplayPrefs.default.fields["theme"] as? String, "system")
        var prefs = DisplayPrefs.default
        prefs.theme = "dark"
        XCTAssertEqual(DisplayPrefs(fields: prefs.fields).appTheme, .dark)
    }

    // MARK: Saved stories (users/{uid}/saved/{alertId})

    func testSavedFieldsAreExactlyWhatTheRulesAllow() {
        let allowedByRules: Set = ["id", "day", "category", "headline", "summary", "where", "isUpdate", "breaking", "time", "savedAt"]
        let written = Set(alert(.traffic).savedFields.keys).union(["savedAt"])   // the store adds savedAt
        XCTAssertEqual(written, allowedByRules)
    }

    func testSavedStoryRoundTrip() throws {
        let original = alert(.traffic, breaking: true, update: true)
        let restored = try XCTUnwrap(NewsAlert(savedFields: original.savedFields))
        XCTAssertEqual(restored.id, "450")
        XCTAssertEqual(restored.category, .traffic)
        XCTAssertEqual(restored.title, original.title)
        XCTAssertEqual(restored.summary, original.summary)
        XCTAssertEqual(restored.location, original.location)
        XCTAssertEqual(restored.time, original.time)
        XCTAssertEqual(restored.day, "2026-10-14")
        XCTAssertTrue(restored.isBreaking)
        XCTAssertEqual(restored.isUpdate, true)
    }

    /// The site's SAVED_LIMITS, so 200 stories fit in one list document.
    func testSavedFieldsRespectTheListSizeLimits() {
        var long = alert(.fire)
        long.title = String(repeating: "a", count: 900)
        long.summary = String(repeating: "b", count: 9000)
        long.location = String(repeating: "c", count: 900)
        XCTAssertEqual((long.savedFields["headline"] as? String)?.count, 300)
        XCTAssertEqual((long.savedFields["summary"] as? String)?.count, 2500)
        XCTAssertEqual((long.savedFields["where"] as? String)?.count, 200)
    }

    func testStoriesSavedOnTheWebsiteAreRead() throws {
        // What the site's toSavedDoc writes, after Timestamps become Dates.
        let restored = try XCTUnwrap(NewsAlert(savedFields: [
            "id": "447", "day": "2026-10-14", "category": "government", "headline": "NAACP hosts candidate forum",
            "summary": "Tonight at 6 p.m.", "where": "", "isUpdate": false, "breaking": false,
            "time": Date(timeIntervalSince1970: 1_791_986_892), "savedAt": Date(),
        ]))
        XCTAssertEqual(restored.category, .government)
        XCTAssertNil(restored.location)
    }

    // MARK: Live scores

    func testDecodesCollegeGames() throws {
        let scores = CollegeScores(fields: ["games": [
            ["id": "2", "sport": "College Football", "start": "2026-10-17T16:00-07:00", "state": "pre",
             "detail": "Sat Oct 17, 4:00 PM", "tv": "ESPN+", "venue": "Roos Field, Cheney",
             "home": ["name": "E Washington", "score": "", "rank": NSNull(), "local": true, "winner": false],
             "away": ["name": "Montana St", "score": "", "rank": 6, "local": false, "winner": false]],
            ["id": "1", "sport": "Women's Basketball", "start": "2026-10-14T13:00-07:00", "state": "in", "detail": "3rd 4:12",
             "tv": "ESPN+", "venue": "", "home": ["name": "Gonzaga", "score": "51", "local": true], "away": ["name": "Portland", "score": "44"]],
        ]])
        XCTAssertEqual(scores.games.map(\.id), ["1", "2"], "ordered by start")
        let upcoming = scores.games[1]
        XCTAssertEqual(upcoming.state, .pre)
        XCTAssertEqual(upcoming.away.rank, 6)
        XCTAssertTrue(upcoming.home.isLocal)
        XCTAssertEqual(upcoming.metaLine, "COLLEGE FOOTBALL · ESPN+ · ROOS FIELD, CHENEY")
        XCTAssertEqual(scores.games[0].state, .live)
        XCTAssertEqual(scores.filtered(sport: "College Football", needle: "").map(\.id), ["2"])
        XCTAssertEqual(scores.filtered(sport: nil, needle: "gonzaga").map(\.id), ["1"])
    }

    func testDecodesYouthFootball() throws {
        let youth = YouthScores(fields: ["league": "INYFC", "divisions": [
            ["name": "4th Grade", "games": [
                ["id": "y1", "state": "post", "detail": "Final", "location": "Union Stadium",
                 "home": ["name": "Falcons", "score": "18", "winner": true], "away": ["name": "Wildcats", "score": "6", "winner": false]],
                ["id": "y2", "state": "pre", "detail": "Score not posted", "location": "",
                 "home": ["name": "Wildcats", "score": ""], "away": ["name": "G-Men", "score": ""]],
            ], "standings": [["team": "Wildcats", "w": 4, "l": 2, "t": 0, "pf": 137, "pa": 66]]],
        ]])
        XCTAssertEqual(youth.league, "INYFC")
        XCTAssertEqual(youth.gameCount, 2)
        let division = try XCTUnwrap(youth.divisions.first)
        XCTAssertEqual(division.shortName, "4th")
        XCTAssertTrue(division.games[0].home.isWinner)
        XCTAssertTrue(division.games[1].isResult, "a past game without a score is listed with the results")
        XCTAssertEqual(division.standings.first?.pointsFor, 137)
        XCTAssertEqual(division.filteredGames(needle: "union").map(\.id), ["y1"])
    }
}

private extension DisplayPrefs {
    /// As read back from the site's shape, where every category is listed explicitly.
    var normalized: DisplayPrefs {
        var copy = self
        copy.categories = Dictionary(uniqueKeysWithValues: AlertCategory.allCases.map { ($0.rawValue, shows($0)) })
        return copy
    }
}
