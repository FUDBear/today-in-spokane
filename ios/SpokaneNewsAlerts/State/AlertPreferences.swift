import Foundation
import Observation

/// A team with a game day notification of its own (the PC's gameday.py sends one per team, to
/// `gameday_<team>`, on days that team has a game on TV).
enum GameDayTeam: String, CaseIterable, Identifiable {
    case gonzaga, wsu, ewu

    var id: String { rawValue }

    /// The Settings switch's label: the team and the sport its notification covers.
    var label: String {
        switch self {
        case .gonzaga: "Gonzaga men’s basketball"
        case .wsu: "WSU football"
        case .ewu: "EWU football"
        }
    }

    var topic: String { "gameday_\(rawValue)" }
}

/// The reader's push choices, kept on this phone: breaking alerts per category, the daily summary,
/// the morning weather, game day per team, the school lunch, and "Only alerts near me".
@MainActor @Observable
final class AlertPreferences {
    private var overrides: [String: Bool]
    /// The daily summary (7 PM). On unless turned off.
    private(set) var summariesOn: Bool
    /// The day's forecast at 6:00 AM. On unless turned off.
    private(set) var forecastOn: Bool
    /// Game day per team: team key → on. A team is on unless turned off.
    private var gameDayOverrides: [String: Bool]
    /// Today's school lunch at 6:30 AM on school days, for `lunchLevels`. Off unless turned on.
    private(set) var lunchOn: Bool
    /// Whose lunch: the levels of the picked schools (`SchoolLunch.levels`). Kept here so the
    /// topics are right at launch, before the school list has loaded.
    private(set) var lunchLevels: [SchoolLunch.Level]
    private(set) var nearMe: NearMeSettings

    @ObservationIgnored private let defaults: UserDefaults
    private static let key = "pushCategoryPreferences"
    private static let summariesKey = "pushSummaries"
    private static let nearMeKey = "pushNearMe"
    private static let forecastKey = "pushForecast"
    /// The single Game day switch of an earlier test build: off there means every team starts off.
    private static let oldGameDayKey = "pushGameDay"
    private static let gameDayTeamsKey = "pushGameDayTeams"
    private static let lunchKey = "pushLunch"
    private static let lunchLevelsKey = "pushLunchLevels"

    init(defaults: UserDefaults = .standard) {
        self.defaults = defaults
        overrides = defaults.dictionary(forKey: Self.key) as? [String: Bool] ?? [:]
        summariesOn = defaults.object(forKey: Self.summariesKey) as? Bool ?? true
        forecastOn = defaults.object(forKey: Self.forecastKey) as? Bool ?? true
        gameDayOverrides = defaults.dictionary(forKey: Self.gameDayTeamsKey) as? [String: Bool] ?? [:]
        lunchOn = defaults.object(forKey: Self.lunchKey) as? Bool ?? false
        lunchLevels = (defaults.stringArray(forKey: Self.lunchLevelsKey) ?? []).compactMap(SchoolLunch.Level.init(rawValue:))
        nearMe = defaults.data(forKey: Self.nearMeKey).flatMap { try? JSONDecoder().decode(NearMeSettings.self, from: $0) }
            .map(\.withSupportedRange) ?? NearMeSettings()
    }

    func isOn(_ category: AlertCategory) -> Bool {
        overrides[category.rawValue] ?? category.pushEnabledByDefault
    }

    func set(_ category: AlertCategory, on: Bool) {
        overrides[category.rawValue] = on
        defaults.set(overrides, forKey: Self.key)
    }

    func setSummaries(on: Bool) {
        summariesOn = on
        defaults.set(on, forKey: Self.summariesKey)
    }

    func setForecast(on: Bool) {
        forecastOn = on
        defaults.set(on, forKey: Self.forecastKey)
    }

    func isOn(_ team: GameDayTeam) -> Bool {
        gameDayOverrides[team.rawValue] ?? (defaults.object(forKey: Self.oldGameDayKey) as? Bool ?? true)
    }

    func set(_ team: GameDayTeam, on: Bool) {
        gameDayOverrides[team.rawValue] = on
        defaults.set(gameDayOverrides, forKey: Self.gameDayTeamsKey)
    }

