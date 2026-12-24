import SwiftUI

/// The one strong action on a screen: solid ink.
struct PrimaryButton: View {
    let text: String
    var isEnabled = true
    let action: () -> Void
    @Environment(\.windowColors) private var colors

    var body: some View {
        ButtonFace(
            text: text, fill: isEnabled ? colors.ink : colors.groove, ink: isEnabled ? colors.onInk : colors.inkSoft,
            action: action
        )
        .disabled(!isEnabled)
    }
}

/// Something else that can be done here: a shade of the window itself.
struct SoftButton: View {
    let text: String
    let action: () -> Void
    @Environment(\.windowColors) private var colors

    var body: some View { ButtonFace(text: text, fill: colors.groove, ink: colors.ink, action: action) }
}

private struct ButtonFace: View {
    let text: String
    let fill: Color
    let ink: Color
    let action: () -> Void

    var body: some View {
        Button {
            Touch.tap()
            action()
        } label: { ButtonLabel(text: text, fill: fill, ink: ink) }
            .buttonStyle(PressDepth())
    }
}

/// How a button looks, also for what is not Sabr's own button, such as sharing.
struct ButtonLabel: View {
    let text: String
    let fill: Color
    let ink: Color

    var body: some View {
        Text(text)
            .type(.titleMedium)
            .multilineTextAlignment(.center)
            .foregroundColor(ink)
            .padding(.horizontal, Spacing.lg)
            .padding(.vertical, 12)
            .frame(maxWidth: .infinity, minHeight: 60)
            .background(fill, in: RoundedRectangle(cornerRadius: 21, style: .continuous))
    }
}

/// A quiet, text-only action such as "Another verse".
struct QuietButton: View {
    let text: String
    var color: Color?
    let action: () -> Void
    @Environment(\.windowColors) private var colors

    var body: some View {
        Button {
            Touch.tap()
            action()
        } label: {
            Text(text)
                .type(.label)
                .foregroundColor(color ?? colors.ink)
                .padding(.horizontal, Spacing.sm)
                .frame(minHeight: 48)
                .contentShape(Rectangle())
        }
        .buttonStyle(PressDepth())
    }
}

/// A few choices of which exactly one is made.
struct ChoicePills<Option: Hashable>: View {
    let options: [Option]
    let selected: Option?
    let label: (Option) -> String
    let onSelect: (Option) -> Void
    @Environment(\.windowColors) private var colors

    var body: some View {
        ScrollView(.horizontal, showsIndicators: false) {
            HStack(spacing: Spacing.sm) {
                ForEach(options, id: \.self) { option in pill(option, isSelected: option == selected) }
            }
            .padding(.horizontal, Spacing.lg)
            .padding(.vertical, Spacing.sm)
        }
    }

    private func pill(_ option: Option, isSelected: Bool) -> some View {
        Button {
            Touch.tap()
            onSelect(option)
        } label: {
            Text(label(option))
                .type(.label)
                .foregroundColor(isSelected ? colors.onInk : colors.ink)
                .padding(.horizontal, 18)
                .frame(minHeight: 48)
                .background(
                    isSelected ? colors.ink : colors.groove, in: RoundedRectangle(cornerRadius: 15, style: .continuous)
                )
        }
        .buttonStyle(PressDepth())
        .accessibilityAddTraits(isSelected ? .isSelected : [])
        .animation(.easeOut(duration: 0.25), value: isSelected)
    }
}

/// A ball in a groove. Switched on, it rises out of the groove, floats above its own shadow and glows,
/// just as the number does. The row around it owns the tap and what VoiceOver says.
struct SabrSwitch: View {
    let isOn: Bool

    var body: some View {
        SwitchFace(on: isOn ? 1 : 0)
            .frame(width: 58, height: 42)
            .animation(.spring(response: 0.36, dampingFraction: 0.5), value: isOn)
            .flipsForRightToLeftLayoutDirection(true)
            .accessibilityHidden(true)
    }
}

private struct SwitchFace: View, Animatable {
    var on: Double
    @Environment(\.windowColors) private var colors

    var animatableData: Double {
        get { on }
        set { on = newValue }
    }

    var body: some View {
        Canvas { context, size in
            let lit = min(1, max(0, on))
            let groove = 34.0, top = size.height - groove
            context.fill(
                Path(roundedRect: CGRect(x: 0, y: top, width: size.width, height: groove), cornerRadius: groove / 2),
                with: .color(colors.ink.opacity(0.15 + 0.19 * lit))
            )
            let x = groove / 2 + (size.width - groove) * on
            let shadow = CGPoint(x: x, y: top + groove - 8), wide = 12 * (1 - 0.1 * lit)
            context.drawLayer { layer in
                layer.translateBy(x: shadow.x, y: shadow.y)
                layer.scaleBy(x: 1, y: 0.45)
                layer.fill(circle(.zero, wide), with: .radialGradient(
                    Gradient(colors: [.black.opacity(0.2 + 0.28 * lit), .clear]), center: .zero, startRadius: 0, endRadius: wide
                ))
            }
            Ball.draw(in: context, at: CGPoint(x: x, y: top + groove / 2 - on * 6), radius: 12, lit: lit, colors: colors)
        }
    }
}

private func circle(_ centre: CGPoint, _ radius: Double) -> Path {
    Path(ellipseIn: CGRect(x: centre.x - radius, y: centre.y - radius, width: radius * 2, height: radius * 2))
}

