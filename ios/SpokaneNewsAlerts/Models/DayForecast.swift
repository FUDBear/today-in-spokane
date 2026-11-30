import Foundation

/// The day's forecast for downtown Spokane, from `meta/forecast` (posted by the PC's forecast.py
/// every morning at 6:00; the document holds the latest day only). National Weather Service text,
/// shown as written. It is a Weather entry in Now with a screen of its own (forecastByDay and
/// ForecastDetail on the site).
struct DayForecast: Codable, Hashable {
    /// One of up to four parts of the day.
    struct Part: Codable, Hashable {
        /// "Morning", "Afternoon", "Evening", "Overnight".
        var label: String
        var tempF: Int?
        var precipChance: Int
        /// A site sky icon name (see `EntryIcon.sky`).
        var icon: String?
    }

    static let idPrefix = "forecast-"

    /// "2026-11-09"
    var day: String
    var postedAt: Date?
    /// "Rain likely; high 47°"
    var headline: String
    /// "Rain likely"
    var short: String?
    var summary: String
    var tonight: String?
    var high: Int?
    var low: Int?
    var icon: String?
    /// "Rain" or "Snow".
    var precipKind: String
    /// 0–100.
    var precipChance: Int
    /// "S 5–10 mph"
    var wind: String?
    /// "6:53 AM"
    var sunrise: String?
    var sunset: String?
    var parts: [Part]
    /// The National Weather Service's forecast page.
    var url: URL?
    var sender: String

    var id: String { Self.idPrefix + day }

    /// Firestore timestamps must already be converted to `Date`. nil without a day and a headline.
    init?(fields: [String: Any]) {
        let text = { (key: String) -> String? in
            let value = (fields[key] as? String)?.trimmingCharacters(in: .whitespacesAndNewlines) ?? ""
            return value.isEmpty ? nil : value
        }
        let number = { (key: String) in (fields[key] as? NSNumber)?.intValue }
        guard let day = text("day"), let headline = text("headline") else { return nil }
        self.day = day
        self.headline = headline
        postedAt = (fields["postedAt"] as? Date) ?? text("postedAt").flatMap(SpokaneTime.parseISO)
        short = text("short")
        summary = text("summary") ?? ""
        tonight = text("tonight")
        high = number("high")
        low = number("low")
        icon = text("icon")
        precipKind = text("precipKind") ?? "Rain"
        precipChance = number("precipChance") ?? 0
        wind = text("wind")
        sunrise = text("sunrise")
        sunset = text("sunset")
        parts = (fields["parts"] as? [[String: Any]] ?? []).prefix(4).compactMap { part in
            guard let label = (part["label"] as? String), !label.isEmpty else { return nil }
            return Part(label: label, tempF: (part["tempF"] as? NSNumber)?.intValue,
                        precipChance: (part["precipChance"] as? NSNumber)?.intValue ?? 0, icon: part["icon"] as? String)
        }
        url = text("url").flatMap(URL.init(string:)).flatMap { ["https", "http"].contains($0.scheme) ? $0 : nil }
        sender = text("sender") ?? "National Weather Service"
    }

    /// When the row sits in the timeline: when it was posted, or 6:00 AM on its day.
    var time: Date {
        postedAt ?? SpokaneTime.at(hour: 6, on: SpokaneTime.parseISO(day) ?? .now)
    }

    /// "47° / 33°", or "HIGH 47°" without a low.
    var temperatures: String? {
        guard let high else { return nil }
        return low.map { "\(high)° / \($0)°" } ?? "HIGH \(high)°"
    }

    /// "RAIN 70%"
    var chance: String { "\(precipKind.uppercased()) \(precipChance)%" }

    /// The quick facts under the timeline row: high and low, the rain chance when 20% or more, wind.
    var chips: [String] {
        [temperatures, precipChance >= 20 ? chance : nil,
         wind.map { "WIND \($0.replacingOccurrences(of: " mph", with: "").uppercased())" }].compactMap { $0 }
    }

    /// The forecast screen's label and value pairs: rain, wind, sunrise, sunset.
    var facts: [(label: String, value: String)] {
        var facts = [(precipKind.uppercased(), precipChance >= 10 ? "\(precipChance)% chance" : "None expected")]
        if let wind { facts.append(("WIND", wind)) }
        if let sunrise { facts.append(("SUNRISE", sunrise)) }
        if let sunset { facts.append(("SUNSET", sunset)) }
        return facts
    }

    /// The Weather entry in Now. `today` is the Spokane day ID the timeline is on.
    func timelineEntry(today: String) -> NewsAlert {
        let label = day == today ? "TODAY’S FORECAST" : "FORECAST"
        return NewsAlert(id: id, category: .weather, time: time, label: AlertCategory.weather.label, title: headline,
                         pushText: nil, summary: summary, source: sender, sourceNote: nil, sourceURL: url, isBreaking: false,
                         imageURL: nil, location: nil, isUpdate: false, day: day, tag: .forecast,
                         ownMeta: "\(SpokaneTime.clockWithPeriod(time)) · \(label)", icon: EntryIcon.sky(icon), forecast: self)
    }
}
