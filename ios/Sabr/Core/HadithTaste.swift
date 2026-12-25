import Foundation

/// What the user did with a card, and how much it says about what they are looking for.
enum Signal {
    case liked, kept, shared
    /// The reader chose this need themselves. Nothing else says so plainly what they are looking for.
    case chosen
    /// The explanation was opened.
    case opened
    /// It was on the screen for as long as it takes to read.
    case read
    case passed, notNow

    var weight: Float {
        switch self {
        case .liked: return 1
        case .kept, .shared: return 1.2
        case .chosen: return 0.8
        case .opened: return 0.5
        case .read: return 0.25
        case .passed: return -0.12
        case .notNow: return -1.5
        }
    }
}

/// What the feed has learned about one reader. It is kept on the phone only, the reader can see it, and it
/// can be forgotten at once. What was learned long ago fades, so that nobody is held to what they were.
struct HadithTaste: Codable, Equatable {
    /// A single heart is enough to be shown as something the reader likes.
    static let noticed: Float = 0.4
    static let strongest: Float = 6
    /// A hadith about many things says less about each of them, but not nothing.
    private static let mostShared = 3
    private static let mostSeen = 1_200
    private static let eachDay: Float = 0.97, trace: Float = 0.02

    /// How much each subject is wanted: more than 0 for more of it, less than 0 for less.
    private(set) var weights: [String: Float] = [:]
    /// The hadiths that were on the screen, and on which day last.
    private(set) var seen: [Int: Int] = [:]
    private(set) var liked: Set<Int> = []
    /// Whether the feed may learn at all.
    var isLearning = true
    /// The day up to which what was learned has faded.
    private(set) var day = 0

    init(liked: Set<Int> = [], isLearning: Bool = true, seen: [Int: Int] = [:], weights: [String: Float] = [:], day: Int = 0) {
        self.weights = weights
        self.day = day
        self.liked = liked
        self.isLearning = isLearning
        self.seen = seen
    }

    /// What the reader likes most, the dearest first.
    var dearest: [String] {
        weights.filter { $0.value >= Self.noticed }.sorted { ($1.value, $0.key) < ($0.value, $1.key) }.map(\.key)
    }

    mutating func learn(_ subjects: [String], _ signal: Signal, today: Int) {
        guard isLearning, !subjects.isEmpty else { return }
        let each = signal.weight / Float(min(subjects.count, Self.mostShared))
        fade(to: today)
        for subject in subjects {
            weights[subject] = min(max((weights[subject] ?? 0) + each, -Self.strongest), Self.strongest)
        }
    }

    mutating func see(_ id: Int, today: Int) {
        seen[id] = today
        if seen.count > Self.mostSeen, let oldest = seen.min(by: { $0.value < $1.value })?.key { seen[oldest] = nil }
    }

    /// The heart is the reader's own mark, so it is kept even when the feed does not learn.
    mutating func toggleLike(_ id: Int) {
        if liked.remove(id) == nil { liked.insert(id) }
    }

    /// Forgets what was learned and what was seen. The hearts stay, because the user gave them.
    mutating func forget() { self = HadithTaste(liked: liked, isLearning: isLearning) }

    /// This and `other` as one, such as after a change of phones. What was learned here counts more.
    func joined(_ other: HadithTaste) -> HadithTaste {
        let all = other.seen.merging(seen, uniquingKeysWith: max).sorted { $0.value < $1.value }.suffix(Self.mostSeen)
        return HadithTaste(
            liked: liked.union(other.liked), isLearning: isLearning && other.isLearning,
            seen: Dictionary(uniqueKeysWithValues: all.map { ($0.key, $0.value) }),
            weights: other.weights.merging(weights) { $1 }, day: max(day, other.day)
        )
    }

    private mutating func fade(to today: Int) {
        if day > 0, today > day {
            let rest = pow(Self.eachDay, Float(min(today - day, 365)))
            weights = weights.mapValues { $0 * rest }.filter { abs($0.value) > Self.trace }
        }
        day = max(day, today)
    }
}
