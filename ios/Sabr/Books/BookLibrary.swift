import Foundation

/// The Qur'an, its translations and the hadiths. All of it is in the app and works without internet;
/// further translations are fetched from their publisher when the user asks for one. Each book is read
/// once, away from the screen, the first time it is opened.
actor BookLibrary {
    /// The explanation in Arabic, which has the same form as a translation.
    static let explanation = "arabic_moyassar"
    private static let bundled: Set<String> = ["english_saheeh", "urdu_junagarhi", explanation]
    private static let languages = ["en", "ar", "ur"]
    private static let most: Int64 = 40 * 1_024 * 1_024
    private static let folder = URL.applicationSupportDirectory.appending(path: "translations")

    /// Everything QuranEnc publishes, in the order of its list.
    static let offered = TranslationInfo.list(bundledText("translations.tsv"))

    private lazy var openedQuran = Quran(text: bundledText("uthmani.txt"), divisions: bundledText("divisions.tsv"))
    private(set) lazy var topics = Topics(bundledText("topics.tsv"))
    private var openedTranslations: [String: Translation] = [:]
    private var openedHadiths: [String: Hadiths] = [:]
    private var openedFeed: (language: String, feed: HadithFeed)?
    /// The index of a whole translation is large, so only the one in use is kept.
    private var openedSearch: (key: String?, search: QuranSearch)?

    func quran() -> Quran? { openedQuran }

    /// What someone who uses Sabr in `language` reads under the Arabic, until they choose.
    static func usual(_ language: String) -> String? {
        switch language {
        case "ar": return nil
        case "ur": return "urdu_junagarhi"
        default: return "english_saheeh"
        }
    }

    /// Whether a translation can be read without internet.
    nonisolated static func isHere(_ key: String) -> Bool { bundled.contains(key) || FileManager.default.fileExists(atPath: file(key).path) }

    nonisolated static func canRemove(_ key: String) -> Bool { !bundled.contains(key) && isHere(key) }

    /// The translation with `key`, or nil when it is not on the phone or its file is damaged.
    func translation(_ key: String) -> Translation? {
        if let opened = openedTranslations[key] { return opened }
        let text = Self.bundled.contains(key) ? bundledText("\(key).csv") : try? String(contentsOf: Self.file(key), encoding: .utf8)
        guard let translation = text.flatMap(Translation.init(csv:)) else { return nil }
        // Two are enough: the one that is read, and the explanation.
        if openedTranslations.count > 1 { openedTranslations = openedTranslations.filter { $0.key == Self.explanation } }
        openedTranslations[key] = translation
        return translation
    }

    func hadiths(_ language: String) -> Hadiths {
        let language = Self.known(language)
        if let opened = openedHadiths[language] { return opened }
        let hadiths = Hadiths(bundledText("\(language).tsv"), topics: topics)
        // Two are enough: the one that is read, and the Arabic for a picture.
        if openedHadiths.count > 1 { openedHadiths = [:] }
        openedHadiths[language] = hadiths
        return hadiths
    }

    /// What puts hadiths together for one reader.
    func feed(_ language: String) -> HadithFeed {
        if let openedFeed, openedFeed.language == language { return openedFeed.feed }
        let feed = HadithFeed(hadiths(language), topics, Subjects(bundledText("subjects.tsv"), topics: topics))
        openedFeed = (language, feed)
        return feed
    }

    func find(hadith question: String, _ language: String) -> [Hadith] { hadiths(language).find(question) }

    func lesson(_ language: String, id: Int) -> HadithLesson? {
        guard let url = Bundle.main.url(forResource: "\(Self.known(language))-more", withExtension: "tsv"),
              let file = try? Data(contentsOf: url, options: .mappedIfSafe) else { return nil }
        return Hadiths.lesson(in: file, id: id)
    }

    func find(ayah question: String, translation key: String?) -> [Int] {
        guard let quran = openedQuran else { return [] }
        if openedSearch == nil || openedSearch?.key != key {
            let meanings = key.flatMap(translation)?.texts
            openedSearch = (key, QuranSearch(quran, plainText: bundledText("clean.txt"), meanings: meanings, topics: topics))
        }
        return openedSearch?.search.ayahs(question) ?? []
    }

    /// The cards of `day`, always the same ones.
    func cards(_ day: Int, hardest: Trigger?, _ language: String) -> [Card] {
        guard let quran = openedQuran else { return [] }
        return DailyCards.of(day, hardest: hardest, topics: topics, quran: quran, hadiths: hadiths(language))
    }

    /// What may stand on Home, in another order for every `visit`.
    func homeCards(_ visit: Int, _ language: String) -> [Card] {
        guard let quran = openedQuran else { return [] }
        var chance = Chance(visit)
        return DailyCards.forHome(topics: topics, quran: quran, hadiths: hadiths(language), using: &chance)
    }

    /// Fetches the newest version of a translation from its publisher.
    func fetch(_ key: String, onPart: @escaping @Sendable (Int) -> Void) async throws {
        let list = URL.cachesDirectory.appending(path: "translations.json")
        try await Web.save("https://quranenc.com/api/v1/translations/list", as: list, most: Self.most)
        let offered = try JSONDecoder().decode(Offer.self, from: Data(contentsOf: list)).translations
        guard let address = offered.first(where: { $0.key == key })?.csv_url else { throw WebError.notAsked }
        let next = Self.folder.appending(path: "\(key).new")
        try await Web.save(address, as: next, most: Self.most, onPart: onPart)
        defer { try? FileManager.default.removeItem(at: next) }
        guard Translation(csv: try String(contentsOf: next, encoding: .utf8)) != nil else { throw WebError.brokeOff }
        remove(key)
        try FileManager.default.moveItem(at: next, to: Self.file(key))
    }

    func remove(_ key: String) {
        try? FileManager.default.removeItem(at: Self.file(key))
        openedTranslations[key] = nil
        if openedSearch?.key == key { openedSearch = nil }
    }

    private struct Offer: Decodable {
        struct One: Decodable {
            let key: String
            let csv_url: String?
        }

        let translations: [One]
    }

    private static func file(_ key: String) -> URL { folder.appending(path: "\(key).csv") }

    private static func known(_ language: String) -> String { languages.contains(language) ? language : languages[0] }
}
