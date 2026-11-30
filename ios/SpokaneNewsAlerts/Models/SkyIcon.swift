import Foundation

/// The app's own black line weather icon (Icons/wx-*, drawn for the newspaper look) for the sky the PC reports (`meta/conditions.sky`, the National Weather
/// Service's observation text such as "Partly Cloudy", "Light Rain" or "Fog/Mist"), with night
/// versions after sunset in Spokane.
enum SkyIcon {
    /// The icon for a WMO 4677 weather code (Open-Meteo's `weather_code`), or nil for an unknown code.
    static func symbol(forCode code: Int, isDay: Bool) -> String? {
        switch code {
        case 0, 1: isDay ? "wx-clear" : "wx-clear-night"   // clear, mainly clear (the site's skyIcon)
        case 2: isDay ? "wx-partly" : "wx-partly-night"
        case 3: "wx-cloudy"
        case 45, 48: "wx-fog"
        case 51, 53, 55: "wx-drizzle"
        case 56, 57, 66, 67: "wx-sleet"
        case 61, 63, 80, 81: isDay ? "wx-rain" : "wx-rain"
        case 65, 82: "wx-heavy-rain"
        case 71, 73, 75, 77, 85, 86: "wx-snow"
        case 95, 96, 99: "wx-storm"
        default: nil
        }
    }

    /// The icon's asset name, or nil when the text isn't recognized (no icon rather than a wrong one).
    static func symbol(for sky: String?, at date: Date = .now) -> String? {
        guard let text = sky?.lowercased(), !text.isEmpty else { return nil }
        let night = !SpokaneSun.isDaylight(at: date)
        let has = { (words: String...) in words.contains { text.contains($0) } }

        if has("thunder", "t-storm", "tstorm") { return "wx-storm" }
        if has("freezing", "sleet", "ice pellets", "hail") { return "wx-sleet" }
        if has("snow", "flurr", "blizzard") { return "wx-snow" }
        if has("drizzle") { return "wx-drizzle" }
        if has("heavy rain") { return "wx-heavy-rain" }
        if has("rain", "shower") { return night ? "wx-rain" : "wx-rain" }
        if has("fog", "mist") { return "wx-fog" }
        if has("smoke") { return "wx-smoke" }
        if has("haze") { return night ? "wx-haze" : "wx-haze" }
        if has("dust", "sand") { return "wx-haze" }
        if has("mostly cloudy", "overcast") || text == "cloudy" { return "wx-cloudy" }
        if has("partly", "mostly clear", "mostly sunny", "few clouds") { return night ? "wx-partly-night" : "wx-partly" }
        if has("clear", "sunny", "fair") { return night ? "wx-clear-night" : "wx-clear" }
        if has("wind", "breez") { return "wx-wind" }
        if has("cloud") { return "wx-cloudy" }
        return nil
    }
}

/// Sunrise and sunset in Spokane (NOAA's general solar position formulas, good to a minute or two).
enum SpokaneSun {
    static let latitude = 47.6588
    static let longitude = -117.4260

    static func isDaylight(at date: Date) -> Bool {
        guard let (rise, set) = sunriseAndSunset(on: date) else { return true }
        return date >= rise && date < set
    }

    /// Sunrise and sunset on the Spokane day containing `date`.
    static func sunriseAndSunset(on date: Date) -> (Date, Date)? {
        var utc = Calendar(identifier: .gregorian)
        utc.timeZone = TimeZone(identifier: "UTC")!
        let local = SpokaneTime.calendar.dateComponents([.year, .month, .day], from: date)
        guard let midnightUTC = utc.date(from: local),
              let dayOfYear = utc.ordinality(of: .day, in: .year, for: midnightUTC) else { return nil }

        let gamma = 2 * Double.pi / 365 * Double(dayOfYear - 1)
        let equationOfTime = 229.18 * (0.000075 + 0.001868 * cos(gamma) - 0.032077 * sin(gamma)
            - 0.014615 * cos(2 * gamma) - 0.040849 * sin(2 * gamma))
        let declination = 0.006918 - 0.399912 * cos(gamma) + 0.070257 * sin(gamma) - 0.006758 * cos(2 * gamma)
            + 0.000907 * sin(2 * gamma) - 0.002697 * cos(3 * gamma) + 0.00148 * sin(3 * gamma)
        let lat = latitude * .pi / 180
        let cosHourAngle = cos(90.833 * .pi / 180) / (cos(lat) * cos(declination)) - tan(lat) * tan(declination)
        guard (-1...1).contains(cosHourAngle) else { return nil }
        let hourAngle = acos(cosHourAngle) * 180 / .pi
        // Minutes after midnight UTC of Spokane's date (sunset can run past 24 hours, into the next UTC day).
        let sunrise = 720 - 4 * (longitude + hourAngle) - equationOfTime
        let sunset = 720 - 4 * (longitude - hourAngle) - equationOfTime
        return (midnightUTC.addingTimeInterval(sunrise * 60), midnightUTC.addingTimeInterval(sunset * 60))
    }
}
