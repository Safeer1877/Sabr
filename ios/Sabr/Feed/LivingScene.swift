import SwiftUI

/// One drawing that lives. `draw` shows it as it is after some seconds, always in the same way. What stands
/// out in it is at the right, or at the left when the words begin at the right. The Android app draws the same.
final class LivingScene {
    private static let steps = 36, leaves = 17, ridge = 120
    private static let cream = rgb(0xFFF8EA)

    let kind: SceneKind
    private let spots: [Double]
    private let turn: Double
    /// What only depends on the size, and need not be made again for every moment.
    private var measured = CGSize.zero
    private var pattern = Path()
    private var vines: [Vine] = []

    init(_ kind: SceneKind, seed: Int) {
        self.kind = kind
        // Always the same luck for the same hadith.
        var chance = Chance(seed)
        spots = (0..<640).map { _ in Double.random(in: 0..<1, using: &chance) }
        turn = Double.random(in: 0..<1, using: &chance)
    }

    private func x(_ spot: Int) -> Double { spots[spot * 4] }
    private func y(_ spot: Int) -> Double { spots[spot * 4 + 1] }
    private func a(_ spot: Int) -> Double { spots[spot * 4 + 2] }
    private func b(_ spot: Int) -> Double { spots[spot * 4 + 3] }

    func draw(_ context: GraphicsContext, _ size: CGSize, time: Double, isMirrored: Bool = false) {
        var here = context
        if isMirrored {
            here.translateBy(x: size.width, y: 0)
            here.scaleBy(x: -1, y: 1)
        }
        let page = Ground(context: here, w: size.width, h: size.height)
        switch kind {
        case .night: night(page, time)
        case .dunes: dunes(page, time)
        case .rain: rain(page, time)
        case .girih: girih(page, time)
        case .lanterns: lanterns(page, time)
        case .mountains: mountains(page, time)
        case .sea: sea(page, time)
        case .garden: garden(page, time)
        }
        measured = size
    }

    /// Quiet shade behind the words, so that they can be read over every drawing.
    func veil(_ context: GraphicsContext, _ size: CGSize) {
        let strength: Double
        switch kind {
        case .dunes, .mountains: strength = 0.42
        case .lanterns, .rain: strength = 0.3
        case .garden: strength = 0.36
        default: strength = 0.24
        }
        let edge = Color.black.opacity(strength * 0.45), middle = Color.black.opacity(strength)
        context.fill(Path(CGRect(origin: .zero, size: size)), with: .linearGradient(
            Gradient(stops: [.init(color: edge, location: 0), .init(color: middle, location: 0.22), .init(color: middle, location: 0.8), .init(color: edge, location: 1)]),
            startPoint: .zero, endPoint: CGPoint(x: 0, y: size.height)
        ))
    }

    // MARK: - The night

    private func night(_ page: Ground, _ time: Double) {
        let (w, h, unit) = (page.w, page.h, page.unit)
        page.sky(0x070B26, 0x141C4F, 0x2F2F74, 0x6A4A86)
        stars(page, time, 74, 0.86)
        let centre = CGPoint(x: w * (0.78 + 0.06 * turn), y: w * 0.16)
        page.glow(rgb(0xFFE3AE), centre, w * 0.5, 0.32 + 0.04 * sin(time * 0.6))
        moon(page, centre, w * 0.085)
        // Now and then a star falls.
        let fall = (time + turn * 9).truncatingRemainder(dividingBy: 9)
        if fall < 1 {
            let head = CGPoint(x: w * (0.72 - 0.5 * fall), y: h * (0.08 + 0.2 * fall)), tail = head + CGPoint(x: w * 0.15, y: -h * 0.05)
            let trail = Gradient(colors: [Self.cream.opacity(sin(fall * .pi)), Self.cream.opacity(0)])
            page.context.stroke(line(head, tail), with: .linearGradient(trail, startPoint: head, endPoint: tail), style: page.round(1.8 * unit))
        }
        for index in 0..<3 { cloud(page, time, index, rgb(0xB9A7E0), 0.6 + 0.1 * Double(index)) }
        city(page, rgb(0x0B0C2A))
    }