/// Dull while it rests, and lit from within while it floats.
enum Ball {
    static func draw(in context: GraphicsContext, at centre: CGPoint, radius: Double, lit: Double, colors: WindowColors) {
        let halo = radius * 2
        context.fill(circle(centre, halo), with: .radialGradient(
            Gradient(colors: [colors.light.opacity(0.75 * lit), colors.light.opacity(0)]),
            center: centre, startRadius: 0, endRadius: halo
        ))
        context.fill(circle(centre, radius), with: .color(colors.dull))
        var glowing = context
        glowing.opacity = lit
        glowing.fill(circle(centre, radius), with: .radialGradient(
            Gradient(stops: [
                .init(color: .white, location: 0), .init(color: colors.light, location: 0.55), .init(color: colors.rim, location: 1),
            ]),
            center: CGPoint(x: centre.x - radius * 0.28, y: centre.y - radius * 0.48), startRadius: 0, endRadius: radius * 1.6
        ))
    }
}

/// Turning focus off needs the finger held down, and the number sinks while it is, so it cannot be done
/// by accident or in a weak second; even then the countdown still follows. VoiceOver users get the same
/// from a double tap, because the countdown is the real safeguard.
struct HoldToTurnOff: View {
    private static let seconds = 1.6

    let text: String
    let onHeld: (Float) -> Void
    let onDone: () -> Void
    @Environment(\.windowColors) private var colors
    @State private var held = 0.0
    @State private var holding: Task<Void, Never>?

    var body: some View {
        Text(text)
            .type(.label)
            .foregroundColor(colors.inkSoft)
            .multilineTextAlignment(.center)
            .frame(maxWidth: .infinity, minHeight: 52)
            .overlay(alignment: .bottom) {
                GeometryReader { area in
                    Capsule().fill(colors.ink).frame(width: area.size.width * 0.62 * held).frame(maxWidth: .infinity)
                }
                .frame(height: 3)
                .padding(.bottom, 5)
            }
            .contentShape(Rectangle())
            .onLongPressGesture(minimumDuration: Self.seconds, maximumDistance: 40) {
                Touch.done()
                onDone()
            } onPressingChanged: { isPressing in
                isPressing ? begin() : letGo()
            }
            .onDisappear(perform: letGo)
            .accessibilityElement(children: .ignore)
            .accessibilityLabel(Say.text("home_status_on"))
            .accessibilityHint(Say.text("turn_off"))
            .accessibilityAddTraits(.isButton)
            .accessibilityAction { onDone() }
    }

    private func begin() {
        Touch.tap()
        holding?.cancel()
        holding = Task { @MainActor in
            let began = Date()
            while !Task.isCancelled {
                held = min(1, Date().timeIntervalSince(began) / Self.seconds)
                onHeld(Float(held))
                try? await Task.sleep(nanoseconds: 16_000_000)
            }
        }
    }

    private func letGo() {
        holding?.cancel()
        holding = nil
        withAnimation(.spring(response: 0.3)) { held = 0 }
        onHeld(0)
    }
}

/// The ball must be dragged across the whole groove. Letting go early springs it back. VoiceOver users
/// confirm with a double tap.
struct SlideToConfirm: View {
    private static let height: CGFloat = 68

    let text: String
    let onConfirm: () -> Void
    @Environment(\.windowColors) private var colors
    @Environment(\.layoutDirection) private var direction
    @State private var pulled: CGFloat = 0

    var body: some View {
        GeometryReader { area in
            let travel = max(1, area.size.width - Self.height)
            let share = Double(pulled / travel)
            ZStack(alignment: .leading) {
                Capsule().fill(colors.groove)
                Text(text)
                    .type(.label)
                    .foregroundColor(colors.ink)
                    .frame(maxWidth: .infinity)
                    .padding(.horizontal, Self.height)
                    .opacity(1 - share)
                Canvas { context, size in
                    Ball.draw(
                        in: context, at: CGPoint(x: size.width / 2, y: size.height / 2), radius: Double(size.width / 2 - 6),
                        lit: 0.35 + 0.65 * share, colors: colors
                    )
                }
                .frame(width: Self.height, height: Self.height)
                .contentShape(Circle())
                .offset(x: pulled)
                .highPriorityGesture(slide(travel))
            }
        }
        .frame(height: Self.height)
        .accessibilityElement(children: .ignore)
        .accessibilityLabel(text)
        .accessibilityAddTraits(.isButton)
        .accessibilityAction { onConfirm() }
    }

    private func slide(_ travel: CGFloat) -> some Gesture {
        DragGesture(minimumDistance: 2, coordinateSpace: .global)
            .onChanged { drag in
                let forward = direction == .rightToLeft ? -drag.translation.width : drag.translation.width
                pulled = min(travel, max(0, forward))
            }
            .onEnded { _ in
                if pulled >= travel * 0.85 {
                    withAnimation(.spring(response: 0.25)) { pulled = travel }
                    Touch.done()
                    onConfirm()
                } else {
                    withAnimation(.spring(response: 0.31, dampingFraction: 0.5)) { pulled = 0 }
                }
            }
    }
}

/// A place to write, cut into the window.
struct WritingField: View {
    let label: String
    @Binding var text: String
    var lines = 1
    @Environment(\.windowColors) private var colors

    var body: some View {
        VStack(alignment: .leading, spacing: Spacing.xs) {
            Text(label).type(.labelSmall).foregroundColor(colors.inkSoft).accessibilityHidden(true)
            field
                .type(.bodyLarge)
                .foregroundColor(colors.ink)
                .tint(colors.ink)
                .accessibilityLabel(label)
        }
        .padding(18)
        .background(colors.groove, in: RoundedRectangle(cornerRadius: 21, style: .continuous))
        .padding(.horizontal, Spacing.lg)
        .padding(.vertical, Spacing.sm)
    }

    @ViewBuilder private var field: some View {
        if lines > 1 {
            TextField("", text: $text, axis: .vertical).lineLimit(lines...6)
        } else {
            TextField("", text: $text).autocorrectionDisabled()
        }
    }
}
