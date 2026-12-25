import SwiftUI

/// The five places stand on the horizon, and the dawn is behind the one the user is in. It moves as the
/// pages do, and a finger can also be drawn along the ground from place to place.
struct HorizonBar: View {
    /// From the top of the light above the horizon down to the labels, without the phone's own bar.
    static let height: CGFloat = 112
    private static let labelTop: CGFloat = 69

    @ObservedObject var position: PlacePosition
    let isOn: Bool
    @EnvironmentObject private var router: Router
    @Environment(\.windowColors) private var colors
    @Environment(\.layoutDirection) private var direction
    @Environment(\.room) private var room
    @Environment(\.accessibilityReduceMotion) private var isStill
    /// Seconds since a place was entered.
    @State private var since = Ground.hopSeconds

    var body: some View {
        ZStack(alignment: .top) {
            Ground(
                at: position.at, power: isOn ? 1 : 0, since: since, hopping: router.tab,
                isRightToLeft: direction == .rightToLeft, colors: colors
            )
                .animation(.easeOut(duration: 0.8), value: isOn)
                .accessibilityHidden(true)
            GeometryReader { area in
                HStack(spacing: 0) {
                    ForEach(Tab.allCases) { tab in item(tab) }
                }
                .highPriorityGesture(
                    DragGesture(minimumDistance: 10)
                        .onChanged { finger in position.drag(place(finger.location.x / max(1, area.size.width))) }
                        .onEnded { _ in position.release() }
                )
            }
            .frame(height: Self.height)
        }
        .frame(height: Self.height + room.bottom)
        .accessibilityElement(children: .contain)
        .modifier(TabBarTrait())
        .onChange(of: router.tab) { _ in
            Touch.play(Feelings.place)
            if isStill { return }
            since = 0
            // Only once the start has been drawn, or there would be nothing to animate from.
            DispatchQueue.main.async {
                withAnimation(.linear(duration: Ground.hopSeconds)) { since = Ground.hopSeconds }
            }
        }
    }

    /// The place under the finger, from 0 to 4.
    private func place(_ along: CGFloat) -> CGFloat {
        let count = CGFloat(Tab.allCases.count)
        return min(count - 1, max(0, (direction == .rightToLeft ? 1 - along : along) * count - 0.5))
    }

    private func item(_ tab: Tab) -> some View {
        let isSelected = tab == position.nearest
        return Button {
            router.tab = tab
        } label: {
            Text(Say.text(tab.textKey))
                .font(Font(Typeface.font(12.5, weight: isSelected ? 800 : 600)))
                .foregroundColor(colors.groundInk)
                .lineLimit(1)
                .minimumScaleFactor(0.75)
                .opacity(0.72 + 0.28 * Places.nearness(position.at, tab.rawValue))
                .padding(.top, Self.labelTop)
                .frame(maxWidth: .infinity, maxHeight: .infinity, alignment: .top)
                .contentShape(Rectangle())
        }
        .buttonStyle(PressDepth())
        .accessibilityAddTraits(isSelected ? .isSelected : [])
        .accessibilityShowsLargeContentViewer { Text(Say.text(tab.textKey)) }
    }
}

/// VoiceOver then says "tab, 2 of 5".
private struct TabBarTrait: ViewModifier {
    func body(content: Content) -> some View {
        if #available(iOS 17.0, *) { content.accessibilityAddTraits(.isTabBar) } else { content }
    }
}

/// Where on the drawn horizon everything stands.
private struct Places {
    let position: CGFloat
    let isRightToLeft: Bool
    let width: CGFloat

    var dawn: CGFloat { centre(position) }

    func centre(_ index: CGFloat) -> CGFloat {
        let along = (index + 0.5) * width / CGFloat(Tab.allCases.count)
        return isRightToLeft ? width - along : along
    }

    /// The ground rises a little under the place the user is in, and the rise goes along with the finger.
    func line(_ x: CGFloat) -> CGFloat {
        let away = (x - dawn) / (width / CGFloat(Tab.allCases.count) * 0.62)
        return CGFloat(Horizon.line(at: Float(x), width: Float(width))) - 3 * exp(-away * away)
    }

    /// 1 for the place the user is in, 0 for every place that is at least one step away.
    static func nearness(_ position: CGFloat, _ index: Int) -> CGFloat {
        let near = min(1, max(0, 1 - abs(position - CGFloat(index))))
        return near * near * (3 - 2 * near)
    }
}

private struct Ground: View, Animatable {
    /// So long it takes for a place that was entered to come to rest.
    static let hopSeconds = 0.9

