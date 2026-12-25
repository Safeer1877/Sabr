import Foundation

/// What the hadiths are about: chosen by hand for a need, or by the subject the publisher put them under.
struct Subjects {
    private static let apartKey = "apart"

    private let byCategory: [Int: [String]], byHand: [Int: [String]]
    private let apart: Set<Int>
    /// Every need there is, in the order of the list.
    let all: [String]

    init(_ text: String, topics: Topics) {
        let lines = text.cut("\n").filter { !$0.isEmpty && !$0.hasPrefix("#") }.map { line -> (key: String, numbers: [Int]) in
            let fields = line.cut("\t")
            return (String(fields[0]), fields.count > 1 ? fields[1].split(separator: ",").compactMap { Int($0) } : [])
        }
        apart = Set(lines.first { $0.key == Self.apartKey }?.numbers ?? [])
        let needs = lines.filter { $0.key != Self.apartKey }
        all = needs.map(\.key)
        byCategory = needs.reduce(into: [:]) { found, need in need.numbers.forEach { found[$0, default: []].append(need.key) } }
        byHand = topics.all.reduce(into: [:]) { found, topic in topic.hadiths.forEach { found[$0, default: []].append(topic.key) } }
    }

    func isByHand(_ hadith: Hadith) -> Bool { byHand[hadith.id] != nil }

    /// What `hadith` is about, the surest first.
    func of(_ hadith: Hadith) -> [String] {
        ((byHand[hadith.id] ?? []) + hadith.categories.flatMap { byCategory[$0] ?? [] }).unique
    }

    /// Whether it can be shown to someone who did not ask for it.
    func isForAll(_ hadith: Hadith) -> Bool { isByHand(hadith) || !hadith.categories.contains(where: apart.contains) }
}

/// One card of the feed. `subject` is what it was chosen for.
struct FeedCard: Hashable, Identifiable {
    let id: Int
    let subject: String
}

/// Puts hadiths together for one reader: those that fit what they asked for, or what they liked before.
/// There is always something else among them, so that the feed never closes in on a single subject.
final class HadithFeed {
    /// How many cards come before the feed rests and asks whether to go on.
    static let part = 12
    static let longest = 700
    private static let room = 4, apartBy = 3, otherEach = 4, lookAt = 240
    private static let repeats: Float = 1.6, knownCosts: Float = 4, helps: Float = 0.8, byHand: Float = 0.7, luck: Float = 0.75

    private struct Entry {
        let hadith: Hadith
        let subjects: [String]
        let isByHand: Bool
    }

    let hadiths: Hadiths
    let subjects: Subjects
    private let topics: Topics
    private let entries: [Int: Entry]
    /// Those that say something to anyone, and can be read on one card.
    private let open: [Entry]

    init(_ hadiths: Hadiths, _ topics: Topics, _ subjects: Subjects) {
        self.hadiths = hadiths
        self.topics = topics
        self.subjects = subjects
        let all = hadiths.all.filter(subjects.isForAll)
            .map { Entry(hadith: $0, subjects: subjects.of($0), isByHand: subjects.isByHand($0)) }
        entries = Dictionary(uniqueKeysWithValues: all.map { ($0.hadith.id, $0) })
        open = all.filter { !$0.subjects.isEmpty && $0.hadith.text.utf16.count <= Self.longest }
    }

    func subjects(of id: Int) -> [String] { entries[id]?.subjects ?? [] }

    /// The next cards for those who chose `needs`, each need in its turn. `before` are the cards they have had.
    func cards(for needs: [String], _ taste: HadithTaste, before: Set<Int>, count: Int = part) -> [FeedCard] {
        let rows = needs.map { need in (need: need, row: Row(sure(need), taste) { self.byWord(need) }) }
        var taken = before, cards: [FeedCard] = [], isFound = true
        while cards.count < count, isFound {
            isFound = false
            for (need, row) in rows {
                guard let id = row.next(notIn: taken) else { continue }
                isFound = true
                taken.insert(id)
                cards.append(FeedCard(id: id, subject: need))
            }
        }
        return Array(cards.prefix(count))
    }

    /// The hadiths for one need: first the new ones, then those the reader has had on other days. To look
    /// for `words` every hadith has to be read once, so that waits until the others have run out.
    private final class Row {
        private var next: ArraySlice<Int>
        private var known: [Int]
        private let taste: HadithTaste
        private var words: (() -> [Int])?

