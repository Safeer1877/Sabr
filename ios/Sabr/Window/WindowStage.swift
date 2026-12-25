import Combine
import Foundation
import QuartzCore

/// Everything about the window that follows from which screen is open.
struct Outlook: Equatable {
    var scene = Scene()
    var stageHeight: Float = 460
    var stageTop: Float = 0
    var horizon: Float = 0
    var isRightToLeft = false
    var isAtPlaces = false
    /// The welcome chooses what floats in the window.
    var isWelcome = false
}

/// What the screens tell the window. A screen says how far it has scrolled or that the number should
/// spin; the window picks it up without anything on the screen being laid out again.
final class WindowStage: ObservableObject {
    /// Set as a whole, whenever the app's own state changes.
    var outlook = Outlook() { didSet { if outlook != oldValue { wake() } } }
    var page: Float = 0 { didSet { if page != oldValue { wake() } } }
    /// How far each of the places has been scrolled up.
    var scrolls: [Float] = Array(repeating: 0, count: placeCount) { didSet { if scrolls != oldValue { wake() } } }
    /// How far any other page has been scrolled up.
    var pageScroll: Float = 0 { didSet { if pageScroll != oldValue { wake() } } }
    /// The room for the object of a place, which gives way where the page should fit the screen without scrolling.
    var heights: [Int: Float] = [:] { didSet { if heights != oldValue { wake() } } }
    var held: Float = 0 { didSet { if held != oldValue { wake() } } }
    var spins = 0 { didSet { wake() } }
    var nudges = 0 { didSet { wake() } }
    var tilt = SIMD2<Float>(0, 0) { didSet { feel(tilt - oldValue) } }
    /// The part of the tilt that comes from a finger moving over the glass.
    var lean = SIMD2<Float>(0, 0) { didSet { if lean != oldValue { wake() } } }

    /// The arrow of the qibla while that page is open, in a scene that has nothing else in it.
    var needle: Subject? { didSet { if needle != oldValue { wake() } } }

    /// What the welcome shows, on which of the places, and with which arches lit.
    var greeting = Subject.word { didSet { if greeting != oldValue { wake() } } }
    var greetingHeight: Float? { didSet { if greetingHeight != oldValue { wake() } } }
    var greetingTop: Float = 0 { didSet { if greetingTop != oldValue { wake() } } }
    var greetingPage: Float = 0 { didSet { if greetingPage != oldValue { wake() } } }
    var greetingLayers: [Bool] = [] { didSet { if greetingLayers != oldValue { wake() } } }

    let beads = Beads()
    let water = Rings()
    /// Set by the view that draws the window.
    var onWake: () -> Void = {}

    /// The heights as they are shown. They follow gently when the words of a page change.
    private var shownHeights: [Int: Spring] = [:]
    /// 0 while the horizon stands in its place, 1 once it has sunk away.
    private var away = Spring(0, stiffness: 260, damping: 27)
    private var feltTilt: Float = 0

    var scene: Scene { outlook.scene }
    var isMoving: Bool { !away.isResting || shownHeights.values.contains { !$0.isResting } }

    private func wake() { onWake() }

    /// A hand is never quite still. The drifting air shows small changes soon enough; only a real lean wakes the window.
    private func feel(_ change: SIMD2<Float>) {
        feltTilt += abs(change.x) + abs(change.y)
        if feltTilt > 0.03 {
            feltTilt = 0
            wake()
        }
    }

    /// Lets a drop fall where a finger is. Every place is as wide as the screen, so only that part counts.
    func drop(_ finger: CGPoint, weight: Float, in room: Room) {
        drop(CGPoint(x: finger.x.truncatingRemainder(dividingBy: max(1, room.size.width)), y: finger.y), weight: weight)
    }

    /// Lets a drop fall on the glass at a place in points from the top left corner of the window.
    func drop(_ place: CGPoint, weight: Float = 1) {
        water.fall(Drop(x: Float(place.x), y: Float(place.y), at: CACurrentMediaTime(), weight: weight))
        wake()
    }

    func step(_ seconds: Float) {
        away.target = outlook.isAtPlaces ? 0 : 1
        if scene.moves { away.step(seconds) } else { away.settle() }
        for (place, height) in heights {
            var shown = shownHeights[place] ?? Spring(height, stiffness: 90, damping: 19)
            shown.target = height
            if scene.moves { shown.step(seconds) } else { shown.settle() }
            shownHeights[place] = shown
        }
    }

    /// The whole scene of this moment.
    func compose() -> Scene {
        var whole = scene
        if scene.subject == .nothing, let needle { whole.subject = needle }
        whole.held = held
        whole.beads = Numerals.sculpted(beads.place.count)
        whole.beadsLit = beads.place.count
        whole.beadSteps = beads.steps
        whole.spins = spins
        whole.nudges = nudges
        whole.drops = water.drops
        whole.tiltX = tilt.x + lean.x
        whole.tiltY = tilt.y + lean.y
        if outlook.isWelcome {
            whole.subject = greeting
            whole.layers = greetingLayers
        }
        whole.place = ScenePlace(
            page: outlook.isWelcome ? greetingPage : page, isRightToLeft: outlook.isRightToLeft,
            scroll: outlook.isAtPlaces ? placesScroll : pageScroll,
            stage: outlook.isAtPlaces ? placesHeight : outlook.isWelcome ? greetingHeight ?? outlook.stageHeight : outlook.stageHeight,
            top: outlook.isWelcome ? greetingTop : outlook.stageTop,
            horizon: away.value >= 0.999 ? nil : outlook.horizon + away.value * Self.gone
        )
        return whole
    }

    /// Between two places the scroll of one turns into that of the other.
    private var placesScroll: Float {
        between { scrolls[$0] }
    }

    private var placesHeight: Float { between { shownHeights[$0]?.value ?? heights[$0] ?? outlook.stageHeight } }

    private func between(_ value: (Int) -> Float) -> Float {
        let at = min(Float(placeCount - 1), max(0, page))
        let before = Int(at), after = min(before + 1, placeCount - 1)
        return mix(value(before), value(after), at - Float(before))
    }

    /// How far the horizon sinks when it leaves.
    private static let gone: Float = 140
}

/// The string of beads as the window shows it. The place itself is part of the user's record.
final class Beads {
    private(set) var place = BeadPlace()
    /// How far the string has moved since the window opened.
    private(set) var steps = 0

    func show(_ next: BeadPlace) {
        guard next != place else { return }
        if next == place.next() { steps += 1 }
        place = next
    }
}

/// The drops that are on the glass now, for the window and for the words in front of it.
final class Rings: ObservableObject {
    private(set) var drops: [Drop] = []
    /// While the water moves, whatever is seen through it is drawn anew in every frame.
    @Published private(set) var isMoving = false

    func fall(_ drop: Drop) {
        drops = Water.fall(drops, drop)
        if !isMoving { isMoving = true }
        DispatchQueue.main.asyncAfter(deadline: .now() + Water.life + 0.1) { [weak self] in self?.rest() }
    }

    private func rest() {
        guard isMoving, Water.alive(drops, now: CACurrentMediaTime()).isEmpty else { return }
        drops = []
        isMoving = false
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