    let at: CGFloat
    /// How strongly the dawn shines.
    var power: CGFloat
    var since: Double
    /// The place that was entered last.
    let hopping: Tab
    let isRightToLeft: Bool
    let colors: WindowColors

    var animatableData: AnimatablePair<CGFloat, Double> {
        get { AnimatablePair(power, since) }
        set {
            power = newValue.first
            since = newValue.second
        }
    }

    var body: some View {
        Canvas { context, size in
            let places = Places(position: at, isRightToLeft: isRightToLeft, width: size.width)
            drawDawn(context, size, places)
            drawGround(context, size, places)
            for tab in Tab.allCases { drawPlace(tab, context, size, places) }
        }
        // Everything is already placed for the direction of the language.
        .environment(\.layoutDirection, .leftToRight)
    }

    /// A push on a spring, `since` seconds ago.
    private var hop: CGFloat {
        guard since < Self.hopSeconds else { return 0 }
        return CGFloat(26 / 18.96 * exp(-7.79 * since) * sin(18.96 * since))
    }

    /// The light behind the hill.
    private func drawDawn(_ context: GraphicsContext, _ size: CGSize, _ places: Places) {
        let reach = size.width * 0.2
        let strength = (colors.isDark ? 0.5 : 0.75) * (0.35 + 0.65 * Double(power))
        context.drawLayer { layer in
            layer.translateBy(x: places.dawn, y: places.line(places.dawn))
            layer.scaleBy(x: 1, y: 54 / reach)
            let stops = [(0.0, 1.0), (0.35, 0.42), (0.7, 0.1), (1.0, 0.0)].map { place, part in
                Gradient.Stop(color: colors.light.opacity(strength * part), location: place)
            }
            layer.fill(
                Path(ellipseIn: CGRect(x: -reach, y: -reach, width: reach * 2, height: reach * 2)),
                with: .radialGradient(Gradient(stops: stops), center: .zero, startRadius: 0, endRadius: reach)
            )
        }
    }

    private func drawGround(_ context: GraphicsContext, _ size: CGSize, _ places: Places) {
        let steps = 64
        var line = Path()
        line.addLines((0...steps).map { step in
            let x = size.width * CGFloat(step) / CGFloat(steps)
            return CGPoint(x: x, y: places.line(x))
        })
        var ground = line
        ground.addLine(to: CGPoint(x: size.width, y: size.height))
        ground.addLine(to: CGPoint(x: 0, y: size.height))
        ground.closeSubpath()
        context.fill(ground, with: .color(colors.ground))
        let reach = size.width * 0.24
        context.drawLayer { layer in
            layer.clip(to: ground)
            layer.translateBy(x: places.dawn, y: places.line(places.dawn))
            layer.scaleBy(x: 1, y: 34 / reach)
            let glow = colors.light.opacity(colors.isDark ? 0.275 * power : 0.5)
            layer.fill(
                Path(ellipseIn: CGRect(x: -reach, y: -reach, width: reach * 2, height: reach * 2)),
                with: .radialGradient(
                    Gradient(colors: [glow, colors.light.opacity(0)]), center: .zero, startRadius: 0, endRadius: reach
                )
            )
        }
        let far = colors.groundInk.opacity(0.12)
        context.stroke(line, with: .linearGradient(
            Gradient(colors: [far, colors.light, far]),
            startPoint: CGPoint(x: places.dawn - size.width * 0.42, y: 0),
            endPoint: CGPoint(x: places.dawn + size.width * 0.42, y: 0)
        ), lineWidth: 2)
    }

    /// One place, and its shadow, which falls away from the dawn over the ground in front of it.
    private func drawPlace(_ tab: Tab, _ context: GraphicsContext, _ size: CGSize, _ places: Places) {
        let near = Places.nearness(places.position, tab.rawValue)
        let hop = tab == hopping ? hop : 0
        let up = near * 5.5 + max(hop, -0.6) * 6
        let x = places.centre(CGFloat(tab.rawValue)), y = places.line(x)
        let scale = 1.02 + near * 0.2
        let stretch = 1 + hop * 0.07
        let away = min(1.3, max(-1.3, (x - places.dawn) / size.width * 2.4))
        let shade = colors.isDark ? Color.black : colors.groundInk
        let strength = (0.16 + 0.34 * near) * (0.55 + 0.45 * power)
        let shape = tab.silhouette
        var shadow = context
        shadow.translateBy(x: x + away * up, y: y + up * 0.35)
        shadow.concatenate(CGAffineTransform(a: 1, b: 0, c: -away * 1.1, d: -0.78 - near * 0.1, tx: 0, ty: 0))
        shadow.scaleBy(x: scale, y: scale)
        shadow.translateBy(x: -12, y: -24)
        shadow.fill(shape, with: .linearGradient(
            Gradient(colors: [shade.opacity(0), shade.opacity(strength)]),
            startPoint: .zero, endPoint: CGPoint(x: 0, y: 24)
        ))
        var place = context
        place.translateBy(x: x, y: y - up)
        place.scaleBy(x: scale / stretch, y: scale * stretch)
        place.translateBy(x: -12, y: -24)
        place.opacity = 0.55 + 0.45 * near
        place.fill(shape, with: .color(colors.groundInk))
        // The feet of the place the user is in take on the light they stand in.
        guard colors.isDark, near > 0 else { return }
        place.fill(shape, with: .linearGradient(
            Gradient(colors: [colors.light.opacity(0), colors.light.opacity(0.45 * near * power)]),
            startPoint: CGPoint(x: 0, y: 8.4), endPoint: CGPoint(x: 0, y: 24)
        ))
    }
}

