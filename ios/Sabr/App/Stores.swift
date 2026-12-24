import Foundation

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
    private let defaults: UserDefaults

    init(defaults: UserDefaults = .standard) {
        self.defaults = defaults
        let kept = defaults.data(forKey: "prayer").flatMap { try? JSONDecoder().decode(PrayerSettings.self, from: $0) }
        settings = kept
        day = PrayerDay(kept, now: Date())
    }

    var isReminding: Bool { settings?.remind == true }

    func pick(_ city: City) {
        var next = PrayerSettings(city: city)
        next.remind = isReminding
        save(next)
    }

    func remind(_ isOn: Bool) {
        guard var next = settings else { return }
        next.remind = isOn
        save(next)
    }

    func save(_ next: PrayerSettings) {
        settings = next
        defaults.set(try? JSONEncoder().encode(next), forKey: "prayer")
        refresh()
    }

    func refresh() { day = PrayerDay(settings, now: Date()) }
}

/// The user's own words and moments.
@MainActor
final class JourneyStore: ObservableObject {
    @Published private(set) var journey: Journey
    private let file: SealedFile<Journey>

    init(_ file: SealedFile<Journey>? = nil) {
        let file = file ?? SealedFile("journey", keys: KeychainSigningKeyProvider(service: "app.sabr.journey", account: "aes"))
        self.file = file
        journey = file.load() ?? Journey()
    }

    func record(_ kind: Moment.Kind, trigger: Trigger? = nil) {
        change { $0.note(Moment(at: Date(), kind: kind, trigger: trigger)) }
    }

    func change(_ edit: (inout Journey) -> Void) {
        edit(&journey)
        file.save(journey)
    }

    func erase() {
        file.erase()
        journey = Journey()
    }
}

/// Days, dhikr and reading. It is written a moment after the last bead, not with every single one.
@MainActor
final class PracticeStore: ObservableObject {
    private static let pause: UInt64 = 600_000_000

    @Published private(set) var practice: Practice
    private let file: SealedFile<Practice>
    private var saving: Task<Void, Never>?
    private var lastBead: Date?

    init(_ file: SealedFile<Practice>? = nil) {
        let file = file ?? SealedFile("practice", keys: KeychainSigningKeyProvider(service: "app.sabr.practice", account: "aes"))
        self.file = file
        practice = file.load() ?? Practice()
    }

    var today: PracticeDay { practice.on(Day.today) }

    func change(_ edit: (inout Practice) -> Void) {
        edit(&practice)
        saving?.cancel()
        saving = Task {
            try? await Task.sleep(nanoseconds: Self.pause)
            if !Task.isCancelled { save() }
        }
    }

    /// Before Sabr is left, because iPhone may close it at any time after that.
    func save() {
        saving?.cancel()
        saving = nil
        file.save(practice)
    }

    func changeToday(_ edit: (inout PracticeDay) -> Void) { change { $0.change(Day.today, edit) } }

    /// The next bead of the string on the Heart page.
    func nextBead(_ library: ReflectionLibrary) {
        let seconds = secondsSinceLastBead()
        change {
            $0.beads = $0.beads.next()
            $0.count(Day.today, library.at($0.beads).key, seconds: seconds)
        }
    }

    /// A remembrance said anywhere else, such as while waiting.
    func countDhikr(_ key: String) {
        let seconds = secondsSinceLastBead()
        change { $0.count(Day.today, key, seconds: seconds) }
    }

    /// Stays with `index` from now on, or goes back to the three after the prayer when it is nil.
    func chooseDhikr(_ index: Int?) { change { $0.beads = BeadPlace(remembrance: index ?? 0, isOwn: index != nil) } }

    func toggleSaved(_ kind: Saved.Kind, _ id: Int) { change { $0.toggleSaved(kind, id, at: Date()) } }

    private func secondsSinceLastBead() -> Int {
        defer { lastBead = Date() }
        return lastBead.map { max(0, Int(Date().timeIntervalSince($0))) } ?? 0
    }
}
