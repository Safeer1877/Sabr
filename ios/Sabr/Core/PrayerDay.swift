import Foundation

/// Today's prayers as they stand at `now`. Empty where the user has not chosen a city.
struct PrayerDay: Equatable {
    let now: Date
    let times: [PrayerTime]
    let next: PrayerTime?
    /// The sun does not rise or set today, see `PrayerCalculator`.
    let isEstimated: Bool
    /// The light of the sky outside.
    let sky: Light

    init(_ settings: PrayerSettings?, now: Date, zone: TimeZone = .current) {
        self.now = now
        var calendar = Calendar(identifier: .gregorian)
        calendar.timeZone = zone
        let byHour = Light.of(hour: calendar.component(.hour, from: now))
        guard let settings else {
            times = []
            next = nil
            isEstimated = false
            sky = byHour
            return
        }
        let calculator = PrayerCalculator(settings: settings)
        times = calculator.times(on: now, in: zone)
        next = calculator.next(after: now, in: zone)
        isEstimated = calculator.isEstimated(on: now, in: zone)
        sky = Light.of(calculator.times(from: -1, to: 0, now: now, in: zone), now: now) ?? byHour
    }

    /// The minute that has begun is still counted.
    var minutesLeft: Int { next.map { Int($0.moment.timeIntervalSince(now) / 60) + 1 } ?? 0 }

    /// The next prayer's time and the day's course around it, for the window.
    var sun: SunPath? {
        guard let next, let first = times.first?.at, let last = times.last?.at else { return nil }
        let length = max(1, last.timeIntervalSince(first))
        return SunPath(
            time: Numerals.sculptedTime(Clock.text(next.moment)),
            places: times.map { Float($0.at.timeIntervalSince(first) / length) },
            // After Isha the next prayer is tomorrow's Fajr, where the path begins again.
            next: times.firstIndex { $0.at == next.at } ?? 0
        )
    }
}

enum Clock {
    private static let formatter: DateFormatter = {
        let formatter = DateFormatter()
        formatter.dateStyle = .none
        formatter.timeStyle = .short
        return formatter
    }()

    /// The hours and minutes the way the user's phone shows them.
    static func text(minute: Int) -> String {
        text(Calendar.current.date(bySettingHour: minute / 60, minute: minute % 60, second: 0, of: Date()) ?? Date())
    }

    static func text(_ date: Date) -> String {
        formatter.timeZone = .current
        if formatter.locale != Languages.locale { formatter.locale = Languages.locale }
        return formatter.string(from: date)
    }
}
