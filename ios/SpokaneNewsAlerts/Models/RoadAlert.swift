import Foundation

/// Road work and closures from `meta/roads`, written by the PC from WSDOT and the local
/// governments' notices (see roads.py and localroads.py in the pipeline repo).
struct RoadsReport: Equatable {
    var alerts: [RoadAlert]
    var updatedAt: Date?

    static let empty = RoadsReport(alerts: [], updatedAt: nil)

    /// Firestore timestamps must already be converted to `Date`.
    init(fields: [String: Any]) {
        let entries = fields["alerts"] as? [[String: Any]] ?? []
        alerts = RoadAlert.sorted(entries.compactMap(RoadAlert.init(fields:)))
        updatedAt = fields["updatedAt"] as? Date
    }

    init(alerts: [RoadAlert], updatedAt: Date?) {
        self.alerts = RoadAlert.sorted(alerts)
        self.updatedAt = updatedAt
    }

    /// "6 ALERTS · 12:05", counting what's shown after filtering.
    func statusLine(showing count: Int) -> String {
        let text = "\(count) \(count == 1 ? "ALERT" : "ALERTS")"
        guard let updatedAt else { return text }
        return "\(text) · \(SpokaneTime.clock(updatedAt))"
    }

    /// What a tapped road closure notification opens.
    enum Target: Equatable {
        /// One closure: its detail.
        case detail(RoadAlert)
        /// Several: the list, scrolled to this one (the first still listed).
        case list(RoadAlert.ID)
        /// All of them have since been cleared: just the list.
        case none
    }

    func target(for ids: [RoadAlert.ID]) -> Target {
        let found = ids.compactMap { id in alerts.first { $0.id == id } }
        guard let first = found.first else { return .none }
        return found.count == 1 ? .detail(first) : .list(first.id)
    }
}

struct RoadAlert: Identifiable, Equatable {
    enum Impact: String {
        case high, medium, low, unknown

        var rank: Int {
            switch self {
            case .high: 0
            case .medium: 1
            case .low: 2
            case .unknown: 3
            }
        }
    }

    enum Source: String, CaseIterable {
        case wsdot = "WSDOT"
        case spokane = "City of Spokane"
        case valley = "City of Spokane Valley"
        case county = "Spokane County"

        /// As listed in the filters.
        var filterLabel: String {
            switch self {
            case .wsdot: "State highways"
            case .spokane: "City of Spokane"
            case .valley: "Spokane Valley"
            case .county: "Spokane County"
            }
        }

        /// As printed on the source line.
        var shortLabel: String {
            switch self {
            case .wsdot: "WSDOT"
            case .spokane: "CITY OF SPOKANE"
            case .valley: "SPOKANE VALLEY"
            case .county: "SPOKANE COUNTY"
            }
        }
    }

    /// Where WSDOT puts the alert on its map. The cities' and County's notices have none yet.
    struct Location: Hashable, Codable {
        var latitude: Double
        var longitude: Double

        init?(latitude: Double?, longitude: Double?) {
            guard let latitude, let longitude, latitude != 0, longitude != 0,
                  (-90...90).contains(latitude), (-180...180).contains(longitude) else { return nil }
            self.latitude = latitude
            self.longitude = longitude
        }
    }

    let id: String
    var source: Source
    var title: String?
    var text: String
    var context: String?
    var impact: Impact
    var roads: [String]
    var url: URL?
    var until: Date?
    var updatedAt: Date?
    var location: Location?

    init(id: String, source: Source, title: String? = nil, text: String, context: String? = nil,
         impact: Impact, roads: [String] = [], url: URL? = nil, until: Date? = nil, updatedAt: Date? = nil,
         location: Location? = nil) {
        self.id = id
        self.source = source
        self.title = title
        self.text = text
        self.context = context
        self.impact = impact
        self.roads = roads
        self.url = url
        self.until = until
        self.updatedAt = updatedAt
        self.location = location
    }

    init?(fields: [String: Any]) {
        guard let text = Self.text(fields["text"]) else { return nil }
        self.text = text
        id = Self.text(fields["id"]) ?? text
        source = Self.text(fields["source"]).flatMap(Source.init(rawValue:)) ?? .wsdot
        title = Self.text(fields["title"])
        context = Self.text(fields["context"])
        impact = Self.text(fields["impact"]).flatMap { Impact(rawValue: $0.lowercased()) } ?? .unknown
        roads = (fields["roads"] as? [String] ?? []).filter { !$0.isEmpty }
        url = Self.text(fields["url"]).flatMap(URL.init(string:)).flatMap { ["http", "https"].contains($0.scheme?.lowercased() ?? "") ? $0 : nil }
        until = Self.text(fields["until"]).flatMap(SpokaneTime.parseISO)
        updatedAt = Self.text(fields["updatedAt"]).flatMap(SpokaneTime.parseISO)
        location = Location(latitude: (fields["lat"] as? NSNumber)?.doubleValue, longitude: (fields["lng"] as? NSNumber)?.doubleValue)
    }

    private static func text(_ value: Any?) -> String? {
        guard let string = (value as? String)?.trimmingCharacters(in: .whitespacesAndNewlines),
              !string.isEmpty else { return nil }
        return string
    }

    /// Newest first; the more serious first on the same day (as on the site).
    static func sorted(_ alerts: [RoadAlert]) -> [RoadAlert] {
        alerts.sorted { a, b in
            let aTime = a.updatedAt ?? .distantPast, bTime = b.updatedAt ?? .distantPast
            return aTime != bTime ? aTime > bTime : a.impact.rank < b.impact.rank
        }
    }

    /// Search, as on the site: title, notice, context and road names.
    func matches(_ needle: String) -> Bool {
        needle.isEmpty || "\(title ?? "") \(text) \(context ?? "") \(roads.joined(separator: " "))".lowercased().contains(needle)
    }

    /// "HIGH IMPACT · I-90"
    var metaLine: String {
        let impactText = impact == .unknown ? nil : "\(impact.rawValue.uppercased()) IMPACT"
        return ([impactText] + roads.map(Optional.some)).compactMap { $0 }.joined(separator: " · ")
    }

    /// "WSDOT · UNTIL OCT 16 · UPDATED OCT 14"
    var sourceLine: String {
        var parts = [source.shortLabel]
        if let until { parts.append("UNTIL \(SpokaneTime.shortDate(until))") }
        if let updatedAt {
            let verb = switch source {
            case .spokane: "WEEKLY NOTICE OF"
            case .valley: "POSTED"
            case .wsdot, .county: "UPDATED"
            }
            parts.append("\(verb) \(SpokaneTime.shortDate(updatedAt))")
        }
        return parts.joined(separator: " · ")
    }
}
