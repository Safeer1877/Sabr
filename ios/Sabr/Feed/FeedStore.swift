import Foundation

/// What the feed has learned about the user, sealed like the diary.
@MainActor
final class TasteStore: ObservableObject {
    private static let pause: UInt64 = 1_000_000_000

    @Published private var kept: Kept<HadithTaste>
    private var saving: Task<Void, Never>?

    init(_ file: SealedFile<HadithTaste>? = nil) {
        let file = file ?? SealedFile("taste", keys: KeychainSigningKeyProvider(service: "app.sabr.taste", account: "aes"))
        kept = Kept(file, empty: HadithTaste())
    }

    var taste: HadithTaste { kept.value }

    /// Tries again if the phone was still locked when Sabr started.
    func wake() { if !kept.isRead { save() } }

    func change(_ edit: @escaping (inout HadithTaste) -> Void) {
        kept.change(edit)
        saving?.cancel()
        saving = Task {
            try? await Task.sleep(nanoseconds: Self.pause)
            if !Task.isCancelled { save() }
        }
    }

    func save() {
        saving?.cancel()
        saving = nil
        kept.save()
    }
}

/// The cards of one visit, in the order they come. `scenes` says what lives behind each of them.
struct Feed {
    let hadiths: Hadiths
    let language: String
    var cards: [FeedCard] { didSet { scenes = SceneKind.of(cards) } }
    var hasMore: Bool
    private(set) var scenes: [SceneKind]

    init(_ hadiths: Hadiths, _ cards: [FeedCard], _ language: String, hasMore: Bool) {
        self.hadiths = hadiths
        self.cards = cards
        self.language = language
        self.hasMore = hasMore
        scenes = SceneKind.of(cards)
    }
}

/// Puts the feed together, and lets it learn from what the user does with it. All of it stays on the phone.
@MainActor
final class FeedStore: ObservableObject {
    /// Every need there is, in the order they are shown.
    static let allNeeds = Subjects(bundledText("subjects.tsv"), topics: Topics("")).all

    /// What was chosen on the place of the hadiths. Empty means: whatever fits this user.
    @Published var needs: Set<String> = []
    @Published private(set) var feed: Feed?

    private let books: BookLibrary
    private let tastes: TasteStore
    private let journeys: JourneyStore
    /// The cards that were already there, on this visit.
    private var shown: Set<Int> = []
    private var job: Task<Void, Never>?

    init(_ books: BookLibrary, _ tastes: TasteStore, _ journeys: JourneyStore) {
        self.books = books
        self.tastes = tastes
        self.journeys = journeys
    }

    /// Begins anew with what is chosen now.
    func open(_ language: String) {
        job?.cancel()
        job = nil
        shown = []
        feed = nil
        let chosen = Self.allNeeds.filter(needs.contains), today = Day.today
        if !chosen.isEmpty { tastes.change { $0.learn(chosen, .chosen, today: today) } }
        add(language)
    }

    /// Puts it together when nobody has yet.
    func keep(_ language: String) { if feed?.language != language, job == nil { open(language) } }

    func more() { if let feed { add(feed.language) } }

    private func add(_ language: String) {
        guard job == nil else { return }
        let needs = Self.allNeeds.filter(needs.contains), taste = tastes.taste, before = shown
        let helpful = DailyCards.helpful(journeys.journey.usualTrigger())
        job = Task {
            let engine = await books.feed(language)
            // Away from the screen, because hundreds of hadiths are weighed for it.
            let (next, hasMore) = await Task.detached(priority: .userInitiated) {
                var chance = SystemRandomNumberGenerator()
                func cards(_ before: Set<Int>, _ count: Int) -> [FeedCard] {
                    needs.isEmpty
                        ? engine.cards(taste, helpful: helpful, before: before, count: count, using: &chance)
                        : engine.cards(for: needs, taste, before: before, count: count)
                }
                let next = cards(before, HadithFeed.part)
                return (next, !cards(before.union(next.map(\.id)), 1).isEmpty)
            }.value
            if Task.isCancelled { return }
            shown.formUnion(next.map(\.id))
            feed = Feed(engine.hadiths, (feed?.cards ?? []) + next, language, hasMore: hasMore)
            job = nil
        }
    }

    func learn(_ card: FeedCard, _ signal: Signal) {
        guard let language = feed?.language else { return }
        Task {
            let subjects = (await books.feed(language).subjects(of: card.id) + [card.subject]).unique, today = Day.today
            tastes.change { $0.learn(subjects, signal, today: today) }
        }
    }

    func saw(_ card: FeedCard) {
        let today = Day.today
        tastes.change { $0.see(card.id, today: today) }
    }

    func toggleLike(_ card: FeedCard) {
        if !tastes.taste.liked.contains(card.id) { learn(card, .liked) }
        tastes.change { $0.toggleLike(card.id) }
    }

    /// Takes the card away, and with it the others about the same that would still have come. Whoever chose
    /// the subject keeps those others.
    func less(_ card: FeedCard) {
        learn(card, .notNow)
        guard let cards = feed?.cards, let at = cards.firstIndex(of: card) else { return }
        feed?.cards = cards.enumerated().filter { index, other in
            index < at || other != card && (other.subject != card.subject || needs.contains(card.subject))
        }.map(\.element)
    }

    /// What the time on a card says. In between it says nothing.
    nonisolated static func looked(at hadith: Hadith, for seconds: Double) -> Signal? {
        let needed = Double(hadith.text.utf16.count) * 0.038
        // Much longer than it takes to read means that the phone was put away with the card still open.
        if seconds > needed, seconds < needed * 5 + 60 { return .read }
        return seconds < 1.3 ? .passed : nil
    }
}
