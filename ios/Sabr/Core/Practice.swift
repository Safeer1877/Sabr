import Foundation

/// Days are counted from 1 January 1970 in the user's own time zone.
enum Day {
    private static let seconds = 86_400.0

    static func of(_ date: Date, zone: TimeZone = .current) -> Int {
        Int(((date.timeIntervalSince1970 + Double(zone.secondsFromGMT(for: date))) / seconds).rounded(.down))
    }

    static var today: Int { of(Date()) }
}

/// The good of one day.
struct PracticeDay: Codable, Equatable {
    /// How often each remembrance was said, by its key.
    var dhikr: [String: Int] = [:]
    var dhikrSeconds = 0
    var ayahs = 0
    var hadMorning = false
    var hadEvening = false
    /// The short daily moment was seen to its end.
    var hadMoment = false
    /// Pages of the Qur'an that were read to their end.
    var pages = 0

    var dhikrCount: Int { dhikr.values.reduce(0, +) }
}

/// Where the user is on the string of beads. `isOwn` says that they chose this remembrance and stay
/// with it; otherwise the three that are said after the prayer follow each other.
struct BeadPlace: Codable, Equatable {
    static let round = 33
    /// SubhanAllah, alhamdulillah and Allahu akbar, 33 times each (Muslim 597).
    static let afterPrayer = 3

    var remembrance = 0
    var count = 0
    var isOwn = false

    var isRoundDone: Bool { count == Self.round }

    func next() -> BeadPlace {
        if !isRoundDone { return BeadPlace(remembrance: remembrance, count: count + 1, isOwn: isOwn) }
        let following = isOwn ? remembrance : (remembrance + 1) % Self.afterPrayer
        return BeadPlace(remembrance: following, count: 1, isOwn: isOwn)
    }
}

/// Something the user kept for later. `id` is the number of the ayah, or of the hadith at its source.
struct Saved: Codable, Hashable {
    enum Kind: String, Codable { case ayah, hadith }

    let kind: Kind
    let id: Int
    let at: Date
}

/// What the user did with Sabr that is good: days they came by, dhikr, and how far they are in the
/// Qur'an. It is there to encourage. It is never compared with anyone and never taken away, and it has
/// no part in protection.
struct Practice: Codable, Equatable {
    private static let maxDays = 1_100
    private static let maxSaved = 1_000
    /// A longer time between two beads was a rest.
    private static let longestBreath = 60
    private static let week = 7

    private(set) var days: [Int: PracticeDay] = [:]
    private(set) var saved: [Saved] = []
    /// Pages of the Qur'an read in the round that is under way, from 1.
    private(set) var pages: Set<Int> = []
    /// How often the whole Qur'an has been read.
    private(set) var rounds = 0
    /// The ayah where the user stopped, from 1, or 0 before the first.
    var lastAyah = 0
    /// How many words of `lastAyah` were read.
    var lastWord = 0
    /// Pages of the Qur'an the user wants to read each day, or 0 for no goal.
    var pageGoal = 0
    var beads = BeadPlace()

    func on(_ day: Int) -> PracticeDay { days[day] ?? PracticeDay() }

    mutating func visit(_ day: Int) { change(day) { _ in } }

    mutating func change(_ day: Int, _ edit: (inout PracticeDay) -> Void) {
        edit(&days[day, default: PracticeDay()])
        if days.count > Self.maxDays, let oldest = days.keys.min() { days[oldest] = nil }
    }

    /// Adds one remembrance, and the seconds since the bead before it unless that was a rest.
    mutating func count(_ day: Int, _ key: String, seconds: Int = 0) {
        change(day) {
            $0.dhikr[key, default: 0] += 1
            if (0...Self.longestBreath).contains(seconds) { $0.dhikrSeconds += seconds }
        }
    }

    func total(of key: String) -> Int { days.values.reduce(0) { $0 + ($1.dhikr[key] ?? 0) } }

    /// Days in a row that the user came by, up to `today`. One missed day in seven does not end it:
    /// coming back is worth more than never having been away.
    func visitsInARow(_ today: Int) -> Int {
        var day = days[today] == nil ? today - 1 : today
        var visits = 0
        var sinceGap = Self.week
        while true {
            if days[day] != nil {
                visits += 1
                sinceGap += 1
            } else if visits > 0, sinceGap >= Self.week - 1, days[day - 1] != nil {
                sinceGap = 0
            } else {
                return visits
            }
            day -= 1
        }
    }

    /// For each of the seven days up to and with `today`, whether the user came by.
    func week(_ today: Int) -> [Bool] { (today - Self.week + 1...today).map { days[$0] != nil } }

    func isSaved(_ kind: Saved.Kind, _ id: Int) -> Bool { saved.contains { $0.kind == kind && $0.id == id } }

    mutating func toggleSaved(_ kind: Saved.Kind, _ id: Int, at: Date) {
        if isSaved(kind, id) {
            saved.removeAll { $0.kind == kind && $0.id == id }
        } else {
            saved = Array((saved + [Saved(kind: kind, id: id, at: at)]).suffix(Self.maxSaved))
        }
    }

    /// Marks `page` as read. After the last one a new round begins, and the old one is counted.
    mutating func readPage(_ page: Int, of all: Int) {
        pages.insert(page)
        guard pages.count >= all else { return }
        pages = []
        rounds += 1
    }

    mutating func unreadPage(_ page: Int) { pages.remove(page) }

    /// The name under which a remembrance is counted, from how it is written in Latin letters.
    static func key(_ transliteration: String) -> String {
        transliteration.lowercased().filter { ("a"..."z").contains($0) && $0.isASCII }
    }
}

// What an older Sabr wrote knows nothing of what came later, and must still be read.
extension PracticeDay {
    init(from decoder: Decoder) throws {
        self.init()
        let kept = try decoder.container(keyedBy: CodingKeys.self)
        dhikr = try kept.decodeIfPresent([String: Int].self, forKey: .dhikr) ?? [:]
        dhikrSeconds = try kept.decodeIfPresent(Int.self, forKey: .dhikrSeconds) ?? 0
        ayahs = try kept.decodeIfPresent(Int.self, forKey: .ayahs) ?? 0
        hadMorning = try kept.decodeIfPresent(Bool.self, forKey: .hadMorning) ?? false
        hadEvening = try kept.decodeIfPresent(Bool.self, forKey: .hadEvening) ?? false
        hadMoment = try kept.decodeIfPresent(Bool.self, forKey: .hadMoment) ?? false
        pages = try kept.decodeIfPresent(Int.self, forKey: .pages) ?? 0
    }
}

extension Practice {
    init(from decoder: Decoder) throws {
        self.init()
        let kept = try decoder.container(keyedBy: CodingKeys.self)
        days = try kept.decodeIfPresent([Int: PracticeDay].self, forKey: .days) ?? [:]
        saved = try kept.decodeIfPresent([Saved].self, forKey: .saved) ?? []
        pages = try kept.decodeIfPresent(Set<Int>.self, forKey: .pages) ?? []
        rounds = try kept.decodeIfPresent(Int.self, forKey: .rounds) ?? 0
        lastAyah = try kept.decodeIfPresent(Int.self, forKey: .lastAyah) ?? 0
        lastWord = try kept.decodeIfPresent(Int.self, forKey: .lastWord) ?? 0
        pageGoal = try kept.decodeIfPresent(Int.self, forKey: .pageGoal) ?? 0
        beads = try kept.decodeIfPresent(BeadPlace.self, forKey: .beads) ?? BeadPlace()
    }
}
