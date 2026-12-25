import Foundation

/// Puts the solids of a subject in their places.
struct Arrangement {
    static let beadCount = 33
    static let bead = "bead"
    private static let gap: Float = 58
    private static let letter: Float = 720
    private static let axle: Float = 300
    /// How strongly a bead shines that has not been counted yet.
    private static let uncounted: Float = 0.12

    /// The leaves of the book, how far apart they stand, and how steeply they rise from the spine.
    private enum Book {
        static let leaves = 9
        static let fan: Float = 0.022, paper: Float = 10, rest: Float = 0.16
        static let top: Float = 0.8, under: Float = 0.62, cover: Float = 0.35
    }

    /// The lamp: its height with the ring, its sides, and where its windows begin.
    private enum Lamp {
        static let height: Float = 640, sides = 6, pane: Float = 330, paneLow: Float = 44, flame: Float = 96
    }

    let shapes: [String: Shape]

    /// Everything that decides where the solids are in one frame.
    struct Moment {
        let subject: Subject
        let scene: Scene
        let size: Float, width: Float, centre: Float
        let alpha: Float, scale: Float
        let yaw: Float, pitch: Float, spin: Float, string: Float
        let beadsLit: Float, read: Float
        let layers: [Float]
        let direction: Float
        let day: [Wheels.Wheel], number: [Wheels.Wheel], beads: [Wheels.Wheel]
        let time: Float

        var material: Material { scene.material ?? scene.light.material }

        /// The middle of the object. `aside` is how many pages away it is.
        func base(aside: Float = 0, turn: Float = 0) -> Matrix {
            .chain(
                .move(width / 2 + aside * width * 0.78, centre, -abs(aside) * 420),
                .turnY(yaw + aside * 1.25 + turn),
                .turnX(pitch),
                .scale(1, -1, 1),
                .scale(mix(1, 0.6, abs(aside)) * scale)
            )
        }
    }

    func solids(_ now: Moment) -> [Placed] {
        switch now.subject {
        case .places:
            return places(now)
        case .number:
            return line(now, now.base(turn: now.spin), now.number, size: now.size * 0.8, widest: now.width * 0.8, alpha: now.alpha)
        case .word:
            return [fitted(now, "sabr", now.base(turn: now.spin), width: now.width * 0.74, alpha: now.alpha)].compactMap { $0 }
        case .arches:
            return arches(now, now.base(), alpha: now.alpha)
        case .needle(let turn, let isFacing):
            return [needle(now, turn: turn, isFacing: isFacing)].compactMap { $0 }
        case .nothing, .breath:
            return []
        }
    }

    private func places(_ now: Moment) -> [Placed] {
        (0..<placeCount).flatMap { index -> [Placed] in
            let aside = (Float(index) - now.scene.place.page) * now.direction
            let alpha = now.alpha * smooth((1 - abs(aside)) * 1.7)
            guard abs(aside) <= 0.98, alpha >= 0.01 else { return [] }
            switch index {
            case 0:
                return line(now, now.base(aside: aside, turn: now.spin), now.day, size: now.size, widest: now.width * 0.85, alpha: alpha)
            case 1:
                if let sun = now.scene.sun { return self.sun(now, now.base(aside: aside), alpha: alpha, sun) }
                return [fitted(now, "moon", now.base(aside: aside), width: now.size * 0.92, alpha: alpha)].compactMap { $0 }
            case 2:
                return book(now, now.base(aside: aside), alpha: alpha)
            case 3:
                return lamp(now, now.base(aside: aside), alpha: alpha)
            default:
                return string(now, now.base(aside: aside), alpha: alpha)
            }
        }
    }

    private func digit(_ character: Character) -> Shape? { shapes[String(character)] ?? shapes["0"] }

    /// Digits side by side. Each rolls about its own axle.
    private func line(
        _ now: Moment, _ base: Matrix, _ wheels: [Wheels.Wheel], size: Float, widest: Float, alpha: Float
    ) -> [Placed] {
        guard !wheels.isEmpty else { return [] }
        let widths = wheels.map { wheel -> Float in
            let width = digit(wheel.shown)?.width ?? 0
            guard let before = wheel.before.flatMap(digit) else { return width }
            return mix(before.width, width, smooth(wheel.progress))
        }
        let whole = widths.reduce(0, +) + Self.gap * Float(wheels.count - 1)
        let scale = min(size / Self.letter, widest / whole)
        var x = -whole / 2
        var placed: [Placed] = []
        for (wheel, width) in zip(wheels, widths) {
            let middle = x + width / 2
            x += width + Self.gap
            var faces: [(Character, Float)] = [(wheel.shown, 0)]
            if let before = wheel.before, wheel.progress < 1 {
                faces = [(before, wheel.turn), (wheel.shown, wheel.turn - 1)]
            }
            for (character, turn) in faces where abs(turn) <= 0.52 {
                guard let shape = digit(character) else { continue }
                let model = Matrix.chain(
                    base, .scale(scale), .move(middle, 0, -Self.axle), .turnX(turn * .pi),
                    .move(-(shape.left + shape.right) / 2, -Self.letter / 2, Self.axle)
                )
                let name = shapes[String(character)] == nil ? "0" : String(character)
                placed.append(Placed(shape: name, model: model, alpha: alpha, height: Self.letter, material: now.material))
            }
        }
        return placed
    }

