import Foundation

/// What a prayer reminder sounds like.
enum ReminderSound: String, Codable, CaseIterable {
    case silent, chime, adhan

    var textKey: String { "sound_\(rawValue)" }
}

/// The small reminders of the day that have nothing to do with a prayer time.
enum DailyReminder: String, Codable, CaseIterable, CodingKeyRepresentable {
    case morning, evening, moment

    /// In minutes since midnight.
    var usualMinute: Int {
        switch self {
        case .morning: return 430
        case .evening: return 1_050
        case .moment: return 1_230
        }
    }

    var titleKey: String {
        switch self {
        case .morning: return "reminders_morning"
        case .evening: return "reminders_evening"
        case .moment: return "moment_title"
        }
    }

    var detailKey: String { "reminders_\(rawValue)_detail" }

    func isDone(_ day: PracticeDay) -> Bool {
        switch self {
        case .morning: return day.hadMorning
        case .evening: return day.hadEvening
        case .moment: return day.hadMoment
        }
    }
}

/// What the user wants to be reminded of. Nothing is on until it is chosen. Whether prayers are
/// announced at all is part of the prayer settings; this says which of them, when and with what sound.
struct ReminderSettings: Codable, Equatable {
    static let beforeChoices = [0, 5, 10, 15, 30]

    var prayers = Set(PrayerName.allCases.filter(\.isPrayer))
    /// An extra, always silent notice this many minutes before a prayer. Zero for none.
    var minutesBefore = 0
    var sound = ReminderSound.chime
    /// Minutes since midnight for every daily reminder that is on.
    var daily: [DailyReminder: Int] = [:]
}

/// One notice that iPhone shows for Sabr.
struct Reminder: Equatable {
    enum Kind: Equatable {
        case prayer(PrayerTime)
        case beforePrayer(PrayerTime, minutes: Int)
        case daily(DailyReminder)
    }

    let at: Date
    let kind: Kind

    var id: String {
        let moment = Int(at.timeIntervalSince1970)
        switch kind {
        case .prayer: return "prayer-\(moment)"
        case .beforePrayer: return "before-\(moment)"
        case .daily(let kind): return "\(kind.rawValue)-\(moment)"
        }
    }

    /// Which daily reminder a tapped notice was.
    static func daily(ofID id: String) -> DailyReminder? { id.split(separator: "-").first.flatMap { DailyReminder(rawValue: String($0)) } }

    /// The recording is of the usual adhan. The one of Fajr has words of its own, so Fajr has the soft sound.
    static func sound(_ name: PrayerName, _ chosen: ReminderSound) -> ReminderSound {
        chosen == .adhan && name == .fajr ? .chime : chosen
    }
}

/// Everything iPhone should show from now on. Sabr cannot decide anything while it is closed, so the
/// plan is made again whenever it is opened or left.
enum ReminderPlan {
    /// iPhone keeps at most 64 for one app.
    static let most = 60
    /// After this many daily reminders without an answer they rest, until the user opens Sabr again.
    static let mostUnanswered = 3
    /// Nobody needs a reminder of what they just had open.
    private static let justHere = 30.0 * 60
    private static let days = 13

    static func make(
        _ settings: ReminderSettings, prayer: PrayerSettings?, today: PracticeDay, now: Date, zone: TimeZone = .current
    ) -> [Reminder] {
        let daily = daily(settings, today, now, zone)
        let prayers = prayers(settings, prayer, now, zone).prefix(most - daily.count)
        return (daily + prayers).sorted { $0.at < $1.at }
    }

    private static func daily(_ settings: ReminderSettings, _ today: PracticeDay, _ now: Date, _ zone: TimeZone) -> [Reminder] {
        var calendar = Calendar(identifier: .gregorian)
        calendar.timeZone = zone
        let all = (0...mostUnanswered).flatMap { ahead -> [Reminder] in
            guard let day = calendar.date(byAdding: .day, value: ahead, to: now) else { return [] }
            return settings.daily.compactMap { kind, minute in
                if ahead == 0, kind.isDone(today) { return nil }
                return calendar.date(bySettingHour: minute / 60, minute: minute % 60, second: 0, of: day)
                    .map { Reminder(at: $0, kind: .daily(kind)) }
            }
        }
        return Array(all.filter { $0.at.timeIntervalSince(now) > justHere }.sorted { $0.at < $1.at }.prefix(mostUnanswered))
    }

    private static func prayers(
        _ settings: ReminderSettings, _ prayer: PrayerSettings?, _ now: Date, _ zone: TimeZone
    ) -> [Reminder] {
        guard let prayer, prayer.remind else { return [] }
        let times = PrayerCalculator(settings: prayer).times(from: 0, to: days, now: now, in: zone)
        return times.filter { $0.name.isPrayer && settings.prayers.contains($0.name) }.flatMap { time -> [Reminder] in
            let minutes = settings.minutesBefore
            // The call belongs to the start of a prayer. The early notice is for those who still have to walk to the mosque.
            let before = Reminder(at: time.prayedAt.addingTimeInterval(Double(-minutes) * 60), kind: .beforePrayer(time, minutes: minutes))
            return (minutes > 0 ? [before] : []) + [Reminder(at: time.at, kind: .prayer(time))]
        }.filter { $0.at > now }
    }
}
