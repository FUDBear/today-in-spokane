import Foundation

/// The icon on a timeline entry's circle when it isn't its category's (entryIcon in the site's
/// categories.js): a game's sport, a weather alert's kind, a downed-lines report's lightning bolt,
/// a slowdown's speedometer, the forecast's sky. The circle keeps the category's color.
enum EntryIcon {
    static let congestion = "icon-congestion"
    static let lunch = "icon-lunch"

    /// A sport's name as the data has it ("Men's Basketball", "Slowpitch Softball") → its icon;
    /// the first word found wins, so softball is checked before football and baseball.
    private static let sports: [(word: String, icon: String)] = [
        ("softball", "icon-sport-softball"), ("football", "icon-sport-football"), ("basketball", "icon-sport-basketball"),
        ("volleyball", "icon-sport-volleyball"), ("baseball", "icon-sport-baseball"), ("soccer", "icon-sport-soccer"),
        ("hockey", "icon-sport-hockey"), ("wrestling", "icon-sport-wrestling"), ("swim", "icon-sport-swimming"),
        ("cross country", "icon-sport-cross-country"), ("track", "icon-sport-track"), ("tennis", "icon-sport-tennis"),
        ("golf", "icon-sport-golf"), ("gymnastics", "icon-sport-gymnastics"), ("bowling", "icon-sport-bowling"),
        ("cheer", "icon-sport-cheer"),
    ]

    /// nil for no sport or one without an icon: the entry keeps its category's (the trophy, the schoolhouse).
    static func sport(_ name: String) -> String? {
        first(in: sports, matching: name)
    }

    /// A National Weather Service alert's event ("Dense Fog Advisory") → its icon; the first word
    /// found wins ("freezing fog" is fog, "wind chill" is cold). Sky kinds use the app's own weather
    /// drawings. Anything else (Special Weather Statement) keeps the Weather icon.
    private static let weatherAlerts: [(word: String, icon: String)] = [
        ("tornado", "icon-tornado"), ("thunderstorm", "wx-storm"), ("flood", "icon-flood"), ("hydrologic", "icon-flood"),
        ("fog", "wx-fog"), ("smoke", "icon-smoke"), ("air quality", "icon-smoke"), ("air stagnation", "icon-smoke"),
        ("ashfall", "icon-smoke"),
        ("red flag", "icon-fire"), ("fire weather", "icon-fire"), ("fire warning", "icon-fire"),
        ("ice storm", "wx-sleet"), ("freezing", "wx-sleet"), ("sleet", "wx-sleet"),
        ("blizzard", "wx-snow"), ("winter", "wx-snow"), ("snow", "wx-snow"), ("avalanche", "wx-snow"),
        ("wind chill", "icon-thermometer"), ("cold", "icon-thermometer"), ("freeze", "icon-thermometer"),
        ("frost", "icon-thermometer"),
        ("heat", "wx-clear"), ("wind", "cond-air"), ("dust", "cond-air"), ("rain", "wx-rain"),
    ]

    static func weatherAlert(event: String) -> String? {
        first(in: weatherAlerts, matching: event)
    }

    /// Scanner report types with an icon of their own (REPORT_ICONS); the rest use their category's.
    static func report(type: String) -> String? {
        type == "lines_down" ? "icon-lightning" : nil
    }

    /// The forecast's sky icon names (the site's `sky…` paths) → the app's weather drawings.
    static func sky(_ name: String?) -> String? {
        switch name {
        case "skyClear": "wx-clear"
        case "skyClearNight": "wx-clear-night"
        case "skyPartly": "wx-partly"
        case "skyPartlyNight": "wx-partly-night"
        case "skyCloudy": "wx-cloudy"
        case "skyFog": "wx-fog"
        case "skyDrizzle": "wx-drizzle"
        case "skyRain": "wx-rain"
        case "skySleet": "wx-sleet"
        case "skySnow": "wx-snow"
        case "skyStorm": "wx-storm"
        default: nil
        }
    }

    private static func first(in list: [(word: String, icon: String)], matching name: String) -> String? {
        let name = name.lowercased()
        return name.isEmpty ? nil : list.first { name.contains($0.word) }?.icon
    }
}
