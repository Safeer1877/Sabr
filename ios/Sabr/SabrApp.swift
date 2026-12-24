import SwiftUI
import UserNotifications

@main
@MainActor
struct SabrApp: App {
    private let everything = Everything()
    private let greeter = Greeter()

    init() { UNUserNotificationCenter.current().delegate = greeter }

    var body: some SwiftUI.Scene {
        WindowGroup { RootView(everything) }
    }
}

/// Lets a prayer reminder show while Sabr itself is open.
private final class Greeter: NSObject, UNUserNotificationCenterDelegate {
    func userNotificationCenter(
        _ centre: UNUserNotificationCenter, willPresent notification: UNNotification
    ) async -> UNNotificationPresentationOptions { [.banner, .sound] }
}

/// All that Sabr remembers and does. Made once, and handed to every screen.
@MainActor
final class Everything {
    let model: ProtectionModel
    let appearance: AppearanceStore
    let prayers: PrayerStore
    let journeys: JourneyStore
    let router = Router()
    let stage = WindowStage()
    let position = PlacePosition()

    init(model: ProtectionModel, appearance: AppearanceStore, prayers: PrayerStore, journeys: JourneyStore) {
        self.model = model
        self.appearance = appearance
        self.prayers = prayers
        self.journeys = journeys
    }

    convenience init() {
        self.init(model: ProtectionModel(), appearance: AppearanceStore(), prayers: PrayerStore(), journeys: JourneyStore())
    }
}

extension View {
    @MainActor
    func with(_ all: Everything) -> some View {
        environmentObject(all.model).environmentObject(all.appearance).environmentObject(all.prayers)
            .environmentObject(all.journeys).environmentObject(all.router).environmentObject(all.stage)
    }
}
