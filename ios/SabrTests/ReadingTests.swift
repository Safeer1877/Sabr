import XCTest
@testable import Sabr

final class QuranWayTests: XCTestCase {
    private func read(_ practice: Practice, _ pages: Int, on day: Int) -> Practice {
        var practice = practice
        practice.change(day) { $0.pages += pages }
        return practice
    }

    private func practice(_ pages: some Sequence<Int>, goal: Int = 0, lastAyah: Int = 0) -> Practice {
        var practice = Practice()
        pages.forEach { practice.readPage($0, of: Quran.pages) }
        practice.pageGoal = goal
        practice.lastAyah = lastAyah
        return practice
    }

    func testThePartsFillWithThePagesThatWereRead() throws {
        let quran = try XCTUnwrap(Books.quran)
        let way = QuranWay(quran, practice(Array(quran.pages(ofJuz: 1)) + [quran.pages(ofJuz: 2).lowerBound]), today: 9)
        XCTAssertEqual(way.parts.count, 30)
        XCTAssertEqual(way.parts.reduce(0) { $0 + $1.pages.count }, Quran.pages)
        XCTAssertTrue(way.parts[0].isDone)
        XCTAssertEqual(way.parts[1].read, 1)
        XCTAssertEqual(way.partsDone, 1)
        XCTAssertEqual(way.current.juz, 2)
        let inPart30 = quran.number(sura: 78, ayah: 1)
        XCTAssertEqual(QuranWay(quran, practice([], lastAyah: inPart30), today: 9).current.juz, 30)
        XCTAssertEqual(QuranWay(quran, practice(quran.pages(ofJuz: 30), lastAyah: inPart30), today: 9).current.juz, 1)
    }

    func testTheEndIsReckonedFromWhatWasReallyReadAndFromTheGoalBeforeThat() throws {
        let quran = try XCTUnwrap(Books.quran)
        XCTAssertNil(QuranWay(quran, Practice(), today: 9).daysLeft)
        XCTAssertEqual(QuranWay(quran, practice([], goal: 2), today: 9).daysLeft, 302)
        let reader = read(read(read(practice([], goal: 20), 4, on: 9), 4, on: 8), 6, on: 7)
        XCTAssertEqual(QuranWay(quran, reader, today: 9).daysLeft, 302)
        XCTAssertEqual(QuranWay(quran, reader, today: 9).week, [0, 0, 0, 0, 6, 4, 4])
    }

    func testTheGreatestNewsIsToldAndOnlyOnce() throws {
        let quran = try XCTUnwrap(Books.quran), first = quran.pages(ofJuz: 1)
        let before = read(practice([], goal: 2), 1, on: 9), after = read(before, 1, on: 9)
        XCTAssertEqual(ReadingNews.between(quran, before, after, today: 9), .goalReached)
        XCTAssertNil(ReadingNews.between(quran, after, read(after, 1, on: 9), today: 9))
        XCTAssertNil(ReadingNews.between(quran, Practice(), read(Practice(), 1, on: 9), today: 9))
        let nearly = practice(first.dropLast(), goal: 1)
        var done = read(nearly, 1, on: 9)
        done.readPage(first.upperBound, of: Quran.pages)
        XCTAssertEqual(ReadingNews.between(quran, nearly, done, today: 9), .partDone(1))
        let last = practice(1..<Quran.pages)
        var whole = last
        whole.readPage(Quran.pages, of: Quran.pages)
        XCTAssertEqual(ReadingNews.between(quran, last, whole, today: 9), .roundDone(1))
    }
}

final class ReadingTrailTests: XCTestCase {
    private func quran() throws -> Quran { try XCTUnwrap(Books.quran) }

