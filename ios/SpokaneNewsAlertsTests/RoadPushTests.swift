import XCTest
@testable import SpokaneNewsAlerts

/// Section 9b: a tapped road closure notification ("type": "road", "roadIds") opens the Roads tab.
final class RoadPushTests: XCTestCase {
    private let report = RoadsReport(alerts: [
        RoadAlert(fields: ["id": "wsdot-1", "text": "SR 290 closed at Argonne."])!,
        RoadAlert(fields: ["id": "city-2", "text": "Washington Street closed between 8th and 3rd."])!,
        RoadAlert(fields: ["id": "city-3", "text": "Lane closures on Division."])!,
    ], updatedAt: nil)

    func testIdList() {
        XCTAssertEqual(PushManager.idList("city-2, wsdot-1,,"), ["city-2", "wsdot-1"])
        XCTAssertEqual(PushManager.idList(nil), [])
        XCTAssertEqual(PushManager.idList(42), [])
    }

    func testOneClosureOpensItsDetail() {
        XCTAssertEqual(report.target(for: ["city-2"]), .detail(report.alerts.first { $0.id == "city-2" }!))
    }

    /// Several scroll to the first in the notification's order that is still listed.
    func testSeveralScrollToTheFirst() {
        XCTAssertEqual(report.target(for: ["gone", "city-3", "wsdot-1"]), .list("city-3"))
    }

    /// Only one of several still listed: open it.
    func testOneLeftOfSeveralOpensIt() {
        XCTAssertEqual(report.target(for: ["gone", "wsdot-1"]), .detail(report.alerts.first { $0.id == "wsdot-1" }!))
    }

    func testClearedClosuresJustShowTheList() {
        XCTAssertEqual(report.target(for: ["gone"]), .none)
        XCTAssertEqual(report.target(for: []), .none)
    }
}
