import Foundation

/// The contract with the `spokane-news-alerts` Firebase project, as written by the PC pipeline.
/// Collection, field and topic names live here so a backend rename is a one-file change.
enum Backend {
    /// One document per Spokane day, `days/YYYY-MM-DD`, holding that day's alerts in an array.
    /// See `NewsAlert.init(fields:)` for the fields read from each entry.
    static let daysCollection = "days"
    static let dayAlertsField = "alerts"

    /// `meta/conditions` holds `{ tempF, aqi, aqiLabel, sky, lowNote }`; `meta/roads` holds
    /// `{ alerts, updatedAt }` (see `RoadsReport`).
    static let metaCollection = "meta"
    static let conditionsDocument = "conditions"
    static let roadsDocument = "roads"
    /// `meta/college`: local teams' live scores; `meta/youth`: youth football.
    static let collegeDocument = "college"
    static let youthDocument = "youth"
    /// `meta/reports`: unconfirmed reports heard on public safety radio (see `ScannerReports`).
    static let reportsDocument = "reports"
    /// `meta/nws`: the National Weather Service alerts active now (see `WeatherServiceAlerts`).
    static let nwsDocument = "nws"
    /// `meta/finals`: the local teams' final scores from the last 7 days (see `FinalScores`).
    static let finalsDocument = "finals"
    /// `meta/traffic`: freeway slowdowns from WSDOT's road sensors (see `TrafficSlowdowns`).
    static let trafficDocument = "traffic"
    /// `meta/forecast`: the day's forecast, posted at 6 AM (see `DayForecast`).
    static let forecastDocument = "forecast"
    /// `meta/lunch`: today's school lunch, posted at 6:30 AM on school days (see `SchoolLunch`).
    static let lunchDocument = "lunch"
    /// `meta/events`: things to do in Spokane over the coming weeks (see `LocalEvents`).
    static let eventsDocument = "events"
    /// The website, for links to a story (`/?day=…&alert=…`). The old spokane-news-alerts.web.app
    /// address still works, so links shared before keep opening.
    static let siteURL = URL(string: "https://todayinspokane.com/")!
    /// The privacy policy (also App Store Connect's Privacy Policy URL).
    static let privacyURL = URL(string: "https://todayinspokane.com/privacy")!
    /// `meta/schools`: the list of schools; `schools/{id}`: one school's calendar (see `SchoolEvent`).
    static let schoolListDocument = "schools"
    static let schoolsCollection = "schools"

    /// One document per Spokane day, `scores/YYYY-MM-DD` (see `ScoreDay`).
    static let scoresCollection = "scores"

    /// Key in a push payload's data that carries the alert's `id`.
    static let pushAlertIDKey = "alertId"

    /// FCM topic a category's pushes are sent to.
    static func topic(for category: AlertCategory) -> String {
        category.rawValue
    }

    /// The `days` document ID for the Spokane day containing `date`.
    static func dayID(for date: Date) -> String {
        dayIDFormatter.string(from: date)
    }

    private static let dayIDFormatter: DateFormatter = {
        let formatter = DateFormatter()
        formatter.locale = Locale(identifier: "en_US_POSIX")
        formatter.timeZone = SpokaneTime.timeZone
        formatter.dateFormat = "yyyy-MM-dd"
        return formatter
    }()
}