    private func read(_ trail: inout ReadingTrail, _ quran: Quran, from: WordPlace, to: WordPlace, step: Int = 1) {
        var at = from
        while at < to {
            let words = quran.wordCount(at.ayah)
            let next = at.read < words ? WordPlace(ayah: at.ayah, read: min(at.read + step, words)) : WordPlace(ayah: at.ayah + 1, read: 1)
            trail.move(from: at, to: next)
            at = next
        }
    }

    func testEveryWordOfTheQuranEndsWhereItsLettersEndAndNoSignStandsAlone() throws {
        let quran = try quran()
        for ayah in 1...Quran.ayahs {
            let words = Array(quran.words(ayah).utf16), ends = wordEnds(quran.words(ayah))
            XCTAssertEqual(ends.last, words.count, "ayah \(ayah)")
            let parts = zip([0] + ends, ends).map { words[$0..<$1] }
            XCTAssertTrue(parts.allSatisfy { $0.contains { Unicode.Scalar($0)?.properties.generalCategory.isLetter == true } }, "ayah \(ayah)")
        }
        XCTAssertEqual(wordEnds("ابت ثجح ۖ"), [3, 9])
        XCTAssertEqual(wordEnds("۞ ابت ثجح"), [5, 9])
        XCTAssertEqual(wordEnds("ابت\u{A0}ثجح"), [3, 7])
    }

    func testAPageCountsOnceItsWordsWereGoneOverToTheEnd() throws {
        let quran = try quran(), ayahs = quran.ayahs(ofPage: 3)
        func end(_ ayah: Int) -> WordPlace { WordPlace(ayah: ayah, read: quran.wordCount(ayah)) }
        let start = WordPlace(ayah: ayahs.lowerBound), last = end(ayahs.upperBound)
        var trail = ReadingTrail(quran)
        read(&trail, quran, from: start, to: end(ayahs.upperBound - 1))
        XCTAssertTrue((0.5...0.97).contains(trail.share(3)))
        read(&trail, quran, from: end(ayahs.upperBound - 1), to: last)
        XCTAssertEqual(trail.share(3), 1)
        XCTAssertEqual(trail.share(4), 0)
        trail.move(from: last, to: start)
        XCTAssertEqual(trail.share(3), 1, "going back takes nothing away")
        trail.clear(3)
        XCTAssertEqual(trail.share(3), 0)
        trail.move(from: start, to: last)
        XCTAssertEqual(trail.share(3), 0, "a jump to the last word is not reading")
        read(&trail, quran, from: start, to: last, step: 3)
        XCTAssertEqual(trail.share(3), 1, "a finger that skips a word is")
    }

    func testWhoComesBackHasReadWhatStandsBeforeAndWhatWasHeardCounts() throws {
        let quran = try quran(), ayahs = quran.ayahs(ofPage: 3)
        var trail = ReadingTrail(quran)
        let middle = WordPlace(ayah: ayahs.lowerBound + ayahs.count / 2)
        trail.resume(at: middle)
        XCTAssertGreaterThan(trail.share(3), 0.2)
        read(&trail, quran, from: middle, to: WordPlace(ayah: ayahs.upperBound, read: quran.wordCount(ayahs.upperBound)))
        XCTAssertEqual(trail.share(3), 1)
        quran.ayahs(ofPage: 604).forEach { trail.hear($0) }
        XCTAssertEqual(trail.share(604), 1)
    }

    func testTheLightGoesAboutAsFastAsItSays() throws {
        let quran = try quran()
        let letters = (1...500).map { ayah -> [Int] in
            let words = Array(quran.words(ayah).utf16), ends = wordEnds(quran.words(ayah))
            return zip([0] + ends, ends).map { words[$0..<$1].filter { Unicode.Scalar($0)?.properties.generalCategory.isLetter == true }.count }
        }
        for pace in ReadingPace.allCases {
            let seconds = letters.flatMap { ayah in ayah.enumerated().map { pace.seconds(letters: $1, isLast: $0 == ayah.count - 1) } }
            let real = Double(seconds.count) * 60 / seconds.reduce(0, +)
            XCTAssertTrue((0.8...1.1).contains(real / Double(pace.rawValue)), "\(pace): \(real)")
        }
        XCTAssertEqual(ReadingPace.fastest.moved(by: 1), .fastest)
        XCTAssertEqual(ReadingPace.middle.moved(by: -1), .slow)
    }
}

