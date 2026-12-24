import Foundation

/// What an ayah means in another language, with the translator's notes, exactly as they were published.
struct Rendering: Equatable {
    let text: String
    let notes: String
}

/// One translation in the list of the publisher, QuranEnc.
struct TranslationInfo: Hashable, Identifiable {
    let key: String, language: String
    let isRightToLeft: Bool
    let title: String

    var id: String { key }

    static func list(_ text: String) -> [TranslationInfo] {
        ReflectionLibrary.rows(text, fields: 4).map {
            TranslationInfo(key: $0[0], language: $0[1], isRightToLeft: $0[2] == "rtl", title: $0[3])
        }
    }
}

/// A whole translation, in the order of the ayahs.
struct Translation {
    private let renderings: [Rendering]

    /// Reads the file that QuranEnc publishes. Nil when it is not whole, so that no ayah is ever missing.
    init?(csv: String) {
        var renderings: [Rendering] = []
        for row in Csv.rows(csv) where row.count >= 5 {
            guard let number = Int(row[0]) else { continue }
            let text = row[3].trimmingCharacters(in: .whitespacesAndNewlines)
            guard number == renderings.count + 1, !text.isEmpty else { return nil }
            renderings.append(Rendering(text: text, notes: row[4].trimmingCharacters(in: .whitespacesAndNewlines)))
        }
        guard renderings.count == Quran.ayahs else { return nil }
        self.renderings = renderings
    }

    subscript(ayah: Int) -> Rendering { renderings[ayah - 1] }

    var texts: [String] { renderings.map(\.text) }
}

/// Tables with commas, where a field in quotes may hold commas, line breaks and doubled quotes.
enum Csv {
    static func rows(_ text: String) -> [[String]] {
        let quote = UInt8(ascii: "\""), comma = UInt8(ascii: ","), end = UInt8(ascii: "\n"), back = UInt8(ascii: "\r")
        let bytes = Array(text.utf8)
        var rows: [[String]] = [], row: [String] = [], field: [UInt8] = []
        var isQuoted = false, at = 0
        func close() {
            row.append(String(decoding: field, as: UTF8.self))
            field.removeAll(keepingCapacity: true)
        }
        while at < bytes.count {
            let byte = bytes[at]
            if isQuoted, byte == quote, at + 1 < bytes.count, bytes[at + 1] == quote {
                field.append(quote)
                at += 1
            } else if byte == quote {
                isQuoted.toggle()
            } else if isQuoted {
                field.append(byte)
            } else if byte == comma {
                close()
            } else if byte == end {
                close()
                rows.append(row)
                row = []
            } else if byte != back {
                field.append(byte)
            }
            at += 1
        }
        if !field.isEmpty || !row.isEmpty {
            close()
            rows.append(row)
        }
        return rows
    }
}
