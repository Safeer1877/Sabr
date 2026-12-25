import SwiftUI

/// The open book: one long page, or pages that are turned.
struct BookView: View {
    let book: OpenBook
    let sight: BookSight
    let recited: Int
    let guide: PageGuide
    let onPage: (Int) -> Void
    @EnvironmentObject private var reader: ReaderStore

    var body: some View {
        // Another way to lay it out is another table.
        Group {
            if reader.look.turnsPages {
                TurnedPages(sight: sight) { page in table(page: page) }
            } else {
                table(page: 0)
            }
        }
        .id(hasMeaning)
    }

    private var hasMeaning: Bool { book.translation != nil }

    /// One page, or with 0 all of them.
    private func table(page: Int) -> some View {
        BookTable(book: sight.rows(page, hasMeaning: hasMeaning), page: page, sight: sight, onScroll: { [sight, lamp = guide.lamp] in sight.look(for: lamp.place) }) { row in
            switch row {
            case .head(let sura, _): SuraHead(sura: sura, opening: book.quran.opening(sura.first), size: reader.look.points)
            case .text(let ayahs, _): text(ayahs)
            case .end(let page): PageEnd(page: page, lamp: guide.lamp) { onPage(page) }
            case .credit: Credit(text: book.credit ?? "")
            }
        }
        .mask(EdgeFade(top: 14, bottom: 26))
    }

    @ViewBuilder private func text(_ ayahs: ClosedRange<Int>) -> some View {
        let words = LitAyahs(quran: book.quran, ayahs: ayahs, size: reader.look.points, recited: hasMeaning ? 0 : recited, guide: guide)
        if let translation = book.translation {
            WithMeaning(words: words, meaning: translation[ayahs.lowerBound].text, isRecited: ayahs.lowerBound == recited) {
                guide.onAyah(ayahs.lowerBound)
            }
        } else {
            words.padding(.horizontal, 22)
        }
    }
}

private struct TurnedPages<Page: View>: View {
    @ObservedObject var sight: BookSight
    @ViewBuilder let page: (Int) -> Page

    var body: some View {
        let index = Binding { sight.page - 1 } set: { if sight.page != $0 + 1 { sight.page = $0 + 1 } }
        Leaves(count: Quran.pages, isRightToLeft: true, index: index) { page($0 + 1) }
    }
}

/// An ayah with its meaning below it. A tap on the meaning opens all that is known about it.
private struct WithMeaning: View {
    let words: LitAyahs
    let meaning: String
    let isRecited: Bool
    let onOpen: () -> Void
    @Environment(\.windowColors) private var colors

    var body: some View {
        VStack(alignment: .leading, spacing: Spacing.sm) {
            words
            Written(meaning, hasNotes: true)
                .type(.bodyLarge)
                .contentShape(Rectangle())
                .onTapGesture {
                    Touch.tap()
                    onOpen()
                }
        }
        .padding(.horizontal, 18)
        .padding(.vertical, 10)
        .background(colors.light.opacity(isRecited ? 0.3 : 0), in: RoundedRectangle(cornerRadius: 21, style: .continuous))
        .animation(.easeOut(duration: 0.3), value: isRecited)
        .padding(.horizontal, 6)
    }
}

/// The end of a page of the mushaf in the one long page: its number between two lines, and its light.
private struct PageEnd: View {
    let page: Int
    @ObservedObject var lamp: Lamp
    let onOpen: () -> Void
    /// The light may also be given or taken by hand.
    @EnvironmentObject private var practices: PracticeStore

    var body: some View {
        HStack(spacing: Spacing.md) {
            LineOfLight()
            PageLight(share: lamp.share(page), label: Say.text("quran_page", [page]), onOpen: onOpen).fixedSize()
            LineOfLight()
        }
        .padding(.horizontal, Spacing.lg)
        .padding(.vertical, Spacing.sm)
    }
}

private struct LineOfLight: View {
    @Environment(\.windowColors) private var colors

    var body: some View {
        LinearGradient(colors: [colors.light.opacity(0), colors.light, colors.light.opacity(0)], startPoint: .leading, endPoint: .trailing)
            .frame(height: 2)
            .accessibilityHidden(true)
    }
}

private struct Credit: View {
    let text: String
    @Environment(\.windowColors) private var colors

    var body: some View {
        Text(text)
            .type(.labelSmall)
            .foregroundColor(colors.inkSoft)
            .multilineTextAlignment(.center)
            .frame(maxWidth: .infinity)
            .padding(.horizontal, Spacing.lg)
            .padding(.vertical, Spacing.md)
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
            LineOfLight()
            Text(sura.arabic).font(Font(Typeface.quran(size + 4))).accessibilityAddTraits(.isHeader)
            if needsTransliteration {
                Text(sura.latin).type(.titleMedium)
                Text(sura.english).type(.bodyMedium).foregroundColor(colors.inkSoft)
            }
            LineOfLight().padding(.top, Spacing.md)
            if let opening {
                ArabicText(text: Script(size: size, ink: colors.ink, alignment: .center).write(opening)).padding(.top, Spacing.sm)
            }
        }
        .padding(.horizontal, Spacing.lg)
        .padding(.vertical, Spacing.sm)
    }
}
