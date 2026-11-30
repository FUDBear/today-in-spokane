import SwiftUI
import UserNotifications

/// When the timeline asks for notifications: on first open (before iOS has asked), and while
/// they're turned off in iOS Settings. "Not now" puts it away for two weeks.
enum NotificationAsk: Equatable {
    /// iOS hasn't asked yet: our button brings up its prompt.
    case turnOn
    /// Turned off for this app: only iOS Settings can turn them back on.
    case openSettings

    static let snoozedUntilKey = "notificationPromptSnoozedUntil"
    static let snooze: TimeInterval = 14 * 24 * 60 * 60

    /// Nothing for readers who get notifications, or who switched every alert off in Settings.
    static func current(authorization: UNAuthorizationStatus?, wantsAlerts: Bool,
                        snoozedUntil: Date?, now: Date = .now) -> NotificationAsk? {
        guard wantsAlerts, let authorization else { return nil }
        if let snoozedUntil, now < snoozedUntil { return nil }
        switch authorization {
        case .notDetermined: return .turnOn
        case .denied: return .openSettings
        default: return nil
        }
    }
}

/// The card at the top of the timeline that asks for notifications.
struct NotificationPrompt: View {
    @Environment(PushManager.self) private var push
    @Environment(AlertPreferences.self) private var preferences
    @Environment(\.openURL) private var openURL

    /// Seconds since 1970; 0 when never put away.
    @AppStorage(NotificationAsk.snoozedUntilKey) private var snoozedUntil: Double = 0

    var body: some View {
        if let ask = NotificationAsk.current(authorization: push.checkedAuthorization,
                                             wantsAlerts: !preferences.topics.isEmpty,
                                             snoozedUntil: snoozedUntil > 0 ? Date(timeIntervalSince1970: snoozedUntil) : nil) {
            card(ask)
                .transition(.opacity)
        }
    }

    private func card(_ ask: NotificationAsk) -> some View {
        VStack(alignment: .leading, spacing: 10) {
            HStack(spacing: 8) {
                Image(systemName: ask == .turnOn ? "bell" : "bell.slash")
                    .font(.system(size: 14, weight: .medium))
                Text(ask == .turnOn ? "BREAKING ALERTS" : "NOTIFICATIONS ARE OFF")
                    .monoLabel()
            }
            .foregroundStyle(Palette.secondary)
            .accessibilityElement(children: .combine)

            Text(ask == .turnOn ? "Know what’s happening in Spokane as it happens" : "Breaking alerts can’t reach this phone")
                .appFont(.newsreader(600), size: 21, relativeTo: .title3, tracking: -0.01, lineHeight: 1.2)
                .foregroundStyle(Palette.ink)
                .accessibilityAddTraits(.isHeader)

            Text(ask == .turnOn
                 ? "Fires, crashes, road closures and severe weather\(preferences.summariesOn ? ", plus a short summary three times a day" : ""). You pick which ones in Settings."
                 : "Notifications are turned off for Today in Spokane. Turn them on in iOS Settings to get the alerts you picked.")
                .appFont(.publicSans(400), size: 15, relativeTo: .body, lineHeight: 1.45)
                .foregroundStyle(Palette.body)

            HStack(spacing: 10) {
                Button(ask == .turnOn ? "Turn on notifications" : "Open Settings") {
                    act(on: ask)
                }
                .buttonStyle(ActionButtonStyle(kind: .filled))

                Button("Not now") { putAway() }
                    .buttonStyle(ActionButtonStyle(kind: .quiet))
                    .frame(width: 110)
            }
            .padding(.top, 4)
        }
        .padding(16)
        .frame(maxWidth: .infinity, alignment: .leading)
        .background(Palette.field, in: .rect(cornerRadius: 12))
        .overlay { RoundedRectangle(cornerRadius: 12).strokeBorder(Palette.timelineLine, lineWidth: 1) }
    }

    private func act(on ask: NotificationAsk) {
        switch ask {
        case .turnOn:
            Task {
                await push.requestAuthorizationIfNeeded()
                // "Don't Allow": don't follow straight up with "Notifications are off".
                if push.authorization == .denied { putAway() }
            }
        case .openSettings:
            if let url = URL(string: UIApplication.openNotificationSettingsURLString) { openURL(url) }
        }
    }

    private func putAway() {
        withAnimation(.snappy) {
            snoozedUntil = Date.now.addingTimeInterval(NotificationAsk.snooze).timeIntervalSince1970
        }
    }
}
