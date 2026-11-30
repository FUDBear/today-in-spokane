import XCTest
@testable import SpokaneNewsAlerts

/// Shaped like what the PC publishes: scanner_alerts.py (meta/reports) and schools.py (meta/schools, schools/{id}).
final class ReportsAndSchoolsTests: XCTestCase {
    // MARK: Reports

    func testScannerReportsAreFiledUnderTheirCategoryWithATag() throws {
        let reports = ScannerReports(fields: ["updatedAt": Date(timeIntervalSince1970: 1_792_000_000), "count": 3, "reports": [
            ["id": "scanner-1", "ts": "2026-10-14T21:05:12-07:00", "type": "structure_fire",
             "text": "Structure fire reported in the 1500 block of North Ash Street, Spokane", "area": "Spokane",
             "lat": 47.6712, "lng": -117.4405],
            ["id": "scanner-2", "ts": "2026-10-15T08:40:00-07:00", "type": "pedestrian_struck",
             "text": "Vehicle vs. pedestrian reported at South Lincoln Street and West 2nd Avenue, Spokane area"],
            ["id": "scanner-3", "ts": "2026-10-15T09:10:00-07:00", "type": "police_activity", "text": "Police activity reported"],
            ["id": "bad", "ts": "", "text": "No time, so it is dropped"],
        ]])
        let byDay = reports.entriesByDay
        XCTAssertEqual(Set(byDay.keys), ["2026-10-14", "2026-10-15"], "filed under its Spokane day")
        let fire = try XCTUnwrap(byDay["2026-10-14"]?.first)
        XCTAssertEqual(fire.category, .fire)
        XCTAssertEqual(fire.tag, .scanner)
        XCTAssertEqual(fire.metaLine(now: fire.time), "9:05 · FIRE")
        XCTAssertEqual(fire.sourceLine, "Heard on dispatch radio")
        XCTAssertEqual(fire.summary, ScannerReports.note)
        XCTAssertEqual(fire.coordinate, RoadAlert.Location(latitude: 47.6712, longitude: -117.4405))
        XCTAssertTrue(fire.showsMap, "a placed fire report shows its map")
        XCTAssertEqual(byDay["2026-10-15"]?.map(\.category).sorted { $0.rawValue < $1.rawValue }, [.crime, .traffic])
        XCTAssertEqual(AlertCategory(reportType: "lines_down"), .weather)
        XCTAssertEqual(AlertCategory(reportType: "something_new"), .community)
    }

    /// Checklist 9g: the PC's summary line comes first in the details and is the row's preview;
    /// a report on a whole street carries the street's shape instead of a pin.
    func testScannerReportSummaryLineAndStreet() throws {
        let reports = ScannerReports(fields: ["reports": [
            ["id": "scanner-4", "ts": "2026-10-27T10:48:00-07:00", "type": "structure_fire",
             "text": "Structure fire reported on East Lacrosse Avenue, Spokane area", "area": "Spokane area",
             "details": "Heard on fire dispatch · 3 radio calls · Avoid the area so crews can work",
             "line": ["_p~iF~ps|U_ulLnnqC", ""]],
            ["id": "scanner-5", "ts": "2026-10-27T11:00:00-07:00", "type": "traffic_collision",
             "text": "Crash reported at North Division Street and East Francis Avenue, Spokane",
             "lat": 47.7148, "lng": -117.4113, "details": "Near Nevada Heights · Heard on police dispatch"],
        ]])
        let entries = try XCTUnwrap(reports.entriesByDay["2026-10-27"]).sorted { $0.time < $1.time }
        let street = entries[0]
        XCTAssertEqual(street.summary, "Heard on fire dispatch · 3 radio calls · Avoid the area so crews can work\n\n" + ScannerReports.note)
        XCTAssertEqual(street.preview, "Heard on fire dispatch · 3 radio calls · Avoid the area so crews can work")
        XCTAssertEqual(street.streetLine, ["_p~iF~ps|U_ulLnnqC"], "empty pieces are dropped")
        XCTAssertTrue(street.showsStreet)
        XCTAssertFalse(street.showsMap)

        let pinned = entries[1]
        XCTAssertNil(pinned.streetLine, "a report with an exact spot keeps its pin")
        XCTAssertTrue(pinned.showsMap)
        XCTAssertFalse(pinned.showsStreet)
    }

