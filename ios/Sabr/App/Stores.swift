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

/// The user's city and what follows from it. The city is chosen by name, or found by
/// the phone when the user asks for that.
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
    @Published private var kept: Kept<Journey>

    init(_ file: SealedFile<Journey>? = nil) {
        let file = file ?? SealedFile("journey", keys: KeychainSigningKeyProvider(service: "app.sabr.journey", account: "aes"))
        kept = Kept(file, empty: Journey())
    }

    var journey: Journey { kept.value }

    /// Tries again if the phone was still locked when Sabr started.
    func wake() { if !kept.isRead { kept.save() } }

    func record(_ kind: Moment.Kind, trigger: Trigger? = nil) {
        let moment = Moment(at: Date(), kind: kind, trigger: trigger)
        change { $0.note(moment) }
    }

    func change(_ edit: @escaping (inout Journey) -> Void) {
        kept.change(edit)
        kept.save()
    }

    func erase() { kept.erase() }
}

/// Days, dhikr and reading. It is written a moment after the last bead, not with every single one.
@MainActor
final class PracticeStore: ObservableObject {
    private static let pause: UInt64 = 600_000_000

    @Published private var kept: Kept<Practice>
    private var saving: Task<Void, Never>?
    private var lastBead: Date?

    init(_ file: SealedFile<Practice>? = nil) {
        let file = file ?? SealedFile("practice", keys: KeychainSigningKeyProvider(service: "app.sabr.practice", account: "aes"))
        kept = Kept(file, empty: Practice())
    }

    var practice: Practice { kept.value }
    var today: PracticeDay { practice.on(Day.today) }

    /// Tries again if the phone was still locked when Sabr started.
    func wake() { if !kept.isRead { save() } }

    func change(_ edit: @escaping (inout Practice) -> Void) {
        kept.change(edit)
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
        kept.save()
    }

    func changeToday(_ edit: @escaping (inout PracticeDay) -> Void) {
        let today = Day.today
        change { $0.change(today, edit) }
    }

    /// The next bead of the string on the Heart page.
    func nextBead(_ library: ReflectionLibrary) {
        let seconds = secondsSinceLastBead(), today = Day.today
        change {
            $0.beads = $0.beads.next()
            $0.count(today, library.at($0.beads).key, seconds: seconds)
        }
    }

    /// A remembrance said anywhere else, such as while waiting.
    func countDhikr(_ key: String) {
        let seconds = secondsSinceLastBead(), today = Day.today
        change { $0.count(today, key, seconds: seconds) }
    }

    /// Stays with `index` from now on, or goes back to the three after the prayer when it is nil.
    /// Whoever chooses what they are saying already goes on where they were.
    func chooseDhikr(_ index: Int?) {
        let now = practice.beads
        guard now.isOwn != (index != nil) || index.map({ $0 != now.remembrance }) ?? false else { return }
        change { $0.beads = BeadPlace(remembrance: index ?? 0, isOwn: index != nil) }
    }

    func toggleSaved(_ kind: Saved.Kind, _ id: Int) {
        let now = Date()
        change { $0.toggleSaved(kind, id, at: now) }
    }

    private func secondsSinceLastBead() -> Int {
        defer { lastBead = Date() }
        return lastBead.map { max(0, Int(Date().timeIntervalSince($0))) } ?? 0
    }
}
