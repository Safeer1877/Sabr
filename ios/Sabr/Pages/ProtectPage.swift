import SwiftUI

/// Whoever wants protection for the first time is led through it. First: how long turning it off takes. The
/// time stands in the window while it is chosen.
struct ProtectPage: View {
    static let steps = 2
    private static let share: CGFloat = 0.5

    @EnvironmentObject private var model: ProtectionModel
    @EnvironmentObject private var router: Router
    @EnvironmentObject private var stage: WindowStage
    @Environment(\.room) private var room
    @Environment(\.isOnTop) private var isOnTop
    @State private var chosen: Int?

    var body: some View {
        // What a file from another phone brought along is there already.
        let minutes = chosen ?? model.settings.cooldownMinutes
        let greeting = Greeting(subject: .number(Numerals.sculpted(minutes)), height: Float(room.size.height * Self.share))
        StepPage(place: 0, count: Self.steps, button: "setup_continue", onBack: { router.back() }) {
            router.open(.allowing(minutes: minutes))
        } content: {
            StageSpace(above: room.top + StepPage<EmptyView>.headerHeight, share: Self.share).accessibilityHidden(true)
            StepHeading("welcome_wait", "welcome_wait_detail")
            WaitChoice(minutes: minutes, alignment: .center) { chosen = $0 }.frame(maxWidth: .infinity)
        }
        .onAppear { stage.pageScroll = 0 }
        .onChange(of: isOnTop) { if $0 { stage.pageScroll = 0 } }
        .task(id: greeting) { greeting.show(in: stage) }
    }
}

/// Then the one question iPhone asks, and what it is good for.
struct AllowPage: View {
    let minutes: Int
    @EnvironmentObject private var model: ProtectionModel
    @EnvironmentObject private var router: Router
    @EnvironmentObject private var stage: WindowStage
    @State private var isAsking = false

    var body: some View {
        StepPage(place: 1, count: ProtectPage.steps, button: "welcome_turn_on", onBack: { router.back() }) {
            guard !isAsking else { return }
            isAsking = true
            Task {
                await model.turnOn(waiting: minutes)
                isAsking = false
                // Behind this page the page of protection is waiting, which now says that it is on.
                if model.isOn, router.page == .allowing(minutes: minutes) { router.back() }
            }
        } content: {
            Color.clear.frame(height: Spacing.md)
            StepHeading("welcome_ready", "welcome_ready_detail")
            QuestionSketch()
            if model.wasDeclined { Notice(Say.text("welcome_declined")) }
            FactRow(icon: "info.circle.fill", text: Say.text("limits"))
            FactRow(icon: "heart.fill", text: Say.text("welcome_exit"))
        }
        .onAppear { stage.pageScroll = 0 }
    }
}

/// A small picture of the question iPhone is about to ask, with a fingertip that shows where to tap. The
/// words next to it say the same, so VoiceOver passes it by.
private struct QuestionSketch: View {
    @Environment(\.windowColors) private var colors

    var body: some View {
        VStack(alignment: .leading, spacing: Spacing.md) {
            HStack(spacing: Spacing.sm) {
                Image(systemName: "hourglass").font(.system(size: 19, weight: .semibold))
                Text(verbatim: "Sabr").type(.titleMedium)
            }
            VStack(alignment: .leading, spacing: Spacing.sm) {
                Capsule().fill(colors.ink.opacity(0.22)).frame(height: 8)
                Capsule().fill(colors.ink.opacity(0.22)).frame(width: 170, height: 8)
            }
            Text(Say.text("setup_continue"))
                .type(.titleMedium)
                .foregroundColor(colors.onInk)
                .padding(.horizontal, Spacing.lg)
                .padding(.vertical, Spacing.sm)
                .background(colors.ink, in: RoundedRectangle(cornerRadius: 15, style: .continuous))
                .overlay { Fingertip().padding(-50).allowsHitTesting(false) }
                .frame(maxWidth: .infinity, alignment: .trailing)
        }
        .padding(Spacing.lg)
        .background(colors.groove, in: RoundedRectangle(cornerRadius: 28, style: .continuous))
        .padding(.horizontal, Spacing.xl)
        .padding(.vertical, Spacing.md)
        .accessibilityHidden(true)
    }
}

/// A fingertip that comes, presses and leaves a small wave behind.
private struct Fingertip: View {
    private static let loop = 4.2, touched = 0.27, over = 0.6

    @Environment(\.windowColors) private var colors
    @Environment(\.accessibilityReduceMotion) private var isStill

    var body: some View {
        if !isStill {
            TimelineView(.animation) { time in
                Canvas { context, size in
                    let now = time.date.timeIntervalSinceReferenceDate.truncatingRemainder(dividingBy: Self.loop) / Self.loop
                    draw(context, CGPoint(x: size.width / 2, y: size.height / 2 + 4), now)
                }
            }
        }
    }

    private func draw(_ context: GraphicsContext, _ target: CGPoint, _ now: Double) {
        guard now < Self.over else { return }
        let near = min(1, now / Self.touched), left = pow(1 - near, 2)
        let finger = CGPoint(x: target.x + 26 * left, y: target.y + 40 * left)
        let wave = min(1, max(0, (now - Self.touched) / (Self.over - Self.touched)))
        if wave > 0 {
            context.stroke(
                Path(centre: target, radius: 14 + 26 * wave), with: .color(colors.light.opacity(0.8 * (1 - wave))),
                lineWidth: 3 * (1 - wave) + 0.5
            )
        }
        let shown = min(near, 1 - wave)
        context.fill(Path(centre: finger, radius: 13), with: .color(colors.light.opacity(0.3 * shown)))
        context.stroke(Path(centre: finger, radius: 13), with: .color(colors.onInk.opacity(0.7 * shown)), lineWidth: 1.5)
    }
}