    private func stars(_ page: Ground, _ time: Double, _ count: Int, _ lowest: Double) {
        for spot in 0..<count {
            let shine = 0.45 + 0.55 * sin(time * (0.5 + a(spot)) + b(spot) * 7), radius = (0.5 + 1.3 * b(spot) * b(spot)) * page.unit
            page.dot(CGPoint(x: x(spot) * page.w, y: y(spot) * page.h * lowest), radius, Self.cream.opacity(min(0.95, max(0.08, 0.2 + 0.7 * shine))))
        }
    }

    private func moon(_ page: Ground, _ centre: CGPoint, _ radius: Double) {
        var moon = page.context
        moon.clip(to: Path(centre: centre + CGPoint(x: radius * 0.46, y: -radius * 0.2), radius: radius * 0.86), options: .inverse)
        moon.fill(Path(centre: centre, radius: radius), with: .linearGradient(
            Gradient(colors: [rgb(0xFFF6DF), rgb(0xF3CF93)]), startPoint: centre - CGPoint(x: radius, y: 0), endPoint: CGPoint(x: page.w, y: page.h)
        ))
    }

    private func cloud(_ page: Ground, _ time: Double, _ index: Int, _ color: Color, _ height: Double) {
        let wide = page.w * (0.7 + 0.4 * a(index))
        let along = (x(index) + time * (0.004 + 0.004 * b(index))).truncatingRemainder(dividingBy: 1) * (page.w + wide) - wide
        page.haze(color, CGPoint(x: along + wide / 2, y: page.h * height), wide / 2, flat: page.h * 0.07 / wide, 0.2)
    }

    /// Domes and two minarets against the sky, with a few windows that are lit.
    private func city(_ page: Ground, _ color: Color) {
        let (w, h) = (page.w, page.h), ground = h * 0.965
        let city = Path { path in
            path.move(to: CGPoint(x: 0, y: h))
            path.addLine(to: CGPoint(x: 0, y: ground))
            dome(&path, w * 0.02, w * 0.17, ground, h * 0.03)
            minaret(&path, w * 0.215, w * 0.021, ground, h * 0.13)
            dome(&path, w * 0.27, w * 0.56, ground - h * 0.022, w * 0.14)
            minaret(&path, w * 0.6, w * 0.021, ground, h * 0.13)
            dome(&path, w * 0.68, w * 0.8, ground, h * 0.024)
            dome(&path, w * 0.85, w * 0.98, ground, h * 0.032)
            path.addLine(to: CGPoint(x: w, y: ground))
            path.addLine(to: CGPoint(x: w, y: h))
            path.closeSubpath()
        }
        page.context.fill(city, with: .color(color))
        for window in 0..<6 { page.dot(CGPoint(x: w * (0.33 + 0.036 * Double(window)), y: h * 0.972), 1.5 * page.unit, rgb(0xFFC879).opacity(0.85)) }
    }

    private func dome(_ path: inout Path, _ from: Double, _ to: Double, _ ground: Double, _ high: Double) {
        let middle = (from + to) / 2
        path.addLine(to: CGPoint(x: from, y: ground))
        path.addCurve(
            to: CGPoint(x: middle, y: ground - high * 1.25), control1: CGPoint(x: from - high * 0.12, y: ground - high * 0.7),
            control2: CGPoint(x: middle - high * 0.2, y: ground - high * 0.86)
        )
        path.addCurve(
            to: CGPoint(x: to, y: ground), control1: CGPoint(x: middle + high * 0.2, y: ground - high * 0.86),
            control2: CGPoint(x: to + high * 0.12, y: ground - high * 0.7)
        )
    }

