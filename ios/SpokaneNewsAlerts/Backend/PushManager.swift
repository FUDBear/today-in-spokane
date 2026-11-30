import FirebaseMessaging
import Observation
import UIKit
import UserNotifications

/// Notification permission, FCM topic subscriptions (summaries, breaking alerts per category, and
/// "near me" square), and opening what a tapped notification points at.
@MainActor @Observable
final class PushManager: NSObject {
    private(set) var authorization: UNAuthorizationStatus = .notDetermined
    /// The same, once iOS has been asked at least once (nil before), so the timeline's prompt
    /// never flashes for readers who already get notifications.
    private(set) var checkedAuthorization: UNAuthorizationStatus?

    @ObservationIgnored var onOpenAlert: ((NewsAlert.ID) -> Void)?
    /// A tapped summary: its title and its stories, top first.
    @ObservationIgnored var onOpenSummary: ((String, [NewsAlert.ID]) -> Void)?
    /// A tapped road closure notification: the closures it is about.
    @ObservationIgnored var onOpenRoads: (([RoadAlert.ID]) -> Void)?
    /// A tapped game day notification (no story of its own).
    @ObservationIgnored var onOpenGameDay: (() -> Void)?
    /// Every tapped notification, for usage statistics: its `type`, the id it carries and its day.
    @ObservationIgnored var onOpened: ((_ type: String, _ id: String, _ day: String?) -> Void)?
    @ObservationIgnored private let preferences: AlertPreferences
    @ObservationIgnored private let defaults: UserDefaults

    /// The near-me square topic this phone follows, so a move or a new range unfollows the old one.
    /// (Same key as builds 26-27, which followed one "cell_" topic per square in range: those are
    /// unfollowed by the next sync.)
    private static let cellsKey = "pushFollowedCells"
    /// The last FCM token: a new one starts with no topics, so everything is followed again.
    private static let tokenKey = "pushLastToken"

    init(preferences: AlertPreferences, defaults: UserDefaults = .standard) {
        self.preferences = preferences
        self.defaults = defaults
    }

    /// Call before the app finishes launching, so a notification that started the app is
    /// delivered to this delegate.
    func start() {
        UNUserNotificationCenter.current().delegate = self
        Messaging.messaging().delegate = self
    }

    func refreshAuthorization() async {
        authorization = await UNUserNotificationCenter.current().notificationSettings().authorizationStatus
        checkedAuthorization = authorization
    }

    func requestAuthorizationIfNeeded() async {
        await refreshAuthorization()
        guard authorization == .notDetermined else { return }
        _ = try? await UNUserNotificationCenter.current().requestAuthorization(options: [.alert, .badge, .sound])
        await refreshAuthorization()
    }

    /// The icon badge counts alerts since the app was last opened (the notification extension
    /// adds to it), so opening the app clears it.
    func clearBadge() {
        NotificationSettings.unreadCount = 0
        UNUserNotificationCenter.current().setBadgeCount(0, withCompletionHandler: nil)
    }

    /// Brings this phone's topics in line with the reader's choices. Call after any change in
    /// Alert settings, and with `everything` when FCM hands out a new token (which follows nothing).
    /// The handful of category and summary topics are always sent again; the square only when it changes.
    func syncTopics(everything: Bool = false) {
        let wanted = preferences.topics
        let wantedCells = wanted.subtracting(PushTopics.fixed)
        let followedCells = Set(defaults.stringArray(forKey: Self.cellsKey) ?? [])

        let unfollow = PushTopics.fixed.subtracting(wanted).union(followedCells.subtracting(wantedCells))
        let follow = wanted.intersection(PushTopics.fixed)
            .union(everything ? wantedCells : wantedCells.subtracting(followedCells))
        defaults.set(Array(wantedCells), forKey: Self.cellsKey)

        // One call per topic, off the main thread. Unfollow first, so switching modes or squares
        // never doubles an alert.
        Task.detached(priority: .utility) {
            let messaging = Messaging.messaging()
            for topic in unfollow { messaging.unsubscribe(fromTopic: topic) }
            for topic in follow { messaging.subscribe(toTopic: topic) }
        }
    }

