import XCTest
@testable import SpokaneNewsAlerts

/// Section 9i: the picked schools' events in the Now timeline (schoolsByDay in the site's data.js).
final class SchoolTimelineTests: XCTestCase {
    private func at(_ iso: String) -> Date { SpokaneTime.parseISO(iso)! }

    private let names = [18772: "Ferris High School", 18766: "Peperzak Middle School"]

    private var events: [Int: [SchoolEvent]] {
        [
            18772: [
                SchoolEvent(id: "1", title: "Volleyball Game v Mead @ Ferris", start: at("2026-11-04T16:30:00-08:00"),
                            end: at("2026-11-04T18:30:00-08:00"), place: "Ferris High School Gym", kind: .game, sport: "Volleyball"),
                SchoolEvent(id: "2", title: "Fall Break - NO SCHOOL", start: at("2026-11-03T00:00:00-08:00"),
                            end: at("2026-11-06T00:00:00-08:00"), allDay: true, kind: .schedule),
                SchoolEvent(id: "3", title: "Cross Country Practice", start: at("2026-11-04T15:00:00-08:00"), kind: .practice),
            ],
            18766: [
                SchoolEvent(id: "4", title: "Fall Fest Dance", start: at("2026-11-04T19:00:00-08:00"),
                            end: at("2026-11-04T21:00:00-08:00"), place: "Peperzak Gym", kind: .event),
                SchoolEvent(id: "5", title: "Zero Hour Band", start: at("2026-11-04T05:30:00-08:00"), kind: .event),
                SchoolEvent(id: "6", title: "Tomorrow's Game", start: at("2026-11-05T16:00:00-08:00"), kind: .game),
            ],
        ]
    }

    private func entries(now: String, picked: [Int] = [18772, 18766]) -> [String: [NewsAlert]] {
        SchoolTimeline.entriesByDay(picked: picked, events: events, names: names, now: at(now))
    }

    func testPostedAtSixOnTheirDaySoTonightsEventShowsThisMorning() throws {
        let today = try XCTUnwrap(entries(now: "2026-11-04T07:00:00-08:00")["2026-11-04"])
        let dance = try XCTUnwrap(today.first { $0.title == "Fall Fest Dance" })
        XCTAssertEqual(dance.time, at("2026-11-04T06:00:00-08:00"))
        XCTAssertEqual(dance.id, "school-18766-4")
        XCTAssertEqual(dance.category, .schools)
        XCTAssertEqual(dance.tag, .school)
        XCTAssertEqual(dance.location, "Peperzak Gym")
        XCTAssertEqual(dance.summary, "Peperzak Middle School")
        XCTAssertFalse(today.contains { $0.title == "Cross Country Practice" }, "practices are left out")
        XCTAssertNil(entries(now: "2026-11-04T07:00:00-08:00")["2026-11-05"], "tomorrow's wait for tomorrow")
    }

    func testEarlierThanSixPostsAtItsStart() throws {
        let early = try XCTUnwrap(entries(now: "2026-11-04T05:45:00-08:00")["2026-11-04"])
        XCTAssertEqual(early.map(\.title), ["Zero Hour Band"], "nothing else has reached 6 AM yet")
        XCTAssertEqual(early.first?.time, at("2026-11-04T05:30:00-08:00"))
        XCTAssertNil(entries(now: "2026-11-04T05:00:00-08:00")["2026-11-04"])
    }

    func testMetaLineSaysWhenAndWhat() throws {
        let today = try XCTUnwrap(entries(now: "2026-11-04T07:00:00-08:00")["2026-11-04"])
        func meta(_ title: String) -> String? { today.first { $0.title == title }?.metaLine() }
        XCTAssertEqual(meta("Fall Fest Dance"), "7:00 PM TO 9:00 PM · SCHOOL EVENT")
        XCTAssertEqual(meta("Volleyball Game v Mead @ Ferris"), "4:30 PM TO 6:30 PM · VOLLEYBALL")
        XCTAssertEqual(meta("Zero Hour Band"), "5:30 AM · SCHOOL EVENT", "no end, no TO")
    }

    func testAllDayEventsRunningSeveralDaysSayThroughWhichDay() throws {
        let start = try XCTUnwrap(entries(now: "2026-11-04T07:00:00-08:00")["2026-11-03"])
        let fallBreak = try XCTUnwrap(start.first)
        XCTAssertEqual(fallBreak.metaLine(), "ALL DAY · SCHEDULE")
        XCTAssertEqual(fallBreak.summary, "Ferris High School · Through Thursday, November 5")
        XCTAssertEqual(fallBreak.time, at("2026-11-03T06:00:00-08:00"), "all day: 6 AM, never midnight")
        XCTAssertNil(entries(now: "2026-11-04T07:00:00-08:00")["2026-11-04"]?.first { $0.title.hasPrefix("Fall Break") },
                     "listed only on its first day")
    }

    func testOnlyThePickedSchools() {
        let ferrisOnly = entries(now: "2026-11-04T23:00:00-08:00", picked: [18772])
        XCTAssertTrue(ferrisOnly.values.joined().allSatisfy { $0.id.hasPrefix("school-18772-") })
        XCTAssertTrue(entries(now: "2026-11-04T23:00:00-08:00", picked: []).isEmpty)
    }

    /// Saved on Nov 4 before Schools existed, they said "community".
    func testSavedSchoolEventsReadAsSchools() throws {
        let saved = try XCTUnwrap(NewsAlert(savedFields: ["id": "school-18766-4", "headline": "Fall Fest Dance",
                                                         "time": Date(), "category": "community"]))
        XCTAssertEqual(saved.category, .schools)
        XCTAssertEqual(saved.tag, .school)
    }

    /// Picks made signed out are added to the account's at sign-in, after its own.
    func testSignedOutPicksAreAddedNotReplaced() {
        var account = DisplayPrefs()
        account.schools = [18772, 18727]
        XCTAssertEqual(account.adding(schools: [18766, 18772]).schools, [18772, 18727, 18766])
        XCTAssertEqual(account.adding(schools: []), account)
    }
}
