import Foundation

/// Freeway slowdowns from WSDOT's road sensors on I-90, US 195 and the North Spokane Corridor
/// (`meta/traffic`, written by the PC's traffic_flow.py every 3 minutes). Each is a Traffic entry
/// in Now at the time it started (trafficByDay on the site). An event's text and stretch change
/// while it lasts, and it stays listed for 36 hours after it clears.
struct TrafficSlowdowns: Equatable {
    var events: [TrafficSlowdown]

    static let empty = TrafficSlowdowns(events: [])
    /// Ids are "flow-<road>-<direction>-<started>", which is also how a saved one is recognized.
    static let idPrefix = "flow-"

    /// Shown when a slowdown is opened (FLOW_NOTE in data.js).
    static let note = "From WSDOT's road sensors, which rate traffic every few minutes as wide open, moderate, heavy "
        + "or stop-and-go. This entry follows the slowdown while it lasts."

    init(events: [TrafficSlowdown]) {
        self.events = events
    }

    /// Firestore timestamps must already be converted to `Date`.
    init(fields: [String: Any]) {
        events = (fields["events"] as? [[String: Any]] ?? []).compactMap(TrafficSlowdown.init(fields:))
    }

    /// The slowdowns as timeline entries, by the Spokane day each started.
    var entriesByDay: [String: [NewsAlert]] {
        Dictionary(grouping: events.map(\.timelineEntry)) { $0.day ?? "" }
    }
}

struct TrafficSlowdown: Identifiable, Equatable {
    let id: String
    /// "Stop-and-go traffic on I-90 eastbound from Monroe Street to Division Street"
    var text: String
    var road: String
    var direction: String
    /// "heavy" or "stop_and_go": the latest reading, and the worst it got.
    var level: String
    var worst: String
    var started: Date
    /// nil while it lasts.
    var ended: Date?
    /// The pin, for a slowdown at one sensor.
    var location: RoadAlert.Location?
    /// The slow stretch as encoded polylines (see `StreetLine`).
    var line: [String]

    init(id: String, text: String, road: String, direction: String, level: String, worst: String, started: Date,
         ended: Date? = nil, location: RoadAlert.Location? = nil, line: [String] = []) {
        self.id = id
        self.text = text
        self.road = road
        self.direction = direction
        self.level = level
        self.worst = worst
        self.started = started
        self.ended = ended
        self.location = location
        self.line = line
    }

    init?(fields: [String: Any]) {
        let text = { (key: String) in ((fields[key] as? String) ?? "").trimmingCharacters(in: .whitespacesAndNewlines) }
        let date = { (key: String) in (fields[key] as? Date) ?? SpokaneTime.parseISO(text(key)) }
        guard !text("text").isEmpty, let started = date("started") else { return nil }
        id = text("id").isEmpty ? "\(TrafficSlowdowns.idPrefix)\(Int(started.timeIntervalSince1970))" : text("id")
        self.text = text("text")
        road = text("road")
        direction = text("direction")
        level = text("level")
        worst = text("worst")
        self.started = started
        ended = date("ended")
        location = RoadAlert.Location(latitude: (fields["lat"] as? NSNumber)?.doubleValue,
                                      longitude: (fields["lng"] as? NSNumber)?.doubleValue)
        line = (fields["line"] as? [Any] ?? []).compactMap { $0 as? String }.filter { !$0.isEmpty }
    }

    private static func words(for level: String) -> String {
        level == "stop_and_go" ? "stop-and-go" : "heavy"
    }

    /// "Still heavy as of the latest reading. Slow since 4:51 PM." or
    /// "Cleared about 5:40 PM. Traffic was stop-and-go at its worst."
    var status: String {
        if let ended {
            return "Cleared about \(SpokaneTime.clockWithPeriod(ended)). Traffic was \(Self.words(for: worst)) at its worst."
        }
        return "Still \(Self.words(for: level)) as of the latest reading. Slow since \(SpokaneTime.clockWithPeriod(started))."
    }

    var timelineEntry: NewsAlert {
        let place = [road, direction].filter { !$0.isEmpty }.joined(separator: " ")
        return NewsAlert(id: id, category: .traffic, time: started, label: AlertCategory.traffic.label, title: text,
                         pushText: nil, summary: "\(status)\n\n\(TrafficSlowdowns.note)", source: "WSDOT road sensors",
                         sourceNote: nil, sourceURL: nil, isBreaking: false, imageURL: nil,
                         location: place.isEmpty ? nil : place, isUpdate: false, day: Backend.dayID(for: started),
                         tag: .flow, coordinate: location, streetLine: location == nil && !line.isEmpty ? line : nil,
                         icon: EntryIcon.congestion)
    }
}
