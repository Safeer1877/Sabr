import Foundation

/// The cities bundled with Sabr, so prayer times need neither the internet nor the location
/// permission. Each line is `name, spellings, country, latitude, longitude, time zone`, tab
/// separated, largest city first. `scripts/build-cities.py` folds the spellings beforehand, so the
/// text is searched as it is and only the cities that are found are taken apart.
struct CityDirectory {
    private let text: NSString

    var count: Int { (text as String).utf8.reduce(0) { $0 + ($1 == 10 ? 1 : 0) } }

    init(_ text: String) {
        let whole = text as NSString
        let firstLine = whole.hasPrefix("#") ? NSMaxRange(whole.lineRange(for: NSRange(location: 0, length: 0))) : 0
        self.text = whole.substring(from: firstLine) as NSString
    }

    func search(_ query: String, limit: Int = 8) -> [City] {
        let wanted = Self.fold(query)
        guard !wanted.isEmpty else { return [] }
        let starts = lines(with: "|" + wanted, limit: limit)
        guard starts.count < limit else { return starts.compactMap(city) }
        // A line can hold both, so ask for enough to fill the list without the repeats.
        let contains = lines(with: " " + wanted, limit: limit + starts.count).filter { !starts.contains($0) }
        return (starts + contains).prefix(limit).compactMap(city)
    }

    /// The largest cities that share the phone's time zone: a good first guess to offer.
    func inTimeZone(_ zone: String, limit: Int = 8) -> [City] {
        lines(with: "\t" + zone + "\n", limit: limit).compactMap(city)
    }

    private func lines(with part: String, limit: Int) -> [NSRange] {
        var found: [NSRange] = []
        var from = 0
        while found.count < limit {
            let hit = text.range(of: part, options: .literal, range: NSRange(location: from, length: text.length - from))
            guard hit.location != NSNotFound else { break }
            let line = text.lineRange(for: NSRange(location: hit.location, length: 0))
            found.append(line)
            from = NSMaxRange(line)
        }
        return found
    }

    private func city(_ line: NSRange) -> City? {
        let fields = text.substring(with: line).trimmingCharacters(in: .newlines).components(separatedBy: "\t")
        guard fields.count == 6, let latitude = Double(fields[3]), let longitude = Double(fields[4]) else { return nil }
        return City(name: fields[0], countryCode: fields[2], latitude: latitude, longitude: longitude, timeZone: fields[5])
    }

    /// Arabic, Urdu and Persian keyboards type different letters for the same sound; treat them as one.
    private static let sameLetters: [Unicode.Scalar: Unicode.Scalar] = [
        "\u{06C1}": "\u{0647}", "\u{06BE}": "\u{0647}", "\u{06D5}": "\u{0647}", "\u{0629}": "\u{0647}",
        "\u{06CC}": "\u{064A}", "\u{0649}": "\u{064A}", "\u{06A9}": "\u{0643}",
    ]

    /// Must match `fold` in `scripts/build-cities.py`.
    static func fold(_ text: String) -> String {
        var folded = String.UnicodeScalarView()
        for scalar in text.trimmingCharacters(in: .whitespaces).lowercased().decomposedStringWithCompatibilityMapping.unicodeScalars {
            switch scalar.properties.generalCategory {
            case .nonspacingMark, .spacingMark, .enclosingMark: continue
            default: folded.append(sameLetters[scalar] ?? scalar)
            }
        }
        return String(folded)
    }
}
