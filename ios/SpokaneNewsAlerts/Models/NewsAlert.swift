import Foundation

struct NewsAlert: Identifiable, Codable, Hashable {
    let id: String
    var category: AlertCategory
    var time: Date
    /// Category wording for the meta line, e.g. "Road closure" or "Fire · Level 2".
    var label: String
    var title: String
    /// Short, push-length version of the alert.
    var pushText: String?
    var summary: String
    var source: String
    var sourceNote: String?
    var sourceURL: URL?
    var isBreaking: Bool
    var imageURL: URL?
    /// Where it's happening, e.g. "North Pines Road at Trent and Pines, Spokane Valley".
    var location: String? = nil
    /// The pipeline's 1–5 rating.
    var urgency: Int? = nil
    /// True when this entry updates an earlier story rather than starting a new one.
    var isUpdate: Bool? = nil
    var storyID: String? = nil
    /// The `days` document it was read from (YYYY-MM-DD).
    var day: String? = nil
    /// Set on items that aren't news stories: scanner reports, National Weather Service alerts,
    /// the picked schools' calendar events, the local teams' final scores, freeway slowdowns, the
    /// morning forecast and the school lunch.
    var tag: Tag? = nil
    /// Where it is, when the PC could place it (a corner, a stretch or a block it names).
    var coordinate: RoadAlert.Location? = nil
    /// A whole street, when a scanner report names one without an exact spot: Google encoded
    /// polylines, one per piece (`line` in `meta/reports`). Only set when `coordinate` is nil.
    var streetLine: [String]? = nil
    /// Entries with a meta line of their own (`metaLine` on the site): a school event says when it
    /// happens and what it is, "7:00 PM TO 9:00 PM · SCHOOL EVENT" (`time` is when it was posted,
    /// 6 AM); a final score its time and sport, "9:14 PM · MEN'S BASKETBALL".
    var ownMeta: String? = nil
    /// The icon on its circle when it isn't the category's (`EntryIcon`): a game's sport, a weather
    /// alert's kind, a slowdown's speedometer. An asset name.
    var icon: String? = nil
    /// The morning forecast's numbers, for its own screen (`ForecastDetailView`).
    var forecast: DayForecast? = nil

    /// What kind of item this is; NWS alerts show it as a small outlined tag after the meta line.
    enum Tag: String, Codable, Hashable {
        case scanner, nws, school, score, flow, forecast, lunch

        /// Scanner reports are marked only by "Heard on dispatch radio" under the headline.
        var showsPill: Bool { self == .nws }

        /// Read out by VoiceOver before the headline; school events say so in their meta line.
        var spokenLabel: String? {
            switch self {
            case .scanner: "Scanner report"
            case .nws: "Weather Service alert"
            case .school, .lunch: nil
            case .score: "Final score"
            case .flow: "Freeway slowdown"
            case .forecast: "Forecast"
            }
        }

        var label: String {
            switch self {
            case .scanner: "SCANNER"
            case .nws: "NWS"
            case .school: "SCHOOL"
            case .score: "FINAL"
            case .flow: "SENSORS"
            case .forecast: "FORECAST"
            case .lunch: "LUNCH"
            }
        }
    }

    /// The asset drawn on the entry's circle.
    var iconName: String { icon ?? category.iconName }

    /// Entries whose text is someone else's own (a school's calendar, ESPN's scores, the Weather
    /// Service's forecast, the district's menu) have no Report error, as on the site.
    var canReportError: Bool {
        tag != .school && tag != .score && tag != .forecast && tag != .lunch
    }

    /// Fire and traffic alerts show a street-level map when placed (MAPPED in App.jsx).
    var showsMap: Bool {
        coordinate != nil && (category == .fire || category == .traffic)
    }

    /// Fire and traffic scanner reports on a whole street show it highlighted instead of a pin.
    var showsStreet: Bool {
        coordinate == nil && !(streetLine ?? []).isEmpty && (category == .fire || category == .traffic)
    }