    /// Without the summary line, the preview is the start of the radio note (as on the site).
    func testScannerReportWithoutSummaryLinePreviewsTheNote() {
        let report = ScannerReport(id: "r", time: .now, type: "police_activity", text: "Police activity reported")
        XCTAssertEqual(report.timelineEntry.summary, ScannerReports.note)
        XCTAssertEqual(report.timelineEntry.preview, ScannerReports.note)
    }

    func testWeatherServiceAlertsReadAsWeatherWithAnNWSTag() throws {
        let now = try XCTUnwrap(SpokaneTime.parseISO("2026-10-20T09:00:00-07:00"))
        let nws = WeatherServiceAlerts(fields: ["alerts": [
            ["id": "nws-1", "event": "Wind Advisory", "severity": "Moderate", "urgency": "Expected",
             "sent": "2026-10-20T08:12:00-07:00", "ends": "2026-10-20T18:00:00-07:00",
             "area": "Spokane Area; Washington Palouse", "description": "West winds 20 to 30 mph.",
             "instruction": "Secure outdoor objects.", "sender": "NWS Spokane WA"],
            ["id": "nws-2", "event": "Winter Storm Warning", "severity": "Severe",
             "sent": "2026-10-20T07:00:00-07:00", "ends": "2026-10-21T10:00:00-07:00", "area": "Spokane Area",
             "description": "Heavy snow.", "instruction": ""],
        ]])
        let entries = try XCTUnwrap(nws.entriesByDay(now: now)["2026-10-20"]).sorted { $0.time > $1.time }
        XCTAssertEqual(entries.map(\.title), ["Wind Advisory until 6:00 PM", "Winter Storm Warning until Wed 10:00 AM"])
        XCTAssertEqual(entries[0].category, .weather)
        XCTAssertEqual(entries[0].tag, .nws)
        XCTAssertEqual(entries[0].sourceLine, "National Weather Service")
        XCTAssertEqual(entries[0].summary, "West winds 20 to 30 mph.\n\nWhat to do: Secure outdoor objects.")
        XCTAssertEqual(entries[0].preview, "West winds 20 to 30 mph. What to do: Secure outdoor objects.", "line breaks read as spaces")
        XCTAssertEqual(entries[0].location, "Spokane Area; Washington Palouse")
        XCTAssertEqual(entries.map(\.isBreaking), [false, true], "Severe and Extreme alerts are breaking")
    }

    @MainActor
    func testReportsAndNWSAreMixedIntoTheDaysTimeline() {
        let now = Date.now
        let story = NewsAlert(id: "story", category: .fire, time: now.addingTimeInterval(-3600), label: "Fire", title: "Fire",
                              pushText: nil, summary: "", source: "", sourceNote: nil, sourceURL: nil, isBreaking: false, imageURL: nil)
        let store = AlertsStore(source: .fixed([story], nil, reports: ScannerReports(reports: [
            ScannerReport(id: "scanner-9", time: now.addingTimeInterval(-60), type: "traffic_collision", text: "Crash reported"),
        ]), nws: WeatherServiceAlerts(alerts: [
            WeatherServiceAlert(id: "nws-9", event: "Wind Advisory", sent: now.addingTimeInterval(-1800)),
        ])))
        store.start()
        XCTAssertEqual(store.alerts.map(\.id), ["scanner-9", "nws-9", "story"], "newest first, among the stories")
    }

    func testAlertsShowWhenTheyWerePostedAndCarryTheirPlace() throws {
        let alert = try XCTUnwrap(NewsAlert(fields: [
            "id": "77", "headline": "Crash closes Division", "category": "crash",
            "reportedAt": "2026-10-20T06:10:00-07:00", "postedAt": "2026-10-20T07:05:00-07:00",
            "lat": 47.6713, "lng": -117.4113,
        ]))
        XCTAssertEqual(alert.time, SpokaneTime.parseISO("2026-10-20T07:05:00-07:00"), "posted time, not air time")
        XCTAssertTrue(alert.showsMap)
        let older = try XCTUnwrap(NewsAlert(fields: ["id": "78", "headline": "Council vote", "category": "government",
                                                     "reportedAt": "2026-10-20T06:10:00-07:00", "lat": 47.6, "lng": -117.4]))
        XCTAssertEqual(older.time, SpokaneTime.parseISO("2026-10-20T06:10:00-07:00"), "older entries fall back to reportedAt")
        XCTAssertFalse(older.showsMap, "only fire and traffic alerts show a map")
    }

