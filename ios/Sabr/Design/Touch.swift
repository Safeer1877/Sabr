import SwiftUI
import UIKit

/// Lets the finger feel what happens on the glass. The phone's own setting for haptics always has the last
/// word, and a phone without a motor simply stays silent.
enum Touch {
    private static let key = "touch"
    /// Knocks that follow each other faster than this melt into a buzz.
    private static let leastGap = 0.024
    private static let grain = UIImpactFeedbackGenerator(style: .soft)
    private static let tick = UIImpactFeedbackGenerator(style: .light)
    private static let click = UIImpactFeedbackGenerator(style: .rigid)
    private static let thud = UIImpactFeedbackGenerator(style: .heavy)
    private static var lastAt = 0.0
    /// Changes whenever a longer feeling is stopped or another one begins.
    private static var turn = 0

    static let isThere = UIDevice.current.userInterfaceIdiom == .phone

    static var strength = UserDefaults.standard.string(forKey: key).flatMap(TouchStrength.init) ?? .full {
        didSet { UserDefaults.standard.set(strength.rawValue, forKey: key) }
    }

    static func tap() { play(Feelings.tap) }

    static func play(_ feeling: [Pulse]) {
        let now = CACurrentMediaTime()
        guard isThere, strength != .off, now - lastAt >= leastGap else { return }
        lastAt = now
        turn += 1
        let turn = turn
        var after = 0
        for pulse in feeling {
            after += pulse.after
            if after == 0 {
                knock(pulse)
            } else {
                DispatchQueue.main.asyncAfter(deadline: .now() + .milliseconds(after)) { if turn == Self.turn { knock(pulse) } }
            }
        }
    }

    static func stop() { turn += 1 }

    private static func knock(_ pulse: Pulse) {
        let strength = CGFloat(min(1, max(0.05, pulse.strength * strength.share)))
        switch pulse.knock {
        case .grain: grain.impactOccurred(intensity: strength)
        case .tick: tick.impactOccurred(intensity: strength)
        case .click: click.impactOccurred(intensity: strength)
        case .thud: thud.impactOccurred(intensity: strength)
        case .rise: rise(strength)
        }
    }

    /// iPhone has no knock that swells, so five grains do it.
    private static func rise(_ strength: CGFloat) {
        let turn = turn
        for step in 1...5 {
            DispatchQueue.main.asyncAfter(deadline: .now() + .milliseconds(24 * step)) {
                if turn == Self.turn { grain.impactOccurred(intensity: strength * CGFloat(step) / 5) }
            }
        }
    }
}
