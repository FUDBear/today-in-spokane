import MapKit
import SwiftUI

/// The alerts at one spot on the map. WSDOT often files a closure and its roadwork at the same
/// milepost, so they share a pin rather than hiding one under the other.
struct RoadPin: Identifiable, Equatable {
    let location: RoadAlert.Location
    var alerts: [RoadAlert]

    var id: String { "\(location.latitude),\(location.longitude)" }

    var coordinate: CLLocationCoordinate2D {
        CLLocationCoordinate2D(latitude: location.latitude, longitude: location.longitude)
    }

    /// The most serious alert here sets the pin's color.
    var impact: RoadAlert.Impact {
        alerts.map(\.impact).min { $0.rank < $1.rank } ?? .unknown
    }

    /// "SR 27", or "SR 27 · 2" when two alerts share the spot.
    var label: String {
        let road = alerts.lazy.compactMap(\.roads.first).first ?? ""
        return alerts.count > 1 ? [road, "\(alerts.count)"].filter { !$0.isEmpty }.joined(separator: " · ") : road
    }

    /// True when a pin was placed from the streets a city or County notice names, using
    /// OpenStreetMap's street data (roadpins.py on the PC), which has to be credited.
    var isFromStreetMap: Bool {
        alerts.contains { $0.source != .wsdot }
    }

    /// Apple Maps at this spot.
    var mapsURL: URL? {
        var components = URLComponents(string: "https://maps.apple.com/")
        components?.queryItems = [
            URLQueryItem(name: "ll", value: "\(location.latitude),\(location.longitude)"),
            URLQueryItem(name: "q", value: label.isEmpty ? "Road alert" : label),
            URLQueryItem(name: "z", value: "15"),
        ]
        return components?.url
    }

    /// Pins for the alerts that have a location, in the alerts' order within each pin. The most
    /// serious pins come last so they're drawn on top.
    static func pins(for alerts: [RoadAlert]) -> [RoadPin] {
        var pins: [RoadPin] = []
        for alert in alerts {
            guard let location = alert.location else { continue }
            if let index = pins.firstIndex(where: { $0.location == location }) {
                pins[index].alerts.append(alert)
            } else {
                pins.append(RoadPin(location: location, alerts: [alert]))
            }
        }
        let ranked = pins.enumerated().sorted { a, b -> Bool in
            let aRank = a.element.impact.rank, bRank = b.element.impact.rank
            return aRank != bRank ? aRank > bRank : a.offset < b.offset
        }
        return ranked.map(\.element)
    }
}

/// The map at the top of the Roads tab. It stays still so the page scrolls past it; the expand
/// button opens a full-screen map that pans and zooms.
struct RoadsMapCard: View {
    let pins: [RoadPin]
    /// How many of the listed alerts have no location.
    let unmapped: Int

    @State private var selection: RoadPin.ID?
    @State private var isExpanded = false

    var body: some View {
        VStack(alignment: .leading, spacing: 0) {
            RoadsMap(pins: pins, selection: $selection, isInteractive: false)
                .frame(height: 230)
                .overlay(alignment: .topTrailing) {
                    Button {
                        isExpanded = true
                    } label: {
                        Image(systemName: "arrow.up.left.and.arrow.down.right")
                            .font(.system(size: 14, weight: .semibold))
                            .foregroundStyle(Palette.ink)
                            .frame(width: 36, height: 36)
                            .background(Palette.paper.opacity(0.92), in: .circle)
                            .frame(width: 44, height: 44)
                    }
                    .padding(6)
                    .accessibilityLabel("Open the full-screen map")
                }
            if let pin = pins.first(where: { $0.id == selection }) {
                RoadPinDetail(pin: pin)
                    .padding(16)
            } else {
                Text(caption)
                    .monoLabel()
                    .padding(.horizontal, 16)
                    .padding(.vertical, 12)
            }
            if pins.contains(where: \.isFromStreetMap) {
                StreetMapCredit()
                    .padding(.horizontal, 16)
                    .padding(.bottom, 12)
            }
        }
        .background(Palette.card)
        .clipShape(.rect(cornerRadius: 12))
        .fullScreenCover(isPresented: $isExpanded) {
            RoadsMapScreen(pins: pins, selection: $selection)
        }
        .onChange(of: pins.map(\.id)) { _, ids in
            if let selection, !ids.contains(selection) { self.selection = nil }
        }
    }

    private var caption: String {
        unmapped == 0 ? "TAP A PIN FOR DETAILS" : "TAP A PIN FOR DETAILS · \(unmapped) NOT ON THE MAP"
    }
}

/// The full-screen map: pans and zooms, with the selected pin's alerts along the bottom.
private struct RoadsMapScreen: View {
    let pins: [RoadPin]
    @Binding var selection: RoadPin.ID?

    @Environment(\.dismiss) private var dismiss