        init(_ sure: [Int], _ taste: HadithTaste, words: @escaping () -> [Int]) {
            next = sure.filter { taste.seen[$0] == nil }[...]
            known = sure.filter { taste.seen[$0] != nil }
            self.taste = taste
            self.words = words
        }

        func next(notIn taken: Set<Int>) -> Int? {
            next = next.drop(while: taken.contains)
            if next.isEmpty, let found = words?() {
                words = nil
                next = (found.filter { taste.seen[$0] == nil } + known + found.filter { taste.seen[$0] != nil })
                    .drop(while: taken.contains)
            }
            return next.popFirst()
        }
    }

    /// What was chosen by hand comes first, then what the publisher put under it.
    private func sure(_ need: String) -> [Int] {
        let bySubject = open.filter { $0.subjects.contains(need) }.map(\.hadith).enumerated()
            .sorted { ($0.element.text.utf16.count, $0.offset) < ($1.element.text.utf16.count, $1.offset) }.map(\.element.id)
        return ((topics.all.first { $0.key == need }?.hadiths ?? []) + bySubject).unique.filter { entries[$0] != nil }
    }

    /// What has the words of it.
    private func byWord(_ need: String) -> [Int] {
        guard let word = topics.all.first(where: { $0.key == need })?.words.first else { return [] }
        return hadiths.find(word).filter { $0.text.utf16.count <= Self.longest && entries[$0.id] != nil }.map(\.id)
    }

    /// The next cards for this reader. `helpful` are subjects that fit what their own notes say is hard.
    func cards(
        _ taste: HadithTaste, helpful: [String], before: Set<Int>, count: Int = part, using chance: inout some RandomNumberGenerator
    ) -> [FeedCard] {
        let rest = open.filter { !before.contains($0.hadith.id) }
        let fresh = rest.filter { taste.seen[$0.hadith.id] == nil }
        let pool = fresh.count >= count * Self.room ? fresh : rest
        var scored = pool.map { (entry: $0, score: score($0, taste, helpful) + Self.luck(&chance)) }.sorted { $0.score > $1.score }
        var cards: [FeedCard] = []
        while cards.count < count, !scored.isEmpty {
            let last = cards.suffix(Self.apartBy).map(\.subject)
            let isOther = cards.count % Self.otherEach == Self.otherEach - 1
            func worth(_ index: Int) -> Float {
                let subjects = scored[index].entry.subjects
                let known = isOther ? subjects.filter { (taste.weights[$0] ?? 0) >= HadithTaste.noticed }.count : 0
                return scored[index].score - Self.repeats * Float(last.filter(subjects.contains).count) - Self.knownCosts * Float(known)
            }
            let worths = (0..<min(scored.count, Self.lookAt)).map { (index: $0, worth: worth($0)) }
            guard let next = worths.max(by: { $0.worth < $1.worth })?.index else { break }
            let entry = scored.remove(at: next).entry
            cards.append(FeedCard(id: entry.hadith.id, subject: name(entry, taste, last)))
        }
        return cards
    }

    private func score(_ entry: Entry, _ taste: HadithTaste, _ helpful: [String]) -> Float {
        let wanted = entry.subjects.reduce(Float(0)) { $0 + (taste.weights[$1] ?? 0) } / Float(entry.subjects.count).squareRoot()
        return wanted + (entry.subjects.contains(where: helpful.contains) ? Self.helps : 0) + (entry.isByHand ? Self.byHand : 0)
    }

    /// What the card says it is about: what this reader likes most of it, but not the same as on the last cards.
    private func name(_ entry: Entry, _ taste: HadithTaste, _ last: [String]) -> String {
        func worth(_ subject: String) -> Float { (taste.weights[subject] ?? 0) - (last.contains(subject) ? Self.repeats : 0) }
        return entry.subjects.reduce(entry.subjects[0]) { worth($1) > worth($0) ? $1 : $0 }
    }

    /// Large luck is rare, so that what fits stays in front and still never comes in the same order.
    private static func luck(_ chance: inout some RandomNumberGenerator) -> Float {
        Float(-log(-log(Double.random(in: 1e-6...1 - 1e-6, using: &chance)))) * luck
    }
}
