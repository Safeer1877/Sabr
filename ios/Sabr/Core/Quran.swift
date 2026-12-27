import Foundation

struct Sura: Hashable {
    let number: Int
    let arabic: String, latin: String, english: String
    let isMeccan: Bool
    /// The number of its first ayah in the whole Qur'an, from 1.
    let first: Int
    let ayahs: Int

    var last: Int { first + ayahs - 1 }
}

/// The Qur'an as Tanzil publishes it, with its suras, its thirty parts and the 604 pages of the Madinah
/// mushaf. Every ayah has one number from 1 to 6236. The text is never changed, not even by a sign.
struct Quran {
    static let ayahs = 6_236
    static let pages = 604
    static let parts = 30
    private static let withoutOpening = 9
    private static let openingWords = 4

    let suras: [Sura]
    private let verses: [String]
    /// The first ayah of every page, and of every one of the thirty parts.
    private let pageStarts: [Int], juzStarts: [Int]
    private let prostrations: Set<Int>

    /// Nil when anything is missing, so that no ayah is ever left out.
    init?(text: String, divisions: String) {
        verses = Self.verses(text)
        let rows = divisions.cut("\n").map { $0.cut("\t") }
        var suras: [Sura] = [], first = 1
        for row in rows where row.first == "S" && row.count >= 6 {
            guard let count = Int(row[1]) else { return nil }
            suras.append(Sura(
                number: suras.count + 1, arabic: String(row[2]), latin: String(row[3]), english: String(row[4]),
                isMeccan: row.last == "Meccan", first: first, ayahs: count
            ))
            first += count
        }
        func starts(_ kind: Substring) -> [Int] {
            rows.filter { $0.first == kind }.compactMap { row in
                guard row.count > 2, let sura = Int(row[1]), let ayah = Int(row[2]), suras.indices.contains(sura - 1) else { return nil }
                return suras[sura - 1].first + ayah - 1
            }
        }
        pageStarts = starts("P")
        juzStarts = starts("J")
        prostrations = Set(starts("D"))
        self.suras = suras
        let isWhole = verses.count == Self.ayahs && first == Self.ayahs + 1
        guard isWhole, pageStarts.count == Self.pages, juzStarts.count == Self.parts else { return nil }
    }

    /// The words behind "sura|ayah|" in every line.
    static func verses(_ text: String) -> [String] {
        text.cut("\n").filter { $0.utf8.first.map { (48...57).contains($0) } ?? false }.map { line in
            String(line.cut("|", most: 2).last ?? "")
        }
    }

    /// The number of an ayah in the whole Qur'an.
    func number(sura: Int, ayah: Int) -> Int { suras[sura - 1].first + ayah - 1 }

    func sura(of ayah: Int) -> Sura { suras[Self.count(suras.map(\.first), upTo: ayah) - 1] }

    /// The place of an ayah inside its sura, from 1.
    func inSura(_ ayah: Int) -> Int { ayah - sura(of: ayah).first + 1 }

    /// How an ayah is written in a reference, such as 2:255.
    func reference(_ ayah: Int) -> String {
        let sura = sura(of: ayah)
        return "\(sura.number):\(ayah - sura.first + 1)"
    }

    /// The ayah of a reference such as 2:255, or nil when there is none.
    func ayah(_ reference: String) -> Int? {
        let numbers = reference.trimmingCharacters(in: .whitespaces)
            .split(omittingEmptySubsequences: true) { ":./- ".contains($0) }
        guard numbers.count == 2, numbers.allSatisfy({ $0.count <= 3 }), let sura = Int(numbers[0]), let ayah = Int(numbers[1]),
              suras.indices.contains(sura - 1), (1...suras[sura - 1].ayahs).contains(ayah) else { return nil }
        return number(sura: sura, ayah: ayah)
    }

    func page(of ayah: Int) -> Int { Self.count(pageStarts, upTo: ayah) }

    func juz(of ayah: Int) -> Int { Self.count(juzStarts, upTo: ayah) }

    func ayahs(ofPage page: Int) -> ClosedRange<Int> {
        pageStarts[page - 1]...(page < Self.pages ? pageStarts[page] - 1 : Self.ayahs)
    }

    /// The pages of one of the thirty parts.
    func pages(ofJuz juz: Int) -> ClosedRange<Int> {
        self.page(of: juzStarts[juz - 1])...(juz < Self.parts ? self.page(of: juzStarts[juz]) - 1 : Self.pages)
    }

