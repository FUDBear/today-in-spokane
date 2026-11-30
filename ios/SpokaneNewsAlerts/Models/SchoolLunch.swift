import Foundation

/// Today's school lunch, from `meta/lunch` (posted by the PC's schoollunch.py at 6:30 AM on school
/// days from Spokane Public Schools' menus). The document holds the latest school day only, so an
/// old `day` means there is no lunch today. Each level that one of the reader's picked schools
/// belongs to is a Schools entry in Now (the site has its own level setting, `prefs.lunch`).
struct SchoolLunch: Equatable {
    /// The menus are by level. A reader gets the levels of the schools they picked.
    enum Level: String, CaseIterable, Identifiable {
        case elementary, middle, high

        var id: String { rawValue }

        /// The level a school's lunch menu comes from; nil for schools that are none of the three.
        init?(school level: School.Level) {
            switch level {
            case .elementary: self = .elementary
            case .middle: self = .middle
            case .high: self = .high
            case .other: return nil
            }
        }

        /// "ELEMENTARY LUNCH", "MIDDLE SCHOOL LUNCH", "HIGH SCHOOL LUNCH"
        var metaWords: String {
            switch self {
            case .elementary: "ELEMENTARY LUNCH"
            case .middle: "MIDDLE SCHOOL LUNCH"
            case .high: "HIGH SCHOOL LUNCH"
            }
        }

        /// The FCM topic this level's notification is sent to.
        var topic: String { "lunch_\(rawValue)" }
    }

    struct Menu: Equatable {
        var featured: [String]
        var alternate: [String]
        var also: [String]
        /// True when the alternate is the same daily pizza or burger line (middle and high school).
        var everyday: Bool
    }

    static let idPrefix = "lunch-"

    /// The lunch levels of the picked schools, elementary first, each once. A reader with an
    /// elementary and a high school picked gets both menus.
    static func levels(picked: [Int], schools: [School]) -> [Level] {
        let wanted = Set(schools.filter { picked.contains($0.id) }.compactMap { Level(school: $0.level) })
        return Level.allCases.filter(wanted.contains)
    }

    /// "lunch-2026-11-13-elementary": one entry per level, so several can sit in the timeline.
    static func entryID(day: String, level: Level) -> String {
        "\(idPrefix)\(day)-\(level.rawValue)"
    }

    /// The level an entry id is for; nil for the notification's own "lunch-<day>", which names
    /// its level separately.
    static func level(fromID id: String) -> Level? {
        Level.allCases.first { id.hasSuffix("-\($0.rawValue)") }
    }

    /// "2026-11-13"
    var day: String
    /// Spokane Public Schools' menus page.
    var url: URL?
    var postedAt: Date?
    var levels: [Level: Menu]

    init(day: String, url: URL? = nil, postedAt: Date? = nil, levels: [Level: Menu]) {
        self.day = day
        self.url = url
        self.postedAt = postedAt
        self.levels = levels
    }

    /// Firestore timestamps must already be converted to `Date`. nil without a day.
    init?(fields: [String: Any]) {
        guard let day = (fields["day"] as? String)?.trimmingCharacters(in: .whitespaces), !day.isEmpty else { return nil }
        self.day = day
        url = (fields["url"] as? String).flatMap(URL.init(string:)).flatMap { ["https", "http"].contains($0.scheme) ? $0 : nil }
        postedAt = (fields["postedAt"] as? Date) ?? (fields["postedAt"] as? String).flatMap(SpokaneTime.parseISO)
        let stored = fields["levels"] as? [String: Any] ?? [:]
        let list = { (value: Any?) in
            (value as? [Any] ?? []).compactMap { ($0 as? String)?.trimmingCharacters(in: .whitespaces) }.filter { !$0.isEmpty }
        }
        levels = [:]
        for level in Level.allCases {
            guard let menu = stored[level.rawValue] as? [String: Any] else { continue }
            levels[level] = Menu(featured: list(menu["featured"]), alternate: list(menu["alternate"]), also: list(menu["also"]),
                                 everyday: menu["everyday"] as? Bool ?? false)
        }
    }

    /// When the row sits in the timeline: when it was posted, or 6:30 AM on its day.
    var time: Date {
        postedAt ?? SpokaneTime.at(hour: 6, on: SpokaneTime.parseISO(day) ?? .now).addingTimeInterval(30 * 60)
    }

    /// The Schools entry for a level, or nil when that level has no featured lunch.
    func timelineEntry(for level: Level) -> NewsAlert? {
        guard let menu = levels[level], !menu.featured.isEmpty else { return nil }
        let alternate = menu.alternate.joined(separator: ", ")
        let summary = [
            alternate.isEmpty ? nil : menu.everyday ? "Every day: \(alternate)" : "Or \(alternate)",
            menu.also.isEmpty ? nil : "Also: \(menu.also.joined(separator: ", "))",
        ].compactMap { $0 }.joined(separator: "\n\n")
        return NewsAlert(id: Self.entryID(day: day, level: level), category: .schools, time: time, label: AlertCategory.schools.label,
                         title: menu.featured.joined(separator: ", "), pushText: nil, summary: summary,
                         source: "Spokane Public Schools", sourceNote: nil, sourceURL: url, isBreaking: false, imageURL: nil,
                         location: nil, isUpdate: false, day: day, tag: .lunch,
                         ownMeta: "\(SpokaneTime.clockWithPeriod(time)) · \(level.metaWords)", icon: EntryIcon.lunch)
    }
}
