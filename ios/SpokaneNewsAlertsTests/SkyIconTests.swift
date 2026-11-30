import XCTest
@testable import SpokaneNewsAlerts

final class SkyIconTests: XCTestCase {
    private func at(_ iso: String) -> Date { SpokaneTime.parseISO(iso)! }

    func testNWSSkyTextBecomesASymbol() {
        let noon = at("2026-10-20T12:00:00-07:00")
        let cases: [(String?, String?)] = [
            ("Clear", "wx-clear"), ("Sunny", "wx-clear"), ("Fair", "wx-clear"),
            ("Partly Cloudy", "wx-partly"), ("Mostly clear", "wx-partly"),
            ("Mostly Cloudy", "wx-cloudy"), ("Cloudy", "wx-cloudy"), ("Overcast", "wx-cloudy"),
            ("Light Rain", "wx-rain"), ("Rain Showers", "wx-rain"), ("Heavy Rain", "wx-heavy-rain"),
            ("Light Drizzle", "wx-drizzle"), ("Light Snow", "wx-snow"), ("Freezing Rain", "wx-sleet"),
            ("Thunderstorms and Rain", "wx-storm"), ("Fog/Mist", "wx-fog"), ("Smoke", "wx-smoke"),
            ("Haze", "wx-haze"), ("Windy", "wx-wind"),
            ("Something new", nil), ("", nil), (nil, nil),
        ]
        for (sky, symbol) in cases {
            XCTAssertEqual(SkyIcon.symbol(for: sky, at: noon), symbol, sky ?? "nil")
        }
    }

    func testNightUsesTheMoon() {
        let night = at("2026-10-20T22:30:00-07:00")
        XCTAssertEqual(SkyIcon.symbol(for: "Clear", at: night), "wx-clear-night")
        XCTAssertEqual(SkyIcon.symbol(for: "Partly Cloudy", at: night), "wx-partly-night")
        XCTAssertEqual(SkyIcon.symbol(for: "Light Rain", at: night), "wx-rain")
        XCTAssertEqual(SkyIcon.symbol(for: "Cloudy", at: night), "wx-cloudy", "no sun or moon to show")
    }

    func testSpokaneSunriseAndSunset() throws {
        // Oct 20, 2026 in Spokane: sunrise about 7:15 AM, sunset about 5:55 PM (PDT). The icon only
        // needs day or night, so a quarter hour either way is fine.
        let (rise, set) = try XCTUnwrap(SpokaneSun.sunriseAndSunset(on: at("2026-10-20T12:00:00-07:00")))
        XCTAssertEqual(rise.timeIntervalSince1970, at("2026-10-20T07:15:00-07:00").timeIntervalSince1970, accuracy: 15 * 60)
        XCTAssertEqual(set.timeIntervalSince1970, at("2026-10-20T17:55:00-07:00").timeIntervalSince1970, accuracy: 15 * 60)
        XCTAssertFalse(SpokaneSun.isDaylight(at: at("2026-10-20T06:30:00-07:00")))
        XCTAssertTrue(SpokaneSun.isDaylight(at: at("2026-10-20T08:00:00-07:00")))
        XCTAssertFalse(SpokaneSun.isDaylight(at: at("2026-10-20T19:00:00-07:00")), "after sunset, past midnight UTC")
        // Midsummer: sunrise about 4:55 AM, sunset about 8:55 PM.
        let (juneRise, juneSet) = try XCTUnwrap(SpokaneSun.sunriseAndSunset(on: at("2026-06-21T12:00:00-07:00")))
        XCTAssertEqual(juneRise.timeIntervalSince1970, at("2026-06-21T04:55:00-07:00").timeIntervalSince1970, accuracy: 15 * 60)
        XCTAssertEqual(juneSet.timeIntervalSince1970, at("2026-06-21T20:55:00-07:00").timeIntervalSince1970, accuracy: 15 * 60)
    }
}

final class SkyCodeTests: XCTestCase {
    func testWeatherCodesBecomeSymbols() {
        XCTAssertEqual(SkyIcon.symbol(forCode: 0, isDay: true), "wx-clear")
        XCTAssertEqual(SkyIcon.symbol(forCode: 0, isDay: false), "wx-clear-night")
        XCTAssertEqual(SkyIcon.symbol(forCode: 2, isDay: true), "wx-partly")
        XCTAssertEqual(SkyIcon.symbol(forCode: 3, isDay: true), "wx-cloudy")
        XCTAssertEqual(SkyIcon.symbol(forCode: 45, isDay: true), "wx-fog")
        XCTAssertEqual(SkyIcon.symbol(forCode: 61, isDay: false), "wx-rain")
        XCTAssertEqual(SkyIcon.symbol(forCode: 65, isDay: true), "wx-heavy-rain")
        XCTAssertEqual(SkyIcon.symbol(forCode: 66, isDay: true), "wx-sleet")
        XCTAssertEqual(SkyIcon.symbol(forCode: 73, isDay: true), "wx-snow")
        XCTAssertEqual(SkyIcon.symbol(forCode: 95, isDay: true), "wx-storm")
        XCTAssertNil(SkyIcon.symbol(forCode: 42, isDay: true))
    }

    func testTheCodeWinsAndTheTextIsTheFallback() {
        let fromCode = Conditions(fields: ["tempF": 57, "sky": "", "skyCode": 0, "isDay": true])
        XCTAssertEqual(fromCode?.skySymbol(), "wx-clear", "the observation text is often empty")
        let fromText = Conditions(fields: ["tempF": 57, "sky": "Light Snow"])
        XCTAssertEqual(fromText?.skySymbol(), "wx-snow", "older documents without a code still get an icon")
        XCTAssertNil(Conditions(fields: ["tempF": 57])?.skySymbol(), "nothing to go on: no icon")
    }
}
