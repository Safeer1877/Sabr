import SwiftUI

/// Every language the meaning of the Qur'an can be read in. The ones on the phone come first.
struct TranslationsPage: View {
    @EnvironmentObject private var reader: ReaderStore
    @EnvironmentObject private var router: Router
    @Environment(\.windowColors) private var colors
    @State private var question = ""

    var body: some View {
        VStack(spacing: 0) {
            ScreenHeader(title: Say.text("reader_meaning")) { router.back() }
            SearchField(hint: Say.text("translation_search"), text: $question)
            LongList {
                Paragraph(Say.text("translation_intro"))
                if wanted.isEmpty {
                    ChoiceRow(
                        title: Say.text("translation_none"), detail: Say.text("translation_none_detail"),
                        isSelected: reader.look.shown == nil
                    ) { reader.look.translation = ReaderLook.none } trailing: { EmptyView() }
                }
                ForEach(offered) { row($0) }
            }
        }
    }

    private var wanted: String { question.trimmingCharacters(in: .whitespaces) }

    private var offered: [TranslationInfo] {
        let fitting = BookLibrary.offered.filter { wanted.isEmpty || $0.title.localizedCaseInsensitiveContains(wanted) }
        return fitting.filter { BookLibrary.isHere($0.key) } + fitting.filter { !BookLibrary.isHere($0.key) }
    }

    private func row(_ info: TranslationInfo) -> some View {
        ChoiceRow(title: info.title, detail: detail(info.key), isSelected: reader.look.shown == info.key) {
            if BookLibrary.isHere(info.key) { reader.look.translation = info.key } else { Task { await reader.fetch(info.key) } }
        } trailing: {
            if case .coming(let part) = reader.downloads[info.key] {
                ProgressRing(part: Double(part) / 100)
            } else if BookLibrary.canRemove(info.key) {
                RoundButton(icon: "trash", label: Say.text("translation_remove")) { Task { await reader.remove(info.key) } }
            }
        }
    }

    private func detail(_ key: String) -> String {
        switch reader.downloads[key] {
        case .coming(let part): return Say.text("translation_coming", [part])
        case .failed: return Say.text("translation_failed")
        case nil: return Say.text(BookLibrary.isHere(key) ? "translation_here" : "translation_get")
        }
    }
}

private struct ProgressRing: View {
    let part: Double
    @Environment(\.windowColors) private var colors

    var body: some View {
        ZStack {
            Circle().stroke(colors.groove, lineWidth: 4)
            Circle().trim(from: 0, to: part).stroke(colors.ink, style: StrokeStyle(lineWidth: 4, lineCap: .round))
                .rotationEffect(.degrees(-90))
        }
        .frame(width: 34, height: 34)
        .animation(.easeOut(duration: 0.2), value: part)
        .accessibilityHidden(true)
    }
}

/// Whose voice recites, and how much of the phone the recitations take.
struct RecitersPage: View {
    @EnvironmentObject private var reader: ReaderStore
    @EnvironmentObject private var player: RecitationPlayer
    @EnvironmentObject private var router: Router
    @State private var megabytes = 0

    var body: some View {
        ScreenColumn {
            ScreenHeader(title: Say.text("reader_voice")) { router.back() }
            Paragraph(Say.text("voice_intro"))
            ForEach(Reciter.allCases) { reciter in
                ChoiceRow(title: reciter.name, detail: "", isSelected: reciter == reader.look.reciter) {
                    reader.look.reciter = reciter
                } trailing: { EmptyView() }
            }
            if megabytes > 0 {
                SectionTitle(Say.text("voice_storage"))
                SettingRow(title: Say.text("voice_clear"), detail: Say.text("voice_clear_detail", [megabytes])) {
                    Task {
                        player.close()
                        await player.files.clear()
                        megabytes = 0
                    }
                }
            }
        }
        .task { megabytes = await player.files.megabytes() }
    }
}

extension ChoiceRow where Trailing == EmptyView {
    init(title: String, detail: String, isSelected: Bool, onSelect: @escaping () -> Void) {
        self.init(title: title, detail: detail, isSelected: isSelected, onSelect: onSelect) { EmptyView() }
    }
}

/// One of several things, of which exactly one is chosen.
struct ChoiceRow<Trailing: View>: View {
    let title: String
    let detail: String
    let isSelected: Bool
    let onSelect: () -> Void
    @ViewBuilder let trailing: () -> Trailing
    @Environment(\.windowColors) private var colors

    var body: some View {
        HStack(spacing: Spacing.md) {
            Button {
                Touch.tap()
                onSelect()
            } label: {
                HStack(spacing: Spacing.md) {
                    Chosen(isSelected: isSelected)
                    VStack(alignment: .leading, spacing: 3) {
                        Written(title).type(.titleMedium)
                        if !detail.isEmpty { Text(detail).type(.bodyMedium).foregroundColor(colors.inkSoft) }
                    }
                    .multilineTextAlignment(.leading)
                    .frame(maxWidth: .infinity, alignment: .leading)
                }
                .padding(.vertical, 10)
                .frame(minHeight: 64)
            }
            .buttonStyle(RowPress())
            .accessibilityAddTraits(isSelected ? .isSelected : [])
            trailing()
        }
        .padding(.horizontal, Spacing.lg)
    }
}