    /// The grey line under the headline in the timeline: the start of the details, always one
    /// line (the row cuts it with "…"). Scanner reports, slowdowns and the school lunch show only
    /// their first line, not the note or sides after it; line breaks (weather alerts) read as spaces.
    var preview: String {
        let firstLineOnly = tag == .scanner || tag == .flow || tag == .lunch
        let text = firstLineOnly ? (summary.components(separatedBy: "\n\n").first ?? "") : summary
        return text.split(whereSeparator: \.isWhitespace).joined(separator: " ")
    }
}

extension NewsAlert {
    /// The fields of a saved story in `users/{uid}/saved/{id}`, exactly the set the site writes
    /// and the security rules allow (`time` is converted to a Timestamp and `savedAt` added when
    /// written).
    var savedFields: [String: Any] {
        [
            "id": id,
            "day": day ?? Backend.dayID(for: time),
            "category": category.rawValue,
            // The site's SAVED_LIMITS, so 200 stories fit well inside one document.
            "headline": String(title.prefix(300)),
            "summary": String(summary.prefix(2500)),
            "where": String((location ?? "").prefix(200)),
            "isUpdate": isUpdate == true,
            "breaking": isBreaking,
            "time": time,
        ]
    }

    /// A saved story as the site stores it. Timestamps must already be converted to `Date`.
    init?(savedFields fields: [String: Any]) {
        guard let id = fields["id"] as? String, !id.isEmpty,
              let title = fields["headline"] as? String,
              let time = fields["time"] as? Date
        else { return nil }
        // School events saved before they had their own category (Nov 4) say "community".
        let isSchool = id.hasPrefix(SchoolTimeline.idPrefix)
        let isScore = id.hasPrefix(FinalScores.idPrefix)
        let isLunch = id.hasPrefix(SchoolLunch.idPrefix)
        let isForecast = id.hasPrefix(DayForecast.idPrefix)
        let isFlow = id.hasPrefix(TrafficSlowdowns.idPrefix)
        let category: AlertCategory = isSchool || isLunch ? .schools : isScore ? .sports : isForecast ? .weather : isFlow ? .traffic
            : (fields["category"] as? String).flatMap(AlertCategory.init(rawValue:)) ?? .community
        let location = (fields["where"] as? String).flatMap { $0.isEmpty ? nil : $0 }
        self.init(id: id, category: category, time: time, label: category.label, title: title, pushText: nil,
                  summary: fields["summary"] as? String ?? "", source: "", sourceNote: nil, sourceURL: nil,
                  isBreaking: fields["breaking"] as? Bool ?? false, imageURL: nil, location: location,
                  isUpdate: fields["isUpdate"] as? Bool ?? false, day: fields["day"] as? String,
                  tag: id.hasPrefix("scanner-") ? .scanner : id.hasPrefix("nws-") ? .nws : isSchool ? .school
                      : isScore ? .score : isLunch ? .lunch : isForecast ? .forecast : isFlow ? .flow : nil,
                  icon: isLunch ? EntryIcon.lunch : isFlow ? EntryIcon.congestion : nil)
    }
}

extension NewsAlert {
    /// Urgency at which an alert is styled as breaking (the site uses the same threshold).
    static let breakingUrgency = 4

