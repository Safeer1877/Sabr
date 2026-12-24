import Foundation

/// A drop that fell on the glass: where, in points from the top left corner, when, and how heavy it was.
struct Drop: Equatable {
    let x: Float, y: Float
    /// On the clock of the frames, in seconds.
    let at: Double
    let weight: Float
}

/// The glass as still water. Every drop sends one group of rings outward, and the rings of many drops
/// run through each other. The window's own pictures and the words on top of it are bent by the same
/// numbers, so that all of it moves as one surface.
enum Water {
    /// As many drops as a shader looks at.
    static let most = 8
    /// After this many seconds the rings of a drop have died away.
    static let life = 2.6
    /// How often a finger that is held down lets a drop fall.
    static let every = 0.38

    /// `drops` with one more on the water, and without those that have died away.
    static func fall(_ drops: [Drop], _ drop: Drop) -> [Drop] {
        Array((alive(drops, now: drop.at) + [drop]).suffix(most))
    }

    static func alive(_ drops: [Drop], now: Double) -> [Drop] { drops.filter { age($0, now) < life } }

    /// What the shaders read: x, y, age in seconds and weight of every drop. A weight of 0 is no drop.
    static func numbers(_ drops: [Drop], now: Double) -> [SIMD4<Float>] {
        let falling = alive(drops, now: now).suffix(most).map { SIMD4($0.x, $0.y, Float(age($0, now)), $0.weight) }
        return falling + Array(repeating: SIMD4(0, 0, 0, 0), count: most - falling.count)
    }

    /// A drop that is a little ahead of the clock of the frame has only just fallen.
    private static func age(_ drop: Drop, _ now: Double) -> Double { max(0, now - drop.at) }
}
