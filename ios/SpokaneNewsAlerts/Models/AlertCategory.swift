import Foundation

/// The site's eight categories (see `site/src/categories.js` in the pipeline repo). The pipeline's
/// finer-grained values map onto these; anything unrecognized becomes `.community`, as on the site.
/// Scanner reports and NWS alerts are filed under these too (with a tag), not a category of their own.
/// Schools holds only the picked schools' calendar events (Settings), never news stories.
/// Sports holds sports news and the local teams' final scores (`meta/finals`).
enum AlertCategory: String, CaseIterable, Codable, Identifiable {
    case fire, traffic, weather, crime, government, community, schools, sports

    /// Categories with push topics: all but Schools and Sports (school events, sports alerts,
    /// scanner reports and NWS alerts are not pushed; the PC's push.skip_categories has sports).
    static let pushable: [AlertCategory] = allCases.filter { $0 != .schools && $0 != .sports }

    var id: String { rawValue }

    var label: String {
        switch self {
        case .fire: "Fire"
        case .traffic: "Traffic"
        case .weather: "Weather"
        case .crime: "Crime & courts"
        case .government: "Government"
        case .community: "Community"
        case .schools: "Schools"
        case .sports: "Sports"
        }
    }

    /// What the category covers, shown under it in Alert settings.
    var sources: String {
        switch self {
        case .fire: "Fires and evacuations"
        case .traffic: "Crashes and road closures"
        case .weather: "Storms and weather events"
        case .crime: "Police, courts and missing persons"
        case .government: "City, county and state"
        case .community: "Schools, health, business and events"
        case .schools: "Your schools' games, no-school days and events"
        case .sports: "Local teams' news and final scores"
        }
    }

    var pushEnabledByDefault: Bool {
        switch self {
        case .fire, .traffic, .weather: true
        case .crime, .government, .community, .schools, .sports: false
        }
    }

    var iconName: String { "icon-\(rawValue)" }

    /// The pipeline's story category → the site's (mirrors `FROM_PIPELINE` in categories.js).
    init(backendValue: String) {
        switch backendValue.lowercased() {
        case "fire": self = .fire
        case "crash", "road_closure", "traffic": self = .traffic
        case "weather_event", "weather": self = .weather
        case "crime", "courts", "missing_person": self = .crime
        case "government": self = .government
        case "sports": self = .sports
        default: self = .community
        }
    }

    /// A scanner report's type → the category it is filed under (reportCategory in categories.js).
    init(reportType: String) {
        switch reportType {
        case "structure_fire", "fire_response", "smoke_investigation", "brush_fire", "vehicle_fire", "hazmat", "water_rescue":
            self = .fire
        case "traffic_collision", "pedestrian_struck", "road_blocked": self = .traffic
        case "lines_down": self = .weather
        case "police_activity": self = .crime
        default: self = .community
        }
    }
}