    private func minaret(_ path: inout Path, _ middle: Double, _ wide: Double, _ ground: Double, _ high: Double) {
        let top = ground - high
        let side = [(0.5, ground), (0.5, top), (0.85, top), (0.85, top - wide * 0.35), (0.4, top - wide * 0.35), (0.4, top - wide * 1.4)]
        for (away, y) in side { path.addLine(to: CGPoint(x: middle - wide * away, y: y)) }
        path.addLine(to: CGPoint(x: middle, y: top - wide * 2.8))
        for (away, y) in side.reversed() { path.addLine(to: CGPoint(x: middle + wide * away, y: y)) }
    }

    // MARK: - The dunes

    private func dunes(_ page: Ground, _ time: Double) {
        page.sky(0x22143F, 0x5B2650, 0xA54A4C, 0xD9824F)
        stars(page, time, 26, 0.3)
        let sun = CGPoint(x: page.w * (0.44 + 0.34 * turn), y: page.h * 0.705)
        page.glow(rgb(0xFFD08A), sun, page.w * 0.75, 0.6)
        page.dot(sun, page.w * 0.075, rgb(0xFFC27A).opacity(0.75))
        dune(page, 0.76, 0.03, 1.1, turn * 6, 0xB45A45, 0x8C3E40)
        dune(page, 0.815, 0.045, 0.8, 2 + turn * 5, 0x93433F, 0x6A2B3C)
        dune(page, 0.89, 0.05, 0.9, 4.4 + turn * 4, 0x6C2C3B, 0x3D1831)
        // Sand that the wind takes along over the crests.
        for spot in 0..<46 {
            let along = (x(spot) + time * (0.03 + 0.05 * a(spot))).truncatingRemainder(dividingBy: 1)
            let lift = sin(along * 9 + time * 0.7 + b(spot) * 6), alpha = 0.5 * sin(along * .pi) * (0.3 + 0.7 * b(spot))
            let at = CGPoint(x: along * page.w, y: page.h * (0.75 + 0.18 * y(spot) + 0.008 * lift))
            page.context.stroke(
                line(at, at + CGPoint(x: 6 * page.unit * (0.4 + a(spot)), y: 0)), with: .color(rgb(0xFFDCA6).opacity(alpha)), style: page.round(page.unit)
            )
        }
    }

    private func dune(_ page: Ground, _ top: Double, _ high: Double, _ waves: Double, _ shift: Double, _ light: Int, _ dark: Int) {
        let dune = page.ground(Self.steps) { along in
            // Steep on the side away from the wind, long on the other.
            let across = along * Double.pi * 2 * waves, small = sin(across * 2 + shift * 2 + 0.7)
            return top - high * (sin(across + shift) + 0.32 * small)
        }
        page.context.fill(dune, with: page.down([rgb(light), rgb(dark)], from: top - high, to: top + 0.14))
    }

    // MARK: - The rain

