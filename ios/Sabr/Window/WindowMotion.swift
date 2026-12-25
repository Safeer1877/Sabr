import Foundation

/// Moves the window from what it shows now to what the `Scene` asks for, one frame at a time. It knows
/// nothing about graphics chips, so it can be tested. The numbers are those of the Android app.
final class WindowMotion {
    static let layerCount = 6
    private static let startTime: Float = 40
    private static let readingGlow: Float = 0.16

    private let arrangement: Arrangement
    private var palette: Palette?
    private var time: Float = 0
    private var shown: Subject?
    private var seenSpins = 0
    private var seenNudges = 0
    private var presence = Spring(0, stiffness: 60, damping: 15)
    private var lift = Spring(0, stiffness: 34, damping: 5.4)
    private var power = Spring(0, stiffness: 20, damping: 9)
    private var glow = Spring(1, stiffness: 24, damping: 9.5)
    private var tiltX = Spring(0, stiffness: 70, damping: 9)
    private var tiltY = Spring(0, stiffness: 70, damping: 9)
    private var spin = Spring(0, stiffness: 26, damping: 7.5)
    private var nudge = Spring(0, stiffness: 150, damping: 9)
    private var look = Spring(0, stiffness: 60, damping: 15)
    private var string = Spring(0, stiffness: 90, damping: 13)
    private var beadsLit = Spring(0, stiffness: 40, damping: 12)
    private var read = Spring(0, stiffness: 22, damping: 8)
    private var stars = Spring(0, stiffness: 9, damping: 6)
    private var layers = Array(repeating: Spring(0, stiffness: 60, damping: 9), count: layerCount)
    private var day = Wheels()
    private var number = Wheels()
    private var beads = Wheels()

    /// False when nothing would look different in the next frame, so none needs to be drawn.
    private(set) var isMoving = true

    init(shapes: [String: Shape]) {
        arrangement = Arrangement(shapes: shapes)
    }

    func step(_ scene: Scene, width: Float, height: Float, seconds: Float, now: Double) -> Pose {
        var colours = palette ?? Palette(scene.light)
        colours.go(to: scene.light)
        aim(scene)
        moveSprings(scene.moves ? seconds : nil)
        day.step(seconds)
        number.step(seconds)
        beads.step(seconds)
        colours.step(seconds, atOnce: !scene.moves)
        palette = colours
        if scene.moves && scene.drifts { time += seconds }
        isMoving = isAnythingMoving(scene, colours) || (scene.moves && !Water.alive(scene.drops, now: now).isEmpty)
        return pose(scene, colours, width: width, height: height, now: now)
    }

    /// Without `seconds` everything goes where it belongs at once.
    private func moveSprings(_ seconds: Float?) {
        func move(_ spring: inout Spring) {
            if let seconds { spring.step(seconds) } else { spring.settle() }
        }
        move(&presence); move(&lift); move(&power); move(&glow); move(&tiltX); move(&tiltY)
        move(&spin); move(&nudge); move(&look); move(&string); move(&stars)
        move(&beadsLit); move(&read)
        for index in layers.indices { move(&layers[index]) }
    }

    private func isAnythingMoving(_ scene: Scene, _ colours: Palette) -> Bool {
        if case .breath = scene.subject, scene.moves { return true }
        let springs = [presence, lift, power, glow, spin, nudge, look, string, beadsLit, read, stars] + layers
        // A hand is never quite still, so only a real lean asks for every frame.
        let isLeaning = [tiltX, tiltY].contains { abs($0.target - $0.value) > 0.03 }
        return shown != scene.subject || !colours.isResting || isLeaning || springs.contains { !$0.isResting }
            || !day.isResting || !number.isResting || !beads.isResting
    }

    /// Where every spring should come to rest.
    private func aim(_ scene: Scene) {
        aimLight(scene)
        // An object leaves before the next one comes. A number that only counts on stays where it is.
        let isSame = shown?.kind == scene.subject.kind
        if isSame || presence.value < 0.02 || !scene.moves { shown = scene.subject }
        let isThere = shown?.kind == scene.subject.kind && scene.subject.hasObject
        presence.target = isThere ? 1 : 0
        look.target = scene.isLookOpen ? 1 : 0
        spin.target = Float(scene.spins) * fullTurn
        string.target = Float(scene.beadSteps) * fullTurn / Float(Arrangement.beadCount)
        beadsLit.target = Float(scene.beadsLit)
        read.target = min(1, max(0, scene.read))
        stars.target = Float(scene.stars)
        for index in layers.indices {
            // 1 for a layer that works, 0 for one that is off, and -1 for one this phone does not have.
            layers[index].target = scene.layers.indices.contains(index) ? (scene.layers[index] ? 1 : 0) : -1
        }
        if scene.moves {
            let taps = min(2, max(0, scene.nudges - seenNudges)) + min(1, max(0, scene.spins - seenSpins))
            nudge.push(Float(taps) * 3)
        }
        seenNudges = scene.nudges
        seenSpins = scene.spins
        day.show(scene.day, rolls: scene.moves)
        beads.show(scene.beads, rolls: scene.moves)
        if case .number(let text) = shown { number.show(text, rolls: scene.moves) }
    }

