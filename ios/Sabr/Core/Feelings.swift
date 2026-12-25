import Foundation

/// What the phone's motor can do, from the lightest to the heaviest.
enum Knock {
    /// A grain of sand.
    case grain
    case tick, click, thud
    /// Swells up quickly and leads into what follows.
    case rise
}

/// One `knock` of a `strength` from 0 to 1, `after` so many milliseconds from the one before it.
struct Pulse: Equatable {
    let knock: Knock
    let strength: Float
    let after: Int

    init(_ knock: Knock, _ strength: Float, after: Int = 0) {
        self.knock = knock
        self.strength = strength
        self.after = after
    }
}

/// How much of it the user wants to feel.
enum TouchStrength: String, CaseIterable {
    case off, gentle, full

    var share: Float { self == .off ? 0 : self == .gentle ? 0.5 : 1 }
}

/// What everything in Sabr feels like. Each thing has a feeling of its own, and always the same one, so that
/// the finger learns it: a bead, a word, water, a page, a heart. The Android app follows the same numbers.
enum Feelings {
    static let tap = [Pulse(.tick, 0.5)]
    static let turnedOn = [Pulse(.tick, 0.35), Pulse(.click, 0.85, after: 55)]
    static let turnedOff = [Pulse(.click, 0.5), Pulse(.tick, 0.2, after: 55)]
    /// Another of the five places was reached, or another choice under the finger.
    static let place = [Pulse(.tick, 0.6)]
    /// One word further along the line. It must never tire, however long someone reads.
    static let word = [Pulse(.grain, 0.4)]
    static let ayah = [Pulse(.tick, 0.45), Pulse(.click, 0.6, after: 60)]
    static let page = [Pulse(.grain, 0.3), Pulse(.grain, 0.5, after: 45), Pulse(.click, 0.6, after: 60)]
    /// A heartbeat, for what is loved and kept.
    static let kept = [Pulse(.thud, 0.5), Pulse(.thud, 0.9, after: 130)]
    static let letGo = [Pulse(.grain, 0.5)]
    /// Something was truly decided: held or slid all the way.
    static let decided = [Pulse(.thud, 1), Pulse(.grain, 0.5, after: 110)]
    static let roundDone = [
        Pulse(.tick, 0.5), Pulse(.tick, 0.7, after: 80), Pulse(.thud, 1, after: 90), Pulse(.grain, 0.4, after: 160),
    ]
    static let milestone = [
        Pulse(.rise, 0.8), Pulse(.thud, 1, after: 20), Pulse(.click, 0.6, after: 140), Pulse(.tick, 0.4, after: 140),
        Pulse(.grain, 0.3, after: 140),
    ]
    static let qiblaFound = [Pulse(.thud, 1), Pulse(.click, 0.5, after: 100)]

    /// A drop on still water: where it falls, and two rings that pass under the finger.
    static func drop(_ weight: Float) -> [Pulse] {
        let strength = min(max(0.3 + 0.45 * weight, 0.2), 1)
        return [Pulse(.click, strength), Pulse(.grain, strength * 0.7, after: 85), Pulse(.grain, strength * 0.4, after: 120)]
    }

    /// A bead slides along the string. Each is a little firmer than the last, up to the end of the round.
    static func bead(_ count: Int, of round: Int) -> [Pulse] {
        [Pulse(.tick, 0.4 + 0.5 * min(max(Float(count) / Float(round), 0), 1))]
    }

    /// The nearer the qibla, from 0 to 1, the firmer.
    static func qiblaNear(_ nearness: Float) -> [Pulse] { [Pulse(.tick, 0.2 + 0.6 * min(max(nearness, 0), 1))] }

    /// Four seconds that swell, to breathe in with the eyes closed.
    static let breathIn = (0..<14).map { Pulse(.grain, 0.12 + 0.05 * Float($0), after: $0 == 0 ? 0 : 285) }
    /// Six seconds that fade away, to breathe out.
    static let breathOut = (0..<14).map { Pulse(.grain, 0.72 - 0.048 * Float($0), after: $0 == 0 ? 0 : 430) }
}