final class ReadingLightTests: XCTestCase {
    private func quran() throws -> Quran { try XCTUnwrap(Books.quran) }

    func testTheLightTellsWordsAyahsAndPagesApartAndAPageIsReadOnce() throws {
        var light = ReadingLight(try quran(), start: WordPlace(ayah: 1), isResumed: false)
        XCTAssertEqual(light.move(to: WordPlace(ayah: 1)), .none)
        var steps: [Step] = []
        while let next = light.next, next.ayah <= 7 { steps.append(light.move(to: next)) }
        XCTAssertEqual(steps.first, .word)
        XCTAssertEqual(steps.filter { $0 == .page }.count, 1)
        XCTAssertEqual(steps.last, .page)
        XCTAssertGreaterThanOrEqual(steps.filter { $0 == .ayah }.count, 6)
        XCTAssertEqual(light.newlyRead, [1])
        XCTAssertEqual(light.share(1), 1)
        light.forget(1)
        XCTAssertEqual(light.share(1), 0)
    }

    func testAJumpIsNotReadingAndWhoeverComesBackKeepsWhatTheyRead() throws {
        let quran = try quran(), last = quran.ayahs(ofPage: 2).upperBound
        var light = ReadingLight(quran, start: WordPlace(ayah: quran.ayahs(ofPage: 2).lowerBound), isResumed: false)
        _ = light.move(to: WordPlace(ayah: last, read: quran.wordCount(last)))
        XCTAssertTrue(light.newlyRead.isEmpty)
        XCTAssertLessThan(light.share(2), 0.1)
        let resumed = ReadingLight(quran, start: WordPlace(ayah: last, read: 1), isResumed: true)
        XCTAssertGreaterThan(resumed.share(2), 0.5)
        XCTAssertEqual(resumed.begin.ayah, quran.ayahs(ofPage: 2).lowerBound)
    }

    func testWithoutTheLightAPageNeedsItsTimeAndItsEnd() throws {
        var light = ReadingLight(try quran(), start: WordPlace(ayah: 1), isResumed: false)
        light.watch(1, seconds: 60, isEndInView: false)
        XCTAssertTrue(light.newlyRead.isEmpty)
        light.watch(1, seconds: 0.5, isEndInView: true)
        XCTAssertEqual(light.newlyRead, [1])
    }

    func testEveryWordIsFoundWhereItStands() throws {
        let quran = try quran(), ayahs = quran.ayahs(ofPage: 3), lit = LitText(quran, ayahs)
        for ayah in ayahs {
            let words = Array(quran.words(ayah).utf16)
            let start = lit.end(WordPlace(ayah: ayah))
            for read in 1...quran.wordCount(ayah) {
                let place = WordPlace(ayah: ayah, read: read), word = try XCTUnwrap(lit.word(place))
                XCTAssertNotEqual(words[word.lowerBound - start], 0x20)
                for offset in word { XCTAssertEqual(lit.at(offset).place, place) }
                XCTAssertFalse(lit.at(word.lowerBound).isSign)
                XCTAssertEqual(word.upperBound, lit.end(place))
            }
            let whole = try XCTUnwrap(lit.whole(ayah))
            XCTAssertEqual(whole.count, words.count + 2)
            XCTAssertTrue(lit.at(whole.upperBound - 1).isSign)
        }
        XCTAssertEqual(lit.end(WordPlace(ayah: ayahs.upperBound + 1)), lit.length)
        XCTAssertNil(lit.word(WordPlace(ayah: ayahs.upperBound + 1, read: 1)))
    }
}
