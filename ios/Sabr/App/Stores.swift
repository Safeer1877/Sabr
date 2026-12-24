import CryptoKit
import Foundation
import UserNotifications

/// How the user wants Sabr to look. Never part of the signed protection settings.
struct Look: Codable, Equatable {
    var light: Light = .fajr
    /// The light changes through the day, with the prayers.
    var followsSky = false
    /// What the number is made of. Nil: whatever suits the light.
    var material: Material?
}

/// Remembers the look, and the day the user last saw, from where the number rolls to today.
@MainActor
final class AppearanceStore: ObservableObject {
    @Published var look: Look { didSet { defaults.set(try? JSONEncoder().encode(look), forKey: "look") } }
    private let defaults: UserDefaults

    init(defaults: UserDefaults = .standard) {
        self.defaults = defaults
        look = defaults.data(forKey: "look").flatMap { try? JSONDecoder().decode(Look.self, from: $0) } ?? Look()
    }

    var lastSeenDay: Int {
        get { defaults.integer(forKey: "lastSeenDay") }
        set { defaults.set(newValue, forKey: "lastSeenDay") }
    }
}

/// The user's city and what follows from it. The city is chosen by name; Sabr never asks where the phone is.
@MainActor
final class PrayerStore: ObservableObject {
    @Published private(set) var settings: PrayerSettings?
    @Published private(set) var day: PrayerDay
    /// The user wants reminders, but iPhone does not let Sabr show them.
    @Published private(set) var isRemindingBlocked = false
    private let defaults: UserDefaults
    private let reminders: Reminders?

    init(defaults: UserDefaults = .standard, reminders: Reminders? = Reminders()) {
        self.defaults = defaults
        self.reminders = reminders
        let kept = defaults.data(forKey: "prayer").flatMap { try? JSONDecoder().decode(PrayerSettings.self, from: $0) }
        settings = kept
        day = PrayerDay(kept, now: Date())
    }

    func pick(_ city: City) {
        var next = PrayerSettings(city: city)
        next.remind = settings?.remind ?? false
        save(next)
    }

    func save(_ next: PrayerSettings) {
        settings = next
        defaults.set(try? JSONEncoder().encode(next), forKey: "prayer")
        refresh()
        Task { await remind() }
    }

    func refresh() { day = PrayerDay(settings, now: Date()) }

    /// iPhone keeps only a few reminders at a time, so they are filled up again whenever Sabr is opened.
    func remind() async {
        guard let reminders, let settings else { return }
        isRemindingBlocked = !(await reminders.plan(settings, now: Date())) && settings.remind
    }
}

/// Plans a notification for the beginning of each of the next prayers.
struct Reminders {
    /// iPhone keeps at most 64 for one app.
    private static let most = 60
    private static let days = 13

    /// False if iPhone does not allow Sabr to show them.
    func plan(_ settings: PrayerSettings, now: Date) async -> Bool {
        let centre = UNUserNotificationCenter.current()
        centre.removeAllPendingNotificationRequests()
        guard settings.remind else { return true }
        guard (try? await centre.requestAuthorization(options: [.alert, .sound])) == true else { return false }
        let times = PrayerCalculator(settings: settings).times(from: 0, to: Self.days, now: now, in: .current)
        for time in times.filter({ $0.name.isPrayer && $0.at > now }).prefix(Self.most) {
            let content = UNMutableNotificationContent()
            content.title = Say.text("notification_prayer_title", [Say.text(time.name.textKey)])
            content.body = Clock.text(time.at)
            content.sound = .default
            let trigger = UNTimeIntervalNotificationTrigger(timeInterval: time.at.timeIntervalSince(now), repeats: false)
            let request = UNNotificationRequest(
                identifier: "prayer-\(Int(time.at.timeIntervalSince1970))", content: content, trigger: trigger
            )
            try? await centre.add(request)
        }
        return true
    }
}

/// The user's own words and moments, encrypted with a key that never leaves this phone.
@MainActor
final class JourneyStore: ObservableObject {
    @Published private(set) var journey: Journey
    private let file: URL
    private let keys: SigningKeyProvider

    init(
        file: URL = URL.applicationSupportDirectory.appending(path: "journey"),
        keys: SigningKeyProvider = KeychainSigningKeyProvider(service: "app.sabr.journey", account: "aes")
    ) {
        self.file = file
        self.keys = keys
        journey = Self.open(file, keys.existingKey()) ?? Journey()
    }

    func record(_ kind: Moment.Kind, trigger: Trigger? = nil) {
        save(journey.with(Moment(at: Date(), kind: kind, trigger: trigger)))
    }

    func saveIntention(_ text: String) { save(journey.withIntention(text)) }

    func erase() {
        try? FileManager.default.removeItem(at: file)
        journey = Journey()
    }

    private func save(_ next: Journey) {
        journey = next
        let key = keys.existingKey() ?? keys.createKey()
        guard let plain = try? JSONEncoder().encode(next), let sealed = try? AES.GCM.seal(plain, using: key).combined else { return }
        let folder = file.deletingLastPathComponent()
        try? FileManager.default.createDirectory(at: folder, withIntermediateDirectories: true)
        try? sealed.write(to: file, options: [.atomic, .completeFileProtection])
        // Private words do not belong in a backup, not even an encrypted one.
        var values = URLResourceValues(), kept = file
        values.isExcludedFromBackup = true
        try? kept.setResourceValues(values)
    }

    private static func open(_ file: URL, _ key: SymmetricKey?) -> Journey? {
        guard let key, let sealed = try? Data(contentsOf: file), let box = try? AES.GCM.SealedBox(combined: sealed) else { return nil }
        return (try? AES.GCM.open(box, using: key)).flatMap { try? JSONDecoder().decode(Journey.self, from: $0) }
    }
}
