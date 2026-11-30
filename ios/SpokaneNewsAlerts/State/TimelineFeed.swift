import Foundation

/// What the Now timeline shows. Alerts that arrive while the reader is scrolled down are held
/// back and counted for the "N new alerts" pill instead of shifting the content they're reading.
struct TimelineFeed: Equatable {
    private(set) var visible: [NewsAlert] = []
    private var held: [NewsAlert]?

    var pendingCount: Int {
        guard let held else { return 0 }
        return held.count - visible.count
    }

    mutating func receive(_ latest: [NewsAlert], holdNewArrivals: Bool) {
        let known = Set(visible.map(\.id))
        let stillVisible = latest.filter { known.contains($0.id) }
        if holdNewArrivals, !stillVisible.isEmpty, stillVisible.count < latest.count {
            // Edits and removals to rows already on screen still apply right away.
            visible = stillVisible
            held = latest
        } else {
            visible = latest
            held = nil
        }
    }

    mutating func showPending() {
        guard let held else { return }
        visible = held
        self.held = nil
    }
}

extension TimelineFeed {
    /// "7 ALERTS SINCE 7 AM", counted from the hour of the day's first alert; "0 ALERTS TODAY".
    static func countLabel(for alerts: [NewsAlert]) -> String {
        guard let earliest = alerts.map(\.time).min() else { return "\(plural(0)) TODAY" }
        return "\(plural(alerts.count)) SINCE \(SpokaneTime.hour(earliest))"
    }

    /// "1 ALERT", "3 ALERTS"
    static func plural(_ count: Int) -> String {
        "\(count) \(count == 1 ? "ALERT" : "ALERTS")"
    }
}
