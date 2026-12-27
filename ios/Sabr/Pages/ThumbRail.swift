import SwiftUI

/// The bar below the page, where the thumb already is while a phone is held. Sliding along it takes the light
/// from word to word without a finger ever lying on the words. A thumb that rests lets the light go on by
/// itself until it is lifted, and a tap is one word more. When the light `goesByItself`, a tap starts it and
/// stops it.
struct ThumbRail: View {
    private static let high: CGFloat = 72, side: CGFloat = 14, rest = 0.72

    @ObservedObject var lamp: Lamp
    let goesByItself: Bool
    let pace: () -> ReadingPace
    @StateObject private var rail = Rail()
    @GestureState private var isTouched = false
    @Environment(\.windowColors) private var colors

    var body: some View {
        RailFace(
            offset: rail.offset, lit: rail.thumb != .away || lamp.isRunning ? 1 : Self.rest,
            sign: !goesByItself ? .none : lamp.isRunning ? .pause : .go, colors: colors
        )
        .animation(.interactiveSpring(response: 0.22), value: rail.offset)
        .animation(.easeOut(duration: 0.2), value: rail.thumb)
        .frame(maxWidth: Spacing.widest)
        .frame(height: Self.high)
        .background(colors.groove, in: RoundedRectangle(cornerRadius: 22, style: .continuous))
        .contentShape(Rectangle())
        .gesture(slide)
        .onChange(of: isTouched) { if !$0 { rail.leave(lamp) } }
        .padding(.horizontal, Self.side)
        // The Qur'an goes to the left, whichever way the user's own language goes.
        .environment(\.layoutDirection, .leftToRight)
        .accessibilityElement()
        .accessibilityLabel(Say.text(!goesByItself ? "light_next" : lamp.isRunning ? "light_rest" : "light_go"))
        .accessibilityAddTraits(.isButton)
        .accessibilityAction { rail.tap(lamp, goesByItself, pace) }
        .onDisappear { rail.stop() }
    }

    private var slide: some Gesture {
        DragGesture(minimumDistance: 0, coordinateSpace: .global)
            .updating($isTouched) { _, isTouched, _ in isTouched = true }
            .onChanged { rail.touch($0.translation, lamp, goesByItself, pace) }
            .onEnded { _ in
                if rail.lift(lamp) {
                    Touch.tap()
                    rail.tap(lamp, goesByItself, pace)
                }
            }
    }
}

/// What the thumb asks of the light.
@MainActor
final class Rail: ObservableObject {
    enum Thumb { case away, resting, sliding }

    /// A sweep of the thumb over the bar is about a line of the page.
    static let word: CGFloat = 34
    private static let slop: CGFloat = 8
    private static let hold: UInt64 = 480_000_000

    @Published private(set) var thumb = Thumb.away
    /// How far the thumb is from where it came down.
    @Published private(set) var offset: CGFloat = 0
    private var walk = ThumbWalk(perWord: Double(word))
    private var last = CGSize.zero
    /// The first way a thumb goes, along the bar or up and down, is the one that counts.
    private var isAlong: Bool?
    private var wentOn = false
    private var walking: Task<Void, Never>?
    private var holding: Task<Void, Never>?

    func touch(_ way: CGSize, _ lamp: Lamp, _ goesByItself: Bool, _ pace: @escaping () -> ReadingPace) {
        if thumb == .away { down(lamp, goesByItself, pace) }
        if isAlong == nil {
            guard hypot(way.width, way.height) >= Self.slop else { return }
            isAlong = abs(way.width) >= abs(way.height)
            holding?.cancel()
            wentOn = false
            lamp.rest()
            thumb = .sliding
        }
        // Arabic goes to the left, and a page goes up.
        let moved = isAlong == true ? way.width - last.width : way.height - last.height
        last = way
        offset += moved
        walk.slide(-Double(moved))
        go(lamp)
    }

    private func down(_ lamp: Lamp, _ goesByItself: Bool, _ pace: @escaping () -> ReadingPace) {
        thumb = .resting
        (last, isAlong, wentOn) = (.zero, nil, false)
        walk.stop()
        guard !goesByItself else { return }
        holding = Task { [weak self] in
            try? await Task.sleep(nanoseconds: Self.hold)
            guard !Task.isCancelled, let self, self.thumb == .resting else { return }
            self.wentOn = true
            Touch.play(Feelings.kept)
            lamp.run(pace)
        }
    }

    /// Whether it was only a tap.
    func lift(_ lamp: Lamp) -> Bool {
        let isTap = thumb == .resting && !wentOn
        leave(lamp)
        return isTap
    }