    var body: some View {
        RoadsMap(pins: pins, selection: $selection, isInteractive: true)
            .ignoresSafeArea()
            .overlay(alignment: .topLeading) {
                Button {
                    dismiss()
                } label: {
                    Image(systemName: "xmark")
                        .font(.system(size: 16, weight: .semibold))
                        .foregroundStyle(Palette.ink)
                        .frame(width: 40, height: 40)
                        .background(Palette.paper.opacity(0.92), in: .circle)
                        .frame(width: 44, height: 44)
                }
                .padding(.horizontal, 12)
                .accessibilityLabel("Close the map")
            }
            .overlay(alignment: .topTrailing) {
                if pins.contains(where: \.isFromStreetMap) {
                    StreetMapCredit()
                        .padding(.horizontal, 10)
                        .padding(.vertical, 6)
                        .background(Palette.paper.opacity(0.92), in: .capsule)
                        .padding(.horizontal, 12)
                        .padding(.top, 8)
                }
            }
            .safeAreaInset(edge: .bottom, spacing: 0) {
                if let pin = pins.first(where: { $0.id == selection }) {
                    RoadPinDetail(pin: pin)
                        .padding(18)
                        .frame(maxWidth: .infinity, alignment: .leading)
                        .background(Palette.paper, in: .rect(cornerRadius: 16))
                        .padding(.horizontal, 12)
                        .padding(.bottom, 8)
                        .shadow(color: .black.opacity(0.12), radius: 12, y: 4)
                }
            }
    }
}

private struct RoadsMap: View {
    let pins: [RoadPin]
    @Binding var selection: RoadPin.ID?
    let isInteractive: Bool

    @State private var position = MapCameraPosition.automatic

    var body: some View {
        Map(position: $position, interactionModes: isInteractive ? .all : [], selection: $selection) {
            ForEach(pins) { pin in
                Marker(pin.label, systemImage: "exclamationmark.triangle.fill", coordinate: pin.coordinate)
                    .tint(pin.impact.color)
                    .tag(pin.id)
            }
        }
        .mapStyle(.standard(emphasis: .muted, pointsOfInterest: .excludingAll))
        // Room around the framed pins for a selected (larger) pin and the buttons over the map.
        .safeAreaPadding(isInteractive ? EdgeInsets(top: 72, leading: 44, bottom: 44, trailing: 44)
                                       : EdgeInsets(top: 56, leading: 28, bottom: 16, trailing: 28))
        .mapControls {
            if isInteractive {
                MapCompass()
                MapScaleView()
            }
        }
        .sensoryFeedback(.selection, trigger: selection) { _, picked in picked != nil }   // a pin was tapped
        .onChange(of: pins.map(\.id)) {
            // Filtering or searching changes the pins: frame the ones left.
            position = .automatic
        }
    }
}

/// The alerts at the selected pin, with a way out to Apple Maps and to each notice.
private struct RoadPinDetail: View {
    let pin: RoadPin

    @Environment(\.openURL) private var openURL

    var body: some View {
        VStack(alignment: .leading, spacing: 14) {
            ScrollView {
                VStack(alignment: .leading, spacing: 14) {
                    ForEach(pin.alerts) { alert in
                        VStack(alignment: .leading, spacing: 5) {
                            if !alert.metaLine.isEmpty {
                                Text(alert.metaLine)
                                    .monoLabel(color: alert.impact.color)
                            }
                            Text(alert.title ?? alert.text)
                                .appFont(.publicSans(500), size: 15, relativeTo: .subheadline, lineHeight: 1.4)
                                .foregroundStyle(Palette.ink)
                            Text(alert.sourceLine)
                                .monoLabel()
                        }
                        .frame(maxWidth: .infinity, alignment: .leading)
                        .accessibilityElement(children: .combine)
                    }
                }
            }
            .scrollBounceBehavior(.basedOnSize)
            .frame(maxHeight: 200)
            .fixedSize(horizontal: false, vertical: true)

            HStack(spacing: 10) {
                if let url = pin.mapsURL {
                    Button("Open in Maps") {
                        ReaderAnalytics.openedLink(kind: "map", url: url)
                        openURL(url)
                    }
                        .buttonStyle(ActionButtonStyle(kind: .outlined))
                }
                if let url = pin.alerts.lazy.compactMap(\.url).first {
                    Button("Notice") {
                        ReaderAnalytics.openedLink(kind: "road_notice", url: url)
                        openURL(url)
                    }
                        .buttonStyle(ActionButtonStyle(kind: .quiet))
                }
            }
        }
    }
}

/// The credit OpenStreetMap's license asks for, shown wherever pins placed from its street data are.
private struct StreetMapCredit: View {
    var body: some View {
        Text("CITY PINS FROM © OPENSTREETMAP CONTRIBUTORS")
            .monoLabel(color: Palette.tertiary)
            .lineLimit(1)
            .minimumScaleFactor(0.8)
            .accessibilityLabel("City notice locations from OpenStreetMap contributors")
    }
}