    private func aimLight(_ scene: Scene) {
        lift.target = scene.isOn ? 1 - scene.held * 0.8 : 0
        power.target = scene.isOn ? 1 - scene.held * 0.55 : 0
        glow.target = scene.subject == .nothing ? Self.readingGlow : 1
        tiltX.target = scene.moves ? scene.tiltX : 0
        tiltY.target = scene.moves ? scene.tiltY : 0
    }

    private func pose(_ scene: Scene, _ colours: Palette, width: Float, height: Float, now: Double) -> Pose {
        let place = scene.place
        let shown = self.shown ?? scene.subject
        let isPlaces = shown == .places
        let scrolled = smooth(place.scroll / (place.stage * 0.62))
        let sway: Float = scene.moves ? 1 : 0
        let isTall = isPlaces || shown.kind == Subject.number("").kind
        let size = min(height * 0.235, width * 0.56, (place.stage - place.top) * 0.5) * mix(1, 0.68, look.value) * (isTall ? 1 : 0.94)
        let centre = mix(mix(place.top, place.stage, 0.545) - place.scroll * 0.55, height * 0.155, look.value)
        let nearHome = isPlaces ? 1 - min(1, abs(place.page)) : 1
        let between = isPlaces ? abs(place.page - place.page.rounded()) * 2 : 0
        let floorWidth = mix(width * 0.34, floorWidth(scene, shown, width), nearHome)
        let hold = presence.value * (1 - scrolled)
        let drop = (1 - lift.value) * size * 0.27
        let moment = Arrangement.Moment(
            subject: shown, scene: scene, size: size, width: width,
            centre: centre + sin(time * 1.15) * 5 * lift.value * sway + drop - nudge.value * 6,
            alpha: hold,
            scale: mix(0.72, 1, presence.value) * (1 + nudge.value * 0.05),
            yaw: tiltX.value * 0.62 + 0.09 * sin(time * 0.47) * sway,
            pitch: -tiltY.value * 0.5 + 0.05 * sin(time * 0.61 + 1) * sway,
            spin: spin.value, string: string.value, beadsLit: beadsLit.value, read: min(1, max(0, read.value)),
            layers: layers.map(\.value),
            direction: place.isRightToLeft ? -1 : 1,
            day: day.all, number: number.all, beads: beads.all, time: time
        )
        var isBreathing = false
        if case .breath = shown { isBreathing = true }
        return Pose(
            width: width, height: height, time: time + Self.startTime, palette: colours, corner: scene.corner,
            power: max(0, power.value) * (1 - scrolled * 0.75),
            glow: glow.value * breath(shown, now),
            lamp: SIMD2(width / 2, isBreathing ? height * 0.43 : centre - 6),
            tilt: SIMD2(
                tiltX.value + 0.12 * sin(time * 0.31) * sway, tiltY.value + 0.1 * cos(time * 0.27) * sway
            ),
            floorPool: SIMD4(
                width / 2, centre + size * 0.8,
                max(1, floorWidth * hold * mix(1, 0.4, between)), size * 0.085 * (1 - scrolled) + 0.01
            ),
            dawn: dawn(place, width: width, height: height),
            lift: min(1, max(0, lift.value)),
            stars: stars.value,
            starStrength: mix(0.25, 1, nearHome) * (1 - scrolled) * (shown == .nothing ? 0.35 : 1),
            starSlide: isPlaces ? place.page * moment.direction : 0,
            solids: hold <= 0.02 ? [] : arrangement.solids(moment),
            water: Water.numbers(scene.moves ? scene.drops : [], now: now)
        )
    }

    private func floorWidth(_ scene: Scene, _ shown: Subject, _ width: Float) -> Float {
        if case .number = shown { return width * 0.56 }
        switch scene.day.count {
        case ...1: return width * 0.3
        case 2: return width * 0.42
        default: return width * 0.56
        }
    }

    private func dawn(_ place: ScenePlace, width: Float, height: Float) -> SIMD3<Float> {
        guard let horizon = place.horizon else { return SIMD3(0, height * 2, 0) }
        let along = (place.page + 0.5) * width / Float(placeCount)
        let x = place.isRightToLeft ? width - along : along
        return SIMD3(x, horizon + Horizon.line(at: x, width: width), mix(0.12, 1, min(1, max(0, power.value))))
    }

    /// How strongly the light shines at this moment of the breath.
    private func breath(_ shown: Subject, _ now: Double) -> Float {
        guard case .breath(let since) = shown else { return 1 + 0.05 * sin(time * 0.8) }
        return mix(0.42, 1.75, Breathing.fullness(now - since))
    }
}
