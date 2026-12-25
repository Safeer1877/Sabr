import SwiftUI
import XCTest
@testable import Sabr

/// What Allah and His Messenger said is never left out for want of room.
@MainActor
final class NothingIsLeftOutTests: XCTestCase {
    func testAVerseAndItsMeaningKeepTheirHeight() throws {
        let quran = try XCTUnwrap(Books.quran)
        try keepsItsHeight(AyahRow(quran: quran, ayah: 262, meaning: String(repeating: "Neither drowsiness overtakes Him nor sleep. ", count: 6)) {})
    }

    func testAHadithKeepsItsHeight() throws {
        try keepsItsHeight(HadithWords(String(repeating: "How astonishing the believer's affair is! ", count: 6), style: .bodyLarge))
    }

    /// It stands in thousands of hadiths, and another typeface would let it run into the lines around it.
    func testTheNumberOfAHadithIsWrittenAsItsPublisherWritesIt() throws {
        XCTAssertTrue(try XCTUnwrap(Books.english[3298]).credit.hasSuffix(" 3298"))
    }

    func testTheTypefaceHasTheSignOfTheBlessing() {
        var sign: UniChar = 0xFDFA, glyph: CGGlyph = 0
        XCTAssertTrue(CTFontGetGlyphsForCharacters(Typeface.font(16, weight: 500), &sign, &glyph, 1))
    }

    /// However long a hadith is, its picture holds every word of it, on as many pictures as that takes.
    func testAPictureHoldsTheWholeHadith() throws {
        let subjects = Subjects(bundledText("subjects.tsv"), topics: Books.topics)
        func words(_ parts: [NSAttributedString?]) -> String { parts.compactMap { $0?.string }.joined().filter { !$0.isWhitespace } }
        for language in ["en", "ar", "ur"] {
            let feed = HadithFeed(Hadiths(bundledText("\(language).tsv"), topics: Books.topics), Books.topics, subjects)
            // Those that the feed can show, with the longest sentences first.
            let cards = Set(subjects.all.flatMap { feed.cards(for: [$0], HadithTaste(), before: [], count: 5_000) }.map(\.id))
            func sentence(_ hadith: Hadith) -> Int { Spoken.inParts(hadith.text, most: 1).map(\.count).max() ?? 0 }
            let hardest = cards.compactMap { feed.hadiths[$0] }.sorted { sentence($0) > sentence($1) }.prefix(12)
            for hadith in hardest {
                for shape in PictureShape.allCases {
                    let pages = Picture(
                        hadith: hadith, arabic: hadith.text, subject: "patience", scene: LivingScene(.night, seed: 1), shape: shape
                    ).pages
                    let whole = hadith.text.filter { !$0.isWhitespace }
                    XCTAssertEqual(words(pages.map(\.text)), whole)
                    XCTAssertEqual(words(pages.map(\.arabic)), whole)
                    for page in pages { XCTAssertLessThanOrEqual(page.height, shape.room, "\(language) \(hadith.id)") }
                }
            }
        }
    }

    func testEveryNeedHasItsSignAndEverySignIsDrawn() {
        for need in FeedStore.allNeeds + ["sound", "tune"] { XCTAssertFalse(Signs.of(need)?.isEmpty ?? true, need) }
        XCTAssertEqual(FeedStore.allNeeds.count, 31)
    }

    private func keepsItsHeight(_ view: some View) throws {
        let host = UIHostingController(rootView: view)
        let free = host.sizeThatFits(in: CGSize(width: 320, height: 10_000)).height
        XCTAssertGreaterThan(free, 100)
        XCTAssertEqual(host.sizeThatFits(in: CGSize(width: 320, height: 40)).height, free, accuracy: 1)
    }
}
