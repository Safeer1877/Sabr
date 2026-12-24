import Foundation

/// A meaning in the languages Sabr speaks. Arabic readers need none, so it is nil for them.
struct Meaning: Equatable {
    let english: String
    let urdu: String

    func inLanguage(_ language: String) -> String? {
        switch language {
        case "ar": return nil
        case "ur": return urdu
        default: return english
        }
    }
}

struct Verse: Equatable {
    let reference: String
    let arabic: String
    let meaning: Meaning
}

struct Remembrance: Equatable {
    let arabic: String
    let transliteration: String
    let meaning: Meaning

    /// Its name in the user's record.
    var key: String { Practice.key(transliteration) }
}

/// One morning or evening remembrance, said `times` times.
struct Dhikr: Equatable {
    let isForMorning: Bool, isForEvening: Bool
    let times: Int
    let arabic: String, transliteration: String
    let meaning: Meaning
    let source: String
}

/// The verses and remembrances, read from the same files as on Android. Nothing here is ever typed by hand.
struct ReflectionLibrary {
    let verses: [Verse]
    let remembrances: [Remembrance]
    let adhkar: [Dhikr]

    static let bundled = ReflectionLibrary(
        verses: bundledText("reflections.tsv"), remembrances: bundledText("remembrances.tsv"), adhkar: bundledText("adhkar.tsv")
    )

    init(verses: String, remembrances: String, adhkar: String) {
        self.verses = Self.rows(verses, fields: 4).map {
            Verse(reference: $0[0], arabic: $0[1], meaning: Meaning(english: $0[2], urdu: $0[3]))
        }
        self.remembrances = Self.rows(remembrances, fields: 4).map {
            Remembrance(arabic: $0[0], transliteration: $0[1], meaning: Meaning(english: $0[2], urdu: $0[3]))
        }
        self.adhkar = Self.rows(adhkar, fields: 6).compactMap { row in
            guard let times = Int(row[1]) else { return nil }
            return Dhikr(
                isForMorning: row[0] != "evening", isForEvening: row[0] != "morning", times: times,
                arabic: row[2], transliteration: row[3], meaning: Meaning(english: row[4], urdu: row[4]), source: row[5]
            )
        }
    }

    func at(_ place: BeadPlace) -> Remembrance { remembrances[place.remembrance % remembrances.count] }

    /// The remembrance that `dhikr` begins with, so that it counts in the same record. The longest one that fits.
    func remembrance(in dhikr: Dhikr) -> Remembrance? {
        let whole = Self.letters(dhikr.arabic)
        return remembrances.filter { whole.hasPrefix(Self.letters($0.arabic)) }.max { $0.arabic.count < $1.arabic.count }
    }

    /// Only the letters, because sources mark vowels differently.
    private static func letters(_ text: String) -> String {
        let alifs: Set<Unicode.Scalar> = ["أ", "إ", "آ", "ٱ"]
        return String(String.UnicodeScalarView(
            text.unicodeScalars.filter { $0.properties.generalCategory == .otherLetter }.map { alifs.contains($0) ? "ا" : $0 }
        ))
    }

    static func rows(_ text: String, fields: Int) -> [[String]] {
        text.split(whereSeparator: \.isNewline)
            .filter { !$0.hasPrefix("#") }
            .map { $0.split(separator: "\t", omittingEmptySubsequences: false).map(String.init) }
            .filter { $0.count == fields }
    }
}

/// A plain text file that comes with the app. Empty if it is missing, which the tests rule out.
func bundledText(_ file: String) -> String {
    Bundle.main.url(forResource: file, withExtension: nil).flatMap { try? String(contentsOf: $0, encoding: .utf8) } ?? ""
}

extension String {
    /// A sign where to pause belongs to the word before it, so a line must never begin with one. The
    /// text itself is not touched.
    var keepingMarks: String {
        replacingOccurrences(of: " (?=[\u{06D6}-\u{06DC}])", with: "\u{00A0}", options: .regularExpression)
    }
}