private extension Tab {
    static let drawn: [Tab: Path] = [
        .home: Path(drawing: """
            M2.5,24 L2.5,12.5 L12,4.5 L21.5,12.5 L21.5,24 L15,24 L15,18 C15,16.34 13.66,15 12,15 \
            C10.34,15 9,16.34 9,18 L9,24 L2.5,24 Z
            """),
        .prayer: Path(drawing: """
            M1.5,24 L1.5,6.5 L3.5,2.5 L5.5,6.5 L5.5,15 L6.8,15 C6.5,11.3 9.5,9.3 12.7,6.5 \
            C15.9,9.3 18.9,11.3 18.6,15 L22.5,15 L22.5,24 L15.5,24 L15.5,20.8 C15.5,19.25 14.25,18 12.7,18 \
            C11.15,18 9.9,19.25 9.9,20.8 L9.9,24 L1.5,24 Z
            """),
        .quran: Path(drawing: """
            M11,7.2 C8.6,5.2 5.2,4.4 1.2,4.6 L1.2,20.4 C5.2,20.2 8.6,21.1 11,23.6 Z \
            M13,7.2 C15.4,5.2 18.8,4.4 22.8,4.6 L22.8,20.4 C18.8,20.2 15.4,21.1 13,23.6 Z
            """),
        // A lamp with a flame in its window.
        .hadith: Path(drawing: """
            M12,1 C13.16,1 14.1,1.94 14.1,3.1 C14.1,3.94 13.6,4.66 12.9,5 L18.6,9 L20,9 L20,11.4 L18.9,11.4 L17.9,21 \
            L19,21 L19,24 L5,24 L5,21 L6.1,21 L5.1,11.4 L4,11.4 L4,9 L5.4,9 L11.1,5 C10.4,4.66 9.9,3.94 9.9,3.1 \
            C9.9,1.94 10.84,1 12,1 Z M12,12.2 C10.5,14.2 9.7,15.3 9.7,16.7 C9.7,17.97 10.73,19 12,19 \
            C13.27,19 14.3,17.97 14.3,16.7 C14.3,15.3 13.5,14.2 12,12.2 Z
            """),
        .heart: Path(drawing: """
            M12,24 C5.5,18.8 1.5,15.3 1.5,10.7 C1.5,7.3 4.1,4.8 7.2,4.8 C9.1,4.8 10.9,5.7 12,7.3 \
            C13.1,5.7 14.9,4.8 16.8,4.8 C19.9,4.8 22.5,7.3 22.5,10.7 C22.5,15.3 18.5,18.8 12,24 Z
            """),
    ]

    /// Drawn on a square of 24, with its feet at the bottom.
    var silhouette: Path { Self.drawn[self] ?? Path() }
}

private extension Path {
    /// Reads the few drawing steps that the silhouettes use: move, line, curve and close.
    init(drawing: String) {
        self.init()
        var step: Character = "L"
        var points: [CGPoint] = []
        for part in drawing.split(separator: " ") {
            var part = part
            if let first = part.first, first.isLetter {
                step = first
                part = part.dropFirst()
            }
            let numbers = part.split(separator: ",").compactMap { Double($0) }
            if numbers.count == 2 { points.append(CGPoint(x: numbers[0], y: numbers[1])) }
            switch (step, points.count) {
            case ("M", 1): move(to: points[0])
            case ("L", 1): addLine(to: points[0])
            case ("C", 3): addCurve(to: points[2], control1: points[0], control2: points[1])
            case ("Z", _): closeSubpath()
            default: continue
            }
            points = []
        }
    }
}
