import SwiftUI

/// The Qur'an, page by page as in the mushaf of Madinah, turned from left to right as a book in Arabic is.
struct ReaderPage: View {
    /// Where to open it. Nil: where the user stopped.
    let startAt: Int?
    @EnvironmentObject private var reader: ReaderStore
    @EnvironmentObject private var practices: PracticeStore

    var body: some View {
        Group {
            if let book = reader.book {
                Mushaf(book: book, startAt: startAt ?? max(1, practices.practice.lastAyah))
            } else {
                Waiting()
            }
        }
        .task(id: reader.look.shown) { await reader.open() }
    }
}

private struct Mushaf: View {
    /// A page counts as read when the reader has stayed with it this long and then turns it.
    private static let reading = 15.0

    let book: OpenBook
    @EnvironmentObject private var practices: PracticeStore
    @EnvironmentObject private var player: RecitationPlayer
    @EnvironmentObject private var reader: ReaderStore
    @EnvironmentObject private var router: Router
    @State private var startAt: Int
    @State private var index: Int
    @State private var since = Date()
    @State private var opened = 1
    @State private var isAyahOpen = false
    @State private var isLookOpen = false
    @State private var lastRecited: Int?

    init(book: OpenBook, startAt: Int) {
        self.book = book
        _startAt = State(initialValue: startAt)
        _index = State(initialValue: book.quran.page(of: startAt) - 1)
    }

    var body: some View {
        let quran = book.quran
        VStack(spacing: 0) {
            header
            Leaves(count: Quran.pages, isRightToLeft: true, index: $index) { page in
                MushafPage(book: book, page: page + 1, startAt: startAt) {
                    opened = $0
                    isAyahOpen = true
                }
            }
            foot
        }
        .overlay { ReaderLookSheet(isOpen: $isLookOpen, credit: book.shown == nil ? nil : book.credit) }
        .overlay {
            AyahSheet(isOpen: $isAyahOpen, book: book, ayah: opened) {
                isAyahOpen = false
                player.play(opened)
            }
        }
        .onChange(of: index) { [index] next in turn(from: index, to: next) }
        .onChange(of: player.ayah) { ayah in
            guard player.isOpen else { return }
            // The page turns by itself when the voice reaches the next one, unless the reader has gone elsewhere.
            let page = quran.page(of: ayah) - 1
            if lastRecited == nil || index == lastRecited { index = page }
            lastRecited = page
        }
        .onAppear {
            practices.change { $0.lastAyah = startAt }
            // Nobody should have to touch the screen again and again to keep reading.
            UIApplication.shared.isIdleTimerDisabled = true
        }
        .onDisappear { UIApplication.shared.isIdleTimerDisabled = false }
    }

    private func turn(from page: Int, to next: Int) {
        if next == page + 1, Date().timeIntervalSince(since) >= Self.reading {
            practices.change { $0.readPage(next, of: Quran.pages) }
        }
        since = Date()
        practices.change { $0.lastAyah = book.quran.ayahs(ofPage: next + 1).lowerBound }
    }

    private var header: some View {
        let quran = book.quran, first = quran.ayahs(ofPage: index + 1).lowerBound
        return HStack(spacing: Spacing.xs) {
            RoundButton(icon: "chevron.backward", label: Say.text("back")) { router.back() }
            VStack(alignment: .leading, spacing: 0) {
                Text(quran.sura(of: first).name).type(.titleMedium).lineLimit(1).accessibilityAddTraits(.isHeader)
                PagePart(page: index + 1, part: quran.juz(of: first))
            }
            Spacer(minLength: 0)
            RoundButton(icon: "textformat.size", label: Say.text("reader_look")) { isLookOpen = true }
        }
        .padding(.horizontal, Spacing.sm)
        .padding(.vertical, Spacing.xs)
    }

    /// Below the page: the voice, and the light that says that this page was read.
    private var foot: some View {
        let page = index + 1, isRead = practices.practice.pages.contains(page)
        return VStack(spacing: 0) {
            if player.isOpen { RecitationBar().transition(.opacity) }
            HStack(spacing: 0) {
                if !player.isOpen {
                    IconWord(icon: "play.fill", text: Say.text("listen_play")) { player.play(book.quran.ayahs(ofPage: page).lowerBound) }
                }
                Spacer(minLength: 0)
                PageLight(isRead: isRead) {
                    practices.change { if isRead { $0.unreadPage(page) } else { $0.readPage(page, of: Quran.pages) } }
                }
            }
            .padding(.horizontal, 14)
            .padding(.vertical, Spacing.xs)
        }
        .frame(maxWidth: Spacing.widest)
        .animation(.easeOut(duration: 0.25), value: player.isOpen)
    }
}

private struct PagePart: View {
    let page: Int
    let part: Int
    @Environment(\.windowColors) private var colors