    /// One arch for each layer of protection. A layer that is off stands there unlit; below zero it is not there.
    private func arches(_ now: Moment, _ base: Matrix, alpha: Float) -> [Placed] {
        now.layers.enumerated().compactMap { index, on in
            guard on >= -0.5 else { return nil }
            let model = Matrix.chain(
                base, .turnX(0.06), .move(0, (1 - on) * -5, Float(index - 1) * -34),
                .scale(now.size * 1.18 / 700), .move(0, -350)
            )
            return Placed(
                shape: "arch\(index)", model: model, alpha: alpha, height: Self.letter, material: now.material,
                lit: min(1, max(0, on))
            )
        }
    }

    /// The next prayer's time under the path of the sun, with a bead for every time of the day.
    private func sun(_ now: Moment, _ base: Matrix, alpha: Float, _ path: SunPath) -> [Placed] {
        let wheels = path.time.map { Wheels.Wheel(shown: $0) }
        let time = line(
            now, base * .move(0, -now.size * 0.2), wheels, size: now.size * 0.46, widest: now.width * 0.56, alpha: alpha
        )
        let radius = now.width * 0.345
        return time + path.places.enumerated().map { index, place in
            // The sun rises on the right for those who read from the right.
            let angle = Float.pi * (now.direction > 0 ? 1 - place : place)
            let isNext = index == path.next
            let model = Matrix.chain(
                base,
                .move(cos(angle) * radius, sin(angle) * radius * 0.8 + now.size * 0.02, -20 * sin(angle)),
                .scale(now.width * 0.0225 * (isNext ? 1.9 : 1))
            )
            return Placed(
                shape: Self.bead, model: model, alpha: alpha, height: 1, material: .porcelain,
                lit: index <= path.next ? 1 : 0, warmth: isNext ? 1 : 0
            )
        }
    }

    /// An open book on its stand. As the Qur'an is read its leaves go over from the left to the right, so
    /// that the book itself shows how far the reader has come. There is always one leaf on either side.
    private func book(_ now: Moment, _ base: Matrix, alpha: Float) -> [Placed] {
        let stand = Matrix.chain(base, .move(0, now.size * -0.06), .turnX(-0.56), .scale(now.width * 0.33 / 330))
        let turned = 1 + now.read * Float(Book.leaves - 2)
        let leaves = (0..<Book.leaves).map { index -> Placed in
            let over = smooth(turned - Float(index)), below = Float(Book.leaves - index)
            // The leaves that were turned last lie on top of their side, as in a real book.
            let right = Book.rest + Float(index + 1) * Book.fan
            let left = Float.pi - Book.rest - below * Book.fan
            let isTop = index == Int(turned) || index == Int(turned) - 1
            return leaf(
                "leaf", stand * .turnY(-mix(left, right, over)),
                lift: mix(-below * Book.paper, Float(index + 1) * Book.paper, over),
                now, alpha: alpha, lit: isTop ? Book.top : Book.under
            )
        }
        let covers = [Book.rest, Float.pi - Book.rest].map { angle in
            leaf("cover", stand * .turnY(-angle), lift: 0, now, alpha: alpha, lit: Book.cover)
        }
        return covers + leaves
    }

    /// One leaf of the book, lifted so that it lies on those beneath it.
    private func leaf(_ name: String, _ side: Matrix, lift: Float, _ now: Moment, alpha: Float, lit: Float) -> Placed {
        Placed(shape: name, model: side * .move(0, 0, lift), alpha: alpha, height: 220, material: now.material, lit: lit)
    }