    func testScannerReportsAreNeverPushedAndOldSavedReportsReadAsCommunity() {
        XCTAssertEqual(AlertCategory.pushable.count, 6, "school events aren't pushed either")
        XCTAssertFalse(AlertCategory.pushable.contains(.schools))
        let saved = NewsAlert(savedFields: ["id": "scanner-12", "headline": "Crash reported", "time": Date(), "category": "reports"])
        XCTAssertEqual(saved?.category, .community, "the retired reports category falls back to community")
        XCTAssertEqual(saved?.tag, .scanner)
    }

    // MARK: Schools

    func testDecodesTheSchoolListAndCalendar() throws {
        let schools = School.list(fields: ["schools": [
            ["id": 18772, "name": "Ferris High School", "level": "High"],
            ["id": 18727, "name": "Bemiss Elementary School", "level": "Elementary"],
            ["name": "No id"],
        ]])
        XCTAssertEqual(schools.map(\.shortName), ["Ferris", "Bemiss"])
        XCTAssertEqual(schools.map(\.level), [.high, .elementary])

        let events = SchoolEvent.list(fields: ["events": [
            ["id": "62544406", "title": "Softball Game v Chase @ Peperzak", "start": "2026-10-12T16:15:00.000-07:00",
             "end": "2026-10-12T17:45:00.000-07:00", "allDay": false, "place": "2620 E 63rd Ave, Spokane, WA 99223",
             "kind": "game", "sport": "Softball"],
            ["id": "2", "title": "Teacher Work Day- NO SCHOOL", "start": "2026-10-16T00:00:00.000-07:00",
             "end": "2026-10-16T23:59:00.000-07:00", "allDay": true, "place": "", "kind": "schedule", "sport": ""],
        ]])
        XCTAssertEqual(events.count, 2, "times with milliseconds and an offset parse")
        var game = events[0]
        XCTAssertEqual(game.start, SpokaneTime.parseISO("2026-10-12T16:15:00-07:00"))
        game.school = "Peperzak Middle School"
        XCTAssertEqual(game.gameLine, "MONDAY · 4:15 PM · PEPERZAK · SOFTBALL")
        XCTAssertTrue(events[1].allDay)
    }

    @MainActor
    func testUpcomingKeepsTodayOnwardForThePickedSchools() {
        let day = SpokaneTime.parseISO("2026-10-15T12:00:00-07:00")!
        let at = { (iso: String) in SpokaneTime.parseISO(iso)! }
        let store = SchoolsStore(source: .fixed(schools: [School(id: 1, name: "Ferris High School", level: .high),
                                                          School(id: 2, name: "Lewis and Clark High School", level: .high)],
                                                events: [
            1: [SchoolEvent(id: "a", title: "Yesterday's game", start: at("2026-10-14T16:00:00-07:00"), kind: .game),
                SchoolEvent(id: "b", title: "Late game", start: at("2026-10-16T19:00:00-07:00"), kind: .game)],
            2: [SchoolEvent(id: "c", title: "Earlier game", start: at("2026-10-15T09:00:00-07:00"), kind: .game)],
        ]))
        store.start(watching: [1])
        XCTAssertEqual(store.upcoming(for: [1], today: day).map(\.id), ["b"])
        XCTAssertEqual(store.upcoming(for: [1], today: day).first?.school, "Ferris High School")
        store.watch([1, 2])
        XCTAssertEqual(store.upcoming(for: [1, 2], today: day).map(\.id), ["c", "b"])
        XCTAssertFalse(store.isLoading([1, 2]))
    }

    // MARK: Settings shared with the website

    func testSchoolPicksRoundTripWithTheWebsitesPrefs() throws {
        let prefs = DisplayPrefs(fields: ["categories": ["fire": false], "updates": true, "importantOnly": false,
                                          "scanner": true, "schools": [18772, 18766]])
        XCTAssertEqual(prefs.schools, [18772, 18766])
        XCTAssertEqual(prefs.fields["schools"] as? [Int], [18772, 18766], "uploading keeps the website's picks")
        XCTAssertEqual(DisplayPrefs(fields: [:]).schools, [])
    }

    func testPrefsSavedByAnOlderVersionStillLoad() throws {
        let old = #"{"categories":{"fire":false},"updates":false,"importantOnly":true}"#.data(using: .utf8)!
        let prefs = try JSONDecoder().decode(DisplayPrefs.self, from: old)
        XCTAssertEqual(prefs.categories, ["fire": false])
        XCTAssertEqual(prefs.schools, [])
    }
}
