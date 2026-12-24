import Foundation

typealias Colour = SIMD3<Float>

/// The colours of the moment, on their way from one light to the next. Red, green and blue from 0 to 1.
struct Palette {
    private(set) var dark: Float
    private var now: [Colour]
    private var from: [Colour]
    private var fromDark: Float
    private var goal: Light
    private var progress: Float = 1
    private static let fadeSeconds: Float = 1.1

    var skyTop: Colour { now[0] }
    var skyMiddle: Colour { now[1] }
    var skyBottom: Colour { now[2] }
    var cloudOne: Colour { now[3] }
    var cloudTwo: Colour { now[4] }
    var light: Colour { now[5] }
    var rimOne: Colour { now[6] }
    var rimTwo: Colour { now[7] }
    var solid: Colour { now[8] }
    var solidDeep: Colour { now[9] }
    var ground: Colour { now[10] }
    var star: Colour { now[11] }

    var isResting: Bool { progress >= 1 }

    init(_ light: Light) {
        dark = light.isDark ? 1 : 0
        now = Self.all(light.colors)
        from = now
        fromDark = dark
        goal = light
    }

    mutating func go(to light: Light) {
        guard light != goal else { return }
        goal = light
        from = now
        fromDark = dark
        progress = 0
    }

    mutating func step(_ seconds: Float, atOnce: Bool) {
        guard !isResting else { return }
        progress = atOnce ? 1 : min(1, progress + seconds / Self.fadeSeconds)
        let amount = smooth(progress)
        let target = Self.all(goal.colors)
        for index in now.indices { now[index] = from[index] + (target[index] - from[index]) * amount }
        dark = mix(fromDark, goal.isDark ? 1 : 0, amount)
    }

    private static func all(_ c: LightColors) -> [Colour] {
        [
            c.skyTop, c.skyMiddle, c.skyBottom, c.cloudOne, c.cloudTwo, c.light,
            c.rimOne, c.rimTwo, c.solid, c.solidDeep, c.ground, c.star,
        ].map(rgb)
    }

    private static func rgb(_ colour: Int) -> Colour {
        Colour(Float(colour >> 16 & 0xFF), Float(colour >> 8 & 0xFF), Float(colour & 0xFF)) / 255
    }
}

/// One solid, where it is and how it is lit.
struct Placed {
    var shape: String
    var model: Matrix
    var alpha: Float
    var height: Float
    var material: Material
    var lit: Float = 1
    /// How much of its colour comes from the light. The sun among the beads is all light.
    var warmth: Float = 0
}

/// One moment of the window, worked out and ready to paint. Lengths are in points.
struct Pose {
    var width: Float, height: Float
    var time: Float
    var palette: Palette
    var corner: Float
    var power: Float, glow: Float
    var lamp: SIMD2<Float>
    var tilt: SIMD2<Float>
    /// Centre, width and height of the pool of light under the number.
    var floorPool: SIMD4<Float>
    /// Place of the dawn on the horizon, and its strength.
    var dawn: SIMD3<Float>
    var lift: Float
    var stars: Float, starStrength: Float, starSlide: Float
    var solids: [Placed]
    /// The rings on the glass, as the shaders read them.
    var water: [SIMD4<Float>]
}
