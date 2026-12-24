import Foundation
import UserNotifications

/// What the user wants to be reminded of, and the notices that iPhone holds ready for it.
@MainActor
final class ReminderStore: ObservableObject {
    @Published private(set) var settings: ReminderSettings
    /// The user wants reminders, but iPhone does not let Sabr show them.
    @Published private(set) var isBlocked = false
    private let defaults: UserDefaults
    private let centre: UNUserNotificationCenter?

    init(defaults: UserDefaults = .standard, centre: UNUserNotificationCenter? = .current()) {
        self.defaults = defaults
        self.centre = centre
        settings = defaults.data(forKey: "reminders").flatMap { try? JSONDecoder().decode(ReminderSettings.self, from: $0) }
            ?? ReminderSettings()
    }

    func change(_ edit: (inout ReminderSettings) -> Void) {
        edit(&settings)
        defaults.set(try? JSONEncoder().encode(settings), forKey: "reminders")
    }

    /// Plans everything anew. iPhone keeps only a few notices at a time, so this happens whenever Sabr is
    /// opened, left or changed. The permission is asked for only once there is something to show.
    func plan(_ prayers: PrayerStore, _ today: PracticeDay) async {
        guard let centre else { return }
        let plan = ReminderPlan.make(settings, prayer: prayers.settings, today: today, now: Date())
        guard prayers.isReminding || !settings.daily.isEmpty else {
            centre.removeAllPendingNotificationRequests()
            isBlocked = false
            return
        }
        let isAllowed = (try? await centre.requestAuthorization(options: [.alert, .sound])) == true
        isBlocked = !isAllowed
        centre.removeAllPendingNotificationRequests()
        guard isAllowed else { return }
        for reminder in plan {
            let wait = max(1, reminder.at.timeIntervalSinceNow)
            let trigger = UNTimeIntervalNotificationTrigger(timeInterval: wait, repeats: false)
            try? await centre.add(UNNotificationRequest(identifier: reminder.id, content: content(reminder), trigger: trigger))
        }
    }

    private func content(_ reminder: Reminder) -> UNNotificationContent {
        let content = UNMutableNotificationContent()
        switch reminder.kind {
        case .prayer(let name):
            content.title = Say.text("notification_prayer_title", [Say.text(name.textKey)])
            content.body = Say.text("notification_prayer_text", [Clock.text(reminder.at)])
            content.sound = Self.sound(Reminder.sound(name, settings.sound))
        case .beforePrayer(let name, let minutes):
            content.title = Say.text("notification_before_title", [Say.text(name.textKey), minutes])
            content.body = Clock.text(reminder.at.addingTimeInterval(Double(minutes) * 60))
        case .daily(let kind):
            content.title = Say.text(kind.titleKey)
            content.body = Say.text(kind == .moment ? "notification_moment_text" : "notification_adhkar_text")
            content.sound = Self.sound(.chime)
        }
        return content
    }

    private static func sound(_ sound: ReminderSound) -> UNNotificationSound? {
        sound == .silent ? nil : UNNotificationSound(named: UNNotificationSoundName("\(sound.rawValue).caf"))
    }
}
