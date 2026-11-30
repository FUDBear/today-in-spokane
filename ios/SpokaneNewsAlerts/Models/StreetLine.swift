import CoreLocation
import Foundation

/// A whole-street scanner report (no exact spot given): the PC sends the street's shape as Google
/// encoded polylines, one per piece of the street (street_lines.py; `line` in `meta/reports`).
/// Ported from the site's streetLine.js.
enum StreetLine {
    /// Google's encoded polyline format, precision 5.
    static func decode(_ text: String) -> [CLLocationCoordinate2D] {
        let bytes = Array(text.utf8)
        var points: [CLLocationCoordinate2D] = []
        var index = 0
        var lat = 0
        var lng = 0
        while index < bytes.count {
            var deltas = [0, 0]
            for axis in 0..<2 {
                var shift = 0
                var value = 0
                var byte = 0
                repeat {
                    guard index < bytes.count else { return points }   // cut short: keep what decoded
                    byte = Int(bytes[index]) - 63
                    index += 1
                    value |= (byte & 0x1f) << shift
                    shift += 5
                } while byte >= 0x20
                deltas[axis] = value & 1 != 0 ? ~(value >> 1) : value >> 1
            }
            lat += deltas[0]
            lng += deltas[1]
            points.append(CLLocationCoordinate2D(latitude: Double(lat) / 1e5, longitude: Double(lng) / 1e5))
        }
        return points
    }

    /// The street's pieces grouped into separate places (street_lines.places() on the PC): pieces
    /// within 5 km are one street (gaps in the map data included); same-named streets across the county are separate places.
    static func places(_ paths: [String]) -> [[[CLLocationCoordinate2D]]] {
        var places: [[[CLLocationCoordinate2D]]] = []
        for piece in paths.map(decode) where !piece.isEmpty {
            let near = places.indices.filter { index in
                places[index].contains { other in piece.contains { p in other.contains { q in kmApart(p, q) <= 5 } } }
            }
            let merged = [piece] + near.flatMap { places[$0] }
            for index in near.reversed() { places.remove(at: index) }
            places.append(merged)
        }
        return places
    }

    /// The caption under the map (streetNote in App.jsx).
    static func note(placeCount: Int) -> String {
        guard placeCount > 1 else { return "The exact spot wasn't given, so the whole street is highlighted." }
        let words = [2: "two", 3: "three"]
        return "The exact spot wasn't given, and this street name is in \(words[placeCount] ?? "\(placeCount)") places, so each is circled."
    }

    /// km per degree near Spokane, as the site measures.
    private static func kmApart(_ a: CLLocationCoordinate2D, _ b: CLLocationCoordinate2D) -> Double {
        hypot((b.longitude - a.longitude) * 75.0, (b.latitude - a.latitude) * 110.54)
    }
}
