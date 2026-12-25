import Foundation

/// Since when focus is on, nil while it is off, and the stars there were when the file was written.
struct Steadfast: Equatable {
    var since: Date?
    var stars = 0
    var writtenAt = Date(millis: 0)
}

/// Everything that is worth taking to another phone, in the words that Sabr for Android writes too. What the
/// user did and wrote is joined with what is already there, so nothing gets lost on either side and opening
/// the same file twice changes nothing. Protection only ever becomes stronger by it (invariant S2).
///
/// What only an Android phone can guard is not read here, and not written.
struct Luggage: Equatable {
    fileprivate static let version = "sabr-move-1"

    var practice = Practice()
    var journey = Journey()
    var taste = HadithTaste()
    var steadfast = Steadfast()
    var prayer: PrayerSettings?
    var waitMinutes = 0

    /// `mine` with whatever was stronger on the other phone.
    func strengthen(_ mine: ProtectionSettings, now: Date) -> ProtectionSettings {
        var next = mine
        if mine.isOn, let since = steadfast.since, since <= now { next.protectedSince = min(mine.protectedSince, since) }
        next.cooldownMinutes = max(mine.cooldownMinutes, waitMinutes)
        return ProtectionPolicy.sanitized(next)
    }

    /// The stars of the other phone, which go on counting from when the file was written. Nil if there are more here.
    func stars(mine: Int, now: Date) -> Stars? {
        steadfast.stars > mine ? Stars(bankedDays: steadfast.stars, bankedUntil: min(max(steadfast.writtenAt, Date(millis: 0)), now)) : nil
    }

    var text: String {
        var lines = [
            Self.version, "practice \(Packed.pack(practice.text))", "journey \(Packed.pack(journey.text))",
            "taste \(Packed.pack(taste.text))",
            "steadfast \(steadfast.since?.millis ?? 0) \(steadfast.stars) \(steadfast.writtenAt.millis)", "wait \(waitMinutes)",
        ]
        if let prayer { lines.append("prayer \(prayer.line)") }
        return lines.joined(separator: "\n") + "\n"
    }

    /// Nil for a text that Sabr did not write. A damaged line loses only what it held.
    init?(_ text: String) {
        guard let lines = Line.all(text, version: [Self.version]) else { return nil }
        for line in lines { try? read(line) }
    }

    init(
        practice: Practice = Practice(), journey: Journey = Journey(), taste: HadithTaste = HadithTaste(),
        steadfast: Steadfast = Steadfast(), prayer: PrayerSettings? = nil, waitMinutes: Int = 0
    ) {
        self.practice = practice
        self.journey = journey
        self.taste = taste
        self.steadfast = steadfast
        self.prayer = prayer
        self.waitMinutes = waitMinutes
    }

    private mutating func read(_ line: Line) throws {
        switch line.name {
        case "practice": practice = Practice(text: try Packed.unpack(line.text(1))) ?? practice
        case "journey": journey = Journey(text: try Packed.unpack(line.text(1))) ?? journey
        case "taste": taste = HadithTaste(text: try Packed.unpack(line.text(1))) ?? taste
        case "steadfast":
            let since = try line.long(1)
            steadfast = Steadfast(since: since > 0 ? Date(millis: since) : nil, stars: try line.int(2), writtenAt: Date(millis: try line.long(3)))
        case "wait": waitMinutes = try line.int(1)
        case "prayer": prayer = try PrayerSettings(line)
        default: break
        }
    }
}

/// One line of the file: a name, and fields with a space between them.
struct Line {
    struct Damage: Error {}
    /// More than any number in the file, and small enough to add up without harm.
    private static let longest = 1_000_000_000_000_000

    let fields: [String]
    var name: String { fields[0] }

    /// The lines below the version, or nil if the text is not one of `version`.
    static func all(_ text: String, version: [String]) -> [Line]? {
        let lines = text.components(separatedBy: "\n")
        guard version.contains(lines[0]) else { return nil }
        return lines.dropFirst().filter { !$0.isEmpty }.map { Line(fields: $0.components(separatedBy: " ")) }
    }

    func text(_ place: Int) throws -> String {
        guard fields.indices.contains(place) else { throw Damage() }
        return fields[place]
    }

    func int(_ place: Int) throws -> Int { try Self.int(text(place)) }

    func long(_ place: Int) throws -> Int {
        guard let number = Int(try text(place)), abs(number) <= Self.longest else { throw Damage() }
        return number
    }

