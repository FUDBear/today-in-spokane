import XCTest
@testable import SpokaneNewsAlerts

final class StreetLineTests: XCTestCase {
    /// Google's documented example for the encoded polyline format.
    func testDecodesGooglesExample() {
        let points = StreetLine.decode("_p~iF~ps|U_ulLnnqC_mqNvxq`@")
        XCTAssertEqual(points.count, 3)
        XCTAssertEqual(points[0].latitude, 38.5, accuracy: 1e-9)
        XCTAssertEqual(points[0].longitude, -120.2, accuracy: 1e-9)
        XCTAssertEqual(points[1].latitude, 40.7, accuracy: 1e-9)
        XCTAssertEqual(points[1].longitude, -120.95, accuracy: 1e-9)
        XCTAssertEqual(points[2].latitude, 43.252, accuracy: 1e-9)
        XCTAssertEqual(points[2].longitude, -126.453, accuracy: 1e-9)
    }

    func testCutShortTextKeepsWhatDecoded() {
        XCTAssertEqual(StreetLine.decode("_p~iF~ps|U_ul").count, 1)
        XCTAssertTrue(StreetLine.decode("").isEmpty)
    }

    /// Two pieces of one street close together are one place; a same-named street across the
    /// county is a second place.
    func testPiecesGroupIntoPlaces() {
        let downtownA = encode([(47.6588, -117.4260), (47.6588, -117.4200)])
        let downtownB = encode([(47.6590, -117.4150), (47.6590, -117.4100)])   // ~0.4 km east of A
        let cheney = encode([(47.4874, -117.5758), (47.4880, -117.5700)])
        XCTAssertEqual(StreetLine.places([downtownA, downtownB]).count, 1)
        XCTAssertEqual(StreetLine.places([downtownA, cheney, downtownB]).count, 2)
    }

    /// A gap in the map data (here ~3 km) still counts as one street; 5 km is the limit.
    func testGapUnderFiveKilometersIsOnePlace() {
        let west = encode([(47.6588, -117.4260), (47.6588, -117.4200)])
        let east = encode([(47.6588, -117.3800), (47.6588, -117.3700)])     // ~3 km past the end of west
        XCTAssertEqual(StreetLine.places([west, east]).count, 1)
    }

    func testCaption() {
        XCTAssertEqual(StreetLine.note(placeCount: 1), "The exact spot wasn't given, so the whole street is highlighted.")
        XCTAssertEqual(StreetLine.note(placeCount: 2),
                       "The exact spot wasn't given, and this street name is in two places, so each is circled.")
    }

    /// Encodes points the way the PC does (test helper).
    private func encode(_ points: [(Double, Double)]) -> String {
        var out = ""
        var last = (0, 0)
        for (lat, lng) in points {
            let current = (Int((lat * 1e5).rounded()), Int((lng * 1e5).rounded()))
            for delta in [current.0 - last.0, current.1 - last.1] {
                var value = delta < 0 ? ~(delta << 1) : delta << 1
                while value >= 0x20 {
                    out.append(Character(UnicodeScalar(UInt8((0x20 | (value & 0x1f)) + 63))))
                    value >>= 5
                }
                out.append(Character(UnicodeScalar(UInt8(value + 63))))
            }
            last = current
        }
        return out
    }
}