    /// Builds an alert from one entry of a `days/{date}` document's `alerts` array. Firestore
    /// timestamps must already be converted to `Date`. Returns nil when the entry can't be shown
    /// (no headline or time).
    init?(fields: [String: Any], fallbackID: String? = nil) {
        // Shown: when the alert was posted; older entries have only reportedAt.
        guard let title = Self.text(fields["headline"]) ?? Self.text(fields["title"]),
              let time = Self.date(fields["postedAt"]) ?? Self.date(fields["reportedAt"]) ?? Self.date(fields["time"]),
              let id = Self.identifier(fields["id"]) ?? fallbackID
        else { return nil }

        let rawCategory = Self.text(fields["category"]) ?? ""
        let urgency = (fields["urgency"] as? NSNumber)?.intValue

        self.id = id
        self.title = title
        self.time = time
        self.urgency = urgency
        category = AlertCategory(backendValue: rawCategory)
        // The site labels every alert with its site category ("TRAFFIC", "CRIME & COURTS").
        label = Self.text(fields["label"]) ?? category.label
        pushText = Self.text(fields["alert"]) ?? Self.text(fields["pushText"])
        summary = Self.text(fields["detail"]) ?? Self.text(fields["summary"]) ?? ""
        location = Self.text(fields["where"])
        isUpdate = Self.text(fields["kind"])?.lowercased() == "update"
        storyID = Self.identifier(fields["storyId"])
        source = Self.text(fields["source"]) ?? ""
        sourceNote = Self.text(fields["sourceNote"])
        sourceURL = Self.webURL(fields["sourceUrl"])
        isBreaking = fields["breaking"] as? Bool ?? ((urgency ?? 0) >= Self.breakingUrgency)
        imageURL = Self.webURL(fields["imageUrl"])
        coordinate = RoadAlert.Location(latitude: (fields["lat"] as? NSNumber)?.doubleValue,
                                        longitude: (fields["lng"] as? NSNumber)?.doubleValue)
    }

    private static func text(_ value: Any?) -> String? {
        guard let string = (value as? String)?.trimmingCharacters(in: .whitespacesAndNewlines),
              !string.isEmpty else { return nil }
        return string
    }

    /// IDs arrive as strings ("450") but may be numbers.
    private static func identifier(_ value: Any?) -> String? {
        if let number = value as? NSNumber { return number.stringValue }
        return text(value)
    }

    private static func webURL(_ value: Any?) -> URL? {
        guard let string = text(value), let url = URL(string: string),
              let scheme = url.scheme?.lowercased(), scheme == "https" || scheme == "http"
        else { return nil }
        return url
    }

    /// Accepts a `Date`, epoch seconds or milliseconds, or an ISO 8601 string.
    private static func date(_ value: Any?) -> Date? {
        switch value {
        case let date as Date:
            return date
        case let number as NSNumber:
            let seconds = number.doubleValue
            return Date(timeIntervalSince1970: seconds > 100_000_000_000 ? seconds / 1000 : seconds)
        case let string as String:
            return (try? Date(string, strategy: .iso8601))
                ?? (try? Date(string, strategy: Date.ISO8601FormatStyle(includingFractionalSeconds: true)))
        default:
            return nil
        }
    }
}

extension NewsAlert {
    /// "8:25 · ROAD CLOSURE · UPDATE", with the date in front once the alert is no longer from today.
    /// Scanner reports and NWS alerts read like any other ("8:25 · TRAFFIC"), with their tag beside it.
    /// School events say when they happen and what they are ("4:30 PM TO 6:30 PM · VOLLEYBALL"),
    /// final scores their time and sport ("9:14 PM · MEN'S BASKETBALL").
    func metaLine(now: Date = .now) -> String {
        if let ownMeta { return ownMeta }
        let stamp = SpokaneTime.isSameDay(time, now)
            ? SpokaneTime.clock(time)
            : "\(SpokaneTime.shortDate(time)) · \(SpokaneTime.clock(time))"
        let suffix = isUpdate == true ? " · UPDATE" : ""
        return "\(stamp) · \(label.uppercased())\(suffix)"
    }

    /// Search, as on the site: headline, summary, source line and place.
    func matches(_ needle: String) -> Bool {
        needle.isEmpty || "\(title) \(summary) \(sourceLine) \(location ?? "")".lowercased().contains(needle)
    }

    /// The line under the headline: the official source when there is one, otherwise where it is.
    /// "WSDOT · Expect delays through 11 AM"
    var sourceLine: String {
        if !source.isEmpty {
            return [source, sourceNote ?? ""].filter { !$0.isEmpty }.joined(separator: " · ")
        }
        return location ?? ""
    }
}
