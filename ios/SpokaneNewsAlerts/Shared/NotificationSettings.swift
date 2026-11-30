import Foundation

/// Notification state shared between the app and its notification extension through an App Group:
/// the icon badge count and the reader's quiet hours. (This file is compiled into both targets.)
enum NotificationSettings {
    static let appGroup = "group.com.tms.spokanenewsalerts"

    /// Breaking alerts (the site's threshold) still make a sound during quiet hours.
    static let breakingUrgency = 4

    static var defaults: UserDefaults {
        UserDefaults(suiteName: appGroup) ?? .standard
    }

    enum Key {
        static let unreadCount = "unreadCount"
        static let quietHoursOn = "quietHoursOn"
        static let quietHoursStart = "quietHoursStart"
        static let quietHoursEnd = "quietHoursEnd"
    }

    /// Alerts delivered since the app was last opened: the number on the app icon.
    static var unreadCount: Int {
        get { defaults.integer(forKey: Key.unreadCount) }
        set { defaults.set(newValue, forKey: Key.unreadCount) }
    }

    static var quietHours: QuietHours {
        QuietHours(
            isOn: defaults.bool(forKey: Key.quietHoursOn),
            start: defaults.object(forKey: Key.quietHoursStart) as? Int ?? QuietHours.defaultStart,
            end: defaults.object(forKey: Key.quietHoursEnd) as? Int ?? QuietHours.defaultEnd)
    }
}

/// A nightly window, in minutes after midnight on the phone's clock.
struct QuietHours: Equatable {
    static let defaultStart = 22 * 60   // 10 PM
    static let defaultEnd = 7 * 60      // 7 AM

    var isOn: Bool
    var start: Int
    var end: Int

    func contains(_ date: Date, calendar: Calendar = .current) -> Bool {
        guard isOn, start != end else { return false }
        let parts = calendar.dateComponents([.hour, .minute], from: date)
        let minute = (parts.hour ?? 0) * 60 + (parts.minute ?? 0)
        // A window like 10 PM–7 AM runs past midnight.
        return start < end ? (start <= minute && minute < end) : (minute >= start || minute < end)
    }

    /// Whether a push should arrive silently at `date`: summaries always do during quiet hours
    /// (they're routine, whatever their stories' urgency); single alerts unless they're breaking.
    func silences(urgency: Int, isSummary: Bool = false, at date: Date, calendar: Calendar = .current) -> Bool {
        (isSummary || urgency < NotificationSettings.breakingUrgency) && contains(date, calendar: calendar)
    }
}
