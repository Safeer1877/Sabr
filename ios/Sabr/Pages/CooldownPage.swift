import SwiftUI

/// The wait before focus is turned off. The time stands large in the window until the user scrolls to read;
/// then it leaves the words alone and goes on in a small clock at the top.
struct CooldownPage: View {
    private static let clockFrom: CGFloat = 0.5

    @EnvironmentObject private var journeys: JourneyStore
    @EnvironmentObject private var model: ProtectionModel
    @EnvironmentObject private var router: Router
    @Environment(\.scenePhase) private var phase
    @Environment(\.room) private var room
    @Environment(\.windowColors) private var colors
    @State private var reason: Trigger?
    @State private var isClockShown = false

    var body: some View {
        ScrollViewReader { reader in
            ScreenColumn(alignment: .center, spacing: Spacing.md, sideMargin: Spacing.lg, onScroll: follow) {
                waiting
                if model.progress == .complete { confirm.id("confirm") }
                PrimaryButton(text: Say.text("cooldown_stay"), action: stay)
                Text(Say.count("cooldown_streak", model.dayNumber)).type(.label).foregroundColor(colors.inkSoft)
                WhatIsHappening(reason: $reason, onHelp: help).padding(.top, Spacing.lg).comesForward()
                VersePassage().padding(.top, Spacing.xl).comesForward()
                TasbihCounter().padding(.top, Spacing.xl).comesForward()
            }
            .multilineTextAlignment(.center)
            .onChange(of: model.progress == .complete) { isComplete in
                if isComplete { withAnimation { reader.scrollTo("confirm", anchor: .center) } }
            }
        }
        .overlay(alignment: .top) {
            if isClockShown { SmallClock().transition(.move(edge: .top).combined(with: .opacity)) }
        }
        .animation(.easeOut(duration: 0.3), value: isClockShown)
        .onAppear { UIApplication.shared.isIdleTimerDisabled = true }
        .onDisappear { UIApplication.shared.isIdleTimerDisabled = false }
        .onChange(of: phase) { phase in
            guard phase == .background else { return }
            // Whoever picks the phone up next finds Home, not the countdown.
            model.cancelCooldown()
            router.goHome()
        }
        .accessibilityAction(.escape, stay)
    }

    private func follow(_ scrolled: Float) {
        let isGone = CGFloat(scrolled) > room.size.height * room.stageShare * Self.clockFrom
        if isGone != isClockShown { isClockShown = isGone }
    }

    /// Staying after saying what was going on is a moment that was overcome.
    private func stay() {
        if let reason { journeys.record(.overcame, trigger: reason) }
        model.cancelCooldown()
    }

    /// Whatever helps, focus stays on.
    private func help(_ help: Help) {
        stay()
        router.goHome()
        switch help {
        case .talk: break
        case .breathe: router.open(.calm)
        case .read:
            router.go(to: .quran)
            router.open(.reader(nil))
        case .write:
            router.go(to: .heart)
            router.open(.journey)
        }
    }

    @ViewBuilder private var waiting: some View {
        ZStack(alignment: .top) {
            StageSpace()
                .accessibilityElement()
                .accessibilityLabel(Say.text("cooldown_remaining_description", [model.secondsLeft / 60, model.secondsLeft % 60]))
                .accessibilityAddTraits(.updatesFrequently)
            Text(Say.text("cooldown_title")).type(.headlineMedium).padding(.top, Spacing.lg).accessibilityAddTraits(.isHeader)
        }
        Text(Say.text(model.pendingTurnsOff ? "cooldown_change_off" : "cooldown_change_weaken") + "\n" + Say.text("cooldown_subtitle"))
            .type(.bodyLarge)
            .foregroundColor(colors.inkSoft)
    }

    private var confirm: some View {
        VStack(spacing: Spacing.md) {
            Text(Say.text("cooldown_ready")).type(.titleMedium)
            SlideToConfirm(text: Say.text("cooldown_confirm")) {
                journeys.record(.loosened, trigger: reason)
                Task { await model.confirmCooldown() }
            }
            Text(Say.text("cooldown_slide")).type(.bodySmall).foregroundColor(colors.inkSoft)
        }
        .padding(.vertical, Spacing.sm)
        .transition(.opacity)
    }
}

/// The time that is left, once the large one has gone. VoiceOver already knows the large one.
private struct SmallClock: View {
    @EnvironmentObject private var model: ProtectionModel
    @Environment(\.windowLight) private var light

    var body: some View {
        let colors = WindowColors(light, onGround: true)
        Text(countdownText(model.secondsLeft))
            .type(.titleMedium)
            .foregroundColor(colors.ink)
            .padding(.horizontal, 18)
            .padding(.vertical, Spacing.sm)
            .background(colors.ground, in: Capsule())
            .padding(.top, Spacing.xs)
            .accessibilityHidden(true)
    }
}

func countdownText(_ seconds: Int) -> String {
    "\(Numerals.sculpted(seconds / 60)):\(Numerals.sculpted(seconds % 60 / 10))\(Numerals.sculpted(seconds % 10))"
}

/// What a press on the help does.
enum Help {
    case talk, breathe, read, write

    init(_ trigger: Trigger) {
        switch trigger {
        case .alone: self = .talk
        case .tired, .stressed: self = .breathe
        case .bored, .scrolling: self = .read
        case .sad: self = .write
        }
    }

    var buttonKey: String {
        switch self {
        case .talk: return "calm_message_friend"
        case .breathe: return "help_breathe_do"
        case .read: return "help_read_do"
        case .write: return "help_write_do"
        }
    }
}

/// Asks what is going on, and answers with one thing that fits. The wait runs on while the user thinks.
private struct WhatIsHappening: View {
    @Binding var reason: Trigger?
    let onHelp: (Help) -> Void
    @Environment(\.windowColors) private var colors

    var body: some View {
        VStack(spacing: Spacing.sm) {
            Text(Say.text("reason_title")).type(.titleLarge).accessibilityAddTraits(.isHeader)
            ChoiceLines(options: Trigger.allCases, selected: reason, label: { Say.text($0.textKey) }) { reason = $0 }
            if let reason {
                let help = Help(reason)
                VStack(spacing: Spacing.md) {
                    Text(Say.text("help_\(reason.rawValue)")).type(.bodyLarge)
                    if help == .talk {
                        ShareLink(item: Say.text("calm_message_text")) {
                            ButtonLabel(text: Say.text(help.buttonKey), fill: colors.groove, ink: colors.ink)
                        }
                        .buttonStyle(PressDepth())
                    } else {
                        SoftButton(text: Say.text(help.buttonKey)) { onHelp(help) }
                    }
                }
                .id(reason)
                .transition(.opacity)
            } else {
                Text(Say.text("reason_private")).type(.bodyMedium).foregroundColor(colors.inkSoft)
            }
        }
        .frame(maxWidth: .infinity)
        .animation(.easeOut(duration: 0.25), value: reason)
    }
}
