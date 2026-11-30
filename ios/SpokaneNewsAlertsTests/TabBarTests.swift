import Testing
@testable import SpokaneNewsAlerts

struct TabBarTests {
    @Test func scoresIsOnlyInTheBarWhenSwitchedOn() {
        #expect(AppTab.bar.contains(.scores) == AppTab.showsScores)
        #expect(AppTab.bar.prefix(2) == [.now, .roads])
        #expect(AppTab.bar.last == .saved)
    }
}
