import CoreLocation

/// Asks the phone once, and only roughly, where it is. iPhone asks the user first.
@MainActor
final class WhereIAm: NSObject, CLLocationManagerDelegate {
    private let manager = CLLocationManager()
    private var waiting: CheckedContinuation<CLLocationCoordinate2D?, Never>?

    /// Nil when the user does not allow it, or the phone cannot tell.
    func find() async -> CLLocationCoordinate2D? {
        answer(nil)
        manager.delegate = self
        manager.desiredAccuracy = kCLLocationAccuracyKilometer
        return await withCheckedContinuation { waiting in
            self.waiting = waiting
            ask()
        }
    }

    private func ask() {
        guard waiting != nil else { return }
        switch manager.authorizationStatus {
        case .notDetermined: manager.requestWhenInUseAuthorization()
        case .authorizedWhenInUse, .authorizedAlways: manager.requestLocation()
        default: answer(nil)
        }
    }

    private func answer(_ place: CLLocationCoordinate2D?) {
        waiting?.resume(returning: place)
        waiting = nil
    }

    nonisolated func locationManagerDidChangeAuthorization(_ manager: CLLocationManager) { Task { @MainActor in self.ask() } }

    nonisolated func locationManager(_ manager: CLLocationManager, didUpdateLocations locations: [CLLocation]) {
        let place = locations.last?.coordinate
        Task { @MainActor in self.answer(place) }
    }

    nonisolated func locationManager(_ manager: CLLocationManager, didFailWithError error: Error) {
        Task { @MainActor in self.answer(nil) }
    }
}