    func float(_ place: Int) throws -> Float {
        guard let number = Float(try text(place)), number.isFinite else { throw Damage() }
        return number
    }

    /// Android writes the names of a list in capital letters.
    func name<Name: RawRepresentable>(_ place: Int, _ type: Name.Type = Name.self) throws -> Name where Name.RawValue == String {
        guard let name = Name(rawValue: try text(place).lowercased()) else { throw Damage() }
        return name
    }

    static func int(_ text: String) throws -> Int {
        guard let number = Int32(text) else { throw Damage() }
        return Int(number)
    }

    /// What came later in Sabr may be missing at the end of an older line.
    func has(_ place: Int) -> Bool { fields.indices.contains(place) }
}

/// How words that may hold anything stand in a line, and lists of numbers of which some may be missing.
enum Packed {
    static let none = "-"

    static func pack(_ text: String) -> String { text.isEmpty ? none : Data(text.utf8).base64EncodedString() }

    static func unpack(_ text: String) throws -> String {
        if text == none { return "" }
        guard let data = Data(base64Encoded: text), let words = String(data: data, encoding: .utf8) else { throw Line.Damage() }
        return words
    }

    static func numbers(_ numbers: [Int?]) -> String { numbers.map { $0.map(String.init) ?? none }.joined(separator: ",") }

    static func numbers(_ text: String) throws -> [Int?] {
        try text.components(separatedBy: ",").map { $0 == none ? nil : try Line.int($0) }
    }

    /// The numbers whose bits are set, eight to a byte.
    static func bits(_ numbers: Set<Int>) -> String {
        guard let last = numbers.max() else { return none }
        var bytes = [UInt8](repeating: 0, count: last / 8 + 1)
        for number in numbers { bytes[number / 8] |= 1 << (number % 8) }
        return bytes.map { String(format: "%02x", $0) }.joined()
    }

    static func bits(_ text: String) throws -> Set<Int> {
        if text == none { return [] }
        let digits = Array(text)
        guard digits.count % 2 == 0 else { throw Line.Damage() }
        var numbers: Set<Int> = []
        for place in 0..<digits.count / 2 {
            guard let byte = UInt8(String(digits[place * 2...place * 2 + 1]), radix: 16) else { throw Line.Damage() }
            for bit in 0..<8 where byte & 1 << bit != 0 { numbers.insert(place * 8 + bit) }
        }
        return numbers
    }
}

private func upper(_ text: String) -> String { text.uppercased() }

extension Practice {
    fileprivate static let version = "sabr-practice-1"

    var text: String {
        var lines = [Self.version, "R \(lastAyah) \(rounds) \(Packed.bits(pages)) \(lastWord) \(pageGoal)"]
        lines.append("B \(beads.remembrance) \(beads.count) \(beads.isOwn ? 1 : 0)")
        if let since = past.since {
            lines.append("P \(since) \(past.days) \(past.pages) \(past.ayahs) \(past.dhikrSeconds) \(Self.dhikr(past.dhikr))")
        }
        lines += habits.weights.map { "N \(upper($0.key.step.rawValue)) \(upper($0.key.part.rawValue)) \($0.value)" }.sorted()
        lines += habits.offers.map { "O \(upper($0.key.rawValue)) \(upper($0.value.part.rawValue)) \($0.value.day)" }.sorted()
        lines += habits.taken.map { "T \(upper($0.key.rawValue)) \($0.value)" }.sorted()
        if habits.day > 0 { lines.append("Z \(habits.day)") }
        for (day, good) in days.sorted(by: { $0.key < $1.key }) {
            let flags = [good.hadMorning, good.hadEvening, good.hadMoment, good.openedKahf].map { $0 ? "1" : "0" }.joined()
            lines.append("D \(day) \(flags) \(good.dhikrSeconds) \(good.ayahs) \(Self.dhikr(good.dhikr)) \(good.pages)")
        }
        lines += saved.map { "S \(upper($0.kind.rawValue)) \($0.id) \($0.at.millis)" }
        return lines.joined(separator: "\n") + "\n"
    }

    init?(text: String) {
        guard let lines = Line.all(text, version: [Self.version]) else { return nil }
        self.init()
        var kept = Parts()
        for line in lines { try? kept.read(line) }
        self = Practice(
            days: kept.days, saved: kept.saved, pages: kept.pages, rounds: kept.rounds, lastAyah: kept.lastAyah,
            lastWord: kept.lastWord, pageGoal: kept.pageGoal, beads: kept.beads, past: kept.past,
            habits: Habits(weights: kept.weights, offers: kept.offers, taken: kept.taken, day: kept.day)
        )
    }

