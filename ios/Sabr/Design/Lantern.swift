import SwiftUI

/// The parts of a hanging lantern, in shares of its width and height.
struct LanternShape {
    let glass: Path, frame: Path, ribs: Path

    init(_ size: CGSize) {
        func at(_ x: CGFloat, _ y: CGFloat) -> CGPoint { CGPoint(x: size.width * x, y: size.height * y) }
        glass = Path { path in
            path.move(to: at(0.24, 0.36))
            path.addCurve(to: at(0.3, 0.86), control1: at(0.08, 0.5), control2: at(0.14, 0.7))
            path.addLine(to: at(0.7, 0.86))
            path.addCurve(to: at(0.76, 0.36), control1: at(0.86, 0.7), control2: at(0.92, 0.5))
            path.closeSubpath()
        }
        frame = Path { path in
            // The roof, with the ring it hangs by.
            path.move(to: at(0.17, 0.37))
            path.addCurve(to: at(0.46, 0.13), control1: at(0.24, 0.27), control2: at(0.42, 0.24))
            path.addLine(to: at(0.54, 0.13))
            path.addCurve(to: at(0.83, 0.37), control1: at(0.58, 0.24), control2: at(0.76, 0.27))
            path.closeSubpath()
            // The foot.
            path.addLines([
                at(0.25, 0.855), at(0.75, 0.855), at(0.7, 0.905), at(0.58, 0.925), at(0.5, 0.985), at(0.42, 0.925), at(0.3, 0.905),
            ])
            path.closeSubpath()
        }
        ribs = Path { path in
            for (bulge, end) in [(0.34, 0.37), (0.5, 0.5), (0.66, 0.63)] {
                path.move(to: at(0.5 + (end - 0.5) * 1.6, 0.36))
                path.addQuadCurve(to: at(end, 0.86), control: at(0.5 + (bulge - 0.5) * 1.9, 0.6))
            }
        }
    }
}

/// A hanging lantern whose glass fills with light from below, as high as `share`. Full, a flame burns in it.
struct LanternView: View {
    let share: Double
    let isCurrent: Bool
    @Environment(\.accessibilityReduceMotion) private var isStill
    @State private var filled = 0.0

    var body: some View {
        let burns = !isStill && (isCurrent || share >= 1)
        TimelineView(.animation(minimumInterval: 1 / 30, paused: !burns)) { now in
            let time = burns ? now.date.timeIntervalSinceReferenceDate.truncatingRemainder(dividingBy: 1_000) * 1.2 : 0
            LanternFace(filled: isStill ? share : filled, breath: 1 + 0.05 * sin(time * 2) + 0.03 * sin(time * 5 + 1), isCurrent: isCurrent)
        }
        .onAppear { fill(share) }
        .onChange(of: share, perform: fill)
        .accessibilityHidden(true)
    }

    private func fill(_ share: Double) { withAnimation(.spring(response: 1.1, dampingFraction: 0.7)) { filled = share } }
}

private struct LanternFace: View, Animatable {
    /// The glow reaches this many times the height of the lantern beyond its glass.
    private static let room: CGFloat = 0.9

    var filled: Double
    let breath: Double
    let isCurrent: Bool
    @Environment(\.windowColors) private var colors

    var animatableData: Double {
        get { filled }
        set { filled = newValue }
    }

    var body: some View {
        GeometryReader { area in
            let room = area.size.height * Self.room
            Canvas { context, _ in
                context.translateBy(x: room, y: room)
                draw(context, area.size)
            }
            .frame(width: area.size.width + room * 2, height: area.size.height + room * 2)
            .offset(x: -room, y: -room)
        }
        .allowsHitTesting(false)
    }

    private func draw(_ context: GraphicsContext, _ size: CGSize) {
        let filled = min(1, max(0, filled)), shape = LanternShape(size)
        let metal = colors.isDark ? colors.rim : colors.ink
        let heart = CGPoint(x: size.width / 2, y: size.height * 0.66)
        let strength = (0.12 + 0.6 * filled + (isCurrent ? 0.14 : 0)) * breath
        context.glow(heart, size.height * (0.55 + 0.35 * filled) * breath, colors.light, min(0.85, max(0, strength)))
        var glass = context
        glass.clip(to: shape.glass)
        let whole = CGRect(origin: .zero, size: size), top = size.height * (0.86 - 0.5 * filled)
        glass.fill(Path(whole), with: .color(colors.ink.opacity(0.12)))
        glass.fill(
            Path(CGRect(x: 0, y: top, width: size.width, height: size.height - top)),
            with: .linearGradient(
                Gradient(colors: [colors.light.opacity(0.55), colors.light, colors.light]),
                startPoint: CGPoint(x: 0, y: top), endPoint: CGPoint(x: 0, y: size.height * 0.86)
            )
        )
        glass.fill(
            Path(CGRect(x: 0, y: top, width: size.width, height: size.height - top)),
            with: .linearGradient(
                Gradient(colors: [.white.opacity(0), .white.opacity(0.55 * filled)]),
                startPoint: CGPoint(x: 0, y: (top + size.height * 0.86) / 2), endPoint: CGPoint(x: 0, y: size.height * 0.86)
            )
        )
        if filled > 0 { flame(glass, heart, size.height * 0.2 * filled * breath, filled) }
        let line = max(1, size.width * 0.028)
        context.stroke(shape.ribs, with: .color(metal.opacity(0.55)), lineWidth: line * 0.7)
        context.stroke(shape.glass, with: .color(metal), lineWidth: line)
        context.fill(shape.frame, with: .color(metal))
        context.stroke(
            Path(centre: CGPoint(x: size.width / 2, y: size.height * 0.075), radius: size.width * 0.085), with: .color(metal), lineWidth: line * 1.2
        )
    }

    private func flame(_ context: GraphicsContext, _ heart: CGPoint, _ high: Double, _ filled: Double) {
        let wide = high * 0.42, foot = CGPoint(x: heart.x, y: heart.y + high * 0.55), tip = CGPoint(x: foot.x, y: foot.y - high)
        let flame = Path { path in
            path.move(to: foot)
            path.addCurve(
                to: tip, control1: CGPoint(x: foot.x - wide * 1.3, y: foot.y - high * 0.25),
                control2: CGPoint(x: foot.x - wide * 0.3, y: foot.y - high * 0.6)
            )
            path.addCurve(
                to: foot, control1: CGPoint(x: foot.x + wide * 0.3, y: foot.y - high * 0.6),
                control2: CGPoint(x: foot.x + wide * 1.3, y: foot.y - high * 0.25)
            )
        }
        context.fill(flame, with: .color(.white.opacity(0.95 * filled)))
    }
}