    var body: some View { Text(Say.text("quran_page_part", [page, part])).type(.labelSmall).foregroundColor(colors.inkSoft) }
}

/// One page. With a translation it goes ayah by ayah; without one the Arabic flows.
private struct MushafPage: View {
    let book: OpenBook
    let page: Int
    let startAt: Int
    let onAyah: (Int) -> Void
    @EnvironmentObject private var reader: ReaderStore
    @EnvironmentObject private var player: RecitationPlayer
    @Environment(\.windowColors) private var colors

    private struct Part: Identifiable {
        let sura: Sura
        let ayahs: ClosedRange<Int>
        var id: Int { sura.number }
    }

    private var parts: [Part] {
        let quran = book.quran, all = quran.ayahs(ofPage: page)
        return (quran.sura(of: all.lowerBound).number...quran.sura(of: all.upperBound).number).map {
            let sura = quran.suras[$0 - 1]
            return Part(sura: sura, ayahs: max(sura.first, all.lowerBound)...min(sura.last, all.upperBound))
        }
    }

    var body: some View {
        ScrollViewReader { scroller in
            ScrollView(showsIndicators: false) {
                VStack(spacing: Spacing.xs) {
                    ForEach(parts) { part in
                        if part.ayahs.lowerBound == part.sura.first {
                            SuraHead(sura: part.sura, opening: book.quran.opening(part.sura.first), size: reader.look.points)
                        }
                        if let translation = book.translation {
                            ForEach(part.ayahs, id: \.self) { ayah in withMeaning(ayah, translation).id(ayah) }
                        } else {
                            flowing(part.ayahs)
                        }
                    }
                    if book.translation != nil, let credit = book.credit {
                        Text(credit).type(.labelSmall).foregroundColor(colors.inkSoft).multilineTextAlignment(.center).padding(Spacing.md)
                    }
                }
                .padding(.top, Spacing.sm)
                .padding(.bottom, Spacing.xl)
                .frame(maxWidth: Spacing.widest)
                .frame(maxWidth: .infinity)
            }
            .mask(EdgeFade(top: 14, bottom: 26))
            .onAppear {
                let all = book.quran.ayahs(ofPage: page)
                if book.translation != nil, all.contains(startAt), startAt != all.lowerBound { scroller.scrollTo(startAt, anchor: .top) }
            }
            .onChange(of: player.ayah) { ayah in
                guard book.translation != nil, book.quran.ayahs(ofPage: page).contains(ayah) else { return }
                withAnimation(.easeInOut(duration: 0.5)) { scroller.scrollTo(ayah, anchor: .top) }
            }
        }
    }

    private var script: Script { Script(size: reader.look.points, ink: colors.ink) }

    private func written(_ ayahs: ClosedRange<Int>, recited: Int) -> NSAttributedString {
        script.write(
            ayahs.map { (number: $0, inSura: book.quran.inSura($0), words: book.quran.words($0)) }, recited: recited, light: colors.light
        )
    }

    /// Ayah after ayah, as on a printed page. Each one can be tapped.
    private func flowing(_ ayahs: ClosedRange<Int>) -> some View {
        ArabicText(text: written(ayahs, recited: player.ayah)) { ayah in
            Touch.tap()
            onAyah(ayah)
        }
        .padding(.horizontal, 22)
    }

    private func withMeaning(_ ayah: Int, _ translation: Translation) -> some View {
        Button {
            Touch.tap()
            onAyah(ayah)
        } label: {
            VStack(alignment: .leading, spacing: Spacing.sm) {
                ArabicText(text: written(ayah...ayah, recited: 0)).allowsHitTesting(false)
                Written(translation[ayah].text, hasNotes: true).type(.bodyLarge)
            }
            .padding(.horizontal, 18)
            .padding(.vertical, 10)
            .background(
                colors.light.opacity(ayah == player.ayah ? 0.3 : 0), in: RoundedRectangle(cornerRadius: 21, style: .continuous)
            )
            .animation(.easeOut(duration: 0.3), value: player.ayah)
        }
        .buttonStyle(RowPress())
        .padding(.horizontal, 6)
        .accessibilityHint(Say.text("ayah_open"))
    }
}

/// Where a sura begins: its name between two lines of light, and the opening words.
private struct SuraHead: View {
    let sura: Sura
    let opening: String?
    let size: Double
    @Environment(\.windowColors) private var colors

    var body: some View {
        VStack(spacing: 0) {
            line
            Text(sura.arabic).font(Font(Typeface.quran(size + 4))).accessibilityAddTraits(.isHeader)
            if needsTransliteration {
                Text(sura.latin).type(.titleMedium)
                Text(sura.english).type(.bodyMedium).foregroundColor(colors.inkSoft)
            }
            line.padding(.top, Spacing.md)
            if let opening {
                ArabicText(text: Script(size: size, ink: colors.ink, alignment: .center).write(opening)).padding(.top, Spacing.sm)
            }
        }
        .padding(.horizontal, Spacing.lg)
        .padding(.vertical, Spacing.sm)
    }