    /// The thumb is gone, also when something else took it away.
    func leave(_ lamp: Lamp) {
        guard thumb != .away else { return }
        holding?.cancel()
        if wentOn { lamp.rest() }
        wentOn = false
        thumb = .away
        offset = 0
        walk.lift()
    }

    func tap(_ lamp: Lamp, _ goesByItself: Bool, _ pace: @escaping () -> ReadingPace) {
        if goesByItself {
            lamp.isRunning ? lamp.rest() : lamp.run(pace)
        } else {
            walk.step()
            go(lamp)
        }
    }

    func stop() {
        holding?.cancel()
        walking?.cancel()
        walk.stop()
    }

    /// Takes the light to where the thumb wants it, one word after the other.
    private func go(_ lamp: Lamp) {
        guard walking == nil, walk.ahead != 0 else { return }
        walking = Task { [weak self] in
            while !Task.isCancelled, let wait = self?.next(lamp) { try? await Task.sleep(nanoseconds: UInt64(wait) * 1_000_000) }
            self?.walking = nil
        }
    }

    /// How long the light stays on the next word, or nil when it has arrived.
    private func next(_ lamp: Lamp) -> Int? {
        let wait = ThumbWalk.millis(walk.ahead), way = walk.take()
        guard way != 0 else { return nil }
        if lamp.step(way) { return wait }
        walk.stop()
        return nil
    }
}

/// A string of small marks that goes with the thumb, the light that is led, and the way it goes.
private struct RailFace: View, Animatable {
    enum Sign { case none, go, pause }

    var offset: CGFloat
    var lit: Double
    let sign: Sign
    let colors: WindowColors

    var animatableData: AnimatablePair<CGFloat, Double> {
        get { AnimatablePair(offset, lit) }
        set { (offset, lit) = (newValue.first, newValue.second) }
    }

    var body: some View {
        Canvas { context, size in
            let gap = Rail.word, radius: CGFloat = 15, home = size.width - 46, middle = size.height / 2
            let ball = CGPoint(x: min(size.width - radius * 2, max(radius * 2, home + offset)), y: middle)
            var x = home + offset.truncatingRemainder(dividingBy: gap)
            x -= gap * (x / gap).rounded(.down)
            while x < size.width {
                let edge = min(1, max(0, min(x, size.width - x) / (gap * 1.6)))
                let near = 1 - min(1, abs(x - ball.x) / (gap * 3))
                if abs(x - ball.x) > radius * 1.5 {
                    context.fill(
                        Path(centre: CGPoint(x: x, y: middle), radius: 2 + 1.2 * near * lit),
                        with: .color(colors.ink.opacity(edge * (0.22 + 0.5 * near * lit)))
                    )
                }
                x += gap
            }
            Ball.draw(in: context, at: ball, radius: radius * (0.86 + 0.14 * lit), lit: lit, colors: colors)
            draw(context, ball)
        }
    }

    private func draw(_ context: GraphicsContext, _ ball: CGPoint) {
        let ink = colors.isDark ? colors.ground : colors.ink, line = StrokeStyle(lineWidth: 2.4, lineCap: .round), s: CGFloat = 5
        switch sign {
        case .none:
            for (index, strength) in [0.9, 0.45].enumerated() {
                let left = ball.x - s * 0.9 + CGFloat(index) * s
                var arrow = Path()
                arrow.move(to: CGPoint(x: left + s * 0.7, y: ball.y - s))
                arrow.addLine(to: CGPoint(x: left - s * 0.3, y: ball.y))
                arrow.addLine(to: CGPoint(x: left + s * 0.7, y: ball.y + s))
                context.stroke(arrow, with: .color(ink.opacity(strength)), style: line)
            }
        case .go:
            var arrow = Path()
            arrow.move(to: CGPoint(x: ball.x + s * 0.8, y: ball.y - s * 1.1))
            arrow.addLine(to: CGPoint(x: ball.x - s * 1.1, y: ball.y))
            arrow.addLine(to: CGPoint(x: ball.x + s * 0.8, y: ball.y + s * 1.1))
            arrow.closeSubpath()
            context.fill(arrow, with: .color(ink))
        case .pause:
            for side in [-0.6, 0.6] {
                var bar = Path()
                bar.move(to: CGPoint(x: ball.x + side * s, y: ball.y - s))
                bar.addLine(to: CGPoint(x: ball.x + side * s, y: ball.y + s))
                context.stroke(bar, with: .color(ink), style: line)
            }
        }
    }
}
