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
        func said(_ parts: [NSAttributedString?]) -> String { parts.compactMap { $0?.string }.joined().filter { !$0.isWhitespace } }
        for language in ["en", "ar", "ur"] {
            let feed = HadithFeed(Hadiths(bundledText("\(language).tsv"), topics: Books.topics), Books.topics, subjects)
            // Those that the feed can show, with the longest sentences first.
            let cards = Set(subjects.all.flatMap { feed.cards(for: [$0], HadithTaste(), before: [], count: 5_000) }.map(\.id))
            func sentence(_ hadith: Hadith) -> Int { Spoken.inParts(hadith.text, most: 1).map(\.count).max() ?? 0 }
            let hardest = cards.compactMap { feed.hadiths[$0] }.sorted { sentence($0) > sentence($1) }.prefix(12)
            for hadith in hardest {
                for shape in PictureShape.allCases {
                    let words = PictureWords(arabic: hadith.text, meaning: hadith.text, source: hadith.origin)
                    let pages = Picture(words: words, look: PictureLook(kind: .night, seed: 1), shape: shape).pages
                    let whole = hadith.text.filter { !$0.isWhitespace }
                    XCTAssertEqual(said(pages.map(\.text)), whole)
                    XCTAssertEqual(said(pages.map(\.arabic)), whole)
                    for page in pages { XCTAssertLessThanOrEqual(page.height, shape.room, "\(language) \(hadith.id)") }
                }
            }
        }
    }

    /// The same for the longest ayahs, with their meaning below them and alone.
    func testAPictureHoldsTheWholeAyah() throws {
        let quran = try XCTUnwrap(Books.quran)
        func said(_ parts: [NSAttributedString?]) -> String { parts.compactMap { $0?.string }.joined().filter { !$0.isWhitespace } }
        let longest = (1...Quran.ayahs).sorted { quran.words($0).count > quran.words($1).count }.prefix(6)
        for ayah in longest + [1, 262, 6_236] {
            for (meaning, shape) in [(nil, PictureShape.story), (nil, .post), ("Its meaning.", .story), ("Its meaning.", .post)] as [(String?, PictureShape)] {
                let words = PictureWords(arabic: quran.words(ayah), meaning: meaning, source: quran.place(ayah), isQuran: true)
                let pages = Picture(words: words, look: PictureLook(kind: .sea, seed: 2), shape: shape).pages
                XCTAssertEqual(said(pages.map(\.arabic)), quran.words(ayah).keepingMarks.filter { !$0.isWhitespace }, "\(ayah)")
                XCTAssertEqual(said(pages.map(\.text)), meaning.map { $0.filter { !$0.isWhitespace } } ?? "")
                for page in pages { XCTAssertLessThanOrEqual(page.height, shape.room, "\(ayah)") }
            }
        }
    }

    /// Changing the drawing or the shape again and again, as quickly as a finger can, always ends in a picture.
    @MainActor
    func testTheLookCanBeChangedAgainAndAgain() {
        var look = PictureLook.any
        for turn in 0..<24 {
            let next = look.other
            XCTAssertNotEqual(next.kind, look.kind)
            look = next
            let what = Shareable.ayah("بِسْمِ ٱللَّهِ", meaning: "In the name of Allah [1]", place: "1:1", credit: "Someone")
            let painted = what.paint(look, turn % 2 == 0 ? .story : .post, isFull: turn % 3 > 0, original: nil)
            XCTAssertEqual(painted.count, 1)
            XCTAssertFalse(what.text.contains("[1]"))
        }
    }

    /// Every language has its own words, and Sabr can go from one to the other and back while it is open.
    func testSabrSpeaksAnotherLanguageAtOnce() throws {
        let before = Languages.spoken
        defer { Languages.speak(before) }
        var greetings: Set<String> = []
        for language in Language.allCases {
            Languages.speak(language)
            XCTAssertEqual(Say.text("content_language"), language.rawValue)
            XCTAssertTrue(Languages.locale.identifier.hasPrefix(language.rawValue))
            XCTAssertFalse(Clock.text(Date()).isEmpty)
            greetings.insert(Say.text("settings_title"))
        }
        XCTAssertEqual(greetings.count, 3)
    }

    func testTheChoiceOfALanguageIsKeptAndCanBeGivenBackToThePhone() throws {
        let name = "language-\(UUID().uuidString)", defaults = try XCTUnwrap(UserDefaults(suiteName: name)), before = Languages.spoken
        defer {
            defaults.removePersistentDomain(forName: name)
            Languages.speak(before)
        }
        XCTAssertNil(Languages.chosen(defaults, app: name))
        Languages.choose(.urdu, defaults)
        XCTAssertEqual(Languages.chosen(defaults, app: name), .urdu)
        XCTAssertEqual(Languages.spoken, .urdu)
        Languages.choose(nil, defaults)
        XCTAssertNil(Languages.chosen(defaults, app: name))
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
