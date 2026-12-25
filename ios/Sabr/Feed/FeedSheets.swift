import SwiftUI

/// What else can be done with a card.
struct CardMenu: View {
    @Binding var isOpen: Bool
    let card: FeedCard?
    @EnvironmentObject private var feed: FeedStore

    var body: some View {
        Sheet(isOpen: $isOpen, title: card.map { Say.text("topic_\($0.subject)") } ?? "") {
            SettingRow(title: Say.text("feed_less"), detail: Say.text("feed_less_detail")) {
                isOpen = false
                if let card { withAnimation(.easeOut(duration: 0.3)) { feed.less(card) } }
            }
            SettingRow(title: Say.text("feed_share_text"), detail: Say.text("feed_share_text_detail")) {
                isOpen = false
                if let card, let hadith = feed.feed?.hadiths[card.id] { Pass.on([hadith.shareable]) { feed.learn(card, .shared) } }
            }
        }
    }
}

/// What is heard while reading. Nothing, until the user wants something.
struct BedSheet: View {
    @Binding var isOpen: Bool
    @EnvironmentObject private var player: BedPlayer

    var body: some View {
        Sheet(isOpen: $isOpen, title: Say.text("bed_title"), highest: 0.86) {
            Paragraph(Say.text("bed_detail"))
            ForEach(Bed.allCases, id: \.self) { bed in
                ChoiceRow(
                    title: Say.text(bed.textKey), detail: bed == .hum ? Say.text("bed_hum_detail") : "", isSelected: bed == player.bed
                ) { player.choose(bed) }
            }
        }
    }
}

/// Everything the feed knows about the user, in plain sight, with the way to take it back.
struct LearnedSheet: View {
    private static let most = 8

    @Binding var isOpen: Bool
    @EnvironmentObject private var tastes: TasteStore

    var body: some View {
        let taste = tastes.taste
        Sheet(isOpen: $isOpen, title: Say.text("feed_learned_title"), highest: 0.86) {
            Paragraph(Say.text("feed_learned_detail"))
            if taste.dearest.isEmpty { Paragraph(Say.text("feed_learned_nothing")) }
            ForEach(taste.dearest.prefix(Self.most), id: \.self) { key in
                Liking(key: key, share: CGFloat((taste.weights[key] ?? 0) / HadithTaste.strongest))
            }
            SwitchRow(title: Say.text("feed_learning"), detail: Say.text("feed_learning_detail"), isOn: taste.isLearning) { isOn in
                tastes.change { $0.isLearning = isOn }
            }
            if !taste.weights.isEmpty || !taste.seen.isEmpty {
                QuietButton(text: Say.text("feed_forget")) {
                    tastes.change { $0.forget() }
                    isOpen = false
                }
                .frame(maxWidth: .infinity)
            }
        }
    }
}

private struct Liking: View {
    let key: String
    let share: CGFloat
    @Environment(\.windowColors) private var colors

    var body: some View {
        HStack(spacing: Spacing.md) {
            SignView(key: key, color: colors.ink)
            Text(Say.text("topic_\(key)")).type(.bodyLarge).frame(maxWidth: .infinity, alignment: .leading)
            Capsule().fill(colors.groove).frame(width: 96, height: 8)
                .overlay(alignment: .leading) { Capsule().fill(colors.ink).frame(width: 96 * min(1, max(0.12, share))) }
                .accessibilityHidden(true)
        }
        .padding(.horizontal, Spacing.lg)
        .padding(.vertical, 10)
        .accessibilityElement(children: .combine)
    }
}
