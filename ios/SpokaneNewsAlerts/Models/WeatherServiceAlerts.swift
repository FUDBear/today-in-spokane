import Foundation

/// The National Weather Service alerts active now for Spokane County, from `meta/nws` (written by
/// the PC's nws.py every 5 minutes; an alert disappears when NWS ends it). Shown in the Now
/// timeline as Weather items with an NWS tag (nwsByDay in data.js). NWS text is public domain and
/// is shown as written.
struct WeatherServiceAlerts: Equatable {
    var alerts: [WeatherServiceAlert]

    static let empty = WeatherServiceAlerts(alerts: [])

    init(alerts: [WeatherServiceAlert]) {
        self.alerts = alerts
    }

    init(fields: [String: Any]) {
        alerts = (fields["alerts"] as? [[String: Any]] ?? []).compactMap(WeatherServiceAlert.init(fields:))
    }

    /// The alerts as timeline entries, by the Spokane day each was sent.
    func entriesByDay(now: Date = .now) -> [String: [NewsAlert]] {
        Dictionary(grouping: alerts.map { $0.timelineEntry(now: now) }) { $0.day ?? "" }
    }
}

struct WeatherServiceAlert: Identifiable, Equatable {
    let id: String
    var event: String
    var severity: String
    var sent: Date
    var ends: Date?
    var area: String
    var description: String
    var instruction: String

    init(id: String, event: String, severity: String = "", sent: Date, ends: Date? = nil, area: String = "",
         description: String = "", instruction: String = "") {
        self.id = id
        self.event = event
        self.severity = severity
        self.sent = sent
        self.ends = ends
        self.area = area
        self.description = description
        self.instruction = instruction
    }

    init?(fields: [String: Any]) {
        let text = { (key: String) in ((fields[key] as? String) ?? "").trimmingCharacters(in: .whitespacesAndNewlines) }
        guard !text("event").isEmpty, let sent = SpokaneTime.parseISO(text("sent")) else { return nil }
        id = text("id").isEmpty ? "nws-\(sent.timeIntervalSince1970)" : text("id")
        event = text("event")
        severity = text("severity")
        self.sent = sent
        ends = SpokaneTime.parseISO(text("ends"))
        area = text("area")
        description = text("description")
        instruction = text("instruction")
    }

    /// "Wind Advisory until 6:00 PM", or "until Wed 6:00 PM" when it ends on another day.
    func headline(now: Date = .now) -> String {
        guard let ends else { return event }
        let day = SpokaneTime.isSameDay(ends, now) ? "" : "\(SpokaneTime.weekdayShort(ends).capitalized) "
        return "\(event) until \(day)\(SpokaneTime.clockWithPeriod(ends))"
    }

    /// The description, then "What to do: …" (the site's detail text).
    var detail: String {
        [description, instruction.isEmpty ? "" : "What to do: \(instruction)"].filter { !$0.isEmpty }.joined(separator: "\n\n")
    }

    var isSevere: Bool { severity == "Severe" || severity == "Extreme" }

    func timelineEntry(now: Date = .now) -> NewsAlert {
        let place = area.count > 90 ? "\(area.prefix(87))…" : area
        return NewsAlert(id: id, category: .weather, time: sent, label: AlertCategory.weather.label, title: headline(now: now),
                         pushText: nil, summary: detail, source: "National Weather Service", sourceNote: nil, sourceURL: nil,
                         isBreaking: isSevere, imageURL: nil, location: place.isEmpty ? nil : place, isUpdate: false,
                         day: Backend.dayID(for: sent), tag: .nws, icon: EntryIcon.weatherAlert(event: event))
    }
}
