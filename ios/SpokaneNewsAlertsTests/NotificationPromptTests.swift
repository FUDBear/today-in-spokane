import Testing
import UserNotifications
@testable import SpokaneNewsAlerts

struct NotificationPromptTests {
    private let now = Date(timeIntervalSince1970: 1_800_000_000)

    @Test func asksOnFirstOpenBeforeIOSHas() {
        #expect(NotificationAsk.current(authorization: .notDetermined, wantsAlerts: true, snoozedUntil: nil, now: now) == .turnOn)
    }

    @Test func pointsToSettingsWhenTurnedOff() {
        #expect(NotificationAsk.current(authorization: .denied, wantsAlerts: true, snoozedUntil: nil, now: now) == .openSettings)
    }

    @Test func quietWhenNotificationsAreOn() {
        for status: UNAuthorizationStatus in [.authorized, .provisional, .ephemeral] {
            #expect(NotificationAsk.current(authorization: status, wantsAlerts: true, snoozedUntil: nil, now: now) == nil)
        }
    }

    @Test func quietUntilIOSHasBeenChecked() {
        #expect(NotificationAsk.current(authorization: nil, wantsAlerts: true, snoozedUntil: nil, now: now) == nil)
    }

    @Test func quietWhenEveryAlertIsSwitchedOff() {
        #expect(NotificationAsk.current(authorization: .denied, wantsAlerts: false, snoozedUntil: nil, now: now) == nil)
    }

    @Test func notNowLastsTwoWeeks() {
        let until = now.addingTimeInterval(NotificationAsk.snooze)
        #expect(NotificationAsk.current(authorization: .denied, wantsAlerts: true, snoozedUntil: until, now: now.addingTimeInterval(13 * 86_400)) == nil)
        #expect(NotificationAsk.current(authorization: .denied, wantsAlerts: true, snoozedUntil: until, now: now.addingTimeInterval(15 * 86_400)) == .openSettings)
    }
}
