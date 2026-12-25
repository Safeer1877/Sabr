import SwiftUI

/// Asks for something in the user's own words. `question` changes with every letter, `asked` only once they pause.
private struct Asking<Results: View>: View {
    private static var typing: UInt64 { 260_000_000 }

    let title: String
    let hint: String
    @Binding var question: String
    let onAsk: (String) async -> Void
    @ViewBuilder let results: () -> Results
    @EnvironmentObject private var router: Router

    var body: some View {
        VStack(spacing: 0) {
            ScreenHeader(title: title) { router.back() }
            SearchField(hint: hint, text: $question)
            results()
        }
        .task(id: question) {
            // Nobody waits for the answer to half a word.
            if !question.isBlank {
                do { try await Task.sleep(nanoseconds: Self.typing) } catch { return }
            }
            await onAsk(question)
        }
    }
}

private extension String {
    var isBlank: Bool { trimmingCharacters(in: .whitespaces).isEmpty }
}

/// Finds a sura by its name or number, or ayahs by what they say.
struct FindPage: View {
    private struct Found {
        var question = ""
        var suras: [Sura] = []
        var ayahs: [Int] = []
    }

    @EnvironmentObject private var reader: ReaderStore
    @EnvironmentObject private var router: Router
    @State private var question = ""
    @State private var found: Found?
    @State private var topics: [Topic] = []

    var body: some View {
        Asking(title: Say.text("find_title"), hint: Say.text("find_hint_quran"), question: $question, onAsk: find) {
            if let found, let book = reader.book { results(found, book) } else { Waiting() }
        }
        .task(id: reader.look.shown) {
            await reader.open()
            await find(question)
        }
        .task { topics = await reader.books.topics.all }
    }

    private func find(_ question: String) async {
        guard let book = reader.book else { return }
        var next = Found(question: question)
        if question.isBlank {
            next.suras = book.quran.suras
        } else {
            next.suras = book.quran.suras(named: question)
            next.ayahs = await reader.books.find(ayah: question, translation: book.meaningKey)
        }
        if !Task.isCancelled { found = next }
    }

    private func results(_ found: Found, _ book: OpenBook) -> some View {
        LongList {
            if question.isBlank {
                SectionTitle(Say.text("find_topics"))
                ScrollView(.horizontal, showsIndicators: false) {
                    HStack(spacing: Spacing.sm) {
                        ForEach(topics, id: \.key) { topic in
                            Pill(text: Say.text(topic.textKey), isSelected: false) { question = Say.text(topic.textKey) }
                        }
                    }
                    .padding(.horizontal, Spacing.lg)
                    .padding(.vertical, Spacing.sm)
                }
                SectionTitle(Say.text("find_suras"))
            }
            if found.suras.isEmpty, found.ayahs.isEmpty { Paragraph(Say.text("find_nothing")) }
            ForEach(found.suras, id: \.number) { sura in SuraRow(sura: sura) { router.open(.reader(sura.first)) } }
            ForEach(found.ayahs, id: \.self) { ayah in
                AyahRow(quran: book.quran, ayah: ayah, meaning: book.meaning?[ayah].text) { router.open(.reader(ayah)) }
            }
        }
    }
}

/// Finds what the Prophet, peace be upon him, said about something.
struct AskPage: View {
    private struct Found {
        let question: String
        let hadiths: [Hadith]
    }

    @EnvironmentObject private var reader: ReaderStore
    @State private var question = ""
    @State private var found = Found(question: "", hadiths: [])
    @State private var opened: Hadith?
    @State private var isOpen = false

    var body: some View {
        Asking(title: Say.text("ask_title"), hint: Say.text("find_hint_hadith"), question: $question, onAsk: find) {
            LongList {
                Paragraph(Say.text("hadith_note"))
                if found.hadiths.isEmpty, !found.question.isBlank { Paragraph(Say.text("find_nothing")) }
                ForEach(found.hadiths) { hadith in
                    HadithRow(hadith: hadith) {
                        opened = hadith
                        isOpen = true
                    }
                }
            }
        }
        .overlay { HadithSheet(isOpen: $isOpen, hadith: opened) }
    }

    private func find(_ question: String) async {
        let hadiths = question.isBlank ? [] : await reader.books.find(hadith: question, Say.text("content_language"))
        if !Task.isCancelled { found = Found(question: question, hadiths: hadiths) }
    }
}

private struct SuraRow: View {
    let sura: Sura
    let onOpen: () -> Void
    @Environment(\.windowColors) private var colors

