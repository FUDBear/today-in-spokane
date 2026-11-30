import Foundation

/// `meta/conditions`, published by the PC from the National Weather Service and Open-Meteo.
struct Conditions: Equatable {
    var tempF: Double?
    var aqi: Int?
    var aqiLabel: String?
    /// "Mostly clear" (the airport observation's text; often empty)
    var sky: String?
    /// The current weather as a WMO code (Open-Meteo), for the weather icon.
    var skyCode: Int?
    /// Whether it is daytime in Spokane, from the same source.
    var isDay: Bool?
    /// "Low 38° tonight"
    var lowNote: String?
    var updatedAt: Date?
    /// Spokane average prices in dollars (4.85), and the page they come from. The PC drops all three
    /// when it has nothing younger than two days.
    var gasRegular: Double?
    var gasDiesel: Double?
    var gasURL: URL?
    /// The pages the temperature and the AQI open (`weatherUrl`, `aqiUrl`): the National Weather
    /// Service's forecast for downtown Spokane and AirNow's Spokane page. The PC sends each only
    /// with its value; until it does, the same pages are used (as on the site).
    var weatherURL: URL?
    var aqiURL: URL?

    static let fallbackWeatherURL = URL(string: "https://forecast.weather.gov/MapClick.php?lat=47.6588&lon=-117.4260")!
    static let fallbackAQIURL = URL(string: "https://www.airnow.gov/?city=Spokane&state=WA&country=USA")!

    /// Firestore timestamps must already be converted to `Date`.
    init?(fields: [String: Any]) {
        tempF = (fields["tempF"] as? NSNumber)?.doubleValue
        aqi = (fields["aqi"] as? NSNumber)?.intValue
        aqiLabel = fields["aqiLabel"] as? String
        sky = (fields["sky"] as? String).flatMap { $0.isEmpty ? nil : $0 }
        skyCode = (fields["skyCode"] as? NSNumber)?.intValue
        isDay = fields["isDay"] as? Bool
        lowNote = (fields["lowNote"] as? String).flatMap { $0.isEmpty ? nil : $0 }
        updatedAt = fields["updatedAt"] as? Date
        gasRegular = (fields["gasRegular"] as? NSNumber)?.doubleValue
        gasDiesel = (fields["gasDiesel"] as? NSNumber)?.doubleValue
        gasURL = Self.webURL(fields["gasUrl"])
        weatherURL = Self.webURL(fields["weatherUrl"])
        aqiURL = Self.webURL(fields["aqiUrl"])
        if tempF == nil && aqi == nil { return nil }
    }

    init(tempF: Double?, aqi: Int?, aqiLabel: String? = nil, sky: String? = nil, skyCode: Int? = nil, isDay: Bool? = nil,
         lowNote: String? = nil, updatedAt: Date? = nil, gasRegular: Double? = nil, gasDiesel: Double? = nil, gasURL: URL? = nil,
         weatherURL: URL? = nil, aqiURL: URL? = nil) {
        self.tempF = tempF
        self.aqi = aqi
        self.aqiLabel = aqiLabel
        self.sky = sky
        self.skyCode = skyCode
        self.isDay = isDay
        self.lowNote = lowNote
        self.updatedAt = updatedAt
        self.gasRegular = gasRegular
        self.gasDiesel = gasDiesel
        self.gasURL = gasURL
        self.weatherURL = weatherURL
        self.aqiURL = aqiURL
    }

    /// Only web links are opened.
    private static func webURL(_ value: Any?) -> URL? {
        (value as? String).flatMap(URL.init(string:)).flatMap { ["https", "http"].contains($0.scheme) ? $0 : nil }
    }

    /// Where tapping the temperature goes; the link is the source's credit.
    var weatherLink: URL { weatherURL ?? Self.fallbackWeatherURL }
    /// Where tapping the AQI goes.
    var aqiLink: URL { aqiURL ?? Self.fallbackAQIURL }

    /// The site hides conditions that are missing a timestamp or more than 3 hours old.
    func isFresh(now: Date = .now) -> Bool {
        guard let updatedAt else { return false }
        return now.timeIntervalSince(updatedAt) < 3 * 60 * 60
    }

    /// The weather icon: from the weather code when there is one, otherwise from the sky text.
    func skySymbol(at date: Date = .now) -> String? {
        if let skyCode, let symbol = SkyIcon.symbol(forCode: skyCode, isDay: isDay ?? SpokaneSun.isDaylight(at: date)) {
            return symbol
        }
        return SkyIcon.symbol(for: sky, at: date)
    }

    var temperature: String? {
        tempF.map { "\(Int($0.rounded()))°" }
    }

    /// Gas prices are shown only with the page they came from, which is their credit (never named in text).
    var gas: (regular: String, diesel: String?, url: URL)? {
        guard let gasRegular, let gasURL else { return nil }
        return (Self.dollars(gasRegular), gasDiesel.map(Self.dollars), gasURL)
    }

    /// "$4.85"
    static func dollars(_ value: Double) -> String {
        String(format: "$%.2f", value)
    }
}
