import XCTest
@testable import SpokaneNewsAlerts

final class NewsAlertTests: XCTestCase {
    private let eightTwentyFive = Date(timeIntervalSince1970: 1_791_991_505) // Oct 14 2026, 8:25:05 AM PDT

    /// Shaped like an entry in `days/2026-10-14`'s `alerts` array.
    private func fields(_ overrides: [String: Any?] = [:]) -> [String: Any] {
        var fields: [String: Any] = [
            "id": "450",
            "storyId": "5",
            "kind": "update",
            "category": "road_closure",
            "urgency": 5,
            "scope": "local",
            "headline": "Construction closes Pines Road between Mirabeau Parkway and East Trent Avenue",
            "alert": "Pines Road is closed for construction between Mirabeau Parkway and East Trent Avenue.",
            "detail": "Drivers can use the new Pines Road alignment to reach Trent.",
            "where": "North Pines Road at Trent and Pines, Spokane Valley",
            "eventDate": "2026-10-14",
            "reportedAt": eightTwentyFive,
        ]
        for (key, value) in overrides { fields[key] = value }
        return fields
    }

    func testDecodesAPipelineEntry() throws {
        let alert = try XCTUnwrap(NewsAlert(fields: fields()))
        XCTAssertEqual(alert.id, "450")
        XCTAssertEqual(alert.storyID, "5")
        XCTAssertEqual(alert.category, .traffic)
        XCTAssertEqual(alert.label, "Traffic")
        XCTAssertEqual(alert.time, eightTwentyFive)
        XCTAssertEqual(alert.title, "Construction closes Pines Road between Mirabeau Parkway and East Trent Avenue")
        XCTAssertEqual(alert.pushText, "Pines Road is closed for construction between Mirabeau Parkway and East Trent Avenue.")
        XCTAssertEqual(alert.summary, "Drivers can use the new Pines Road alignment to reach Trent.")
        XCTAssertEqual(alert.sourceLine, "North Pines Road at Trent and Pines, Spokane Valley")
        XCTAssertTrue(alert.isBreaking)
        XCTAssertEqual(alert.metaLine(now: eightTwentyFive), "8:25 · TRAFFIC · UPDATE")
    }

    /// Mirrors FROM_PIPELINE in the site's categories.js.
    func testMapsPipelineCategoriesLikeTheSite() {
        let expected: [String: AlertCategory] = [
            "fire": .fire, "crash": .traffic, "road_closure": .traffic, "weather_event": .weather,
            "crime": .crime, "courts": .crime, "missing_person": .crime, "government": .government,
            "education": .community, "health": .community, "business": .community,
            "community": .community, "other": .community, "something_new": .community,
        ]
        for (raw, category) in expected {
            XCTAssertEqual(NewsAlert(fields: fields(["category": raw]))?.category, category, raw)
        }
    }

    func testOtherCategoryUsesTheSiteLabel() throws {
        let alert = try XCTUnwrap(NewsAlert(fields: fields(["category": "other"])))
        XCTAssertEqual(alert.label, "Community")
    }

    func testBreakingStartsAtUrgencyFour() {
        XCTAssertEqual(NewsAlert(fields: fields(["urgency": 4]))?.isBreaking, true)
        XCTAssertEqual(NewsAlert(fields: fields(["urgency": 3]))?.isBreaking, false)
    }

    func testNewEntryHasNoUpdateTag() throws {
        let alert = try XCTUnwrap(NewsAlert(fields: fields(["kind": "new"])))
        XCTAssertEqual(alert.metaLine(now: eightTwentyFive), "8:25 · TRAFFIC")
    }

    func testEmptyWhereLeavesNoSourceLine() throws {
        let alert = try XCTUnwrap(NewsAlert(fields: fields(["where": ""])))
        XCTAssertNil(alert.location)
        XCTAssertEqual(alert.sourceLine, "")
    }

    func testAcceptsEpochAndISOTimes() {
        XCTAssertEqual(NewsAlert(fields: fields(["reportedAt": 1_791_991_505]))?.time, eightTwentyFive)
        XCTAssertEqual(NewsAlert(fields: fields(["reportedAt": 1_791_991_505_000]))?.time, eightTwentyFive)
        XCTAssertEqual(NewsAlert(fields: fields(["reportedAt": "2026-10-14T15:25:05Z"]))?.time, eightTwentyFive)
    }

    func testRejectsEntriesThatCannotBeShown() {
        XCTAssertNil(NewsAlert(fields: fields(["headline": "  "])))
        XCTAssertNil(NewsAlert(fields: fields(["reportedAt": "yesterday"])))
        XCTAssertNil(NewsAlert(fields: fields(["id": nil])))
        XCTAssertEqual(NewsAlert(fields: fields(["id": nil]), fallbackID: "2026-10-14-0")?.id, "2026-10-14-0")
    }

    func testIgnoresLinksThatAreNotWebURLs() throws {
        let alert = try XCTUnwrap(NewsAlert(fields: fields(["sourceUrl": "javascript:alert(1)", "imageUrl": ""])))
        XCTAssertNil(alert.sourceURL)
        XCTAssertNil(alert.imageURL)
    }

    func testMetaLineAddsTheDateForOlderAlerts() throws {
        let alert = try XCTUnwrap(NewsAlert(fields: fields(["kind": "new"])))
        let nextDay = eightTwentyFive.addingTimeInterval(24 * 60 * 60)
        XCTAssertEqual(alert.metaLine(now: nextDay), "OCT 14 · 8:25 · TRAFFIC")
    }

    func testDayIDUsesSpokaneTime() {
        // 11:30 PM in Spokane is already the next day in UTC.
        let lateEvening = Date(timeIntervalSince1970: 1_792_045_800) // Oct 14 2026, 11:30 PM PDT
        XCTAssertEqual(Backend.dayID(for: lateEvening), "2026-10-14")
    }
}
