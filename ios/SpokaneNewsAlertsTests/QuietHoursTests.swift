import XCTest
@testable import SpokaneNewsAlerts

final class QuietHoursTests: XCTestCase {
    private let calendar: Calendar = {
        var calendar = Calendar(identifier: .gregorian)
        calendar.timeZone = TimeZone(identifier: "America/Los_Angeles")!
        return calendar
    }()

    private func at(_ hour: Int, _ minute: Int = 0) -> Date {
        calendar.date(from: DateComponents(year: 2026, month: 10, day: 14, hour: hour, minute: minute))!
    }

    func testOvernightWindowRunsPastMidnight() {
        let night = QuietHours(isOn: true, start: 22 * 60, end: 7 * 60)
        XCTAssertTrue(night.contains(at(23, 30), calendar: calendar))
        XCTAssertTrue(night.contains(at(2), calendar: calendar))
        XCTAssertTrue(night.contains(at(22), calendar: calendar), "the start minute is quiet")
        XCTAssertFalse(night.contains(at(7), calendar: calendar), "the end minute is not")
        XCTAssertFalse(night.contains(at(12), calendar: calendar))
    }

    func testSameDayWindow() {
        let afternoon = QuietHours(isOn: true, start: 13 * 60, end: 15 * 60)
        XCTAssertTrue(afternoon.contains(at(14), calendar: calendar))
        XCTAssertFalse(afternoon.contains(at(16), calendar: calendar))
    }

    func testOffOrEmptyWindowIsNeverQuiet() {
        XCTAssertFalse(QuietHours(isOn: false, start: 22 * 60, end: 7 * 60).contains(at(23), calendar: calendar))
        XCTAssertFalse(QuietHours(isOn: true, start: 9 * 60, end: 9 * 60).contains(at(9), calendar: calendar))
    }

    func testBreakingAlertsStillSound() {
        let night = QuietHours(isOn: true, start: 22 * 60, end: 7 * 60)
        XCTAssertTrue(night.silences(urgency: 3, at: at(23), calendar: calendar))
        XCTAssertFalse(night.silences(urgency: 4, at: at(23), calendar: calendar))
        XCTAssertFalse(night.silences(urgency: 5, at: at(23), calendar: calendar))
        XCTAssertFalse(night.silences(urgency: 3, at: at(12), calendar: calendar))
        // Summaries are routine even when a story in them is urgent.
        XCTAssertTrue(night.silences(urgency: 5, isSummary: true, at: at(23), calendar: calendar))
        XCTAssertFalse(night.silences(urgency: 5, isSummary: true, at: at(12), calendar: calendar))
    }

    func testDefaultsAreTenToSeven() {
        XCTAssertEqual(QuietHours.defaultStart, 22 * 60)
        XCTAssertEqual(QuietHours.defaultEnd, 7 * 60)
    }
}
