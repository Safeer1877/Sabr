import SwiftUI

struct OnboardingPage: View {
    private static let share: CGFloat = 0.46

    @EnvironmentObject private var model: ProtectionModel
    @Environment(\.windowColors) private var colors
    @State private var hasAgreed = false

    var body: some View {
        ScreenColumn(alignment: .center) {
            StageSpace(share: Self.share).accessibilityHidden(true)
            VStack(spacing: Spacing.sm) {
                Text(Say.text("onboarding_title")).type(.displaySmall).accessibilityAddTraits(.isHeader)
                Text(Say.text("welcome_intro")).type(.bodyLarge).foregroundColor(colors.inkSoft)
            }
            .multilineTextAlignment(.center)
            .padding(.horizontal, Spacing.lg)
            VStack(alignment: .leading, spacing: 0) {
                SectionTitle(Say.text("onboarding_how_title"))
                FactRow(icon: "lock.fill", text: Say.text("welcome_filter"))
                FactRow(icon: "heart.fill", text: Say.text("onboarding_how_patience"))
                SectionTitle(Say.text("onboarding_limits_title"))
                FactRow(icon: "info.circle.fill", text: Say.text("limits"))
                SectionTitle(Say.text("onboarding_exit_title"))
                FactRow(icon: "star.fill", text: Say.text("welcome_exit"))
                consent
                if model.wasDeclined { Notice(Say.text("welcome_declined")) }
                PrimaryButton(text: Say.text("onboarding_turn_on"), isEnabled: hasAgreed) { Task { await model.turnOn() } }
                    .padding(.horizontal, Spacing.lg)
                    .padding(.vertical, Spacing.md)
            }
        }
        .animation(.easeOut(duration: 0.25), value: model.wasDeclined)
    }

    private var consent: some View {
        Button {
            Touch.tap()
            hasAgreed.toggle()
        } label: {
            HStack(spacing: Spacing.md) {
                Image(systemName: hasAgreed ? "checkmark.square.fill" : "square").font(.system(size: 24, weight: .semibold))
                Text(Say.text("onboarding_consent")).type(.bodyLarge).multilineTextAlignment(.leading)
                Spacer(minLength: 0)
            }
            .foregroundColor(colors.ink)
            .padding(.horizontal, Spacing.lg)
            .padding(.vertical, 18)
        }
        .buttonStyle(RowPress())
        .accessibilityRepresentation { Toggle(Say.text("onboarding_consent"), isOn: $hasAgreed) }
    }
}
