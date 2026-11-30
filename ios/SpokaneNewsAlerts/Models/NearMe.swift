import Foundation

/// "Only alerts near me": the server's map squares, about 0.7 x 0.7 miles (newsalerts/nearby.py on
/// the PC). The reader's location never leaves the phone; the app follows the one topic for the
/// square it is in and the chosen range, and the server sends each alert to every square in range.
/// These numbers must match the server's.
enum NearMeGrid {
    static let cellLat = 0.01
    static let cellLng = 0.015

    /// The topic for the square holding a point, for a range: downtown Spokane (47.6588, -117.4260)
    /// at 1 mile is "near1_4765_-7829". `floor`, not truncation: longitudes here are negative.
    static func topic(lat: Double, lng: Double, miles: Int) -> String {
        "near\(miles)_\(Int(floor(lat / cellLat)))_\(Int(floor(lng / cellLng)))"
    }
}

/// The reader's "near me" choices, kept on this phone only.
struct NearMeSettings: Codable, Equatable {
    enum Source: String, Codable, CaseIterable {
        /// The phone's location, read each time the app opens (When In Use permission only).
        case current
        /// A spot the reader drops on a map, such as home. Needs no permission.
        case pinned
    }

    struct Point: Codable, Equatable {
        var lat: Double
        var lng: Double
    }

    /// The slider's whole miles (the server's push.near_ranges).
    static let ranges = 1...5

    var isOn = false
    var miles = 2
    var source = Source.current
    var pinned: Point?
    /// The last location read for `.current`.
    var lastLocation: Point?

    /// Where alerts are measured from, or nil until there is a location or a pin.
    var point: Point? {
        source == .pinned ? pinned : lastLocation
    }

    /// On, with somewhere to measure from. Until then the phone gets every breaking alert as before.
    var isActive: Bool { isOn && point != nil }

    /// The one square topic to follow, or nil when not active.
    var squareTopic: String? {
        guard isActive, let point else { return nil }
        return NearMeGrid.topic(lat: point.lat, lng: point.lng, miles: miles)
    }

    /// Earlier builds offered 5 or 10 miles (and before that 2 to 25); anything past the slider's
    /// ends becomes the nearest end.
    var withSupportedRange: NearMeSettings {
        var copy = self
        copy.miles = min(max(miles, Self.ranges.lowerBound), Self.ranges.upperBound)
        return copy
    }

    /// "Within 2 miles"
    static func label(miles: Int) -> String {
        miles == 1 ? "Within 1 mile" : "Within \(miles) miles"
    }
}
