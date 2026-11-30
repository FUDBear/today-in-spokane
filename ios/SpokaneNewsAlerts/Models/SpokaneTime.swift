import Foundation

/// Dates are always shown in Spokane's time zone: the timeline is about Spokane's day, wherever
/// the phone happens to be.
enum SpokaneTime {
    static let timeZone = TimeZone(identifier: "America/Los_Angeles") ?? .current

    static let calendar: Calendar = {
        var calendar = Calendar(identifier: .gregorian)
        calendar.timeZone = timeZone
        return calendar
    }()

    static func startOfDay(for date: Date) -> Date {
        calendar.startOfDay(for: date)
    }

    static func isSameDay(_ a: Date, _ b: Date) -> Bool {
        calendar.isDate(a, inSameDayAs: b)
    }

    /// "9:35"
    static func clock(_ date: Date) -> String { clockFormatter.string(from: date) }

    /// "9:35 PM", where the day part matters (reports span two days; school events, any hour).
    static func clockWithPeriod(_ date: Date) -> String { clockPeriodFormatter.string(from: date) }

    /// "7 AM"
    static func hour(_ date: Date) -> String { hourFormatter.string(from: date) }

    /// "THURSDAY, OCTOBER 8"
    static func mastheadDate(_ date: Date) -> String {
        mastheadFormatter.string(from: date).uppercased()
    }

    /// "Thursday, November 5"
    static func weekdayDate(_ date: Date) -> String {
        mastheadFormatter.string(from: date)
    }

    /// 6:00 AM (or any hour) on the Spokane day of `date`.
    static func at(hour: Int, on date: Date) -> Date {
        calendar.date(bySettingHour: hour, minute: 0, second: 0, of: date) ?? startOfDay(for: date)
    }

    /// "OCT 8"
    static func shortDate(_ date: Date) -> String {
        shortDateFormatter.string(from: date).uppercased()
    }

    /// "November 2026"
    static func monthYear(_ date: Date) -> String { monthYearFormatter.string(from: date) }

    /// Midnight on the first of the month `date` falls in, shifted by whole months.
    static func startOfMonth(for date: Date, shiftedBy months: Int = 0) -> Date {
        let first = calendar.dateInterval(of: .month, for: date)?.start ?? startOfDay(for: date)
        return calendar.date(byAdding: .month, value: months, to: first) ?? first
    }

    /// "8", the day of the month
    static func dayNumber(_ date: Date) -> String { dayNumberFormatter.string(from: date) }

    /// "TUE"
    static func weekdayShort(_ date: Date) -> String {
        weekdayShortFormatter.string(from: date).uppercased()
    }

    /// "THURSDAY"
    static func weekday(_ date: Date) -> String {
        weekdayFormatter.string(from: date).uppercased()
    }

    /// Parses the pipeline's ISO strings: with or without an offset (no offset means Spokane time),
    /// with or without microseconds, or a bare date (taken as noon that day).
    static func parseISO(_ string: String) -> Date? {
        if let date = try? Date(string, strategy: .iso8601) { return date }
        for formatter in isoFallbacks {
            if let date = formatter.date(from: string) { return date }
        }
        return nil
    }

    private static let isoFallbacks: [DateFormatter] = [
        "yyyy-MM-dd'T'HH:mm:ss.SSSSSSXXXXX", "yyyy-MM-dd'T'HH:mm:ss.SSSXXXXX",   // .SSS: school calendars
        "yyyy-MM-dd'T'HH:mm:ssXXXXX",
        "yyyy-MM-dd'T'HH:mmXXXXX",   // Python's isoformat(timespec="minutes"), used for game start times
        "yyyy-MM-dd'T'HH:mm:ss.SSSSSS", "yyyy-MM-dd'T'HH:mm:ss", "yyyy-MM-dd'T'HH:mm",
    ].map(formatter) + [{
        let dateOnly = formatter("yyyy-MM-dd")
        dateOnly.defaultDate = calendar.date(from: DateComponents(hour: 12))
        return dateOnly
    }()]

    private static let clockFormatter = formatter("h:mm")
    private static let clockPeriodFormatter = formatter("h:mm a")
    private static let hourFormatter = formatter("h a")
    private static let mastheadFormatter = formatter("EEEE, MMMM d")
    private static let shortDateFormatter = formatter("MMM d")
    private static let weekdayShortFormatter = formatter("EEE")
    private static let dayNumberFormatter = formatter("d")
    private static let monthYearFormatter = formatter("MMMM yyyy")
    private static let weekdayFormatter = formatter("EEEE")

    private static func formatter(_ format: String) -> DateFormatter {
        let formatter = DateFormatter()
        formatter.locale = Locale(identifier: "en_US_POSIX")
        formatter.timeZone = timeZone
        formatter.dateFormat = format
        return formatter
    }
}
