import Foundation

/// What was going on.
enum Trigger: String, CaseIterable, Codable {
    case alone, tired, bored, stressed, sad, scrolling

    var textKey: String { "trigger_\(rawValue)" }
}

/// How a day felt, from heavy to light.
enum Mood: Int, CaseIterable, Codable {
    case heavy, low, calm, good, light

    var textKey: String { "mood_\(self)" }
}

/// One page of the diary.
struct DiaryEntry: Codable, Hashable {
    let at: Date
    var mood: Mood
    var text: String
}

struct Moment: Codable, Equatable {
    enum Kind: String, Codable {
        /// An urge the user sat through and let pass.
        case overcame
        /// A slip the user chose to note, to learn from it.
        case slipped
        /// The user waited through the countdown and turned focus off, or loosened it.
        case loosened
    }

    let at: Date
    let kind: Kind
    var trigger: Trigger?
}

enum DayPart: String, CaseIterable, Codable {
    case lateNight = "late_night", morning, afternoon, evening

    var textKey: String { "part_\(rawValue)" }

    static func of(hour: Int) -> DayPart {
        switch hour {
        case 5...11: return .morning
        case 12...16: return .afternoon
        case 17...21: return .evening
        default: return .lateNight
        }
    }
}

/// The user's private record: why they started, the pages of their diary, and the moments along the
/// way. Sabr keeps it encrypted on the phone and never shares it. The number of slips is never shown
/// back as a score.
struct Journey: Codable, Equatable {
    static let maxMoments = 500
    static let maxIntention = 280
    static let maxEntry = 4_000
    private static let maxEntries = 2_000
    private static let minForPattern = 4
    /// Only what was noted lately counts. People change, and nobody should be held to how they were.
    private static let lately = 90 * 86_400.0
    /// Of the last few notes, how many times focus was turned off before a longer wait is offered.
    private static let recent = 10, loosenedOften = 2
    static let roomyWait = 15

    var intention = ""
    var moments: [Moment] = []
    /// The oldest first.
    var entries: [DiaryEntry] = []
    /// Whether the diary only opens with the phone's own lock.
    var isLocked = false

    init(intention: String = "", moments: [Moment] = [], entries: [DiaryEntry] = [], isLocked: Bool = false) {
        self.intention = intention
        self.moments = moments
        self.entries = entries
        self.isLocked = isLocked
    }

    /// What was written before there was a diary has no entries and no lock.
    init(from decoder: Decoder) throws {
        let kept = try decoder.container(keyedBy: CodingKeys.self)
        intention = try kept.decode(String.self, forKey: .intention)
        moments = try kept.decode([Moment].self, forKey: .moments)
        entries = try kept.decodeIfPresent([DiaryEntry].self, forKey: .entries) ?? []
        isLocked = try kept.decodeIfPresent(Bool.self, forKey: .isLocked) ?? false
    }

    var overcame: Int { moments.filter { $0.kind == .overcame }.count }

    mutating func note(_ moment: Moment) { moments = Array((moments + [moment]).suffix(Self.maxMoments)) }

    mutating func begin(with intention: String) { self.intention = Self.clean(intention, most: Self.maxIntention) }

    /// Adds a page, or replaces the one that was written at the same moment.
    mutating func write(_ entry: DiaryEntry) {
        var page = entry
        page.text = Self.clean(entry.text, most: Self.maxEntry)
        let kept = entries.filter { $0.at != entry.at } + [page]
        entries = Array(kept.sorted { $0.at < $1.at }.suffix(Self.maxEntries))
    }

    mutating func remove(_ entry: DiaryEntry) { entries.removeAll { $0.at == entry.at } }

    /// A page from exactly a year, some months or a week ago, to look back on.
    func memory(now: Date, in calendar: Calendar) -> DiaryEntry? {
        let back: [(Calendar.Component, Int)] = [(.year, 1), (.month, 6), (.month, 1), (.day, 7)]
        for (unit, count) in back {
            guard let day = calendar.date(byAdding: unit, value: -count, to: now) else { continue }
            if let page = entries.last(where: { !$0.text.isEmpty && calendar.isDate($0.at, inSameDayAs: day) }) { return page }
        }
        return nil
    }

    /// What the user's own notes show about when it gets hard. Nil until there is enough to say so honestly.
    func hardestTime(in calendar: Calendar, now: Date = Date()) -> DayPart? {
        Self.mostCommon(late(now).map { DayPart.of(hour: calendar.component(.hour, from: $0.at)) })
    }

    func usualTrigger(now: Date = Date()) -> Trigger? { Self.mostCommon(late(now).compactMap(\.trigger)) }

    private func late(_ now: Date) -> [Moment] { moments.filter { $0.at > now.addingTimeInterval(-Self.lately) } }

    /// This record and `other` as one, such as after a change of phones. A lock on either of them stays.
    func joined(_ other: Journey) -> Journey {
        // The file keeps whole milliseconds, this phone may know more.
        struct Same: Hashable { let at: Int, kind: Moment.Kind, trigger: Trigger? }
        var known: Set<Same> = [], days: Set<Int> = []
        let all = (moments + other.moments).filter { known.insert(Same(at: $0.at.millis, kind: $0.kind, trigger: $0.trigger)).inserted }
        let pages = (entries + other.entries).filter { days.insert($0.at.millis).inserted }
        return Journey(
            intention: intention.isEmpty ? other.intention : intention,
            moments: Array(all.sorted { $0.at < $1.at }.suffix(Self.maxMoments)),
            entries: Array(pages.sorted { $0.at < $1.at }.suffix(Self.maxEntries)), isLocked: isLocked || other.isLocked
        )
    }

    /// Focus was turned off more than once lately, after a short wait. A longer one would give more room.
    func needsLongerWait(than minutes: Int) -> Bool {
        minutes < Self.roomyWait && moments.suffix(Self.recent).filter { $0.kind == .loosened }.count >= Self.loosenedOften
    }

    static func clean(_ text: String, most: Int) -> String {
        String(text.trimmingCharacters(in: .whitespacesAndNewlines).prefix(most))
    }

    private static func mostCommon<Value: Hashable>(_ values: [Value]) -> Value? {
        guard values.count >= minForPattern else { return nil }
        let counts = Dictionary(grouping: values) { $0 }.mapValues(\.count)
        return counts.first { $0.value * 2 > values.count }?.key
    }
}

extension Date {
    var millis: Int { Int((timeIntervalSince1970 * 1_000).rounded()) }

    init(millis: Int) { self.init(timeIntervalSince1970: Double(millis) / 1_000) }
}
