import Foundation

struct Verse: Equatable {
    let reference: String
    let arabic: String
    let meaning: String
}

struct Remembrance: Equatable {
    let arabic: String
    let transliteration: String
    let meaning: String
}

struct ReflectionLibrary {
    let verses: [Verse]
    let remembrances: [Remembrance]

    static let bundled = ReflectionLibrary(
        verses: rows(named: "reflections").map { Verse(reference: $0[0], arabic: $0[1], meaning: $0[2]) },
        remembrances: rows(named: "remembrances").map { Remembrance(arabic: $0[0], transliteration: $0[1], meaning: $0[2]) }
    )

    static func parse(_ text: String) -> [[String]] {
        text.split(separator: "\n")
            .filter { !$0.hasPrefix("#") && !$0.trimmingCharacters(in: .whitespaces).isEmpty }
            .map { $0.split(separator: "\t", omittingEmptySubsequences: false).map(String.init) }
            .filter { $0.count >= 3 }
    }

    private static func rows(named name: String) -> [[String]] {
        guard
            let url = Bundle.main.url(forResource: name, withExtension: "tsv"),
            let text = try? String(contentsOf: url, encoding: .utf8)
        else { return [] }
        return parse(text)
    }
}