    func setLunch(on: Bool) {
        lunchOn = on
        defaults.set(on, forKey: Self.lunchKey)
    }

    /// Returns whether it changed (the topics then need syncing).
    @discardableResult
    func setLunchLevels(_ levels: [SchoolLunch.Level]) -> Bool {
        guard levels != lunchLevels else { return false }
        lunchLevels = levels
        defaults.set(levels.map(\.rawValue), forKey: Self.lunchLevelsKey)
        return true
    }

    func updateNearMe(_ change: (inout NearMeSettings) -> Void) {
        change(&nearMe)
        if let data = try? JSONEncoder().encode(nearMe) {
            defaults.set(data, forKey: Self.nearMeKey)
        }
    }

    /// The push topics these choices add up to (`PushTopics.wanted`), plus the dashboard's test
    /// topic in debug builds.
    var topics: Set<String> {
        var topics = PushTopics.wanted(categories: AlertCategory.pushable.filter(isOn), summaries: summariesOn, nearMe: nearMe,
                                       forecast: forecastOn, gameDay: GameDayTeam.allCases.filter(isOn), lunch: lunchOn ? lunchLevels : [])
        #if DEBUG
        topics.insert(PushTopics.nearTest)
        #endif
        return topics
    }
}

/// The FCM topics the PC sends to (newsalerts/push.py, digest.py, nearby.py, forecast.py, gameday.py,
/// schoollunch.py).
enum PushTopics {
    /// The daily summaries.
    static let summaries = "digest"
    /// The day's forecast at 6:00 AM.
    static let forecast = "forecast"
    /// Game day for every team in one notification: what an earlier test build followed. Never
    /// wanted now (each team has its own topic), so it is unfollowed.
    static let oldGameDay = "gameday"

    /// Breaking alerts in a category, for every reader: "fire".
    static func everywhere(_ category: AlertCategory) -> String { Backend.topic(for: category) }

    /// Breaking alerts in a category for "near me" readers: "fire_near", which the server pairs
    /// with a square topic (or sends alone when the alert is area-wide).
    static func near(_ category: AlertCategory) -> String { "\(Backend.topic(for: category))_near" }

    /// The PC dashboard's "Send a test near-me push" goes to this plus one square topic. Debug
    /// builds follow it; release builds unfollow it.
    static let nearTest = "near_test"

    /// Every topic other than the near-me square that the app manages; anything here and not wanted is unfollowed.
    static var fixed: Set<String> {
        Set(AlertCategory.pushable.flatMap { [everywhere($0), near($0)] } + [summaries, nearTest, forecast, oldGameDay]
            + GameDayTeam.allCases.map(\.topic) + SchoolLunch.Level.allCases.map(\.topic))
    }

    /// A reader follows either the plain category topics or the "_near" ones plus exactly one
    /// square, never both, or they would get each alert twice. The summary, the forecast, game day
    /// (a topic per team) and the school lunch (a topic per level of the picked schools) are the same wherever the reader is.
    static func wanted(categories: [AlertCategory], summaries on: Bool, nearMe: NearMeSettings, forecast: Bool = false,
                       gameDay: [GameDayTeam] = [], lunch: [SchoolLunch.Level] = []) -> Set<String> {
        var topics: Set<String> = on ? [summaries] : []
        if forecast { topics.insert(Self.forecast) }
        topics.formUnion(gameDay.map(\.topic))
        topics.formUnion(lunch.map(\.topic))
        if nearMe.isActive {
            topics.formUnion(categories.map(near))
            if let square = nearMe.squareTopic { topics.insert(square) }
        } else {
            topics.formUnion(categories.map(everywhere))
        }
        return topics
    }
}

extension AlertPreferences {
    /// With "near me" measured from the phone's location: reads it (asking permission the first
    /// time) and follows the new square if the reader has moved into another one. Runs when the app comes to the
    /// foreground and when the setting is turned on.
    func refreshNearMeLocation(using reader: LocationReader, push: PushManager) async {
        guard nearMe.isOn, nearMe.source == .current, let location = await reader.read() else { return }
        let before = topics
        updateNearMe { $0.lastLocation = .init(lat: location.coordinate.latitude, lng: location.coordinate.longitude) }
        if topics != before { push.syncTopics() }
    }
}
