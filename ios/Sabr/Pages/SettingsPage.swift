import SwiftUI

/// Everything that is not the days and the switch: how long the wait is, the look, and the promises
/// Sabr makes. Kept off Home so Home stays calm.
struct SettingsPage: View {
    private static let source = URL(string: "https://github.com/Safeer1877/sabr")

    @EnvironmentObject private var model: ProtectionModel
    @EnvironmentObject private var router: Router
    @Environment(\.openURL) private var openURL

    var body: some View {
        ScreenColumn {
            ScreenHeader(title: Say.text("settings_title")) { router.back() }
            SectionTitle(Say.text("section_strength"))
            SettingRow(title: Say.text("strength_cooldown"), detail: Say.text("strength_cooldown_detail"))
            ChoicePills(
                options: Cooldown.allowedMinutes, selected: model.settings.cooldownMinutes,
                label: { Say.text("strength_cooldown_minutes", [$0]) }
            ) { minutes in Task { await model.change { $0.cooldownMinutes = minutes } } }
            Paragraph(Say.text("strength_weakening_note"))
            SectionTitle(Say.text("look"))
            SettingRow(title: Say.text("look_title"), detail: Say.text("look_detail")) { router.openLook() }
            SettingRow(title: Say.text("language_title"), detail: Say.text("language_where")) { openSabrInSettings() }
            SectionTitle(Say.text("section_about"))
            SettingRow(title: Say.text("about_privacy"), detail: Say.text("privacy_detail"))
            SettingRow(title: Say.text("about_source"), detail: Say.text("about_source_detail")) {
                if let source = Self.source { openURL(source) }
            }
            SettingRow(title: Say.text("credits_title"), detail: Say.text("credits_detail")) { router.open(.credits) }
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