    private func rain(_ page: Ground, _ time: Double) {
        let (w, h, unit) = (page.w, page.h, page.unit)
        page.sky(0x0A1526, 0x15304A, 0x28526E, 0x1A3B55)
        page.glow(rgb(0xB7DCF2), CGPoint(x: w * (0.3 + 0.4 * turn), y: 0), w * 0.9, 0.3)
        let water = h * 0.8
        page.context.fill(Path(CGRect(x: 0, y: water, width: w, height: h - water)), with: page.down([rgb(0x3B6E8A), rgb(0x0E2539)], from: 0.8, to: 1))
        for spot in 0..<64 {
            let fallen = (y(spot) + time * (0.55 + 0.5 * a(spot))).truncatingRemainder(dividingBy: 1)
            let lands = water + (h - water) * b(spot) * 0.9, long = h * (0.028 + 0.03 * a(spot))
            let foot = CGPoint(x: x(spot) * w - fallen * w * 0.05, y: fallen * (lands + long)), shown = min(foot.y, lands)
            guard shown > foot.y - long else { continue }
            page.context.stroke(
                line(CGPoint(x: foot.x + 2 * unit, y: foot.y - long), CGPoint(x: foot.x, y: shown)),
                with: .color(rgb(0xD5EDFA).opacity(0.16 + 0.34 * a(spot))), style: page.round((0.8 + 0.7 * a(spot)) * unit)
            )
        }
        for spot in 0..<22 {
            let age = (time * 0.55 + a(spot) * 5).truncatingRemainder(dividingBy: 1), depth = b(spot)
            let centre = CGPoint(x: x(spot) * w, y: water + (h - water) * (0.06 + 0.86 * depth))
            for ring in 0..<2 {
                let grown = age - Double(ring) * 0.22
                guard grown > 0 else { continue }
                let reach = w * 0.1 * (0.35 + 0.65 * depth) * grown
                let area = CGRect(x: centre.x - reach, y: centre.y - reach * 0.3, width: reach * 2, height: reach * 0.6)
                page.context.stroke(Path(ellipseIn: area), with: .color(rgb(0xDFF3FC).opacity(0.55 * (1 - age))), lineWidth: unit)
            }
        }
    }

    // MARK: - The pattern

    private func girih(_ page: Ground, _ time: Double) {
        page.sky(0x081B36, 0x0D2F52, 0x123A5C, 0x0A2140)
        if measured != CGSize(width: page.w, height: page.h) { pattern = lattice(page) }
        let centre = CGPoint(x: page.w * (0.5 + 0.42 * sin(time * 0.21 + turn * 6)), y: page.h * (0.5 + 0.44 * cos(time * 0.17 + turn * 4)))
        let gold = rgb(0xF2C078)
        page.context.stroke(pattern, with: .color(gold.opacity(0.13)), lineWidth: 1.1 * page.unit)
        page.context.stroke(pattern, with: .radialGradient(
            Gradient(stops: [
                .init(color: rgb(0xFFE9BF).opacity(0.95), location: 0), .init(color: gold.opacity(0.5), location: 0.4), .init(color: gold.opacity(0), location: 1),
            ]),
            center: centre, startRadius: 0, endRadius: page.w * (0.62 + 0.05 * sin(time * 0.8))
        ), style: page.round(1.7 * page.unit))
        page.glow(gold, centre, page.w * 0.6, 0.15)
    }

    /// Stars of eight points in rows, joined at their tips, as on the walls of Fez and Granada.
    private func lattice(_ page: Ground) -> Path {
        let cell = page.w / 3, rows = Int(page.h / cell) + 2, top = (page.h - Double(rows) * cell) / 2
        return Path { path in
            for row in 0...rows {
                for column in 0...3 {
                    let centre = CGPoint(x: Double(column) * cell, y: top + Double(row) * cell)
                    star(&path, centre, cell * 0.5, cell * 0.383)
                    star(&path, centre, cell * 0.25, cell * 0.19)
                    star(&path, centre + CGPoint(x: cell / 2, y: cell / 2), cell * 0.207, cell * 0.146)
                    for side in 0..<8 {
                        let way = direction(.pi / 4 * Double(side) + .pi / 8)
                        path.move(to: centre + way * (cell * 0.19))
                        path.addLine(to: centre + way * (cell * 0.383))
                    }
                }
            }
        }
    }

    private func star(_ path: inout Path, _ centre: CGPoint, _ tip: Double, _ dent: Double) {
        path.addLines((0..<16).map { centre + direction(.pi / 8 * Double($0)) * ($0 % 2 == 0 ? tip : dent) })
        path.closeSubpath()
    }

    // MARK: - The lanterns

