import Foundation

/// A place between two words: `read` words of `ayah` are behind the reader.
struct WordPlace: Hashable, Comparable {
    let ayah: Int
    var read = 0

    static func < (one: WordPlace, other: WordPlace) -> Bool { (one.ayah, one.read) < (other.ayah, other.read) }
}

/// Where each word of an ayah ends, counted in UTF-16 as the text on the screen is. A sign that stands
/// alone, such as one that asks for a pause, belongs to the word before it, or to the first word when
/// nothing is before it.
func wordEnds(_ ayah: String) -> [Int] {
    let units = Array(ayah.utf16)
    var ends: [Int] = [], start = 0
    while start < units.count {
        let end = units[start...].firstIndex { $0 == 0x20 || $0 == 0xA0 } ?? units.count
        if units[start..<end].contains(where: { Unicode.Scalar($0)?.properties.generalCategory.isLetter == true }) {
            ends.append(end)
        } else if !ends.isEmpty {
            ends[ends.count - 1] = end
        }
        start = end + 1
    }
    return ends
}

/// Remembers which words the light really went over, so that a page counts when it was read and not when
/// its last line was tapped. The light may skip a line's worth of words, because a finger is not exact.
/// Whatever lies in a longer jump was not read.
struct ReadingTrail {
    /// About two lines of the mushaf.
    static let longestStep = 24
    static let enough: Float = 0.8
    private static let almost: Float = 0.96

    private let quran: Quran
    private var seen: [Int: IndexSet] = [:]

    init(_ quran: Quran) { self.quran = quran }

    /// The reader comes back to a place they had reached before, so what stands before it on the page was read.
    mutating func resume(at place: WordPlace) {
        mark(WordPlace(ayah: quran.ayahs(ofPage: quran.page(of: place.ayah)).lowerBound), place)
    }

    mutating func move(from: WordPlace, to: WordPlace) {
        if to > from, wordsBetween(from, to) <= Self.longestStep { mark(from, to) }
    }

    /// The whole ayah was heard while the reader followed it.
    mutating func hear(_ ayah: Int) { mark(WordPlace(ayah: ayah), WordPlace(ayah: ayah, read: quran.wordCount(ayah))) }

    /// How much of a page was read, from 0 to 1. It is full once nearly all of it and its last word were.
    func share(_ page: Int) -> Float {
        guard let words = seen[page] else { return 0 }
        let all = quran.ayahs(ofPage: page).reduce(0) { $0 + quran.wordCount($1) }
        let share = Float(words.count) / Float(all)
        return words.contains(all - 1) && share >= Self.enough ? 1 : min(share, Self.almost)
    }

    /// The page is given back, to be read anew.
    mutating func clear(_ page: Int) { seen[page] = nil }

    private mutating func mark(_ from: WordPlace, _ to: WordPlace) {
        guard from.ayah <= to.ayah else { return }
        for ayah in from.ayah...to.ayah {
            let first = ayah == from.ayah ? from.read : 0
            let last = ayah == to.ayah ? to.read : quran.wordCount(ayah)
            guard last > first else { continue }
            let page = quran.page(of: ayah)
            let before = (quran.ayahs(ofPage: page).lowerBound..<ayah).reduce(0) { $0 + quran.wordCount($1) }
            seen[page, default: IndexSet()].insert(integersIn: before + first..<before + last)
        }
    }

    /// Stops counting once it is more than the light may skip.
    private func wordsBetween(_ from: WordPlace, _ to: WordPlace) -> Int {
        if from.ayah == to.ayah { return to.read - from.read }
        var words = quran.wordCount(from.ayah) - from.read, ayah = from.ayah + 1
        while ayah < to.ayah, words <= Self.longestStep {
            words += quran.wordCount(ayah)
            ayah += 1
        }
        return words + to.read
    }
}

/// How fast the light goes on by itself, in words a minute: from someone learning to a fluent reader.
enum ReadingPace: Int, Codable, CaseIterable {
    case slowest = 30, slow = 50, middle = 75, fast = 105, fastest = 150

    private static let usualLetters = 4.2, shortWord = 0.35, longestWord = 2.2

    /// How long the light rests on a word. Long words take longer, and an ayah ends with a breath.
    func seconds(letters: Int, isLast: Bool) -> Double {
        let weight = min(Self.shortWord + Double(letters) / Self.usualLetters * (1 - Self.shortWord), Self.longestWord)
        return 60 / Double(rawValue) * (weight + (isLast ? 1 : 0))
    }

    func moved(by step: Int) -> ReadingPace {
        let all = Self.allCases, at = (all.firstIndex(of: self) ?? 0) + step
        return all[min(max(at, 0), all.count - 1)]
    }
}
