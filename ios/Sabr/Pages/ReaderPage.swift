import SwiftUI

/// The Qur'an, as one long page or in the pages of the mushaf of Madinah, which are turned from left to
/// right as a book in Arabic is. A light goes with the reader and is their bookmark.
struct ReaderPage: View {
    /// Where to open it. Nil: where the user stopped.
    let startAt: Int?
    @EnvironmentObject private var reader: ReaderStore
    @EnvironmentObject private var practices: PracticeStore

    var body: some View {
        Group {
            if let book = reader.book {
                Mushaf(book: book, startAt: startAt, practices: practices)
            } else {
                Waiting()
            }
        }
        .task(id: reader.look.shown) { await reader.open() }
    }
}

private struct Mushaf: View {
    private static let glance = 0.5

    let book: OpenBook
    @EnvironmentObject private var player: RecitationPlayer
    @EnvironmentObject private var reader: ReaderStore
    @EnvironmentObject private var router: Router
    @Environment(\.accessibilityVoiceOverEnabled) private var isListened
    // Neither is watched here: a word that lights up must not lay out the whole book again.
    @State private var lamp: Lamp
    @State private var sight: BookSight
    @State private var opened = 1
    @State private var isAyahOpen = false
    @State private var isLookOpen = false
    @State private var asked = 1
    @State private var isPageOpen = false
    @State private var recited = 0

    init(book: OpenBook, startAt: Int?, practices: PracticeStore) {
        self.book = book
        let practice = practices.practice
        let start = startAt.map { WordPlace(ayah: $0) } ?? WordPlace(ayah: max(1, practice.lastAyah), read: practice.lastWord)
        _lamp = State(initialValue: Lamp(book.quran, start: start, isResumed: startAt == nil, practices: practices))
        _sight = State(initialValue: BookSight(book.quran, page: book.quran.page(of: start.ayah)))
    }

    /// With VoiceOver every ayah has to be a thing that can be found and opened, so the light stays away.
    private var isLit: Bool { reader.look.guide != .none && !isListened }

    var body: some View {
        VStack(spacing: 0) {
            ReaderHeader(sight: sight, quran: book.quran) { isLookOpen = true }
            BookView(book: book, sight: sight, recited: player.ayah, guide: guide, onPage: ask)
                .overlay(alignment: .top) { ReaderNews(lamp: lamp) }
                .overlay(alignment: .bottom) { if isLit { BackToLight(sight: sight, lamp: lamp) } }
            if isLit, !reader.look.knowsLight, !player.isOpen { LightHint(lamp: lamp) }
            ReaderFoot(sight: sight, lamp: lamp, onPage: ask)
        }
        .overlay { ReaderLookSheet(isOpen: $isLookOpen, credit: book.shown == nil ? nil : book.credit) }
        .overlay { PageSheet(isOpen: $isPageOpen, page: asked, lamp: lamp) }
        .overlay {
            AyahSheet(isOpen: $isAyahOpen, book: book, ayah: opened) {
                isAyahOpen = false
                player.play(opened)
            }
        }
        .onChange(of: player.ayah, perform: follow)
        .onChange(of: reader.look) { [look = reader.look] next in
            if next.guide != .itself { lamp.rest() }
            // The words stand elsewhere now, but the reader goes on where they were.
            if next.size != look.size || next.turnsPages != look.turnsPages { reopen() }
        }
        .onChange(of: book.shown) { _ in reopen() }
        .task(id: isLit) { await watch() }
        .onAppear {
            sight.turnsPages = reader.look.turnsPages
            lamp.onMove = { [weak sight, weak lamp] in if let lamp { sight?.follow(lamp.place) } }
            sight.bring(lamp.place, isSmooth: false)
            // Nobody should have to touch the screen again and again to keep reading.
            UIApplication.shared.isIdleTimerDisabled = true
        }
        .onDisappear {
            lamp.leave()
            UIApplication.shared.isIdleTimerDisabled = false
        }
    }

    private var guide: PageGuide {
        PageGuide(lamp: lamp, isLit: isLit, waitsForHold: reader.look.turnsPages) { ayah in
            opened = ayah
            isAyahOpen = true
        } onRest: { sight.follow(lamp.place) }
    }

    private func ask(_ page: Int) {
        asked = page
        isPageOpen = true
    }

    private func reopen() {
        let place = isLit ? lamp.place : WordPlace(ayah: sight.firstAyah)
        sight.turnsPages = reader.look.turnsPages
        sight.bring(place, isSmooth: false)
    }

    /// The page and the light go with the recitation, unless the reader has gone elsewhere.
    private func follow(_ ayah: Int) {
        let before = recited
        recited = ayah
        guard ayah > 0 else { return }
        let isFollowing = before == 0 || abs(sight.page - book.quran.page(of: before)) <= 1
        guard isFollowing else { return }
        if before > 0, ayah == before + 1 { lamp.hear(before) }
        sight.bring(WordPlace(ayah: ayah), isSmooth: before > 0)
    }