    private func lanterns(_ page: Ground, _ time: Double) {
        page.sky(0x170B28, 0x3A173D, 0x6B2A40, 0x8F4038)
        let gold = rgb(0xFFC46B)
        // Sparks rise from below.
        for spot in 0..<34 {
            let risen = (y(spot) + time * (0.012 + 0.02 * a(spot))).truncatingRemainder(dividingBy: 1)
            let sway = 0.02 * sin(time * 0.6 + b(spot) * 9), alpha = sin(risen * .pi) * (0.25 + 0.5 * a(spot))
            let at = CGPoint(x: page.w * (x(spot) + sway), y: page.h * (1 - risen))
            page.dot(at, 4.5 * page.unit, gold.opacity(alpha * 0.25))
            page.dot(at, 1.3 * page.unit, rgb(0xFFE6B8).opacity(alpha))
        }
        for (index, (along, down)) in [(0.62, 0.03), (0.775, 0.1), (0.92, 0.05)].enumerated() {
            let wide = page.w * (0.095 + 0.03 * a(index)), body = CGSize(width: wide, height: wide * 1.4)
            var hung = page
            hung.context.translateBy(x: page.w * along, y: 0)
            hung.context.rotate(by: .degrees(2.6 * sin(time * (0.55 + 0.2 * b(index)) + Double(index) * 1.7)))
            hanging(hung, page.w * down, body, time + Double(index) * 2, gold)
        }
    }

    private func hanging(_ page: Ground, _ down: Double, _ body: CGSize, _ time: Double, _ gold: Color) {
        let breath = 1 + 0.07 * sin(time * 2.1) + 0.04 * sin(time * 5.3), unit = page.unit
        page.context.stroke(line(.zero, CGPoint(x: 0, y: down + body.height * 0.03)), with: .color(gold.opacity(0.6)), lineWidth: 1.2 * unit)
        page.glow(gold, CGPoint(x: 0, y: down + body.height * 0.64), body.height * 1.7 * breath, 0.5)
        var here = page.context
        here.translateBy(x: -body.width / 2, y: down)
        let shape = LanternShape(body), metal = rgb(0x3B1620)
        here.fill(shape.glass, with: .radialGradient(
            Gradient(colors: [rgb(0xFFF3D2), gold, rgb(0xD9703F)]), center: CGPoint(x: body.width / 2, y: body.height * 0.66),
            startRadius: 0, endRadius: body.height * 0.42 * breath
        ))
        here.stroke(shape.ribs, with: .color(metal.opacity(0.75)), lineWidth: 1.2 * unit)
        here.stroke(shape.glass, with: .color(metal), lineWidth: 1.7 * unit)
        here.fill(shape.frame, with: .color(metal))
    }

    // MARK: - The mountains

    private func mountains(_ page: Ground, _ time: Double) {
        page.sky(0x141A45, 0x3F3673, 0x9A5A7E, 0xE39A78)
        stars(page, time, 30, 0.3)
        let sun = CGPoint(x: page.w * (0.32 + 0.36 * turn), y: page.h * (0.72 - 0.012 * sin(time * 0.15)))
        page.glow(rgb(0xFFD9A0), sun, page.w * 0.8, 0.62)
        page.dot(sun, page.w * 0.06, rgb(0xFFCFA0).opacity(0.75))
        ridge(page, 0.7, 0.11, 0, 0x8D5A86)
        mist(page, time, 0.755, 0)
        ridge(page, 0.78, 0.1, 40, 0x5E4079)
        mist(page, time, 0.825, 1)
        ridge(page, 0.86, 0.085, 80, 0x39295F)
        mist(page, time, 0.9, 2)
        ridge(page, 0.94, 0.06, 120, 0x1A163D)
    }

    private func ridge(_ page: Ground, _ top: Double, _ high: Double, _ from: Int, _ color: Int) {
        // Up and down in straight lines between 0 and 1.
        func peak(_ at: Double) -> Double { 1 - abs(at.truncatingRemainder(dividingBy: 1) * 2 - 1) }
        // Large peaks with smaller ones on them, and none like the next.
        let ridge = page.ground(Self.ridge) { along in
            let large = peak(along * 1.7 + x(from) * 3) + 0.42 * peak(along * 4.3 + y(from) * 3)
            let small = 0.2 * peak(along * 9.1 + a(from) * 3) + 0.08 * peak(along * 23 + b(from) * 3)
            return top - high * (large + small - 0.55)
        }
        page.context.fill(ridge, with: page.down([rgb(color), rgb(color).opacity(0.86)], from: top - high, to: 1))
    }

