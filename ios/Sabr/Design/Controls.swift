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

extension SoftButton {
    /// The smaller of two buttons side by side. A fixed width broke its one word in two with large letters.
    func asWideAsItsWords() -> some View { fixedSize(horizontal: true, vertical: false) }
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
            // Grows with its words, whatever height it is offered. A page that measures it first would keep it low.
            .fixedSize(horizontal: false, vertical: true)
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
            OnOneLine { Text(text).type(.label).foregroundColor(color ?? colors.ink) }
                .padding(.horizontal, Spacing.sm)
                .frame(minHeight: 48)
                .contentShape(Rectangle())
        }
        .buttonStyle(PressDepth())
    }
}

/// Keeps a short text on one line as long as there is room for it. iPhone tells a button its own width again,
/// but rounded down. A word that then lacks a hair is broken in two, or its last word falls to a second line.
private struct OnOneLine: Layout {
    private static let hair: CGFloat = 1

    func sizeThatFits(proposal: ProposedViewSize, subviews: Subviews, cache: inout ()) -> CGSize {
        subviews.first.map { $0.sizeThatFits(fitting(proposal.width, $0)) } ?? .zero
    }

    func placeSubviews(in bounds: CGRect, proposal: ProposedViewSize, subviews: Subviews, cache: inout ()) {
        guard let text = subviews.first else { return }
        text.place(at: CGPoint(x: bounds.midX, y: bounds.midY), anchor: .center, proposal: fitting(bounds.width, text))
    }

    private func fitting(_ width: CGFloat?, _ text: LayoutSubview) -> ProposedViewSize {
        guard let width, text.sizeThatFits(.unspecified).width > width + Self.hair else { return .unspecified }
        return ProposedViewSize(width: width, height: nil)
    }
}

/// A few choices of which exactly one is made. All of them are in view: a choice beyond the edge is never found.
struct ChoicePills<Option: Hashable>: View {
    let options: [Option]
    let selected: Option?
    let label: (Option) -> String
    let onSelect: (Option) -> Void

    var body: some View {
        ChoiceLines(options: options, selected: selected, alignment: .leading, label: label, onSelect: onSelect)
            .padding(.horizontal, Spacing.lg)
            .padding(.vertical, Spacing.sm)
    }
}

/// Choices that are all in view at once, on as many lines as they need.
struct ChoiceLines<Option: Hashable>: View {
    let options: [Option]
    let selected: Option?
    var alignment = HorizontalAlignment.center
    let label: (Option) -> String
    let onSelect: (Option) -> Void

    var body: some View {
        Lines(alignment: alignment, spacing: Spacing.sm) {
            ForEach(options, id: \.self) { option in
                Pill(text: label(option), isSelected: option == selected) { onSelect(option) }
            }
        }
    }
}

struct Pill: View {
    let text: String
    let isSelected: Bool
    let action: () -> Void
    @Environment(\.windowColors) private var colors