    var body: some View {
        let length = Say.count("sura_ayahs", sura.ayahs)
        Button {
            Touch.tap()
            onOpen()
        } label: {
            HStack(spacing: Spacing.sm) {
                Text(Say.text("tasbih_count", [sura.number])).type(.titleMedium).foregroundColor(colors.inkSoft)
                    .frame(width: 44, alignment: .leading)
                VStack(alignment: .leading, spacing: 2) {
                    Text(sura.name).type(.titleMedium)
                    Text(needsTransliteration ? Say.text("sura_detail", [sura.english, length]) : length)
                        .type(.bodyMedium)
                        .foregroundColor(colors.inkSoft)
                }
                .multilineTextAlignment(.leading)
                Spacer(minLength: Spacing.sm)
                if needsTransliteration { Text(sura.arabic).scripture(20).frame(height: 44) }
            }
            .padding(.horizontal, Spacing.lg)
            .padding(.vertical, 9)
        }
        .buttonStyle(RowPress())
        .accessibilityElement(children: .combine)
    }
}

/// The ayahs or the hadiths the user kept, the newest first. Something let go here stays in the list until
/// the page is left.
struct KeptPage: View {
    let kind: Saved.Kind
    @EnvironmentObject private var practices: PracticeStore
    @EnvironmentObject private var reader: ReaderStore
    @EnvironmentObject private var router: Router
    @State private var shown: [Saved] = []
    @State private var hadiths: Hadiths?
    @State private var opened: Hadith?
    @State private var isHadithOpen = false

    var body: some View {
        VStack(spacing: 0) {
            ScreenHeader(title: Say.text(kind == .ayah ? "ayahs_kept_title" : "hadith_kept_title")) { router.back() }
            if saved.isEmpty, shown.isEmpty {
                Paragraph(Say.text("kept_empty")).frame(maxWidth: .infinity, alignment: .leading)
                Spacer()
            } else if let book = reader.book, let hadiths {
                LongList {
                    ForEach(shown, id: \.self) { kept in
                        HStack(alignment: .top, spacing: 0) {
                            row(kept, book, hadiths)
                            KeepButton(kind: kept.kind, id: kept.id).padding(.top, 6).padding(.trailing, 10)
                        }
                    }
                }
            } else {
                Waiting()
            }
        }
        .overlay { HadithSheet(isOpen: $isHadithOpen, hadith: opened) }
        .onAppear { shown = saved.reversed() }
        .task(id: reader.look.shown) { await reader.open() }
        .task { hadiths = await reader.books.hadiths(Say.text("content_language")) }
    }

    private var saved: [Saved] { practices.practice.saved.filter { $0.kind == kind } }

    @ViewBuilder private func row(_ kept: Saved, _ book: OpenBook, _ hadiths: Hadiths) -> some View {
        if kept.kind == .ayah {
            AyahRow(quran: book.quran, ayah: kept.id, meaning: book.meaning?[kept.id].text) { router.open(.reader(kept.id)) }
        } else if let hadith = hadiths[kept.id] {
            HadithRow(hadith: hadith) {
                opened = hadith
                isHadithOpen = true
            }
        }
    }
}

/// One hadith, whole: its words, where it stands, how sound it is, and what the scholars take from it.
struct HadithSheet: View {
    @Binding var isOpen: Bool
    let hadith: Hadith?
    var onKept: () -> Void = {}
    @EnvironmentObject private var reader: ReaderStore
    @Environment(\.windowLight) private var light
    @State private var lesson: HadithLesson?

    var body: some View {
        let colors = WindowColors(light, onGround: true)
        Sheet(isOpen: $isOpen, title: Say.text("hadith_name"), highest: 0.88) {
            if let hadith {
                VStack(alignment: .leading, spacing: Spacing.md) {
                    HadithWords(hadith.text, style: .titleMedium)
                    HStack(spacing: 0) {
                        Text(hadith.origin).type(.label).foregroundColor(colors.inkSoft).frame(maxWidth: .infinity, alignment: .leading)
                        KeepButton(kind: .hadith, id: hadith.id, onKept: onKept)
                        ShareButton(text: hadith.shareable)
                    }
                }
                .padding(.horizontal, Spacing.lg)
                TalkRow(words: "\(hadith.text)\n\n\(hadith.origin)")
                VStack(alignment: .leading, spacing: Spacing.md) {
                    if let lesson { explained(lesson) }
                    Text(hadith.credit).type(.labelSmall).foregroundColor(colors.inkSoft)
                }
                .padding(.horizontal, Spacing.lg)
            }
        }
        .task(id: hadith?.id) {
            lesson = nil
            if let hadith { lesson = await reader.books.lesson(Say.text("content_language"), id: hadith.id) }
        }
    }

    @ViewBuilder private func explained(_ lesson: HadithLesson) -> some View {
        Text(Say.text("hadith_explained")).type(.titleMedium).accessibilityAddTraits(.isHeader)
        Text(lesson.explanation).type(.bodyLarge)
        if !lesson.points.isEmpty {
            Text(Say.text("hadith_teaches")).type(.titleMedium).accessibilityAddTraits(.isHeader)
            ForEach(Array(lesson.points.enumerated()), id: \.offset) { _, point in
                HStack(alignment: .firstTextBaseline, spacing: Spacing.sm) {
                    Text(verbatim: "\u{2022}").type(.bodyLarge).accessibilityHidden(true)
                    Text(point).type(.bodyLarge)
                }
            }
        }
    }
}