    func isProstration(_ ayah: Int) -> Bool { prostrations.contains(ayah) }

    /// The words "In the name of Allah" that Tanzil writes before the first ayah of a sura, or nil.
    func opening(_ ayah: Int) -> String? {
        let sura = sura(of: ayah)
        guard ayah == sura.first, sura.number != 1, sura.number != Self.withoutOpening else { return nil }
        return verses[ayah - 1].cut(" ").prefix(Self.openingWords).joined(separator: " ")
    }

    /// The words of an ayah, without the opening that stands before it.
    func words(_ ayah: Int) -> String {
        let whole = verses[ayah - 1]
        guard opening(ayah) != nil else { return whole }
        return whole.cut(" ", most: Self.openingWords).last.map(String.init) ?? whole
    }

    /// How many words an ayah has. Signs are not words.
    func wordCount(_ ayah: Int) -> Int { wordEnds(words(ayah)).count }

    /// An ayah of so many words and signs is always shown in full.
    private static let short = 14
    /// The signs that allow the reader to pause: must, may as well not, may, and may as well.
    private static let pauses: Set<Unicode.Scalar> = ["\u{06D8}", "\u{06D6}", "\u{06DA}", "\u{06D7}"]

    /// Parts of an ayah of at most about `most` letters each, for a picture that cannot hold it whole. An ayah is
    /// only ever parted at a sign that allows the reader to pause, never at one that forbids it, and no word is
    /// left out.
    static func inParts(_ ayah: String, most: Int) -> [String] {
        let signs = Array(ayah.unicodeScalars), pauses = signs.indices.filter { Self.pauses.contains(signs[$0]) }.map { $0 + 1 }
        var parts: [Range<Int>] = [], from = 0
        while signs.count - from > most {
            let ahead = pauses.filter { $0 > from && $0 < signs.count }
            guard let end = ahead.last(where: { $0 - from <= most }) ?? ahead.first else { break }
            parts.append(from..<end)
            from = end
        }
        return (parts + [from..<signs.count]).map {
            String(String.UnicodeScalarView(signs[$0])).trimmingCharacters(in: .whitespaces)
        }
    }

    /// How an ayah begins, for a list. A long one ends only where the signs of the text allow a pause, so
    /// that no word is cut and no meaning is broken off. If there is no such place the whole ayah is shown.
    func beginning(_ ayah: Int) -> String {
        let parts = words(ayah).cut(" ")
        if parts.count <= Self.short { return parts.joined(separator: " ") }
        let pauses = parts.indices.filter { parts[$0].unicodeScalars.contains(where: Self.pauses.contains) }
        let end = pauses.last { $0 < Self.short } ?? pauses.first
        guard let end, end != parts.count - 1 else { return parts.joined(separator: " ") }
        return parts.prefix(end + 1).joined(separator: " ") + " …"
    }

    /// How many of `starts` are not after `ayah`.
    private static func count(_ starts: [Int], upTo ayah: Int) -> Int {
        var low = 0, high = starts.count
        while low < high {
            let middle = (low + high) / 2
            if starts[middle] <= ayah { low = middle + 1 } else { high = middle }
        }
        return low
    }
}

extension String {
    /// How a hadith or a meaning begins, for a list: the sentences that fit into about `most` letters. It never
    /// stops within a sentence, not even at a comma, because "there is no god" with the rest left out would say
    /// the opposite. A sentence that is longer is shown to its end.
    func beginning(_ most: Int) -> String {
        let signs = Array(unicodeScalars), marks = Set(".!?؟۔".unicodeScalars)
        // For the last few words it is not worth leaving anything out.
        guard signs.count > most + most / 3 else { return self }
        // Right before the space that follows a mark, behind any quotation mark or note.
        let ends = signs.indices.filter { marks.contains(signs[$0]) }.compactMap { mark -> Int? in
            var after = mark + 1
            while after < signs.count, !signs[after].properties.isAlphabetic, !signs[after].properties.isWhitespace { after += 1 }
            return after == signs.count || signs[after].properties.isWhitespace ? after : nil
        }
        guard let end = ends.last(where: { $0 <= most }) ?? ends.first, end < signs.count else { return self }
        var short = UnicodeScalarView()
        short.append(contentsOf: signs[..<end])
        return String(short) + " …"
    }
}

