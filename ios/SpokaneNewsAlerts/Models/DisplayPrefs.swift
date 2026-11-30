import Foundation

/// What appears in the feed, shared with the website (`usePrefs` in site/src/data.js): stored on
/// the device, and in `users/{uid}.prefs` when signed in so it follows the reader everywhere.
struct DisplayPrefs: Codable, Equatable {
    /// Category key → shown. Missing keys count as shown. The feed filters by category only (the
    /// site's `wanted`); older `updates`, `importantOnly` and `scanner` settings are ignored.
    var categories: [String: Bool] = [:]
    /// Apptegy ids of the schools picked in the school picker, in the order picked; their events
    /// go into the Now timeline.
    var schools: [Int] = []
    /// Light or dark mode: "system" (follows the phone), "light" or "dark" (`AppTheme`).
    var theme: String = AppTheme.system.rawValue

    static let `default` = DisplayPrefs()

    func shows(_ category: AlertCategory) -> Bool {
        categories[category.rawValue] != false
    }

    /// The site's `wanted` filter.
    func wants(_ alert: NewsAlert) -> Bool {
        shows(alert.category)
    }

    /// These prefs with `schools` added after the ones already picked (picks made signed out, at sign-in).
    func adding(schools more: [Int]) -> DisplayPrefs {
        var copy = self
        for id in more where !copy.schools.contains(id) { copy.schools.append(id) }
        return copy
    }

    var shownCategoryCount: Int {
        AlertCategory.allCases.filter(shows).count
    }

    /// Reads `prefs` as the site writes it, filling in defaults for anything missing.
    init(fields: [String: Any]) {
        if let stored = fields["categories"] as? [String: Any] {
            categories = stored.compactMapValues { $0 as? Bool }
        }
        schools = (fields["schools"] as? [Any] ?? []).compactMap { ($0 as? NSNumber)?.intValue }
        theme = AppTheme(stored: fields["theme"] as? String).rawValue
    }

    init() {}

    // Decoded by hand so preferences saved by an older version (without `schools` or `theme`) still load.
    // The site's `lunch` level is left alone: in the app the picked schools decide whose lunch shows.
    init(from decoder: Decoder) throws {
        let container = try decoder.container(keyedBy: CodingKeys.self)
        categories = try container.decodeIfPresent([String: Bool].self, forKey: .categories) ?? [:]
        schools = try container.decodeIfPresent([Int].self, forKey: .schools) ?? []
        theme = try container.decodeIfPresent(String.self, forKey: .theme) ?? AppTheme.system.rawValue
    }

    var appTheme: AppTheme { AppTheme(stored: theme) }

    /// The `prefs` map as the site writes it: every category listed.
    var fields: [String: Any] {
        [
            "categories": Dictionary(uniqueKeysWithValues: AlertCategory.allCases.map { ($0.rawValue, shows($0)) }),
            "schools": schools,
            "theme": appTheme.rawValue,
        ]
    }
}
