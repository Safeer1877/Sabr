import Foundation

/// Turns the way of a thumb into words. The light does not jump to where the thumb is: it walks there word by
/// word, so that the eye can go with it, and it never has more than about a line before it.
struct ThumbWalk {
    private static let most = 10, last = 5
    private static let slowest = 210, fastest = 85

    /// So far the thumb slides for one word, in the unit the way is given in.
    let perWord: Double
    private var rest = 0.0
    /// The words the light still has to go: forward, or back when it is less than nothing.
    private(set) var ahead = 0

    init(perWord: Double) { self.perWord = perWord }

    /// The thumb went `forward`, which in Arabic is to the left, or back when it is less than nothing.
    mutating func slide(_ forward: Double) {
        // Whoever turns round wants to go back at once, not first undo the way they came.
        if forward * rest < 0 { rest = 0 }
        if forward * Double(ahead) < 0 { ahead = 0 }
        rest += forward
        let words = Int(rest / perWord)
        rest -= Double(words) * perWord
        ahead = min(Self.most, max(-Self.most, ahead + words))
    }

    /// One word more, for a tap.
    mutating func step() { ahead = min(Self.most, ahead + 1) }

    /// Takes the next word: 1 forward, -1 back, 0 when the light has arrived.
    mutating func take() -> Int {
        let way = ahead.signum()
        ahead -= way
        return way
    }

    /// The thumb was lifted. The light finishes what a quick sweep asked for, but it does not run away.
    mutating func lift() {
        rest = 0
        ahead = min(Self.last, max(-Self.last, ahead))
    }

    mutating func stop() {
        rest = 0
        ahead = 0
    }

    /// How long the light stays on a word with so many still `ahead`: quicker when the thumb is far on.
    static func millis(_ ahead: Int) -> Int { max(fastest, slowest - max(0, abs(ahead) - 1) * (slowest - fastest) / (most / 2)) }
}