    private var line: some View {
        LinearGradient(colors: [colors.light.opacity(0), colors.light, colors.light.opacity(0)], startPoint: .leading, endPoint: .trailing)
            .frame(height: 2)
            .accessibilityHidden(true)
    }
}

/// How the Qur'an is shown and heard: three things to choose, and the page behind changes at once.
private struct ReaderLookSheet: View {
    @Binding var isOpen: Bool
    let credit: String?
    @EnvironmentObject private var reader: ReaderStore
    @EnvironmentObject private var router: Router

    var body: some View {
        Sheet(isOpen: $isOpen, title: Say.text("reader_look")) {
            Text(Say.text("reader_size")).type(.titleMedium).padding(.horizontal, Spacing.lg)
            Sizes(selected: reader.look.size) { reader.look.size = $0 }
            SettingRow(title: Say.text("reader_meaning"), detail: credit ?? Say.text("translation_none")) { router.open(.translations) }
            SettingRow(title: Say.text("reader_voice"), detail: reader.look.reciter.name) { router.open(.reciters) }
            PrimaryButton(text: Say.text("after_off_done")) { isOpen = false }
                .padding(.horizontal, Spacing.lg)
                .padding(.top, Spacing.md)
        }
    }
}

private struct Sizes: View {
    let selected: Int
    let onSelect: (Int) -> Void
    @Environment(\.windowColors) private var colors

    var body: some View {
        HStack(spacing: 0) {
            ForEach(ReaderLook.sizes.indices, id: \.self) { index in
                let isSelected = index == selected
                Button {
                    Touch.tap()
                    onSelect(index)
                } label: {
                    Text(verbatim: "\u{0639}")
                        .font(.system(size: CGFloat(16 + index * 5)))
                        .foregroundColor(isSelected ? colors.onInk : colors.ink)
                        .frame(maxWidth: .infinity, minHeight: 56)
                        .background(isSelected ? colors.ink : .clear, in: RoundedRectangle(cornerRadius: 12, style: .continuous))
                        .contentShape(Rectangle())
                }
                .buttonStyle(PressDepth())
                .accessibilityLabel(Say.text("reader_size_step", [index + 1, ReaderLook.sizes.count]))
                .accessibilityAddTraits(isSelected ? .isSelected : [])
            }
        }
        .padding(Spacing.xs)
        .background(colors.groove, in: RoundedRectangle(cornerRadius: 15, style: .continuous))
        .padding(.horizontal, Spacing.lg)
        .padding(.vertical, Spacing.sm)
    }
}

/// Everything about one ayah: its meaning, the notes, what scholars say of it, and what can be done with it.
private struct AyahSheet: View {
    @Binding var isOpen: Bool
    let book: OpenBook
    let ayah: Int
    let onListen: () -> Void

    var body: some View {
        let quran = book.quran, title = quran.place(ayah)
        Sheet(isOpen: $isOpen, title: title, highest: 0.88) {
            HStack(spacing: 0) {
                IconWord(icon: "play.fill", text: Say.text("listen_from_here"), action: onListen)
                Spacer(minLength: 0)
                KeepButton(kind: .ayah, id: ayah)
                ShareButton(text: shareable(title))
            }
            .padding(.horizontal, 14)
            VStack(alignment: .leading, spacing: Spacing.md) {
                AyahText(words: quran.words(ayah), size: 28)
                if let meaning = book.translation?[ayah] {
                    Written(meaning.text, hasNotes: true).type(.bodyLarge)
                    if !meaning.notes.isEmpty { titled("ayah_notes", meaning.notes) }
                }
                if let explanation = book.explanation?[ayah] { titled("ayah_explanation", explanation.text) }
            }
            .padding(.horizontal, Spacing.lg)
        }
    }

    private func titled(_ key: String, _ text: String) -> some View {
        VStack(alignment: .leading, spacing: Spacing.xs) {
            Text(Say.text(key)).type(.titleMedium).accessibilityAddTraits(.isHeader)
            Written(text).type(.bodyLarge)
        }
    }

    /// The ayah as it is sent to someone: whole, with its meaning, its place and whose translation it is.
    private func shareable(_ title: String) -> String {
        let meaning = book.translation?[ayah].text
        return [book.quran.words(ayah), meaning, meaning == nil ? title : [title, book.credit].compactMap { $0 }.joined(separator: "\n")]
            .compactMap { $0 }.joined(separator: "\n\n")
    }
}

extension Reciter {
    var name: String { needsTransliteration ? latin : arabic }
}
