import Foundation

/// The languages Sabr speaks. Each has its own name, so whoever landed in the wrong one finds the way back.
enum Language: String, CaseIterable {
    case english = "en", arabic = "ar", urdu = "ur"

    var ownName: String {
        switch self {
        case .english: return "English"
        case .arabic: return "العربية"
        case .urdu: return "اردو"
        }
    }

    var isRightToLeft: Bool { self != .english }
}

/// The language of Sabr alone. iPhone keeps it for each app and shows the same choice in its settings, but by
/// itself it would only count once Sabr is opened anew. So Sabr looks its words up in the right book itself.
enum Languages {
    private static let key = "AppleLanguages"

    private(set) static var spoken = Bundle.main.preferredLocalizations.first.flatMap(Language.init) ?? .english
    private(set) static var words = book(of: spoken)
    /// How numbers, dates and the names of countries are written.
    private(set) static var locale = Locale.current

    /// What was chosen for Sabr, or nil while it follows the phone.
    static func chosen(_ defaults: UserDefaults = .standard, app: String? = Bundle.main.bundleIdentifier) -> Language? {
        let own = app.flatMap(defaults.persistentDomain)?[key] as? [String]
        return own.flatMap(first)
    }

    static func choose(_ language: Language?, _ defaults: UserDefaults = .standard) {
        if let language { defaults.set([language.rawValue], forKey: key) } else { defaults.removeObject(forKey: key) }
        // Without a choice of its own, this is what the phone speaks.
        speak(language ?? defaults.stringArray(forKey: key).flatMap(first) ?? .english)
    }

    static func speak(_ language: Language) {
        spoken = language
        words = book(of: language)
        // The phone's own way to write, as long as it is in this language.
        let own = Locale.current
        locale = own.language.languageCode?.identifier == language.rawValue
            ? own : Locale(identifier: [language.rawValue, own.region?.identifier].compactMap { $0 }.joined(separator: "_"))
    }

    private static func first(_ wanted: [String]) -> Language? {
        Bundle.preferredLocalizations(from: Language.allCases.map(\.rawValue), forPreferences: wanted).first.flatMap(Language.init)
    }

    private static func book(of language: Language) -> Bundle {
        Bundle.main.path(forResource: language.rawValue, ofType: "lproj").flatMap(Bundle.init(path:)) ?? .main
    }
}