    /// Lets time and sight count for those who read without the light.
    private func watch() async {
        guard !isLit else { return }
        let first = sight.firstAyah
        while !Task.isCancelled {
            try? await Task.sleep(nanoseconds: UInt64(Self.glance * 1_000_000_000))
            guard !Task.isCancelled else { return }
            lamp.watch(sight.page, seconds: Self.glance, isEndInView: sight.isEndInView)
            if sight.firstAyah != first { lamp.stop(at: WordPlace(ayah: sight.firstAyah)) }
        }
    }
}

private struct ReaderHeader: View {
    @ObservedObject var sight: BookSight
    let quran: Quran
    let onLook: () -> Void
    @EnvironmentObject private var router: Router
    @Environment(\.windowColors) private var colors

    var body: some View {
        let first = quran.ayahs(ofPage: sight.page).lowerBound
        HStack(spacing: Spacing.xs) {
            RoundButton(icon: "chevron.backward", label: Say.text("back")) { router.back() }
            VStack(alignment: .leading, spacing: 0) {
                Text(quran.sura(of: first).name).type(.titleMedium).lineLimit(1).accessibilityAddTraits(.isHeader)
                Text(Say.text("quran_page_part", [sight.page, quran.juz(of: first)])).type(.labelSmall).foregroundColor(colors.inkSoft)
            }
            Spacer(minLength: 0)
            RoundButton(icon: "textformat.size", label: Say.text("reader_look"), action: onLook)
        }
        .padding(.horizontal, Spacing.sm)
        .padding(.vertical, Spacing.xs)
    }
}

/// Below the page: the voice, the light that goes on by itself, and how much of this page was read.
private struct ReaderFoot: View {
    @ObservedObject var sight: BookSight
    @ObservedObject var lamp: Lamp
    let onPage: (Int) -> Void
    @EnvironmentObject private var practices: PracticeStore
    @EnvironmentObject private var player: RecitationPlayer
    @EnvironmentObject private var reader: ReaderStore

    var body: some View {
        let page = sight.page, share = lamp.share(page), quran = lamp.light.quran
        VStack(spacing: 0) {
            if player.isOpen { RecitationBar().transition(.opacity) }
            HStack(spacing: 0) {
                if !player.isOpen {
                    IconWord(icon: "play.fill", text: Say.text("listen_play")) {
                        player.play(quran.page(of: lamp.place.ayah) == page ? lamp.place.ayah : quran.ayahs(ofPage: page).lowerBound)
                    }
                    if reader.look.guide == .itself {
                        QuietButton(text: Say.text(lamp.isRunning ? "light_rest" : "light_go")) {
                            lamp.isRunning ? lamp.rest() : lamp.run { [reader] in reader.look.pace }
                        }
                    }
                }
                Spacer(minLength: 0)
                PageLight(share: share, label: share >= 1 ? Say.text("page_read") : Say.text("page_share", [Int(share * 100)])) { onPage(page) }
            }
            .padding(.horizontal, 14)
            .padding(.vertical, Spacing.xs)
        }
        .frame(maxWidth: Spacing.widest)
        .animation(.easeOut(duration: 0.25), value: player.isOpen)
    }
}

/// The reader looks at something elsewhere in the book, and the light still waits where they stopped.
private struct BackToLight: View {
    @ObservedObject var sight: BookSight
    let lamp: Lamp
    @Environment(\.windowColors) private var colors

    var body: some View {
        ZStack {
            if sight.isAway {
                Button {
                    Touch.tap()
                    sight.bring(lamp.place, isSmooth: false)
                } label: {
                    Text(Say.text("light_back"))
                        .type(.label)
                        .foregroundColor(colors.onInk)
                        .padding(.horizontal, Spacing.lg)
                        .padding(.vertical, 14)
                        .background(colors.ink, in: Capsule())
                }
                .buttonStyle(PressDepth())
                .transition(.opacity)
            }
        }
        .padding(.bottom, Spacing.sm)
        .animation(.easeOut(duration: 0.25), value: sight.isAway)
        .onReceive(lamp.$light) { sight.look(for: $0.place) }
    }
}

/// Told once, and gone as soon as the reader has done it.
private struct LightHint: View {
    private static let wordsToKnow = 5

    @ObservedObject var lamp: Lamp
    @EnvironmentObject private var reader: ReaderStore
    @State private var words = 0

    var body: some View {
        Paragraph(Say.text(reader.look.turnsPages ? "light_hint_hold" : "light_hint"))
            .frame(maxWidth: Spacing.widest, alignment: .leading)
            .onChange(of: lamp.place) { _ in
                words += 1
                if words == Self.wordsToKnow { reader.look.knowsLight = true }
            }
    }
}

