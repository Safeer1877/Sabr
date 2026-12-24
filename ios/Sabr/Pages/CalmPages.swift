import SwiftUI

/// The light in the window grows and sinks, and the words say when to breathe. That, and the way out, is
/// all that is seen at first. Whoever wants to stay longer finds words and remembrance further down.
struct CalmPage: View {
    /// A little of what comes next is in view, so it is plain that the page goes on.
    private static let opening: CGFloat = 0.86

    @EnvironmentObject private var journeys: JourneyStore
    @EnvironmentObject private var router: Router
    @Environment(\.room) private var room
    @Environment(\.windowColors) private var colors

    var body: some View {
        ScreenColumn(alignment: .center, spacing: Spacing.lg, sideMargin: Spacing.lg) {
            VStack(spacing: 0) {
                Text(Say.text("calm_title"))
                    .type(.headlineMedium)
                    .multilineTextAlignment(.center)
                    .accessibilityAddTraits(.isHeader)
                    .padding(.top, Spacing.xl)
                Spacer(minLength: Spacing.lg)
                BreathWord(since: router.breathSince)
                Spacer(minLength: Spacing.xl)
                PrimaryButton(text: Say.text("calm_passed")) {
                    journeys.record(.overcame)
                    router.goHome()
                }
            }
            .frame(maxWidth: .infinity)
            .frame(minHeight: (room.size.height - room.top - room.bottom) * Self.opening)
            if !journeys.journey.intention.isEmpty { ownWords }
            VersePassage()
            TasbihCounter()
            ShareLink(item: Say.text("calm_message_text")) {
                ButtonLabel(text: Say.text("calm_message_friend"), fill: colors.groove, ink: colors.ink)
            }
            .buttonStyle(PressDepth())
            QuietButton(text: Say.text("back")) { router.back() }
        }
    }

    private var ownWords: some View {
        VStack(alignment: .leading, spacing: Spacing.xs) {
            Text(Say.text("calm_your_words")).type(.label).foregroundColor(colors.inkSoft)
            Text(journeys.journey.intention).type(.titleLarge)
        }
        .frame(maxWidth: .infinity, alignment: .leading)
    }
}

/// Follows the same breath as the light. The words also guide it on a phone with reduced motion.
private struct BreathWord: View {
    let since: Double
    @Environment(\.windowColors) private var colors
    @State private var step = Breathing.Step.breatheIn

    var body: some View {
        ZStack {
            Text(words)
                .type(.headlineLarge)
                .multilineTextAlignment(.center)
                .shadow(color: colors.isDark ? colors.ground.opacity(0.9) : .clear, radius: 5)
                .shadow(color: colors.isDark ? colors.ground.opacity(0.7) : .clear, radius: 14)
                .id(step)
                .transition(.opacity)
        }
        .animation(.easeInOut(duration: 0.5), value: step)
        .task {
            while !Task.isCancelled {
                let now = Breathing.step(CACurrentMediaTime() - since)
                if now != step { step = now }
                try? await Task.sleep(nanoseconds: 100_000_000)
            }
        }
    }

    private var words: String {
        switch step {
        case .breatheIn: return Say.text("calm_breathe_in")
        case .hold: return Say.text("calm_hold")
        case .breatheOut: return Say.text("calm_breathe_out")
        }
    }
}

/// The time that is left floats in the window, between a word of calm and the reason for the wait.
struct CooldownPage: View {
    @EnvironmentObject private var model: ProtectionModel
    @Environment(\.scenePhase) private var phase
    @Environment(\.windowColors) private var colors

    var body: some View {
        ScrollViewReader { reader in
            ScreenColumn(alignment: .center, spacing: Spacing.md, sideMargin: Spacing.lg) {
                ZStack(alignment: .top) {
                    StageSpace()
                        .accessibilityElement()
                        .accessibilityLabel(Say.text("cooldown_remaining_description", [model.secondsLeft / 60, model.secondsLeft % 60]))
                        .accessibilityAddTraits(.updatesFrequently)
                    Text(Say.text("cooldown_title")).type(.headlineMedium).padding(.top, Spacing.lg)
                        .accessibilityAddTraits(.isHeader)
                }
                Text(Say.text(model.pendingTurnsOff ? "cooldown_change_off" : "cooldown_change_weaken") + "\n" + Say.text("cooldown_subtitle"))
                    .type(.bodyLarge)
                    .foregroundColor(colors.inkSoft)
                if model.progress == .complete { confirm.id("confirm") }
                PrimaryButton(text: Say.text("cooldown_stay")) { model.cancelCooldown() }
                Text(Say.count("cooldown_streak", model.dayNumber)).type(.label).foregroundColor(colors.inkSoft)
                VersePassage().padding(.top, Spacing.lg)
                TasbihCounter().padding(.top, Spacing.lg)
            }
            .multilineTextAlignment(.center)
            .onChange(of: model.progress == .complete) { isComplete in
                if isComplete { withAnimation { reader.scrollTo("confirm", anchor: .center) } }
            }
        }
        .onAppear { UIApplication.shared.isIdleTimerDisabled = true }
        .onDisappear { UIApplication.shared.isIdleTimerDisabled = false }
        .onChange(of: phase) { if $0 == .background { model.cancelCooldown() } }
        .accessibilityAction(.escape) { model.cancelCooldown() }
    }

    private var confirm: some View {
        VStack(spacing: Spacing.md) {
            Text(Say.text("cooldown_ready")).type(.titleMedium)
            SlideToConfirm(text: Say.text("cooldown_confirm")) { Task { await model.confirmCooldown() } }
            Text(Say.text("cooldown_slide")).type(.bodySmall).foregroundColor(colors.inkSoft)
        }
        .padding(.vertical, Spacing.sm)
        .transition(.opacity)
    }
}
