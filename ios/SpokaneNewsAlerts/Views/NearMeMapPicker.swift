import MapKit
import SwiftUI

/// "Only alerts near me" without sharing location: the reader taps the map to drop a pin (such as
/// home), and sees the range around it.
struct NearMeMapPicker: View {
    let start: NearMeSettings.Point?
    let miles: Int
    let onPick: (NearMeSettings.Point) -> Void

    @Environment(\.dismiss) private var dismiss
    @State private var pin: CLLocationCoordinate2D?
    @State private var position: MapCameraPosition

    /// Downtown Spokane.
    private static let spokane = CLLocationCoordinate2D(latitude: 47.6588, longitude: -117.4260)

    init(start: NearMeSettings.Point?, miles: Int, onPick: @escaping (NearMeSettings.Point) -> Void) {
        self.start = start
        self.miles = miles
        self.onPick = onPick
        let center = start.map { CLLocationCoordinate2D(latitude: $0.lat, longitude: $0.lng) }
        _pin = State(initialValue: center)
        _position = State(initialValue: .region(MKCoordinateRegion(
            center: center ?? Self.spokane,
            latitudinalMeters: max(Double(miles) * 1609.34 * 2.6, 8000),
            longitudinalMeters: max(Double(miles) * 1609.34 * 2.6, 8000))))
    }

    var body: some View {
        VStack(spacing: 0) {
            HStack {
                Text("PICK A SPOT").monoLabel()
                Spacer()
                Button {
                    dismiss()
                } label: {
                    Image(systemName: "xmark")
                        .font(.system(size: 16, weight: .medium))
                        .foregroundStyle(Palette.secondary)
                        .frame(width: 44, height: 44)
                }
                .accessibilityLabel("Close")
            }
            .padding(.horizontal, 20)
            .padding(.top, 8)

            MapReader { proxy in
                Map(position: $position) {
                    if let pin {
                        MapCircle(center: pin, radius: Double(miles) * 1609.34)
                            .foregroundStyle(Palette.ink.opacity(0.08))
                            .stroke(Palette.ink.opacity(0.5), lineWidth: 1)
                        Marker("Your spot", coordinate: pin)
                            .tint(AlertCategory.fire.color)
                    }
                }
                .mapStyle(.standard(emphasis: .muted, pointsOfInterest: .excludingAll))
                .onTapGesture { point in
                    if let tapped = proxy.convert(point, from: .local) { pin = tapped }
                }
            }

            VStack(alignment: .leading, spacing: 12) {
                Text(pin == nil ? "Tap the map where you want alerts measured from, such as your home."
                                : "Alerts within \(miles == 1 ? "1 mile" : "\(miles) miles") of this spot. Tap elsewhere to move it.")
                    .appFont(.publicSans(400), size: 15, relativeTo: .body, lineHeight: 1.4)
                    .foregroundStyle(Palette.body)
                    .frame(maxWidth: .infinity, alignment: .leading)
                Button("Use this spot") {
                    if let pin { onPick(.init(lat: pin.latitude, lng: pin.longitude)) }
                    dismiss()
                }
                .buttonStyle(ActionButtonStyle(kind: .filled))
                .disabled(pin == nil)
            }
            .padding(20)
        }
        .background(Palette.paper.ignoresSafeArea())
    }
}