    private static func dhikr(_ said: [String: Int]) -> String {
        said.isEmpty ? Packed.none : said.sorted { $0.key < $1.key }.map { "\($0.key)=\($0.value)" }.joined(separator: ",")
    }

    private struct Parts {
        var days: [Int: PracticeDay] = [:], saved: [Saved] = [], pages: Set<Int> = []
        var rounds = 0, lastAyah = 0, lastWord = 0, pageGoal = 0
        var beads = BeadPlace(), past = Past()
        var weights: [Habits.Place: Float] = [:], offers: [HomeStep: Offer] = [:], taken: [HomeStep: Int] = [:], day = 0

        mutating func read(_ line: Line) throws {
            switch line.name {
            case "R":
                lastAyah = min(max(try line.int(1), 0), Quran.ayahs)
                rounds = try line.int(2)
                pages = try Packed.bits(line.text(3)).filter { (1...Quran.pages).contains($0) }
                lastWord = line.has(4) ? max(0, try line.int(4)) : 0
                pageGoal = line.has(5) ? max(0, try line.int(5)) : 0
            case "B": beads = BeadPlace(remembrance: max(0, try line.int(1)), count: try line.int(2), isOwn: try line.text(3) == "1")
            case "P":
                past = Past(
                    since: try line.int(1), days: try line.int(2), pages: try line.int(3), ayahs: try line.int(4),
                    dhikrSeconds: try line.int(5), dhikr: try Self.dhikr(line.text(6))
                )
            case "N":
                let place = Habits.Place(step: try line.name(1), part: try line.name(2))
                weights[place] = min(max(try line.float(3), -Habits.strongest), Habits.strongest)
            case "O": offers[try line.name(1)] = Offer(part: try line.name(2), day: try line.int(3))
            case "T": taken[try line.name(1)] = try line.int(2)
            case "Z": day = try line.int(1)
            case "S": saved.append(Saved(kind: try line.name(1), id: try line.int(2), at: Date(millis: try line.long(3))))
            case "D": days[try line.int(1)] = try Self.good(line)
            default: break
            }
        }

        private static func good(_ line: Line) throws -> PracticeDay {
            let flags = try line.text(2).map { $0 == "1" }
            guard flags.count >= 3 else { throw Line.Damage() }
            return PracticeDay(
                dhikr: try dhikr(line.text(5)), dhikrSeconds: try line.int(3), ayahs: try line.int(4), hadMorning: flags[0],
                hadEvening: flags[1], hadMoment: flags[2], pages: line.has(6) ? try line.int(6) : 0,
                openedKahf: flags.count > 3 && flags[3]
            )
        }

        private static func dhikr(_ text: String) throws -> [String: Int] {
            if text == Packed.none { return [:] }
            var said: [String: Int] = [:]
            for part in text.components(separatedBy: ",") {
                let pair = part.components(separatedBy: "=")
                guard pair.count == 2 else { throw Line.Damage() }
                if !pair[0].isEmpty, Practice.key(pair[0]) == pair[0] { said[pair[0]] = try Line.int(pair[1]) }
            }
            return said
        }
    }
}

extension Journey {
    /// The first is from before there was a diary.
    private static let versions = ["sabr-journey-2", "sabr-journey-1"]
    private static let page = "E", lock = "L"

    var text: String {
        // The words of the beginning always have their own line, also when there are none.
        var lines = [Self.versions[0], Data(intention.utf8).base64EncodedString()]
        lines += moments.map { "\($0.at.millis) \(upper($0.kind.rawValue)) \($0.trigger.map { upper($0.rawValue) } ?? Packed.none)" }
        if isLocked { lines.append(Self.lock) }
        lines += entries.map { "\(Self.page) \($0.at.millis) \(upper("\($0.mood)")) \(Data($0.text.utf8).base64EncodedString())" }
        return lines.joined(separator: "\n")
    }

    init?(text: String) {
        let all = text.components(separatedBy: "\n")
        guard all.count > 1, let lines = Line.all(text, version: Self.versions), let intention = try? Packed.unpack(all[1]) else { return nil }
        self.init(intention: Journey.clean(intention, most: Self.maxIntention))
        // An empty beginning is an empty line, which `Line` leaves out.
        for line in all[1].isEmpty ? lines : Array(lines.dropFirst()) { try? read(line) }
    }

