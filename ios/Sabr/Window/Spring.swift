import Foundation

/// A weight on a spring: it moves to `target` with a little life, and comes to rest.
struct Spring {
    private(set) var value: Float
    var target: Float
    private let stiffness: Float
    private let damping: Float
    private var speed: Float = 0
    private static let rest: Float = 0.0008
    private static let longestStep: Float = 0.008

    init(_ start: Float, stiffness: Float, damping: Float) {
        value = start
        target = start
        self.stiffness = stiffness
        self.damping = damping
    }

    var isResting: Bool { abs(target - value) < Self.rest && abs(speed) < Self.rest }

    mutating func push(_ amount: Float) { speed += amount }

    mutating func step(_ seconds: Float) {
        let parts = max(1, (seconds / Self.longestStep).rounded(.up))
        for _ in 0..<Int(parts) {
            speed += ((target - value) * stiffness - speed * damping) * seconds / parts
            value += speed * seconds / parts
        }
        if isResting { settle() }
    }

    mutating func settle() {
        value = target
        speed = 0
    }
}

/// A line of digits. A digit that changes rolls over like the wheel of a counter.
struct Wheels {
    struct Wheel: Equatable {
        var shown: Character
        var before: Character?
        var progress: Float = 1
        var wait: Float = 0

        /// 0 while the old digit still faces front, 1 when the new one does; it swings a little past.
        var turn: Float {
            guard progress < 1 else { return 1 }
            let left = 1 - progress
            return 1 - left * left * left * cos(progress * 5.5)
        }
    }

    private(set) var all: [Wheel] = []
    private var text = ""

    var isResting: Bool { all.allSatisfy { $0.progress >= 1 } }

    mutating func show(_ new: String, rolls: Bool) {
        guard new != text else { return }
        let isFirst = text.isEmpty
        let old = Array(all.suffix(new.count))
        text = new
        all = new.enumerated().map { index, digit in
            let place = index - (new.count - old.count)
            guard rolls, !isFirst, old.indices.contains(place) else { return Wheel(shown: digit) }
            if old[place].shown == digit { return old[place] }
            let wait = Float(new.count - 1 - index) * 0.09
            return Wheel(shown: digit, before: old[place].shown, progress: 0, wait: wait)
        }
    }

    mutating func step(_ seconds: Float) {
        for index in all.indices where all[index].progress < 1 {
            if all[index].wait > 0 {
                all[index].wait -= seconds
            } else {
                all[index].progress = min(1, all[index].progress + seconds / 0.75)
            }
        }
    }
}

let fullTurn: Float = 2 * .pi

func mix(_ a: Float, _ b: Float, _ amount: Float) -> Float { a + (b - a) * amount }

/// The usual soft start and end.
func smooth(_ amount: Float) -> Float {
    let x = min(1, max(0, amount))
    return x * x * (3 - 2 * x)
}
