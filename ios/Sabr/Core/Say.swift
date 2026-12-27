import Foundation

/// The texts, in the language the user chose for Sabr. They come from the Android app's own files, so
/// both apps always say the same: see scripts/ios-strings.py.
enum Say {
    static func text(_ key: String, _ arguments: [CVarArg] = []) -> String {
        let format = Languages.words.localizedString(forKey: key, value: nil, table: nil)
        let text = arguments.isEmpty ? format : String(format: format, locale: Languages.locale, arguments: arguments)
        return Languages.spoken.isRightToLeft && (!arguments.isEmpty || beginsWithName(text)) ? rightToLeft + text : text
    }

    /// A sentence that begins with a name such as iPhone would be laid out from the left.
    static func beginsWithName(_ text: String) -> Bool {
        text.first(where: \.isLetter)?.isASCII == true && text.contains { $0.isLetter && !$0.isASCII }
    }

    /// iPhone closes every inserted word off from the rest. A text of nothing else, such as a sura and its
    /// ayah, then no longer says by itself that it runs from the right, so this mark says it.
    private static let rightToLeft = "\u{200F}"

    static func number(_ number: Int) -> String { number.formatted(.number.locale(Languages.locale)) }

    static func day(_ day: Date, _ style: Date.FormatStyle.DateStyle = .long, zone: TimeZone = .current) -> String {
        var form = Date.FormatStyle(date: style, time: .omitted, locale: Languages.locale)
        form.timeZone = zone
        return day.formatted(form)
    }

    /// A text that depends on how many there are. `arguments` begins with the count unless given.
    static func count(_ key: String, _ count: Int, _ arguments: [CVarArg]? = nil) -> String {
        let form = "\(key)#\(PluralForm.of(count, language: text("content_language")))"
        return text(form, arguments ?? [count])
    }
}

/// Which form of a word a number takes, by the rules of Unicode CLDR for the languages Sabr speaks.
enum PluralForm: String {
    case zero, one, two, few, many, other

    static func of(_ count: Int, language: String) -> PluralForm {
        guard language == "ar" else { return count == 1 ? .one : .other }
        switch (count, count % 100) {
        case (0, _): return .zero
        case (1, _): return .one
        case (2, _): return .two
        case (_, 3...10): return .few
        case (_, 11...99): return .many
        default: return .other
        }
    }
}

/// The window holds sculpted digits in the Latin, Arabic and Urdu forms.
enum Numerals {
    private static let arabicZero: UInt32 = 0x0660
    private static let urduZero: UInt32 = 0x06F0
    private static let urduOnly: ClosedRange<UInt32> = 0x06F4...0x06F7

    /// Any other digits become Latin ones, and whatever stands between hours and minutes becomes a colon.
    static func sculpted(_ text: String) -> String {
        String(String.UnicodeScalarView(text.unicodeScalars.compactMap { scalar -> Unicode.Scalar? in
            switch scalar.value {
            case 0x30...0x39, arabicZero...(arabicZero + 9), urduOnly: return scalar
            // The other Urdu digits look the same as the Arabic ones.
            case urduZero...(urduZero + 9): return Unicode.Scalar(arabicZero + scalar.value - urduZero)
            default:
                guard let value = scalar.properties.numericValue, scalar.properties.numericType == .decimal else { return ":" }
                return Unicode.Scalar(0x30 + UInt32(value))
            }
        }))
    }

    /// `number` in the digits of the user's language.
    static func sculpted(_ number: Int, locale: Locale = .current) -> String {
        sculpted(String(format: "%lld", locale: locale, number))
    }

    /// Only the hours and minutes of a clock time, without "AM", "PM" or direction marks around them.
    static func sculptedTime(_ clock: String) -> String {
        clock.split { !$0.isNumber }.map { sculpted(String($0)) }.joined(separator: ":")
    }
}