    private func mist(_ page: Ground, _ time: Double, _ height: Double, _ index: Int) {
        for spot in index * 3..<index * 3 + 3 {
            let wide = page.w * (0.9 + 0.5 * a(spot))
            let along = (x(spot) + time * (0.006 + 0.005 * b(spot))).truncatingRemainder(dividingBy: 1) * (page.w + wide) - wide
            page.haze(rgb(0xFFDCC8), CGPoint(x: along + wide / 2, y: page.h * height), wide / 2, flat: 0.09, 0.42)
        }
    }

    // MARK: - The sea

    private func sea(_ page: Ground, _ time: Double) {
        let (w, h) = (page.w, page.h), horizon = h * 0.66
        page.sky(0x050F26, 0x0B2A4A, 0x16506E, 0x0A2E4B)
        stars(page, time, 46, 0.5)
        let moon = CGPoint(x: w * (0.62 + 0.2 * turn), y: w * 0.17)
        page.glow(rgb(0xDDF1FF), moon, w * 0.55, 0.4)
        page.dot(moon, w * 0.052, rgb(0xF4FAFF))
        page.context.fill(Path(CGRect(x: 0, y: horizon, width: w, height: h - horizon)), with: page.down([rgb(0x1F6483), rgb(0x061A30)], from: 0.66, to: 1))
        // The way of light that the moon lays on the water.
        for spot in 0..<74 {
            let depth = b(spot) * b(spot), spread = w * (0.03 + 0.17 * depth)
            let shine = max(0, sin(time * (1.1 + 1.4 * a(spot)) + x(spot) * 9))
            let at = CGPoint(x: moon.x + (x(spot) * 2 - 1) * spread, y: horizon + (h - horizon) * depth)
            let half = CGPoint(x: w * (0.008 + 0.035 * depth) * (0.5 + a(spot)), y: 0)
            page.context.stroke(line(at - half, at + half), with: .color(rgb(0xE4F5FF).opacity(0.75 * shine)), style: page.round((0.9 + 1.6 * depth) * page.unit))
        }
        for swell in 0..<4 {
            let depth = Double(swell + 1) / 5
            wave(page, time, 0.66 + 0.34 * depth, depth, Double(swell))
        }
    }

    private func wave(_ page: Ground, _ time: Double, _ height: Double, _ depth: Double, _ index: Double) {
        let wave = page.ground(Self.steps) { along in
            let across = along * Double.pi, pace = time * (0.35 + 0.25 * depth)
            let long: Double = across * (5 - 2.4 * depth) + pace + index * 2, short: Double = across * 11 - time * 0.8 + index
            return height - (0.003 + 0.011 * depth) * (sin(long) + 0.35 * sin(short))
        }
        let deep = Color(red: mix(0x12, 0x04, depth), green: mix(0x49, 0x14, depth), blue: mix(0x6A, 0x2A, depth))
        page.context.fill(wave, with: page.down([deep.opacity(0.62), deep.opacity(0.2)], from: height, to: 1))
    }

    private func mix(_ from: Double, _ to: Double, _ part: Double) -> Double { (from + (to - from) * part) / 255 }

    // MARK: - The garden

    /// A stem as a line of points, with the way behind each of them.
    private struct Vine {
        let points: [CGPoint]
        let lengths: [Double]
        var length: Double { lengths.last ?? 0 }

        init(_ points: [CGPoint]) {
            self.points = points
            var lengths = [0.0]
            for (from, to) in zip(points, points.dropFirst()) { lengths.append((lengths.last ?? 0) + hypot(to.x - from.x, to.y - from.y)) }
            self.lengths = lengths
        }

