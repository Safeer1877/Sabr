import SwiftUI

/// One place to ask: for a sura or an ayah, or for what the Prophet, peace be upon him, said about something.
struct FindPage: View {
    private static let typing: UInt64 = 260_000_000

    /// What was found for a question.
    private struct Found {
        var question = ""
        var suras: [Sura] = []
        var ayahs: [Int] = []
        var hadiths: [Hadith] = []
        var isEmpty: Bool { suras.isEmpty && ayahs.isEmpty && hadiths.isEmpty }
    }

    private struct Ask: Equatable {
        let question: String
        let kind: Saved.Kind
        let meaning: String?
    }

    @EnvironmentObject private var reader: ReaderStore
    @EnvironmentObject private var router: Router
    @State private var kind: Saved.Kind
    @State private var question = ""
    @State private var found: Found?
    @State private var topics: [Topic] = []
    @State private var opened: Hadith?
    @State private var isHadithOpen = false

    init(kind: Saved.Kind) { _kind = State(initialValue: kind) }

    var body: some View {
        VStack(spacing: 0) {
            ScreenHeader(title: Say.text("find_title")) { router.back() }
            SearchField(hint: Say.text(kind == .hadith ? "find_hint_hadith" : "find_hint_quran"), text: $question)
            ChoicePills(
                options: [Saved.Kind.ayah, .hadith], selected: kind, label: { Say.text($0 == .hadith ? "hadith_name" : "tab_quran") }
            ) { kind = $0 }
            if let found, let book = reader.book { results(found, book) } else { Waiting() }
        }
        .overlay { HadithSheet(isOpen: $isHadithOpen, hadith: opened) }
        .task(id: reader.look.shown) { await reader.open() }
        .task(id: Ask(question: question, kind: kind, meaning: reader.book?.meaningKey)) { await find() }
    }

    private func find() async {
        guard let book = reader.book else { return }
        let question = question, isBlank = question.trimmingCharacters(in: .whitespaces).isEmpty, books = reader.books
        if topics.isEmpty { topics = await books.topics.all }
        if !isBlank {
            // Nobody waits for the answer to half a word.
            do { try await Task.sleep(nanoseconds: Self.typing) } catch { return }
        }
        var next = Found(question: question)
        if kind == .hadith {
            if !isBlank { next.hadiths = await books.find(hadith: question, Say.text("content_language")) }
        } else if isBlank {
            next.suras = book.quran.suras
        } else {
            next.suras = book.quran.suras(named: question)
            next.ayahs = await books.find(ayah: question, translation: book.meaningKey)
        }
        if !Task.isCancelled { found = next }
    }

    private func results(_ found: Found, _ book: OpenBook) -> some View {
        LongList {
            if question.trimmingCharacters(in: .whitespaces).isEmpty {
                SectionTitle(Say.text("find_topics"))
                topicPills
                if kind == .ayah { SectionTitle(Say.text("find_suras")) }
            }
            if kind == .hadith { Paragraph(Say.text("hadith_note")) }
            if found.isEmpty, !found.question.isEmpty { Paragraph(Say.text("find_nothing")) }
            ForEach(found.suras, id: \.number) { sura in SuraRow(sura: sura) { router.open(.reader(sura.first)) } }
            ForEach(found.ayahs, id: \.self) { ayah in
                AyahRow(quran: book.quran, ayah: ayah, meaning: book.meaning?[ayah].text) { router.open(.reader(ayah)) }
            }
            ForEach(found.hadiths) { hadith in
                HadithRow(hadith: hadith) {
                    opened = hadith
                    isHadithOpen = true
                }
            }
        }
    }

    /// What people need help with, ready to be tapped. For hadiths all of them are in view, as there is no other list.
    @ViewBuilder private var topicPills: some View {
        let pills = ForEach(topics, id: \.key) { topic in
            Pill(text: Say.text(topic.textKey), isSelected: false) { question = Say.text(topic.textKey) }
        }
        if kind == .hadith {
            Lines(alignment: .leading) { pills }.padding(.horizontal, Spacing.lg).padding(.vertical, Spacing.sm)
        } else {
            ScrollView(.horizontal, showsIndicators: false) {
                HStack(spacing: Spacing.sm) { pills }.padding(.horizontal, Spacing.lg).padding(.vertical, Spacing.sm)
            }
        }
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

/// What the user kept, the newest first. Something let go here stays in the list until the page is left.
struct KeptPage: View {
    @EnvironmentObject private var practices: PracticeStore
    @EnvironmentObject private var reader: ReaderStore
    @EnvironmentObject private var router: Router
    @State private var shown: [Saved] = []
    @State private var hadiths: Hadiths?
    @State private var opened: Hadith?
    @State private var isHadithOpen = false

    var body: some View {
        VStack(spacing: 0) {
            ScreenHeader(title: Say.text("kept_title")) { router.back() }
            if practices.practice.saved.isEmpty, shown.isEmpty {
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
        .onAppear { shown = practices.practice.saved.reversed() }
        .task(id: reader.look.shown) { await reader.open() }
        .task { hadiths = await reader.books.hadiths(Say.text("content_language")) }
    }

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
private struct HadithSheet: View {
    @Binding var isOpen: Bool
    let hadith: Hadith?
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
                        KeepButton(kind: .hadith, id: hadith.id)
                        ShareButton(text: hadith.shareable)
                    }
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
