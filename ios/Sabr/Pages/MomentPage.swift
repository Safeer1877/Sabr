import SwiftUI

/// The few cards of today, to swipe through. After the last one it says that this is enough, and means it.
struct MomentPage: View {
    private struct Today {
        let cards: [Card]
        let hadiths: Hadiths
    }

    @EnvironmentObject private var journeys: JourneyStore
    @EnvironmentObject private var practices: PracticeStore
    @EnvironmentObject private var reader: ReaderStore
    @EnvironmentObject private var router: Router
    @EnvironmentObject private var stage: WindowStage
    @Environment(\.layoutDirection) private var direction
    @State private var today: Today?
    @State private var index = 0
    @State private var place: CGFloat = 0

    var body: some View {
        VStack(spacing: 0) {
            ScreenHeader(title: Say.text("moment_title")) { router.back() }
            if let today, let book = reader.book {
                Leaves(
                    count: today.cards.count + 1, isRightToLeft: direction == .rightToLeft, index: $index, recede: true
                ) { place = $0 } leaf: { index in
                    CardSpace { card(today.cards.indices.contains(index) ? today.cards[index] : nil, today, book) }
                }
                Steps(place: place, count: today.cards.count).frame(width: 190, height: 16)
                QuietButton(text: Say.text("moment_next")) { index = min(today.cards.count, index + 1) }
                    .opacity(index < today.cards.count ? 1 : 0)
                    .disabled(index >= today.cards.count)
                    .padding(.bottom, Spacing.xs)
            } else {
                Waiting()
            }
        }
        .task(id: reader.look.shown) { await reader.open() }
        .task { await prepare() }
        .onChange(of: index) { index in
            stage.nudges += 1
            if let today, index == today.cards.count { practices.changeToday { $0.hadMoment = true } }
        }
    }

    /// The cards stay as they were when the page was opened, whatever is written or whichever day begins.
    private func prepare() async {
        guard today == nil else { return }
        let language = Say.text("content_language")
        let cards = await reader.books.cards(Day.today, hardest: journeys.journey.usualTrigger(), language)
        today = Today(cards: DailyCards.after(reader.wordsOfHome?.card, cards), hadiths: await reader.books.hadiths(language))
    }

    @ViewBuilder private func card(_ card: Card?, _ today: Today, _ book: OpenBook) -> some View {
        switch card {
        case .ayah(let ayah): AyahCard(ayah: ayah, book: book)
        case .hadith(let id): if let hadith = today.hadiths[id] { HadithCard(hadith: hadith) }
        case nil: enough
        }
    }

    @ViewBuilder private var enough: some View {
        Text(Say.text("moment_enough")).type(.headlineSmall).accessibilityAddTraits(.isHeader)
        Text(Say.text("moment_enough_detail")).type(.bodyLarge)
        PrimaryButton(text: Say.text("moment_done")) { router.back() }
    }
}

/// The words stand in the middle, larger when there are few.
private struct CardSpace<Content: View>: View {
    @ViewBuilder let content: () -> Content

    var body: some View {
        GeometryReader { area in
            ScrollView(showsIndicators: false) {
                VStack(spacing: Spacing.md, content: content)
                    .multilineTextAlignment(.center)
                    .padding(.horizontal, Spacing.xl)
                    .padding(.vertical, Spacing.lg)
                    .frame(maxWidth: Spacing.widest)
                    .frame(maxWidth: .infinity, minHeight: area.size.height)
            }
            .stillIfItFits()
            .mask(EdgeFade(top: 14, bottom: 22))
        }
    }
}

private struct AyahCard: View {
    private static let short = 160

    let ayah: Int
    let book: OpenBook
    @EnvironmentObject private var router: Router
    @Environment(\.windowColors) private var colors

    var body: some View {
        let quran = book.quran, words = quran.words(ayah), place = quran.place(ayah)
        // The numbers of notes that cannot be opened here would only disturb.
        let meaning = book.meaning?[ayah].text.withoutNotes
        let source = [place, meaning == nil ? nil : book.credit].compactMap { $0 }.joined(separator: "\n")
        AyahText(words: words, size: words.unicodeScalars.count < Self.short ? 34 : 26, alignment: .center)
        if let meaning { Written(meaning, alignment: .center).type(.titleMedium) }
        Text(source).type(.labelSmall).foregroundColor(colors.inkSoft)
        HStack(spacing: 0) {
            KeepButton(kind: .ayah, id: ayah)
            ShareButton { .ayah(words, meaning: meaning, place: place, credit: book.credit) }
            QuietButton(text: Say.text("moment_open")) { router.open(.reader(ayah)) }
        }
    }
}

private struct HadithCard: View {
    let hadith: Hadith
    @Environment(\.windowColors) private var colors

    var body: some View {
        HadithWords(hadith.text, style: .titleLarge, alignment: .center)
        Text(hadith.origin).type(.labelSmall).foregroundColor(colors.inkSoft)
        HStack(spacing: 0) {
            KeepButton(kind: .hadith, id: hadith.id)
            ShareButton { .hadith(hadith) }
        }
    }
}

/// One small light for each card. They light up as the user goes along.
struct Steps: View {
    /// Where the finger is between the cards.
    let place: CGFloat
    let count: Int
    @Environment(\.windowColors) private var colors

    var body: some View {
        Canvas { context, size in
            for index in 0..<count {
                let lit = min(1, max(0, place - CGFloat(index) + 1))
                let centre = CGPoint(x: size.width * (CGFloat(index) + 0.5) / CGFloat(count), y: size.height / 2)
                context.fill(Path(centre: centre, radius: 7 * lit), with: .color(colors.light.opacity(0.8 * lit)))
                context.fill(Path(centre: centre, radius: 2.5), with: .color(colors.ink.opacity(0.28 + 0.72 * lit)))
            }
        }
        .flipsForRightToLeftLayoutDirection(true)
        .accessibilityElement()
        .accessibilityLabel(Say.text("moment_step", [min(count, Int(place.rounded()) + 1), count]))
    }
}
