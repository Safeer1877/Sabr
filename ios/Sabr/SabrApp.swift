import SwiftUI
import UserNotifications

@main
@MainActor
struct SabrApp: App {
    private let everything = Everything()
    private let greeter: Greeter

    init() {
        greeter = Greeter(everything.router)
        UNUserNotificationCenter.current().delegate = greeter
    }

    var body: some SwiftUI.Scene {
        WindowGroup { RootView(everything) }
    }
}

/// Lets a reminder show while Sabr itself is open, and leads to what it was about.
private final class Greeter: NSObject, UNUserNotificationCenterDelegate {
    private let router: Router

    init(_ router: Router) { self.router = router }

    func userNotificationCenter(
        _ centre: UNUserNotificationCenter, willPresent notification: UNNotification
    ) async -> UNNotificationPresentationOptions { [.banner, .sound] }

    func userNotificationCenter(_ centre: UNUserNotificationCenter, didReceive response: UNNotificationResponse) async {
        guard let reminder = Reminder.daily(ofID: response.notification.request.identifier) else { return }
        await router.answer(reminder)
    }
}

/// All that Sabr remembers and does. Made once, and handed to every screen.
@MainActor
final class Everything {
    let model: ProtectionModel
    let appearance: AppearanceStore
    let prayers: PrayerStore
    let journeys: JourneyStore
    let practices: PracticeStore
    let reminders: ReminderStore
    let reader: ReaderStore
    let player: RecitationPlayer
    let router = Router()
    let stage = WindowStage()
    let position = PlacePosition()

    init(
        model: ProtectionModel, appearance: AppearanceStore, prayers: PrayerStore, journeys: JourneyStore,
        practices: PracticeStore, reminders: ReminderStore, reader: ReaderStore
    ) {
        self.model = model
        self.appearance = appearance
        self.prayers = prayers
        self.journeys = journeys
        self.practices = practices
        self.reminders = reminders
        self.reader = reader
        player = RecitationPlayer(reader.books) { [reader] in reader.look.reciter }
    }

    convenience init() {
        self.init(
            model: ProtectionModel(), appearance: AppearanceStore(), prayers: PrayerStore(), journeys: JourneyStore(),
            practices: PracticeStore(), reminders: ReminderStore(), reader: ReaderStore()
        )
    }

    func planReminders() async { await reminders.plan(prayers, practices.today) }
}

extension View {
    @MainActor
    func with(_ all: Everything) -> some View {
        environmentObject(all.model).environmentObject(all.appearance).environmentObject(all.prayers)
            .environmentObject(all.journeys).environmentObject(all.practices).environmentObject(all.reminders)
            .environmentObject(all.reader).environmentObject(all.player)
            .environmentObject(all.router).environmentObject(all.stage)
    }
}
