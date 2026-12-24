import Combine
import Foundation

/// Everything about the window that follows from which screen is open.
struct Outlook: Equatable {
    var scene = Scene()
    var stageHeight: Float = 460
    var horizon: Float = 0
    var isRightToLeft = false
    var isAtPlaces = false
}

/// What the screens tell the window. A screen says how far it has scrolled or that the number should
/// spin; the window picks it up without anything on the screen being laid out again.
final class WindowStage: ObservableObject {
    /// Set as a whole, whenever the app's own state changes.
    var outlook = Outlook() { didSet { if outlook != oldValue { wake() } } }
    var page: Float = 0 { didSet { if page != oldValue { wake() } } }
    /// How far each of the four places has been scrolled up.
    var scrolls: [Float] = [0, 0, 0, 0] { didSet { if scrolls != oldValue { wake() } } }
    /// How far any other page has been scrolled up.
    var pageScroll: Float = 0 { didSet { if pageScroll != oldValue { wake() } } }
    var held: Float = 0 { didSet { if held != oldValue { wake() } } }
    var spins = 0 { didSet { wake() } }
    var nudges = 0 { didSet { wake() } }
    var tilt = SIMD2<Float>(0, 0) { didSet { feel(tilt - oldValue) } }
    /// The part of the tilt that comes from a finger moving over the glass.
    var lean = SIMD2<Float>(0, 0) { didSet { if lean != oldValue { wake() } } }

    /// The arrow of the qibla while that page is open, in a scene that has nothing else in it.
    var needle: Subject? { didSet { if needle != oldValue { wake() } } }

    let beads = Beads()
    /// Set by the view that draws the window.
    var onWake: () -> Void = {}

    /// 0 while the horizon stands in its place, 1 once it has sunk away.
    private var away = Spring(0, stiffness: 260, damping: 27)
    private var feltTilt: Float = 0

    var scene: Scene { outlook.scene }
    var isMoving: Bool { !away.isResting }

    private func wake() { onWake() }

    /// A hand is never quite still. The drifting air shows small changes soon enough; only a real lean wakes the window.
    private func feel(_ change: SIMD2<Float>) {
        feltTilt += abs(change.x) + abs(change.y)
        if feltTilt > 0.03 {
            feltTilt = 0
            wake()
        }
    }

    func step(_ seconds: Float) {
        away.target = outlook.isAtPlaces ? 0 : 1
        if scene.moves { away.step(seconds) } else { away.settle() }
    }

    /// The whole scene of this moment.
    func compose() -> Scene {
        var whole = scene
        if scene.subject == .nothing, let needle { whole.subject = needle }
        whole.held = held
        whole.beads = Numerals.sculpted(beads.count)
        whole.beadSteps = beads.steps
        whole.spins = spins
        whole.nudges = nudges
        whole.tiltX = tilt.x + lean.x
        whole.tiltY = tilt.y + lean.y
        whole.place = ScenePlace(
            page: page, isRightToLeft: outlook.isRightToLeft, scroll: outlook.isAtPlaces ? placesScroll : pageScroll,
            stage: outlook.stageHeight,
            horizon: away.value >= 0.999 ? nil : outlook.horizon + away.value * Self.gone
        )
        return whole
    }

    /// Between two places the scroll of one turns into that of the other.
    private var placesScroll: Float {
        let at = min(Float(scrolls.count - 1), max(0, page))
        let before = Int(at), after = min(before + 1, scrolls.count - 1)
        return mix(scrolls[before], scrolls[after], at - Float(before))
    }

    /// How far the horizon sinks when it leaves.
    private static let gone: Float = 140
}

/// A string of 33. After the last bead the next remembrance begins, the way tasbih is made by hand.
final class Beads: ObservableObject {
    private static let round = 33

    @Published private(set) var count = 0
    @Published private(set) var remembrance = 0
    /// How far the string has moved since the window opened.
    private(set) var steps = 0

    var isRoundDone: Bool { count == Self.round }

    func next() {
        if isRoundDone {
            count = 0
            remembrance += 1
        }
        count += 1
        steps += 1
    }
}

/// Watches how long frames take, and paints the air smaller on a phone that cannot keep up.
struct Pace {
    private static let scales: [Float] = [0.42, 0.3, 0.2]
    private static let patience = 24
    private var level = 0
    private var slow = 0

    var skyScale: Float { Self.scales[min(level, Self.scales.count - 1)] }
    /// The phone cannot keep up even with the smallest picture, so the window stands still between changes.
    var isTooSlow: Bool { level >= Self.scales.count }

    mutating func note(_ seconds: Double, wasSteady: Bool) {
        // After a rest the time since the last frame says nothing.
        guard wasSteady, seconds < 0.4 else { return }
        let isSlow = seconds > (level < Self.scales.count - 1 ? 0.024 : 0.055)
        slow = isSlow ? slow + 1 : max(0, slow - 1)
        if slow > Self.patience, !isTooSlow {
            level += 1
            slow = 0
        }
    }
}
