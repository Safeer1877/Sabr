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
            VersePassage().comesForward()
            TasbihCounter().comesForward()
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
                // One word goes before the next one comes.
                .transition(.asymmetric(
                    insertion: .opacity.animation(.easeOut(duration: 0.4).delay(0.3)), removal: .opacity.animation(.easeIn(duration: 0.3))
                ))
        }
        .animation(.easeInOut(duration: 0.7), value: step)
        // The breath can be felt too, so the eyes may close.
        .onAppear { feel(step) }
        .onChange(of: step, perform: feel)
        .onDisappear { Touch.stop() }
        .task {
            while !Task.isCancelled {
                let now = Breathing.step(CACurrentMediaTime() - since)
                if now != step { step = now }
                try? await Task.sleep(nanoseconds: 100_000_000)
            }
        }
    }

    private func feel(_ step: Breathing.Step) {
        switch step {
        case .breatheIn: Touch.play(Feelings.breathIn)
        case .hold: break
        case .breatheOut: Touch.play(Feelings.breathOut)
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

