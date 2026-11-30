import XCTest
@testable import SpokaneNewsAlerts

final class PushTopicsTests: XCTestCase {
    private var downtown: NearMeSettings {
        var settings = NearMeSettings()
        settings.isOn = true
        settings.miles = 3
        settings.source = .pinned
        settings.pinned = .init(lat: 47.6588, lng: -117.4260)
        return settings
    }

    func testPlainModeFollowsCategoriesAndSummaries() {
        let topics = PushTopics.wanted(categories: [.fire, .traffic], summaries: true, nearMe: NearMeSettings())
        XCTAssertEqual(topics, ["fire", "traffic", "digest"])
    }

    func testSummariesOffDropsTheDigestTopic() {
        let topics = PushTopics.wanted(categories: [.fire], summaries: false, nearMe: NearMeSettings())
        XCTAssertEqual(topics, ["fire"])
    }

    /// Near-me readers follow "_near" topics and exactly one square instead, never the plain ones.
    func testNearMeSwapsToNearTopicsAndOneSquare() {
        let topics = PushTopics.wanted(categories: [.fire, .crime], summaries: true, nearMe: downtown)
        XCTAssertEqual(topics, ["fire_near", "crime_near", "digest", "near3_4765_-7829"])
    }

    /// Turned on without a location or pin yet: stays on the plain topics so nothing is missed.
    func testNearMeWithoutAPlaceKeepsPlainTopics() {
        var settings = NearMeSettings()
        settings.isOn = true
        XCTAssertEqual(PushTopics.wanted(categories: [.fire], summaries: true, nearMe: settings), ["fire", "digest"])
    }

    func testFixedTopicsCoverEveryCategoryBothWays() {
        // Each category both ways, the summary and the test topic, then the forecast, game day (three teams
        // and the old shared topic) and three lunch levels.
        XCTAssertEqual(PushTopics.fixed.count, AlertCategory.pushable.count * 2 + 2 + 1 + 4 + 3)
        XCTAssertFalse(PushTopics.fixed.contains("schools"), "school events are only shown in the timeline")
        XCTAssertTrue(PushTopics.fixed.contains("community_near"))
    }
}