/// A quiet word when the day's pages, a part or the whole Qur'an were read. It leaves by itself.
private struct ReaderNews: View {
    private static let shown: UInt64 = 6_000_000_000

    @ObservedObject var lamp: Lamp

    var body: some View {
        ZStack {
            if let news = lamp.news { Notice(text(news)) { lamp.news = nil }.transition(.opacity.combined(with: .move(edge: .top))) }
        }
        .animation(.easeOut(duration: 0.3), value: lamp.news)
        .task(id: lamp.news) {
            guard lamp.news != nil else { return }
            try? await Task.sleep(nanoseconds: Self.shown)
            if !Task.isCancelled { lamp.news = nil }
        }
    }

    private func text(_ news: ReadingNews) -> String {
        switch news {
        case .goalReached: return Say.text("news_goal")
        case .partDone(let juz): return Say.text("news_part", [juz])
        case .roundDone: return Say.text("news_round")
        }
    }
}

/// A page that was read in another book can be lit by hand, and one that was not read well can be given back.
private struct PageSheet: View {
    @Binding var isOpen: Bool
    let page: Int
    let lamp: Lamp
    @EnvironmentObject private var practices: PracticeStore
    /// The sheet keeps saying the same while it goes down.
    @State private var isRead = false

    var body: some View {
        Sheet(isOpen: $isOpen, title: Say.text("quran_page", [page])) {
            Paragraph(Say.text(isRead ? "page_forget_ask" : "page_mark_ask"))
            PrimaryButton(text: Say.text(isRead ? "page_forget" : "page_mark")) {
                isRead ? lamp.forget(page) : lamp.read(page)
                isOpen = false
            }
            .padding(.horizontal, Spacing.lg)
            .padding(.top, Spacing.md)
            QuietButton(text: Say.text("page_leave")) { isOpen = false }.frame(maxWidth: .infinity)
        }
        .onChange(of: isOpen) { if $0 { isRead = practices.practice.pages.contains(page) } }
    }
}

/// How the Qur'an is shown, followed and heard. The page behind changes at once.
private struct ReaderLookSheet: View {
    @Binding var isOpen: Bool
    let credit: String?
    @EnvironmentObject private var reader: ReaderStore
    @EnvironmentObject private var router: Router

    var body: some View {
        Sheet(isOpen: $isOpen, title: Say.text("reader_look"), highest: 0.88) {
            title("reader_size")
            Sizes(selected: reader.look.size) { reader.look.size = $0 }
            guide
            title("reader_pages")
            ChoicePills(options: [false, true], selected: reader.look.turnsPages, label: { Say.text($0 ? "pages_turn" : "pages_scroll") }) {
                reader.look.turnsPages = $0
            }
            SettingRow(title: Say.text("reader_meaning"), detail: credit ?? Say.text("translation_none")) { router.open(.translations) }
            SettingRow(title: Say.text("reader_voice"), detail: reader.look.reciter.name) { router.open(.reciters) }
            PrimaryButton(text: Say.text("after_off_done")) { isOpen = false }
                .padding(.horizontal, Spacing.lg)
                .padding(.top, Spacing.md)
        }
    }

    private func title(_ key: String) -> some View {
        Text(Say.text(key)).type(.titleMedium).padding(.horizontal, Spacing.lg).padding(.top, Spacing.sm)
    }

    /// What goes with the reader from word to word, and how fast when it goes by itself.
    private var guideDetail: String {
        switch reader.look.guide {
        case .finger: return Say.text("guide_finger_detail")
        case .itself: return Say.text("guide_itself_detail")
        case .none: return Say.text("guide_none_detail")
        }
    }

    @ViewBuilder private var guide: some View {
        title("reader_guide")
        ChoicePills(options: Guide.allCases, selected: reader.look.guide, label: { Say.text($0.textKey) }) { reader.look.guide = $0 }
        Paragraph(guideDetail)
        if reader.look.guide == .itself {
            HStack(spacing: 0) {
                QuietButton(text: Say.text("pace_slower")) { reader.look.pace = reader.look.pace.moved(by: -1) }
                Text(Say.text("pace_words", [reader.look.pace.rawValue])).type(.bodyLarge).multilineTextAlignment(.center).frame(maxWidth: .infinity)
                QuietButton(text: Say.text("pace_faster")) { reader.look.pace = reader.look.pace.moved(by: 1) }
            }
            .padding(.horizontal, Spacing.sm)
        }
    }
}

private extension Guide {
    var textKey: String {
        switch self {
        case .finger: return "guide_finger"
        case .itself: return "guide_itself"
        case .none: return "guide_none"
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
            TalkRow(words: shareable(title)).padding(.top, Spacing.sm)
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
