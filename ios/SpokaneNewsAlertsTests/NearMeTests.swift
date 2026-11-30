import XCTest
@testable import SpokaneNewsAlerts

final class NearMeTests: XCTestCase {
    /// The server's example (docs/ios-app-changes.md 9b): downtown at 1 mile.
    func testDowntownSquareMatchesTheServer() {
        XCTAssertEqual(NearMeGrid.topic(lat: 47.6588, lng: -117.4260, miles: 1), "near1_4765_-7829")
        XCTAssertEqual(NearMeGrid.topic(lat: 47.6588, lng: -117.4260, miles: 5), "near5_4765_-7829")
    }

    /// floor, not truncation: a longitude just west of a square's edge is in the next square west.
    func testNegativeLongitudesRoundDown() {
        XCTAssertEqual(NearMeGrid.topic(lat: 47.66, lng: -117.4351, miles: 2), "near2_4766_-7830")
    }

    func testNotActiveWithoutAPlace() {
        var settings = NearMeSettings()
        settings.isOn = true
        XCTAssertFalse(settings.isActive)
        XCTAssertNil(settings.squareTopic)
        settings.source = .pinned
        settings.pinned = .init(lat: 47.6588, lng: -117.4260)
        XCTAssertTrue(settings.isActive)
        XCTAssertEqual(settings.squareTopic, "near2_4765_-7829")
    }

    /// Earlier builds offered 5 or 10 (and 2 to 25) miles; the slider runs 1 to 5.
    func testOldRangesMoveOntoTheSlider() {
        var settings = NearMeSettings()
        for (old, new) in [(10, 5), (25, 5), (5, 5), (2, 2), (0, 1)] {
            settings.miles = old
            XCTAssertEqual(settings.withSupportedRange.miles, new, "\(old) miles")
        }
    }

    func testRangeLabel() {
        XCTAssertEqual(NearMeSettings.label(miles: 1), "Within 1 mile")
        XCTAssertEqual(NearMeSettings.label(miles: 3), "Within 3 miles")
    }

    @MainActor
    func testSavedOldRangeIsMovedWhenLoaded() throws {
        let defaults = try XCTUnwrap(UserDefaults(suiteName: "NearMeTests"))
        defaults.removePersistentDomain(forName: "NearMeTests")
        var old = NearMeSettings()
        old.miles = 10
        defaults.set(try JSONEncoder().encode(old), forKey: "pushNearMe")
        XCTAssertEqual(AlertPreferences(defaults: defaults).nearMe.miles, 5)
        defaults.removePersistentDomain(forName: "NearMeTests")
    }

    /// Debug builds follow the dashboard's test topic; it is managed (unfollowed) like the others.
    @MainActor
    func testDebugBuildsFollowTheTestTopic() throws {
        let defaults = try XCTUnwrap(UserDefaults(suiteName: "NearMeTests2"))
        defaults.removePersistentDomain(forName: "NearMeTests2")
        XCTAssertTrue(AlertPreferences(defaults: defaults).topics.contains("near_test"))
        XCTAssertTrue(PushTopics.fixed.contains("near_test"))
        defaults.removePersistentDomain(forName: "NearMeTests2")
    }
}