extension StringProtocol {
    /// Cuts at every `sign`, byte by byte. A vowel sign that stands after a space or a line end would
    /// otherwise make one letter of the two, and the cut would be missed.
    func cut(_ sign: Unicode.Scalar, most: Int = .max) -> [Substring] {
        String(self)[...].utf8.split(separator: UInt8(ascii: sign), maxSplits: most, omittingEmptySubsequences: false).map { Substring($0) }
    }
}

/// Finds a sura by its name, however it is spelled, and an ayah by its place, its words or its meaning.
struct QuranSearch {
    private static let most = 60

    private let quran: Quran
    private let topics: Topics
    private let arabic: SearchIndex
    private let meaning: SearchIndex?

    init(_ quran: Quran, plainText: String, meanings: [String]?, topics: Topics) {
        self.quran = quran
        self.topics = topics
        arabic = SearchIndex(Quran.verses(plainText))
        meaning = meanings.map(SearchIndex.init)
    }

    /// Ayahs that fit `question`: the ones chosen for its topic first, then those with its words.
    func ayahs(_ question: String) -> [Int] {
        if let one = quran.ayah(question) { return [one] }
        let chosen = topics.about(question).first?.ayahs.compactMap(quran.ayah) ?? []
        let wishes = topics.wishes(question)
        let isArabic = question.unicodeScalars.contains { (0x600...0x6FF).contains($0.value) }
        let found = (isArabic ? arabic.find(wishes) : []) + (meaning?.find(wishes) ?? [])
        return Array((chosen + found.map { $0 + 1 }).unique.prefix(Self.most))
    }
}

extension Quran {
    private static let longEnough = 4

    /// The suras whose name or number fits `question`. All of them when it is empty.
    func suras(named question: String) -> [Sura] {
        let wanted = question.trimmingCharacters(in: .whitespacesAndNewlines)
        if wanted.isEmpty { return suras }
        if let number = Int(wanted) { return suras.filter { $0.number == number } }
        let sound = Self.sound(wanted)
        guard sound.count >= 2 else { return [] }
        let names = suras.map { [Self.sound($0.latin), Self.sound($0.arabic)] }
        let exact = zip(suras, names).filter { sura, names in
            names.contains { $0.hasPrefix(sound) } || sura.english.localizedCaseInsensitiveContains(wanted)
        }
        if !exact.isEmpty { return exact.map(\.0) }
        guard sound.count >= Self.longEnough else { return [] }
        return zip(suras, names).filter { $0.1.contains { Self.isClose($0, sound) } }.map(\.0)
    }

    /// How a name sounds, so that Yaseen, Yasin and Ya-Sin, or Al-Mulk and mulk, are one.
    private static func sound(_ name: String) -> String {
        let leading = #"^((sura|surah|surat|سورة|سورہ)\s+)?((al|ar|as|at|ad|an|az|ash|adh|ath)[-\s]+|ال)?"#
        let forms: [Unicode.Scalar: Unicode.Scalar] = [
            "أ": "ا", "إ": "ا", "آ": "ا", "ى": "ي", "ی": "ي", "ة": "ه", "ہ": "ه", "ھ": "ه", "ک": "ك",
        ]
        let folded = name.decomposedStringWithCanonicalMapping.lowercased()
            .replacingOccurrences(of: leading, with: "", options: .regularExpression)
            .unicodeScalars.filter { $0.properties.generalCategory.isLetter }.map { forms[$0] ?? $0 }
        var sound = String(String.UnicodeScalarView(folded))
        for (written, heard) in [("ee", "i"), ("oo", "u"), ("ou", "u"), ("aw", "au"), ("q", "k"), ("dh", "d"), ("th", "t")] {
            sound = sound.replacingOccurrences(of: written, with: heard)
        }
        return sound.replacingOccurrences(of: #"(.)\1+"#, with: "$1", options: .regularExpression)
    }

    /// At most one letter is missing, added or different.
    private static func isClose(_ one: String, _ other: String) -> Bool {
        guard abs(one.count - other.count) <= 1 else { return false }
        let start = one.commonPrefix(with: other, options: .literal).count
        let rest = one.dropFirst(start), otherRest = other.dropFirst(start)
        return rest.dropFirst() == otherRest.dropFirst() || rest.dropFirst() == otherRest || rest == otherRest.dropFirst()
    }
}

extension Unicode.GeneralCategory {
    var isLetter: Bool {
        [.uppercaseLetter, .lowercaseLetter, .titlecaseLetter, .modifierLetter, .otherLetter].contains(self)
    }
}
