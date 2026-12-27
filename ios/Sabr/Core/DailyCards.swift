import Foundation

/// One card of the daily moment.
enum Card: Hashable {
    case ayah(Int), hadith(Int)
}

/// A few ayahs and hadiths for one day, and then it ends. It is not made to keep anyone scrolling: the
/// same day always has the same cards. What the user's own notes say is hard for them comes first.
enum DailyCards {
    static let count = 7
    private static let themes = 3
    private static let longest = 420
    private static let help: [Trigger: [String]] = [
        .alone: ["loneliness", "desire", "trust"],
        .tired: ["patience", "prayer", "gratitude"],
        .bored: ["time", "quran", "gratitude"],
        .stressed: ["worry", "trust", "patience"],
        .sad: ["sadness", "gratitude", "repentance"],
        .scrolling: ["time", "desire", "heart"],
    ]

    /// Not for every age, or not for every eye. Only whoever looks for them, or whose notes ask for them, finds them.
    private static let personal: Set = ["desire", "marriage", "alcohol"]
    private static let personalAyahs = ["2:187", "3:135"]

    /// These finish or begin a sentence that other ayahs carry. Whoever searches finds them where they belong; a
    /// card on its own shows only what is whole on its own.
    private static let partOfMore: Set = [
        "2:156", "2:184", "3:134", "25:28", "25:70", "42:37", "43:67", "71:10", "73:4", "89:27", "90:17", "103:1",
        "104:1", "113:5", "114:4",
    ]

    /// The topics that fit what someone's own notes say is hard for them.
    static func helpful(_ hardest: Trigger?) -> [String] { hardest.flatMap { help[$0] } ?? [] }

    static func of(_ day: Int, hardest: Trigger?, topics: Topics, quran: Quran, hadiths: Hadiths) -> [Card] {
        var chance = Chance(day)
        let keys = helpful(hardest), fitting = topics.all.filter { keys.contains($0.key) }
        // One theme fits the user's notes; the others change from day to day, and are for everybody.
        let others = topics.all.filter { !personal.contains($0.key) }
        let chosen = (fitting.shuffled(using: &chance).prefix(1) + others.shuffled(using: &chance)).unique.prefix(themes)
        let cards = chosen.map { topic -> [Card] in
            let ayahs = topic.ayahs.filter { !partOfMore.contains($0) }.compactMap(quran.ayah).filter { quran.words($0).count <= longest }
                .shuffled(using: &chance).map(Card.ayah)
            let sayings = topic.hadiths.filter { (hadiths[$0]?.text.count ?? .max) <= longest }
                .shuffled(using: &chance).map(Card.hadith)
            return inTurn([ayahs, sayings])
        }
        // One card of each theme in turn, so that no two in a row say the same.
        return Array(inTurn(cards).unique.prefix(count))
    }

    /// Everything that may stand on Home, which anyone who looks over a shoulder can read. The `chance` of each
    /// visit decides which comes first, so that Home greets with other words every time.
    static func forHome(topics: Topics, quran: Quran, hadiths: Hadiths, using chance: inout some RandomNumberGenerator) -> [Card] {
        let own = topics.all.filter { personal.contains($0.key) }, open = topics.all.filter { !personal.contains($0.key) }
        let ayahs = (own.flatMap(\.ayahs) + personalAyahs + partOfMore).compactMap(quran.ayah).map(Card.ayah)
        let kept = Set(ayahs + own.flatMap(\.hadiths).map(Card.hadith))
        let all = open.flatMap(\.ayahs).compactMap(quran.ayah).map(Card.ayah)
            + open.flatMap(\.hadiths).filter { hadiths[$0] != nil }.map(Card.hadith)
        return all.unique.filter { !kept.contains($0) }.shuffled(using: &chance)
    }

    /// The cards of the day, after the `first`, whose words were on Home when they were opened.
    static func after(_ first: Card?, _ cards: [Card]) -> [Card] { Array(([first].compactMap { $0 } + cards).unique.prefix(count)) }

    private static func inTurn(_ lists: [[Card]]) -> [Card] {
        (0..<(lists.map(\.count).max() ?? 0)).flatMap { place in lists.compactMap { $0.indices.contains(place) ? $0[place] : nil } }
    }
}

/// Always the same numbers for the same day.
struct Chance: RandomNumberGenerator {
    private var state: UInt64

    init(_ day: Int) { state = UInt64(bitPattern: Int64(day)) }

    mutating func next() -> UInt64 {
        state &+= 0x9E37_79B9_7F4A_7C15
        var mixed = state
        mixed = (mixed ^ (mixed >> 30)) &* 0xBF58_476D_1CE4_E5B9
        mixed = (mixed ^ (mixed >> 27)) &* 0x94D0_49BB_1331_11EB
        return mixed ^ (mixed >> 31)
    }
}
