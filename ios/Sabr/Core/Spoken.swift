import Foundation

/// How a hadith is taken apart for a card.
enum Spoken {
    private static let opening: Set<Unicode.Scalar> = ["“", "«"], closing: Set<Unicode.Scalar> = ["”", "»"]
    private static let either: Unicode.Scalar = "\""
    private static let sentenceEnds: Set<Unicode.Scalar> = [".", "!", "?", "؟", "۔"]
    private static let shortest = 8

    /// What is said in a hadith, between its quotation marks, so that a card can let it stand out from the
    /// names of those who passed it on. Empty when the text marks nothing.
    static func parts(_ text: String) -> [Range<String.Index>] {
        let signs = text.unicodeScalars
        var parts: [Range<String.Index>] = [], start: String.Index?
        for index in signs.indices {
            let sign = signs[index]
            if let from = start {
                guard closing.contains(sign) || sign == either else { continue }
                if signs.distance(from: from, to: index) >= shortest { parts.append(from..<signs.index(after: index)) }
                start = nil
            } else if opening.contains(sign) || sign == either {
                start = index
            }
        }
        return parts
    }

    /// Parts of `text` of at most about `most` letters each, which end only where a sentence ends.
    static func inParts(_ text: String, most: Int) -> [String] {
        var parts: [String] = []
        var rest = Array(text.trimmingCharacters(in: .whitespacesAndNewlines).unicodeScalars)[...]
        while rest.count > most {
            let ends = rest.indices.filter { sentenceEnds.contains(rest[$0]) || rest[$0] == "\n" }
                .map { behind($0, in: rest) }.filter { $0 < rest.endIndex }
            guard let end = ends.last(where: { $0 - rest.startIndex <= most }) ?? ends.first else { break }
            parts.append(string(rest[..<end]))
            rest = rest[end...].drop { $0.properties.isWhitespace }
        }
        return rest.isEmpty ? parts : parts + [string(rest)]
    }

    private static func string(_ signs: ArraySlice<Unicode.Scalar>) -> String {
        String(String.UnicodeScalarView(signs)).trimmingCharacters(in: .whitespacesAndNewlines)
    }

    /// The place after a mark and after the quotation marks and brackets that close with it.
    private static func behind(_ mark: Int, in text: ArraySlice<Unicode.Scalar>) -> Int {
        var after = mark + 1
        while after < text.endIndex, closes(text[after]) { after += 1 }
        return after
    }

    private static func closes(_ sign: Unicode.Scalar) -> Bool {
        let kind = sign.properties.generalCategory
        return !kind.isLetter && kind != .decimalNumber && !sign.properties.isWhitespace && !opening.contains(sign)
    }
}
