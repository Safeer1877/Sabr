import SwiftUI

/// Everything that is not the days and the switch: how long the wait is, the look, and the promises
/// Sabr makes. Kept off Home so Home stays calm.
struct SettingsPage: View {
    private static let source = URL(string: "https://github.com/Safeer1877/sabr")

    @EnvironmentObject private var model: ProtectionModel
    @EnvironmentObject private var router: Router
    @Environment(\.openURL) private var openURL
    @State private var touch = Touch.strength

    var body: some View {
        ScreenColumn {
            ScreenHeader(title: Say.text("settings_title")) { router.back() }
            SectionTitle(Say.text("section_strength"))
            SettingRow(title: Say.text("strength_cooldown"), detail: Say.text("strength_cooldown_detail"))
            WaitChoice(minutes: model.settings.cooldownMinutes) { minutes in
                Task { await model.change { $0.cooldownMinutes = minutes } }
            }
            Paragraph(Say.text("strength_weakening_note"))
            RemindersRow().padding(.top, Spacing.sm)
            SectionTitle(Say.text("look"))
            SettingRow(title: Say.text("look_title"), detail: Say.text("look_detail")) { router.openLook() }
            SettingRow(title: Say.text("language_title"), detail: Say.text("language_where")) { openSabrInSettings() }
            if Touch.isThere { feeling }
            SectionTitle(Say.text("move_title"))
            SettingRow(title: Say.text("move_title"), detail: Say.text("move_row_detail")) { router.open(.move) }
            SectionTitle(Say.text("section_about"))
            SettingRow(title: Say.text("about_privacy"), detail: Say.text("privacy_detail"))
            SettingRow(title: Say.text("about_source"), detail: Say.text("about_source_detail")) {
                if let source = Self.source { openURL(source) }
            }
            SettingRow(title: Say.text("credits_title"), detail: Say.text("credits_detail")) { router.open(.credits) }
        }
    }

    /// How strongly the phone answers the finger. Each choice can be felt at once.
    @ViewBuilder private var feeling: some View {
        SettingRow(title: Say.text("touch_title"), detail: Say.text("touch_detail"))
        ChoicePills(options: TouchStrength.allCases, selected: touch, label: { Say.text($0.textKey) }) { strength in
            touch = strength
            Touch.strength = strength
            Touch.play(Feelings.kept)
        }
    }
}

private extension TouchStrength {
    var textKey: String {
        switch self {
        case .off: return "touch_off"
        case .gentle: return "touch_gentle"
        case .full: return "touch_full"
        }
    }
}

/// Whose work Sabr stands on, and under which licences. The text ships in one plain file.
struct CreditsPage: View {
    @EnvironmentObject private var router: Router

    var body: some View {
        let parts = bundledText("credits.txt").trimmingCharacters(in: .whitespacesAndNewlines).components(separatedBy: "\n\n")
        ScreenColumn {
            ScreenHeader(title: Say.text("credits_title")) { router.back() }
            VStack(alignment: .leading, spacing: Spacing.sm) {
                ForEach(Array(parts.enumerated()), id: \.offset) { _, part in Paragraph(part) }
            }
            .environment(\.layoutDirection, .leftToRight)
        }
    }
}