    private mutating func read(_ line: Line) throws {
        switch line.name {
        case Self.lock: isLocked = true
        case Self.page:
            guard let mood = Mood.allCases.first(where: { "\($0)" == (try? line.text(2))?.lowercased() }) else { throw Line.Damage() }
            entries.append(DiaryEntry(at: Date(millis: try line.long(1)), mood: mood, text: try Packed.unpack(line.text(3))))
        default:
            guard let at = Int(line.name) else { throw Line.Damage() }
            // A reason that only Android knows is left open.
            moments.append(Moment(at: Date(millis: at), kind: try line.name(1), trigger: try? line.name(2)))
        }
    }
}

extension HadithTaste {
    private static let version = "sabr-taste-1"

    var text: String {
        var lines = [Self.version, "L \(isLearning ? 1 : 0) \(day)"]
        lines += weights.map { "W \($0.key) \($0.value)" }.sorted()
        if !liked.isEmpty { lines.append("H \(Self.list(liked))") }
        let byDay: [Int: [Int]] = Dictionary(grouping: seen.keys) { seen[$0] ?? 0 }
        for (day, ids) in byDay.sorted(by: { $0.key < $1.key }) { lines.append("S \(day) \(Self.list(ids))") }
        return lines.joined(separator: "\n") + "\n"
    }

    private static func list(_ ids: some Collection<Int>) -> String { ids.sorted().map(String.init).joined(separator: ",") }

    init?(text: String) {
        guard let lines = Line.all(text, version: [Self.version]) else { return nil }
        var weights: [String: Float] = [:], seen: [Int: Int] = [:], liked: Set<Int> = [], isLearning = true, day = 0
        func read(_ line: Line) throws {
            switch line.name {
            case "L": (isLearning, day) = (try line.text(1) == "1", try line.int(2))
            case "W": weights[try line.text(1)] = min(max(try line.float(2), -Self.strongest), Self.strongest)
            case "H": liked.formUnion(try Packed.numbers(line.text(1)).compactMap { $0 })
            case "S":
                let on = try line.int(1)
                for id in try Packed.numbers(line.text(2)).compactMap({ $0 }) { seen[id] = on }
            default: break
            }
        }
        for line in lines { try? read(line) }
        self.init(liked: liked, isLearning: isLearning, seen: seen, weights: weights, day: day)
    }
}

extension PrayerSettings {
    private static let coordinates = 5

    fileprivate var line: String {
        let place = [city.name, city.countryCode, "\(city.latitude)", "\(city.longitude)", city.timeZone].joined(separator: "\t")
        return [
            Packed.pack(place), method.name, upper(asrRule.rawValue),
            Packed.numbers(PrayerName.allCases.map { adjustments[$0.rawValue] }),
            Packed.numbers(PrayerName.allCases.map { mosque[$0] } + [mosque.jumuah]),
        ].joined(separator: " ")
    }

    fileprivate init(_ line: Line) throws {
        let place = try Packed.unpack(line.text(1)).components(separatedBy: "\t")
        guard place.count == Self.coordinates, let latitude = Double(place[2]), let longitude = Double(place[3]),
              (-90...90).contains(latitude), (-180...180).contains(longitude) else { throw Line.Damage() }
        self.init(city: City(name: place[0], countryCode: place[1], latitude: latitude, longitude: longitude, timeZone: place[4]))
        let name = try line.text(2)
        guard let method = PrayerMethod.allCases.first(where: { $0.name == name }) else { throw Line.Damage() }
        self.method = method
        asrRule = try line.name(3)
        let added = try Packed.numbers(line.text(4)), mosqueTimes = try Packed.numbers(line.text(5)), names = PrayerName.allCases
        guard added.count == names.count, mosqueTimes.count == names.count + 1 else { throw Line.Damage() }
        for name in names {
            adjustments[name.rawValue] = added[name.rawValue]
            mosque[name] = mosqueTimes[name.rawValue]
        }
        mosque.jumuah = mosqueTimes[names.count]
    }
}

extension PrayerMethod {
    /// Its name on Android: UMM_AL_QURA for ummAlQura.
    fileprivate var name: String {
        self == .moonsighting ? "MOONSIGHTING_COMMITTEE" : "\(self)".map { $0.isUppercase ? "_\($0)" : $0.uppercased() }.joined()
    }
}