    /// A lamp with six sides, each with a star in its window, and the flame in the middle. It hangs from its
    /// ring and turns slowly, so that light and lattice pass over each other.
    private func lamp(_ now: Moment, _ base: Matrix, alpha: Float) -> [Placed] {
        let hung = Matrix.chain(
            base, .turnY(now.time * 0.16), .scale(now.size * 1.12 / Lamp.height), .move(0, -Lamp.height * 0.47)
        )
        let sides = (0..<Lamp.sides).flatMap { index -> [Placed] in
            func side(_ name: String, low: Float, out: Float, lean: Float, lit: Float) -> Placed {
                let model = Matrix.chain(hung, .turnY(Float(index) * fullTurn / Float(Lamp.sides)), .move(0, low, out), .turnX(lean))
                return Placed(shape: name, model: model, alpha: alpha, height: Lamp.pane, material: now.material, lit: lit)
            }
            return [
                side("foot", low: 0, out: 130, lean: 0.8, lit: 0.6),
                side("pane", low: Lamp.paneLow, out: 165, lean: 0.08, lit: 0.86),
                side("roof", low: Lamp.paneLow + Lamp.pane - 2, out: 224, lean: -0.93, lit: 0.72),
            ]
        }
        // The flame is never quite still, and it is all light.
        let flicker = 1 + 0.05 * sin(now.time * 7.3) + 0.04 * sin(now.time * 11.9 + 1)
        let flame = Matrix.chain(
            hung, .move(0, Lamp.paneLow + 142), .turnY(now.time * -0.16), .turnZ(0.05 * sin(now.time * 2.1)),
            .scale(1.15, 1.15 * flicker, 1.15)
        )
        let ring = hung * .move(0, Lamp.height - 62), knob = Matrix.chain(hung, .move(0, Lamp.height - 138), .scale(33))
        return sides + [
            Placed(shape: "flame", model: flame, alpha: alpha, height: Lamp.flame, material: .porcelain, lit: 1, warmth: 1),
            Placed(shape: "ring", model: ring, alpha: alpha, height: 60, material: now.material, lit: 0.8),
            Placed(shape: Self.bead, model: knob, alpha: alpha, height: 1, material: now.material),
        ]
    }

    /// A string of 33 beads round the count. The bead at the top has just been counted.
    private func string(_ now: Moment, _ base: Matrix, alpha: Float) -> [Placed] {
        // As wide as the screen allows, but never higher than the room that the page leaves for it.
        let radius = min(now.width * 0.262, now.size * 0.86)
        let leaning = base * .turnX(-0.5)
        let count = Float(Self.beadCount)
        // The more of the round is said, the warmer every counted bead becomes.
        let warmth = mix(0.12, 0.75, min(1, max(0, now.beadsLit / count)))
        let beads = (0..<Self.beadCount).map { index -> Placed in
            let along = Float(index) * fullTurn / count - now.string
            let fromTop = along - (along / fullTurn).rounded() * fullTurn
            let near = exp(-fromTop * fromTop * 60)
            let angle = Float.pi / 2 + along
            let model = Matrix.chain(
                leaning,
                .move(cos(angle) * radius, sin(angle) * radius + near * 4, near * 16),
                .scale(radius * 0.0885 * (1 + near * 0.28))
            )
            // The bead at the top was counted last, and those before it lie behind it along the string.
            let steps = now.string * count / fullTurn - Float(index)
            let behind = steps - (steps / count).rounded(.down) * count
            let lit = min(1, max(0, now.beadsLit - behind))
            return Placed(
                shape: Self.bead, model: model, alpha: alpha, height: 1, material: now.material,
                lit: mix(Self.uncounted, 1, lit), warmth: warmth * lit
            )
        }
        let middle = Matrix.chain(base, .turnX(-0.1), .move(0, 0, 26))
        return beads + line(now, middle, now.beads, size: now.size * 0.34, widest: radius * 1.3, alpha: alpha)
    }

    private func needle(_ now: Moment, turn: Float, isFacing: Bool) -> Placed? {
        guard let shape = shapes["needle"] else { return nil }
        let model = Matrix.chain(
            now.base(), .turnX(-0.72), .turnZ(-turn * .pi / 180), .scale(now.size * 1.15 / shape.width)
        )
        return Placed(
            shape: "needle", model: model, alpha: now.alpha, height: Self.letter, material: now.material,
            lit: isFacing ? 1 : 0.45
        )
    }

    private func fitted(_ now: Moment, _ name: String, _ base: Matrix, width: Float, alpha: Float) -> Placed? {
        guard let shape = shapes[name] else { return nil }
        let model = Matrix.chain(
            base, .scale(width / shape.width),
            .move(-(shape.left + shape.right) / 2, -(shape.bottom + shape.top) / 2)
        )
        return Placed(shape: name, model: model, alpha: alpha, height: shape.top, material: now.material)
    }
}
