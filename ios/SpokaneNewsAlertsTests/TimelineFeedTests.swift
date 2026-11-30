import XCTest
@testable import SpokaneNewsAlerts

final class TimelineFeedTests: XCTestCase {
    private func alert(_ id: String, minutesAfterSeven: Int = 0, title: String = "Headline") -> NewsAlert {
        // 7:00 AM PDT on Oct 8 2026
        let time = Date(timeIntervalSince1970: 1_791_468_000 + Double(minutesAfterSeven) * 60)
        return NewsAlert(
            id: id, category: .traffic, time: time, label: "Traffic", title: title, pushText: nil,
            summary: "", source: "WSDOT", sourceNote: nil, sourceURL: nil, isBreaking: false, imageURL: nil)
    }

    func testShowsEverythingWhileAtTheTop() {
        var feed = TimelineFeed()
        feed.receive([alert("a")], holdNewArrivals: false)
        feed.receive([alert("b"), alert("a")], holdNewArrivals: false)
        XCTAssertEqual(feed.visible.map(\.id), ["b", "a"])
        XCTAssertEqual(feed.pendingCount, 0)
    }

    func testHoldsNewArrivalsWhileScrolledDown() {
        var feed = TimelineFeed()
        feed.receive([alert("a")], holdNewArrivals: false)
        feed.receive([alert("c"), alert("b"), alert("a")], holdNewArrivals: true)
        XCTAssertEqual(feed.visible.map(\.id), ["a"])
        XCTAssertEqual(feed.pendingCount, 2)

        feed.showPending()
        XCTAssertEqual(feed.visible.map(\.id), ["c", "b", "a"])
        XCTAssertEqual(feed.pendingCount, 0)
    }

    func testEditsAndRemovalsApplyWhileHolding() {
        var feed = TimelineFeed()
        feed.receive([alert("b"), alert("a")], holdNewArrivals: false)
        feed.receive([alert("c"), alert("a", title: "Updated")], holdNewArrivals: true)
        XCTAssertEqual(feed.visible.map(\.id), ["a"])
        XCTAssertEqual(feed.visible.first?.title, "Updated")
        XCTAssertEqual(feed.pendingCount, 1)
    }

    func testFirstLoadIsNeverHeld() {
        var feed = TimelineFeed()
        feed.receive([alert("a")], holdNewArrivals: true)
        XCTAssertEqual(feed.visible.map(\.id), ["a"])
        XCTAssertEqual(feed.pendingCount, 0)
    }

    func testCountLabel() {
        XCTAssertEqual(TimelineFeed.countLabel(for: []), "0 ALERTS TODAY")
        XCTAssertEqual(TimelineFeed.countLabel(for: [alert("a", minutesAfterSeven: 30)]), "1 ALERT SINCE 7 AM")
        XCTAssertEqual(
            TimelineFeed.countLabel(for: [alert("b", minutesAfterSeven: 155), alert("a", minutesAfterSeven: 30)]),
            "2 ALERTS SINCE 7 AM")
    }
}
