import XCTest
@testable import SpokaneNewsAlerts

/// The fields must match the site's firestore.rules for errorReports exactly, or the write is refused.
final class ErrorReportTests: XCTestCase {
    private func alert(tag: NewsAlert.Tag? = nil) -> NewsAlert {
        var alert = SampleData.alerts()[0]
        alert.tag = tag
        return alert
    }

    func testOnlyTheFieldsTheRulesAllow() {
        let fields = ErrorReport.story(alert()).fields(reasons: ["duplicate"], message: " Same as the 9:12 story ", uid: nil, appVersion: "1.0")
        XCTAssertEqual(Set(fields.keys), ["kind", "itemId", "day", "headline", "reasons", "message", "uid", "platform", "appVersion", "status"])
        XCTAssertEqual(fields["platform"] as? String, "ios")
        XCTAssertEqual(fields["status"] as? String, "new")
        XCTAssertEqual(fields["message"] as? String, "Same as the 9:12 story")
        XCTAssertTrue(fields["uid"] is NSNull)
        XCTAssertEqual((fields["day"] as? String)?.count, 10)
    }

    func testKindFollowsTheTag() {
        XCTAssertEqual(ErrorReport.story(alert()).kind, .alert)
        XCTAssertEqual(ErrorReport.story(alert(tag: .scanner)).kind, .report)
        XCTAssertEqual(ErrorReport.story(alert(tag: .nws)).kind, .nws)
        XCTAssertEqual(ErrorReport.road(SampleData.roads.alerts[0]).kind, .road)
        XCTAssertEqual(ErrorReport.road(SampleData.roads.alerts[0]).day, "")
    }

    /// A road reason ("reopened") is not sent for a story, and the order is the sheet's.
    func testReasonsAreLimitedToTheKindsKeys() {
        let story = ErrorReport.story(alert()).fields(reasons: ["other", "reopened", "wrong_location"], message: "", uid: "u", appVersion: "1.0")
        XCTAssertEqual(story["reasons"] as? [String], ["wrong_location", "other"])
        let allowed: Set = ["wrong_location", "missing_info", "wrong_details", "outdated", "not_local", "duplicate", "names_person", "reopened", "other"]
        XCTAssertTrue(Set((ErrorReport.storyReasons + ErrorReport.roadReasons).map(\.key)).isSubset(of: allowed))
        XCTAssertLessThanOrEqual(ErrorReport.storyReasons.count, 8)
    }

    func testLimits() {
        var report = ErrorReport.story(alert())
        report.headline = String(repeating: "h", count: 400)
        report.itemID = String(repeating: "i", count: 150)
        let fields = report.fields(reasons: [], message: String(repeating: "m", count: 1500), uid: nil, appVersion: String(repeating: "9", count: 30))
        XCTAssertEqual((fields["headline"] as? String)?.count, 300)
        XCTAssertEqual((fields["itemId"] as? String)?.count, 100)
        XCTAssertEqual((fields["message"] as? String)?.count, 1000)
        XCTAssertEqual((fields["appVersion"] as? String)?.count, 20)
    }

    func testNeedsAReasonOrANote() {
        XCTAssertFalse(ErrorReport.canSend(reasons: [], message: "   "))
        XCTAssertTrue(ErrorReport.canSend(reasons: ["other"], message: ""))
        XCTAssertTrue(ErrorReport.canSend(reasons: [], message: "Wrong street"))
    }
}