    fileprivate func tokenArrived(_ token: String) {
        let isNew = defaults.string(forKey: Self.tokenKey) != token
        defaults.set(token, forKey: Self.tokenKey)
        syncTopics(everything: isNew)
    }
}

extension PushManager: UNUserNotificationCenterDelegate {
    nonisolated func userNotificationCenter(
        _ center: UNUserNotificationCenter,
        willPresent notification: UNNotification,
        withCompletionHandler completionHandler: @escaping (UNNotificationPresentationOptions) -> Void
    ) {
        completionHandler([.banner, .list, .sound])
        // The reader is in the app, so this alert isn't "since they last opened it".
        Task { @MainActor in self.clearBadge() }
    }

    nonisolated func userNotificationCenter(
        _ center: UNUserNotificationCenter,
        didReceive response: UNNotificationResponse,
        withCompletionHandler completionHandler: @escaping () -> Void
    ) {
        let content = response.notification.request.content
        let pushedID = content.userInfo[Backend.pushAlertIDKey] as? String
        // A summary lists its stories, top first ("alertIds"); older app builds open the top one.
        let summaryIDs = Self.idList(content.userInfo["alertIds"])
        // Road closures near the reader carry "roadIds" and no "alertId".
        let roadIDs = Self.idList(content.userInfo["roadIds"])
        let type = content.userInfo["type"] as? String
        let day = content.userInfo["day"] as? String
        let title = content.title
        // The forecast ("forecast-<day>") and the school lunch open like a story.
        let alertID = Self.storyID(pushedID, type: type, day: day, level: content.userInfo["level"] as? String)
        if type == "digest", !summaryIDs.isEmpty {
            Task { @MainActor in
                self.onOpened?("digest", summaryIDs[0], day)
                self.onOpenSummary?(title, summaryIDs)
            }
        } else if type == "road", !roadIDs.isEmpty {
            Task { @MainActor in
                self.onOpened?("road", roadIDs[0], day)
                self.onOpenRoads?(roadIDs)
            }
        } else if type == "gameday" {
            Task { @MainActor in
                self.onOpened?("gameday", "gameday-\(day ?? "")", day)
                self.onOpenGameDay?()
            }
        } else if let alertID, !alertID.isEmpty {
            Task { @MainActor in
                self.onOpened?(type ?? "alert", alertID, day)
                self.onOpenAlert?(alertID)
            }
        }
        completionHandler()
    }

    /// The story a notification opens. The school lunch's "lunch-<day>" is the same for every
    /// level, so its `level` picks the entry ("lunch-<day>-<level>"); everything else opens its `alertId`.
    nonisolated static func storyID(_ alertID: String?, type: String?, day: String?, level: String?) -> String? {
        guard type == "lunch", let day, let level = level.flatMap(SchoolLunch.Level.init(rawValue:)) else { return alertID }
        return SchoolLunch.entryID(day: day, level: level)
    }

    /// A comma-separated id list from a notification's data ("a, b,,c" → ["a", "b", "c"]).
    nonisolated static func idList(_ value: Any?) -> [String] {
        (value as? String ?? "")
            .split(separator: ",").map { $0.trimmingCharacters(in: .whitespaces) }.filter { !$0.isEmpty }
    }
}

extension PushManager: MessagingDelegate {
    nonisolated func messaging(_ messaging: Messaging, didReceiveRegistrationToken fcmToken: String?) {
        guard let fcmToken else { return }
        #if DEBUG
        // Paste into Firebase console > Messaging > "Send test message" to push to this device.
        print("FCM registration token: \(fcmToken)")
        #endif
        Task { @MainActor in self.tokenArrived(fcmToken) }
    }
}
