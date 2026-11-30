import CoreLocation
import Observation

/// One-off readings of the phone's location for "Only alerts near me": When In Use permission only,
/// read when the app opens, never in the background. The location stays on the phone; only the
/// map square it falls in is used (as push topics).
@MainActor @Observable
final class LocationReader: NSObject {
    private(set) var authorization: CLAuthorizationStatus

    @ObservationIgnored private let manager = CLLocationManager()
    @ObservationIgnored private var waiting: [CheckedContinuation<CLLocation?, Never>] = []
    @ObservationIgnored private var askingPermission: CheckedContinuation<Void, Never>?

    override init() {
        authorization = manager.authorizationStatus
        super.init()
        manager.delegate = self
        // The squares are ~0.7 miles across, so a fix to about a block is plenty and still quick.
        manager.desiredAccuracy = kCLLocationAccuracyHundredMeters
    }

    var isDenied: Bool { authorization == .denied || authorization == .restricted }

    /// The phone's location, asking for permission the first time; nil when it isn't allowed or
    /// can't be found.
    func read() async -> CLLocation? {
        if authorization == .notDetermined {
            await withCheckedContinuation { continuation in
                askingPermission = continuation
                manager.requestWhenInUseAuthorization()
            }
        }
        guard authorization == .authorizedWhenInUse || authorization == .authorizedAlways else { return nil }
        return await withCheckedContinuation { continuation in
            waiting.append(continuation)
            if waiting.count == 1 { manager.requestLocation() }
        }
    }

    private func finish(_ location: CLLocation?) {
        let continuations = waiting
        waiting = []
        continuations.forEach { $0.resume(returning: location) }
    }
}

extension LocationReader: CLLocationManagerDelegate {
    nonisolated func locationManagerDidChangeAuthorization(_ manager: CLLocationManager) {
        let status = manager.authorizationStatus
        Task { @MainActor in
            self.authorization = status
            if status != .notDetermined {
                self.askingPermission?.resume()
                self.askingPermission = nil
            }
        }
    }

    nonisolated func locationManager(_ manager: CLLocationManager, didUpdateLocations locations: [CLLocation]) {
        let location = locations.last
        Task { @MainActor in self.finish(location) }
    }

    nonisolated func locationManager(_ manager: CLLocationManager, didFailWithError error: Error) {
        Task { @MainActor in self.finish(nil) }
    }
}
