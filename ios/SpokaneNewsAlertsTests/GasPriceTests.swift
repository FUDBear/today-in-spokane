import XCTest
@testable import SpokaneNewsAlerts

/// Section 9h: gas prices next to AQI, from meta/conditions.
final class GasPriceTests: XCTestCase {
    func testPricesAndTheirPage() throws {
        let conditions = try XCTUnwrap(Conditions(fields: [
            "tempF": 43, "aqi": 64, "gasRegular": 4.85, "gasDiesel": 7.18, "gasUrl": "https://example.com/wa",
        ]))
        let gas = try XCTUnwrap(conditions.gas)
        XCTAssertEqual(gas.regular, "$4.85")
        XCTAssertEqual(gas.diesel, "$7.18")
        XCTAssertEqual(gas.url.absoluteString, "https://example.com/wa")
    }

    /// Two decimals always: 4.8 is "$4.80".
    func testTwoDecimals() {
        XCTAssertEqual(Conditions.dollars(4.8), "$4.80")
        XCTAssertEqual(Conditions.dollars(5), "$5.00")
    }

    /// The PC drops the fields when its prices are older than two days: show nothing.
    func testNothingWithoutPrices() {
        XCTAssertNil(Conditions(fields: ["tempF": 43])?.gas)
    }

    /// The link is the credit, so no link means no price; diesel is optional.
    func testNeedsTheSourcePage() throws {
        XCTAssertNil(Conditions(fields: ["tempF": 43, "gasRegular": 4.85])?.gas)
        XCTAssertNil(Conditions(fields: ["tempF": 43, "gasRegular": 4.85, "gasUrl": "javascript:alert(1)"])?.gas)
        let regularOnly = try XCTUnwrap(Conditions(fields: ["tempF": 43, "gasRegular": 4.85, "gasUrl": "https://example.com"])?.gas)
        XCTAssertNil(regularOnly.diesel)
    }
}
