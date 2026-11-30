import XCTest
@testable import SpokaneNewsAlerts

/// Sections 9l and 9m: the weather and the AQI open their sources; the sky icon follows the site.
final class ConditionsLinksTests: XCTestCase {
    func testLinksFromTheDocument() throws {
        let conditions = try XCTUnwrap(Conditions(fields: [
            "tempF": 54, "aqi": 22,
            "weatherUrl": "https://forecast.weather.gov/MapClick.php?lat=1&lon=2",
            "aqiUrl": "https://www.airnow.gov/?city=X",
        ]))
        XCTAssertEqual(conditions.weatherLink.absoluteString, "https://forecast.weather.gov/MapClick.php?lat=1&lon=2")
        XCTAssertEqual(conditions.aqiLink.absoluteString, "https://www.airnow.gov/?city=X")
    }

    /// Until the PC restarts the links are missing; the site falls back to the same two pages.
    func testFallbackPages() throws {
        let conditions = try XCTUnwrap(Conditions(fields: ["tempF": 54, "aqi": 22]))
        XCTAssertEqual(conditions.weatherLink, Conditions.fallbackWeatherURL)
        XCTAssertEqual(conditions.aqiLink, Conditions.fallbackAQIURL)
        XCTAssertEqual(Conditions.fallbackWeatherURL.host, "forecast.weather.gov")
        XCTAssertEqual(Conditions.fallbackAQIURL.host, "www.airnow.gov")
    }

    func testOnlyWebLinks() throws {
        let conditions = try XCTUnwrap(Conditions(fields: ["tempF": 54, "weatherUrl": "javascript:alert(1)", "aqiUrl": 7]))
        XCTAssertEqual(conditions.weatherLink, Conditions.fallbackWeatherURL)
        XCTAssertEqual(conditions.aqiLink, Conditions.fallbackAQIURL)
    }

    /// The site's skyIcon: "mainly clear" (code 1) is clear, not partly cloudy.
    func testMainlyClearIsClear() {
        XCTAssertEqual(SkyIcon.symbol(forCode: 1, isDay: true), "wx-clear")
        XCTAssertEqual(SkyIcon.symbol(forCode: 1, isDay: false), "wx-clear-night")
    }

    func testNewIconsExist() {
        for name in ["cond-air", "cond-gas"] {
            XCTAssertNotNil(UIImage(named: name), name)
        }
    }
}