        /// The point after a part of the way, and where the stem is heading there.
        func at(_ part: Double) -> (place: CGPoint, angle: Double) {
            let wanted = length * part, next = min(points.count - 1, max(1, lengths.firstIndex { $0 >= wanted } ?? points.count - 1))
            let from = points[next - 1], to = points[next], long = lengths[next] - lengths[next - 1]
            let rest = long > 0 ? (wanted - lengths[next - 1]) / long : 0
            return (from + (to - from) * rest, atan2(to.y - from.y, to.x - from.x))
        }
    }

    private func garden(_ page: Ground, _ time: Double) {
        let (w, h, unit) = (page.w, page.h, page.unit)
        page.sky(0x200B2A, 0x481841, 0x7A2C50, 0x4A1A3E)
        page.glow(rgb(0xFFB9A0), CGPoint(x: w / 2, y: h * 0.5), w * 0.9, 0.22)
        if measured != CGSize(width: w, height: h) { vines = [false, true].map { vine(page, isTop: $0) } }
        let gold = rgb(0xF6C58E), grown = min(1, 0.35 + time / 5)
        for (index, vine) in vines.enumerated() {
            var page = page
            // The lower one stands behind the names of those who passed the words on.
            if index == 1 { page.context.opacity = 0.45 }
            let end = vine.at(grown).place
            let stem = Path { $0.addLines(zip(vine.points, vine.lengths).filter { $0.1 < vine.length * grown }.map(\.0) + [end]) }
            page.context.stroke(stem, with: .color(gold.opacity(0.75)), style: page.round(1.8 * unit))
            for leaf in 0..<Self.leaves {
                let along = (Double(leaf) + 0.6) / Double(Self.leaves), opened = min(1, max(0, (grown - along) * 6))
                guard opened > 0 else { continue }
                let (place, angle) = vine.at(along), sway = 0.1 * sin(time * 0.7 + Double(leaf + index))
                self.leaf(
                    page, place, angle + (leaf % 2 == 0 ? 0.9 : -0.9) + sway, w * (0.07 - 0.035 * along) * opened, leaf % 3 == 0 ? rgb(0xE79A84) : gold
                )
            }
            if grown > 0.94 { blossom(page, vine.at(1).place, w * (index == 0 ? 0.075 : 0.055), time + Double(index)) }
        }
        // Petals that fall.
        for spot in 0..<16 {
            let fallen = (y(spot) + time * (0.022 + 0.02 * a(spot))).truncatingRemainder(dividingBy: 1)
            let at = CGPoint(x: w * (x(spot) + 0.05 * sin(time * 0.5 + b(spot) * 8)), y: h * fallen)
            leaf(page, at, time * 0.4 + b(spot) * 7, w * 0.028, rgb(0xFFC2C2).opacity(0.8 * sin(fallen * .pi)))
        }
    }

    /// From two corners a stem that rolls itself up, as in the margins of old books. The rest belongs to the words.
    private func vine(_ page: Ground, isTop: Bool) -> Vine {
        let reach = page.w * (isTop ? 0.2 : 0.27)
        return Vine((0...Self.steps * 2).map { step in
            let along = Double(step) / Double(Self.steps * 2)
            // First out of the corner, then in a spiral around one place.
            let angle = Double.pi * (1.1 + 2.9 * along), wide = reach * (1.05 - 0.85 * pow(along, 0.8))
            let x = reach * 0.4 + wide * cos(angle), y = reach * 0.42 + wide * sin(angle) * 1.05
            return CGPoint(x: page.w - x, y: isTop ? y : page.h - y)
        })
    }

    private func leaf(_ page: Ground, _ at: CGPoint, _ angle: Double, _ long: Double, _ color: Color) {
        let way = direction(angle), side = CGPoint(x: -way.y, y: way.x), tip = at + way * long, belly = at + way * (long * 0.45)
        page.context.fill(Path { path in
            path.move(to: at)
            path.addQuadCurve(to: tip, control: belly + side * (long * 0.34))
            path.addQuadCurve(to: at, control: belly - side * (long * 0.34))
        }, with: .color(color))
    }

