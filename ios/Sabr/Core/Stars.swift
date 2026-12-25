import Foundation

/// One star for every day with focus on. A star that was once earned stays: turning focus off begins a
/// new count of days, but it does not take away what is behind you. `bankedDays` are the days counted
/// up to `bankedUntil`, the last time focus was turned off.
struct Stars: Codable, Equatable {
    var bankedDays = 0
    var bankedUntil = Date(timeIntervalSince1970: 0)

    func total(_ settings: ProtectionSettings, now: Date) -> Int {
        settings.isOn ? bankedDays + newDays(since: settings.protectedSince, now: now) : bankedDays
    }

    /// The stars after `before` was replaced by `after`.
    func afterChange(from before: ProtectionSettings, to after: ProtectionSettings, now: Date) -> Stars {
        let isSameCount = after.isOn && after.protectedSince == before.protectedSince
        if !before.isOn || isSameCount { return self }
        return Stars(bankedDays: total(before, now: now), bankedUntil: now)
    }

    private func newDays(since: Date, now: Date) -> Int {
        let days = Streak.dayNumber(since: max(since, bankedUntil), now: now)
        // A day counts from its beginning, but turning focus off and on again must not make a new day of it.
        let isNewDay = bankedDays == 0 || since.timeIntervalSince(bankedUntil) >= Streak.day
        return isNewDay ? days : days - 1
    }
}

enum Streak {
    static let day = 86_400.0

    static func dayNumber(since: Date, now: Date) -> Int {
        Int(max(0, now.timeIntervalSince(since)) / day) + 1
    }
}

/// The days worth stopping at.
enum Milestones {
    /// The milestone reached on `day`, or the next one after it.
    static func next(from day: Int) -> Int {
        [7, 21, 40, 70, 100, 150, 200, 300, 365].first { $0 >= day } ?? (day + 99) / 100 * 100
    }
}

/// Keeps the stars that were earned before focus was last turned off. They only decorate the sky, so
/// they are not part of the signed protection settings, and losing them can never weaken anything.
final class StarStore {
    private static let key = "stars"
    private let defaults: UserDefaults

    init(defaults: UserDefaults = .standard) { self.defaults = defaults }

    private var kept: Stars {
        defaults.data(forKey: Self.key).flatMap { try? JSONDecoder().decode(Stars.self, from: $0) } ?? Stars()
    }

    func total(_ settings: ProtectionSettings, now: Date = Date()) -> Int { kept.total(settings, now: now) }

    /// Takes over the stars that were earned on another phone.
    func adopt(_ stars: Stars) { defaults.set(try? JSONEncoder().encode(stars), forKey: Self.key) }

    func onReplaced(_ before: ProtectionSettings, by after: ProtectionSettings, now: Date = Date()) {
        let changed = kept.afterChange(from: before, to: after, now: now)
        if changed != kept { adopt(changed) }
    }
}
