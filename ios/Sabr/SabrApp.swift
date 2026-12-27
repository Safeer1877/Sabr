import SwiftUI
import UserNotifications

@main
@MainActor
struct SabrApp: App {
    private let home = Home()
    private let greeter: Greeter

    init() {
        greeter = Greeter(home.router)
        UNUserNotificationCenter.current().delegate = greeter
    }

    var body: some SwiftUI.Scene {
        WindowGroup { Door(home: home) }
    }
}

/// iPhone may start Sabr long before the user opens it, even while the phone is still locked. What Sabr
/// remembers is therefore only read once there is something to show.
@MainActor
private final class Home {
    let router = Router()
    lazy var everything = Everything(router: router)
}

private struct Door: View {
    let home: Home

    var body: some View { Speaking { RootView(home.everything) } }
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
    let tastes: TasteStore
    let reminders: ReminderStore
    let reader: ReaderStore
    let player: RecitationPlayer
    let feed: FeedStore
    let bed: BedPlayer
    let router: Router
    let stage = WindowStage()
    let position = PlacePosition()

    init(
        model: ProtectionModel, appearance: AppearanceStore, prayers: PrayerStore, journeys: JourneyStore,
        practices: PracticeStore, tastes: TasteStore, reminders: ReminderStore, reader: ReaderStore, bed: BedPlayer, router: Router
    ) {
        self.router = router
        self.model = model
        self.appearance = appearance
        self.prayers = prayers
        self.journeys = journeys
        self.practices = practices
        self.tastes = tastes
        self.reminders = reminders
        self.reader = reader
        self.bed = bed
        feed = FeedStore(reader.books, tastes, journeys)
        player = RecitationPlayer(reader.books) { [reader] in reader.look.reciter }
    }

    convenience init(router: Router) {
        self.init(
            model: ProtectionModel(), appearance: AppearanceStore(), prayers: PrayerStore(), journeys: JourneyStore(),
            practices: PracticeStore(), tastes: TasteStore(), reminders: ReminderStore(), reader: ReaderStore(), bed: BedPlayer(),
            router: router
        )
    }

    func planReminders() async { await reminders.plan(prayers, practices.today) }
}

extension View {
    @MainActor
    func with(_ all: Everything) -> some View {
        environmentObject(all.model).environmentObject(all.appearance).environmentObject(all.prayers)
            .environmentObject(all.journeys).environmentObject(all.practices).environmentObject(all.reminders)
            .environmentObject(all.reader).environmentObject(all.player).environmentObject(all.tastes)
            .environmentObject(all.feed).environmentObject(all.bed)
            .environmentObject(all.router).environmentObject(all.stage)
    }
}