    var body: some View {
        Button {
            Touch.tap()
            action()
        } label: {
            Text(text)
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

/// Lays things side by side, and begins a new line when one is full.
struct Lines: Layout {
    var alignment = HorizontalAlignment.center
    var spacing: CGFloat = 8

    func sizeThatFits(proposal: ProposedViewSize, subviews: Subviews, cache: inout ()) -> CGSize {
        let lines = lines(proposal.width ?? .infinity, subviews)
        let height = lines.reduce(0) { $0 + $1.height } + spacing * CGFloat(max(0, lines.count - 1))
        return CGSize(width: proposal.width ?? lines.map(\.width).max() ?? 0, height: height)
    }

    func placeSubviews(in bounds: CGRect, proposal: ProposedViewSize, subviews: Subviews, cache: inout ()) {
        var y = bounds.minY
        for line in lines(bounds.width, subviews) {
            var x = bounds.minX + (alignment == .center ? (bounds.width - line.width) / 2 : 0)
            for (index, size) in line.items {
                let place = CGPoint(x: x, y: y + (line.height - size.height) / 2)
                // Its own size, unless it needs the whole line: a rounding must not break a word.
                subviews[index].place(at: place, proposal: size.width < bounds.width ? .unspecified : ProposedViewSize(size))
                x += size.width + spacing
            }
            y += line.height + spacing
        }
    }

    private struct Line {
        var items: [(Int, CGSize)] = []
        var width: CGFloat = 0, height: CGFloat = 0
    }

    private func lines(_ width: CGFloat, _ subviews: Subviews) -> [Line] {
        var lines = [Line()]
        for (index, view) in subviews.enumerated() {
            let size = view.sizeThatFits(ProposedViewSize(width: width.isFinite ? width : nil, height: nil))
            if !lines[lines.count - 1].items.isEmpty, lines[lines.count - 1].width + spacing + size.width > width { lines.append(Line()) }
            var line = lines[lines.count - 1]
            line.width += (line.items.isEmpty ? 0 : spacing) + size.width
            line.height = max(line.height, size.height)
            line.items.append((index, size))
            lines[lines.count - 1] = line
        }
        return lines
    }
}

/// Several of a few things can be chosen.
struct TogglePills<Option: Hashable>: View {
    let options: [Option]
    let chosen: Set<Option>
    let label: (Option) -> String
    let onChange: (Set<Option>) -> Void

    var body: some View {
        Lines(alignment: .leading) {
            ForEach(options, id: \.self) { option in
                Pill(text: label(option), isSelected: chosen.contains(option)) { onChange(chosen.symmetricDifference([option])) }
            }
        }
        .padding(.horizontal, Spacing.lg)
        .padding(.vertical, Spacing.sm)
    }
}

/// A few usual lengths for the wait, and any other the user likes.
struct WaitChoice: View {
    /// Stands for a length of the user's own.
    private static let own = 0

    let minutes: Int
    var alignment = HorizontalAlignment.leading
    let onSelect: (Int) -> Void
    @Environment(\.windowColors) private var colors
    @State private var isOwnOpen = false
    @State private var chosen = 0.0

    var body: some View {
        let isOwn = !Cooldown.usualMinutes.contains(minutes)
        VStack(alignment: alignment, spacing: Spacing.sm) {
            ChoiceLines(options: Cooldown.usualMinutes + [Self.own], selected: isOwn ? Self.own : minutes, alignment: alignment) {
                if $0 != Self.own { return Say.text("strength_cooldown_minutes", [$0]) }
                return isOwn ? Say.text("wait_own_minutes", [minutes]) : Say.text("wait_own")
            } onSelect: { choice in
                if choice != Self.own { onSelect(choice) }
                chosen = Double(minutes)
                isOwnOpen = choice == Self.own && !isOwnOpen
            }
            if isOwnOpen { own }
        }
        .padding(.horizontal, Spacing.lg)
        .padding(.vertical, Spacing.sm)
        .animation(.easeOut(duration: 0.25), value: isOwnOpen)
    }

    private var own: some View {
        VStack(spacing: Spacing.sm) {
            Text(Say.text("wait_own_title")).type(.titleMedium)
            Text(Say.text("strength_cooldown_minutes", [Int(chosen)])).type(.displaySmall)
            Slider(value: $chosen, in: Double(Cooldown.minimumMinutes)...Double(Cooldown.maximumMinutes), step: 1) {
                Text(Say.text("wait_own_title"))
            }
            .tint(colors.ink)
            Text(Say.text("wait_own_detail")).type(.bodyMedium).foregroundColor(colors.inkSoft)
            PrimaryButton(text: Say.text("save")) {
                isOwnOpen = false
                onSelect(Int(chosen))
            }
        }
        .multilineTextAlignment(.center)
        .frame(maxWidth: .infinity)
        .padding(18)
        .background(colors.groove, in: RoundedRectangle(cornerRadius: 21, style: .continuous))
        .transition(.opacity)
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
    /// How far the light reaches beyond the groove.
    private static let glow = 14.0

    var on: Double
    @Environment(\.windowColors) private var colors

    var animatableData: Double {
        get { on }
        set { on = newValue }
    }

    var body: some View {
        Canvas { context, whole in
            context.translateBy(x: Self.glow, y: Self.glow)
            let size = CGSize(width: whole.width - 2 * Self.glow, height: whole.height - 2 * Self.glow)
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
        .padding(-Self.glow)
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
/// by accident or in a weak second; even then the countdown still follows. While it is held, drop after
/// drop falls from the finger and runs through everything that is seen. VoiceOver users get the same
/// from a double tap, because the countdown is the real safeguard.
struct HoldToTurnOff: View {
    private static let seconds = 1.6

    let text: String
    let onHeld: (Float) -> Void
    /// A drop falls: where on the screen, and for how much of the time the finger has held.
    let onPulse: (CGPoint, Float) -> Void
    let onDone: () -> Void
    @Environment(\.windowColors) private var colors
    @State private var held = 0.0
    @State private var holding: Task<Void, Never>?
    @State private var finger = Finger()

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
            .onMiddle { finger.middle = $0 }
            .contentShape(Rectangle())
            .onLongPressGesture(minimumDuration: Self.seconds, maximumDistance: 40) {
                Touch.play(Feelings.decided)
                onDone()
            } onPressingChanged: { isPressing in
                isPressing ? begin() : letGo()
            }
            .simultaneousGesture(
                DragGesture(minimumDistance: 0, coordinateSpace: .global).onChanged { finger.place = $0.location }
            )
            .onDisappear(perform: letGo)
            .accessibilityElement(children: .ignore)
            .accessibilityLabel(Say.text("protection_title"))
            .accessibilityHint(Say.text("turn_off"))
            .accessibilityAddTraits(.isButton)
            .accessibilityAction { onDone() }
    }

    private func begin() {
        holding?.cancel()
        holding = Task { @MainActor in
            let began = Date()
            var drops = 0.0
            while !Task.isCancelled {
                let time = Date().timeIntervalSince(began)
                held = min(1, time / Self.seconds)
                onHeld(Float(held))
                if time >= drops * Water.every {
                    drops += 1
                    Touch.play(Feelings.drop(Float(held)))
                    onPulse(finger.place ?? finger.middle, Float(held))
                }
                try? await Task.sleep(nanoseconds: 16_000_000)
            }
        }
    }

    private func letGo() {
        holding?.cancel()
        holding = nil
        finger.place = nil
        withAnimation(.spring(response: 0.3)) { held = 0 }
        onHeld(0)
    }
}

/// Where the finger is. Kept aside, so that nothing is laid out again when it moves.
private final class Finger {
    var place: CGPoint?
    var middle = CGPoint.zero
}

/// The ball must be dragged across the whole groove. Letting go early springs it back. VoiceOver users
/// confirm with a double tap.
struct SlideToConfirm: View {
    private static let height: CGFloat = 68
    /// The groove is felt like beads that pass under the finger, each firmer than the last.
    private static let notches = 9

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

    private func notch(_ travel: CGFloat) -> Int { Int(pulled / travel * CGFloat(Self.notches)) }

    private func slide(_ travel: CGFloat) -> some Gesture {
        DragGesture(minimumDistance: 2, coordinateSpace: .global)
            .onChanged { drag in
                let forward = direction == .rightToLeft ? -drag.translation.width : drag.translation.width
                let before = notch(travel)
                pulled = min(travel, max(0, forward))
                if notch(travel) != before { Touch.play(Feelings.bead(notch(travel), of: Self.notches)) }
            }
            .onEnded { _ in
                if pulled >= travel * 0.85 {
                    withAnimation(.spring(response: 0.25)) { pulled = travel }
                    Touch.play(Feelings.decided)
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
    /// The most that lines grow to while the user writes.
    var mostLines = 6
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
            TextField("", text: $text, axis: .vertical).lineLimit(lines...mostLines)
        } else {
            TextField("", text: $text).autocorrectionDisabled()
        }
    }
}
