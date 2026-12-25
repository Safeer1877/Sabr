import Foundation

/// What goes with the reader from word to word.
enum Guide: String, Codable, CaseIterable {
    /// The light follows the finger.
    case finger
    /// The light goes on by itself, as fast as the reader likes.
    case itself
    case none
}

/// How the user likes to read. A matter of taste only, so nothing here is secret or protected.
struct ReaderLook: Codable, Equatable {
    static let none = "none"
    /// The sizes of the Arabic, from fine to very large.
    static let sizes: [Double] = [23, 27, 32, 38, 46]

    /// One of `sizes`.
    var size = 1
    /// The translation under every ayah, `none`, or nil for the one that suits the language of the app.
    var translation: String?
    var reciter = Reciter.husary
    var guide = Guide.finger
    var pace = ReadingPace.middle
    /// Pages that are turned like those of a book, instead of one long page.
    var turnsPages = false
    /// The reader has once drawn the light along a line, so nobody needs to tell them.
    var knowsLight = false

    var points: Double { Self.sizes[min(Self.sizes.count - 1, max(0, size))] }

    /// The translation to show, or nil for the Arabic alone.
    var shown: String? {
        translation == Self.none ? nil : translation ?? BookLibrary.usual(Say.text("content_language"))
    }
}

// What an older Sabr wrote knows nothing of what came later, and must still be read.
extension ReaderLook {
    init(from decoder: Decoder) throws {
        self.init()
        let kept = try decoder.container(keyedBy: CodingKeys.self)
        size = try kept.decodeIfPresent(Int.self, forKey: .size) ?? size
        translation = try kept.decodeIfPresent(String.self, forKey: .translation)
        reciter = try kept.decodeIfPresent(Reciter.self, forKey: .reciter) ?? reciter
        guide = try kept.decodeIfPresent(Guide.self, forKey: .guide) ?? guide
        pace = try kept.decodeIfPresent(ReadingPace.self, forKey: .pace) ?? pace
        turnsPages = try kept.decodeIfPresent(Bool.self, forKey: .turnsPages) ?? turnsPages
        knowsLight = try kept.decodeIfPresent(Bool.self, forKey: .knowsLight) ?? knowsLight
    }
}

/// The Qur'an as the user reads it now.
struct OpenBook {
    let quran: Quran
    /// The key of the translation under the ayahs, or nil when only the Arabic is wanted.
    let shown: String?
    let translation: Translation?
    /// What an ayah means where only a few of them are shown, even for those who read the Arabic alone.
    let meaning: Translation?
    /// What is searched through beside the Arabic.
    let meaningKey: String
    /// Whose work `meaning` is.
    let credit: String?
    /// For readers of Arabic, who need no translation.
    let explanation: Translation?
}

/// How the first of today's cards begins: enough to want to read on, and never cut within a sentence.
struct WordsOfToday: Equatable {
    fileprivate static let letters = 100
    /// More than this does not fit between the days and the button.
    fileprivate static let most = 135

    let text: String
    let source: String
    let isQuran: Bool
}

/// Where the user is in the books: how they read, the sura or ayah that is open, and what is coming in.
@MainActor
final class ReaderStore: ObservableObject {
    enum Download: Equatable { case coming(Int), failed }

    @Published var look: ReaderLook { didSet { defaults.set(try? JSONEncoder().encode(look), forKey: "reader") } }
    /// Nil until it has been read from its files.
    @Published private(set) var book: OpenBook?
    @Published private(set) var downloads: [String: Download] = [:]
    @Published private(set) var wordsOfToday: WordsOfToday?
    /// The day and the translation that `wordsOfToday` belong to.
    private var chosenFor: [String] = []
    let books: BookLibrary
    private let defaults: UserDefaults

    init(_ books: BookLibrary = BookLibrary(), defaults: UserDefaults = .standard) {
        self.books = books
        self.defaults = defaults
        look = defaults.data(forKey: "reader").flatMap { try? JSONDecoder().decode(ReaderLook.self, from: $0) } ?? ReaderLook()
    }

    /// Opens the books, or changes the translation when another one was chosen.
    func open() async {
        let shown = look.shown, language = Say.text("content_language")
        if let book, book.shown == shown { return }
        guard let quran = await books.quran() else { return }
        let key = shown ?? BookLibrary.usual(language)
        var meaning: Translation?
        if let key { meaning = await books.translation(key) }
        let explanation = language == "ar" ? await books.translation(BookLibrary.explanation) : nil
        guard shown == look.shown else { return }
        book = OpenBook(
            quran: quran, shown: shown, translation: shown == nil ? nil : meaning, meaning: meaning,
            meaningKey: key ?? BookLibrary.explanation,
            credit: meaning == nil ? nil : BookLibrary.offered.first { $0.key == key }?.title, explanation: explanation
        )
    }

    /// Finds the first of today's cards that is short enough for Home.
    func chooseWordsOfToday(hardest: Trigger?) async {
        let language = Say.text("content_language"), day = Day.today
        guard let book, chosenFor != ["\(day)", book.meaningKey] else { return }
        chosenFor = ["\(day)", book.meaningKey]
        let cards = await books.homeCards(day, hardest: hardest, language), hadiths = await books.hadiths(language)
        for card in cards {
            let next: WordsOfToday?
            switch card {
            case .ayah(let ayah):
                let text = language == "ar" ? book.quran.beginning(ayah) : book.meaning?[ayah].text
                next = text.map { WordsOfToday(text: $0, source: book.quran.place(ayah), isQuran: language == "ar") }
            case .hadith(let id): next = hadiths[id].map { WordsOfToday(text: $0.text, source: $0.origin, isQuran: false) }
            }
            guard let next else { continue }
            // The numbers of notes that cannot be opened here would only disturb.
            let text = next.text.replacingOccurrences(of: #"\[\d+\]"#, with: "", options: .regularExpression)
                .beginning(WordsOfToday.letters)
            guard !text.isEmpty, text.unicodeScalars.count <= WordsOfToday.most else { continue }
            wordsOfToday = WordsOfToday(text: text, source: next.source, isQuran: next.isQuran)
            return
        }
        wordsOfToday = nil
    }

    /// Brings a translation to the phone and reads it from then on.
    func fetch(_ key: String) async {
        if case .coming = downloads[key] { return }
        downloads[key] = .coming(0)
        do {
            try await books.fetch(key) { part in Task { @MainActor in self.came(key, part) } }
            downloads[key] = nil
            look.translation = key
        } catch {
            downloads[key] = .failed
        }
    }

    private func came(_ key: String, _ part: Int) { if case .coming = downloads[key] { downloads[key] = .coming(part) } }

    func remove(_ key: String) async {
        if look.translation == key { look.translation = ReaderLook.none }
        await books.remove(key)
        objectWillChange.send()
    }
}