    private func blossom(_ page: Ground, _ at: CGPoint, _ radius: Double, _ time: Double) {
        for petal in 0..<8 { leaf(page, at, .pi / 4 * (Double(petal) + 0.5), radius * 1.55, rgb(0xD9657B).opacity(0.9)) }
        for petal in 0..<8 { leaf(page, at, .pi / 4 * Double(petal) + 0.08 * sin(time * 0.6), radius * 1.25, rgb(0xFFB3A8).opacity(0.92)) }
        page.dot(at, radius * 0.26, rgb(0xFFE7B5))
    }
}

/// What a scene is drawn on.
private struct Ground {
    var context: GraphicsContext
    let w: Double, h: Double

    /// A point on a card that is as wide as a phone, so that a picture to share looks the same as the card.
    var unit: Double { w / 380 }

    func round(_ line: Double) -> StrokeStyle { StrokeStyle(lineWidth: line, lineCap: .round, lineJoin: .round) }

    func sky(_ colors: Int...) { context.fill(Path(CGRect(x: 0, y: 0, width: w, height: h)), with: down(colors.map(rgb), from: 0, to: 1)) }

    /// Colours from one height to another, in shares of the whole.
    func down(_ colors: [Color], from: Double, to: Double) -> GraphicsContext.Shading {
        .linearGradient(Gradient(colors: colors), startPoint: CGPoint(x: 0, y: h * from), endPoint: CGPoint(x: 0, y: h * to))
    }

    func dot(_ centre: CGPoint, _ radius: Double, _ color: Color) { context.fill(Path(centre: centre, radius: radius), with: .color(color)) }

    func glow(_ color: Color, _ centre: CGPoint, _ reach: Double, _ strength: Double) {
        context.fill(Path(centre: centre, radius: reach), with: .radialGradient(
            Gradient(stops: [
                .init(color: color.opacity(strength), location: 0), .init(color: color.opacity(strength * 0.42), location: 0.35),
                .init(color: color.opacity(0), location: 1),
            ]),
            center: centre, startRadius: 0, endRadius: reach
        ))
    }

    /// Light that lies flat, such as mist and clouds.
    func haze(_ color: Color, _ centre: CGPoint, _ reach: Double, flat: Double, _ strength: Double) {
        var lying = self
        lying.context.translateBy(x: centre.x, y: centre.y)
        lying.context.scaleBy(x: 1, y: flat)
        lying.glow(color, .zero, reach, strength)
    }

    /// Everything below a line from the left edge to the right. `height` gives it in shares of the whole.
    func ground(_ steps: Int, _ height: (Double) -> Double) -> Path {
        Path { path in
            path.move(to: CGPoint(x: 0, y: h))
            for step in 0...steps {
                let along = Double(step) / Double(steps)
                path.addLine(to: CGPoint(x: along * w, y: h * height(along)))
            }
            path.addLine(to: CGPoint(x: w, y: h))
            path.closeSubpath()
        }
    }
}

private func rgb(_ hex: Int) -> Color { Color(hex: hex) }

private func line(_ from: CGPoint, _ to: CGPoint) -> Path { Path { $0.addLines([from, to]) } }

private func direction(_ angle: Double) -> CGPoint { CGPoint(x: cos(angle), y: sin(angle)) }

private func + (one: CGPoint, other: CGPoint) -> CGPoint { CGPoint(x: one.x + other.x, y: one.y + other.y) }

private func - (one: CGPoint, other: CGPoint) -> CGPoint { CGPoint(x: one.x - other.x, y: one.y - other.y) }

private func * (one: CGPoint, times: Double) -> CGPoint { CGPoint(x: one.x * times, y: one.y * times) }
