import XCTest
@testable import Sabr

/// The books as they are in the app. Reading them takes a moment, so it is done once.
enum Books {
    static let quran = try? Quran(text: Shared.text("quran/uthmani.txt"), divisions: Shared.text("quran/divisions.tsv"))
    static let topics = Topics((try? Shared.text("hadith/topics.tsv")) ?? "")
    static let english = Hadiths((try? Shared.text("hadith/en.tsv")) ?? "", topics: topics)
    static let meanings = (try? Shared.text("quran/english_saheeh.csv")).flatMap(Translation.init(csv:))
}

final class QuranTests: XCTestCase {
    private func quran() throws -> Quran { try XCTUnwrap(Books.quran) }

    func testThePagesAndTheThirtyPartsHoldEveryAyahExactlyOnce() throws {
        let quran = try quran()
        XCTAssertEqual(quran.suras.count, 114)
        XCTAssertEqual(quran.suras.last?.last, Quran.ayahs)
        XCTAssertEqual((1...Quran.pages).flatMap { Array(quran.ayahs(ofPage: $0)) }, Array(1...Quran.ayahs))
        XCTAssertEqual((1...Quran.parts).flatMap { Array(quran.pages(ofJuz: $0)) }, Array(1...Quran.pages))
        for page in 1...Quran.pages { XCTAssertTrue(quran.ayahs(ofPage: page).allSatisfy { quran.page(of: $0) == page }) }
    }

    func testWellKnownPlacesAreWhereTheyShouldBe() throws {
        let quran = try quran()
        XCTAssertEqual(quran.ayah("2:255"), 262)
        XCTAssertEqual(quran.reference(262), "2:255")
        XCTAssertEqual(quran.page(of: 262), 42)
        XCTAssertEqual(quran.juz(of: 262), 3)
        XCTAssertEqual(quran.page(of: quran.number(sura: 18, ayah: 1)), 293)
        XCTAssertEqual(quran.page(of: Quran.ayahs), 604)
        XCTAssertEqual(quran.juz(of: quran.number(sura: 78, ayah: 1)), 30)
        XCTAssertTrue(quran.isProstration(quran.number(sura: 96, ayah: 19)))
        for wrong in ["2:287", "115:1", "0:1", "2", "2:x", ""] { XCTAssertNil(quran.ayah(wrong), wrong) }
    }

    func testAnAyahAndItsOpeningTogetherAreThePublishedTextSignForSign() throws {
        let quran = try quran()
        let published = try Shared.text("quran/uthmani.txt").cut("\n").filter { ("0"..."9").contains($0.prefix(1)) }
        XCTAssertEqual(published.count, Quran.ayahs)
        for (index, line) in published.enumerated() {
            let shown = [quran.opening(index + 1), quran.words(index + 1)].compactMap { $0 }.joined(separator: " ")
            let whole = quran.reference(index + 1).replacingOccurrences(of: ":", with: "|") + "|" + shown
            XCTAssertEqual(Array(whole.utf8), Array(line.utf8))
        }
    }

    func testAListEndsAnAyahOnlyWhereTheReaderMayPause() throws {
        let quran = try quran(), pauses: Set<Unicode.Scalar> = ["\u{06D8}", "\u{06D6}", "\u{06DA}", "\u{06D7}"]
        for ayah in 1...6236 {
            let whole = Array(quran.words(ayah).unicodeScalars), shown = Array(quran.beginning(ayah).unicodeScalars)
            if shown == whole { continue }
            let kept = shown.dropLast(2)
            XCTAssertTrue(whole.starts(with: kept + [" "]), "\(ayah) was changed")
            XCTAssertTrue(kept.last.map(pauses.contains) == true, "\(ayah) is broken off")
        }
    }

    func testAListNeverBreaksOffASentence() {
        XCTAssertEqual("He said: \"Be patient.\" There is no god but Allah.".beginning(30), "He said: \"Be patient.\" …")
        XCTAssertEqual(
            "The Self-Sustaining.[99] Neither drowsiness overtakes Him nor sleep.".beginning(40), "The Self-Sustaining.[99] …"
        )
        let thorn = "No distress befalls a Muslim, even if it were a thorn, but Allah forgives some of his sins."
        XCTAssertEqual(thorn.beginning(40), thorn)
        let text = "There is no god but Allah the Most Great the Forbearing. He is the Lord."
        XCTAssertEqual(text.beginning(18), "There is no god but Allah the Most Great the Forbearing. …")
        XCTAssertEqual("There is no god but Allah".beginning(15), "There is no god but Allah")
    }

    func testEverySuraButTwoBeginsWithTheNameOfAllahOnItsOwnLine() throws {
        let quran = try quran()
        let openings = quran.suras.filter { quran.opening($0.first) != nil }.map(\.number)
        XCTAssertEqual(openings, (1...114).filter { $0 != 1 && $0 != 9 })
        XCTAssertNil(Quran(text: "1|1|x", divisions: ""))
    }

    func testTheTranslationsInTheAppAreWhole() throws {
        for key in ["english_saheeh", "urdu_junagarhi", "arabic_moyassar"] {
            XCTAssertEqual(Translation(csv: try Shared.text("quran/\(key).csv"))?.texts.count, Quran.ayahs, key)
        }
        let whole = try Shared.text("quran/english_saheeh.csv")
        XCTAssertNil(Translation(csv: String(whole.prefix(400_000))))
        XCTAssertNil(Translation(csv: whole.cut("\n").filter { !$0.hasPrefix("300,") }.joined(separator: "\n")))
        XCTAssertNil(Translation(csv: "<html>Service unavailable</html>"))
    }

    func testTheNotesOfTheTranslatorStayWithTheirAyah() {
        let rows = Csv.rows("1,1,1,\"He said, \"\"Be\"\"\",\"[1] one\ntwo\"\r\n2,1,2,plain,\n")
        XCTAssertEqual(rows, [["1", "1", "1", "He said, \"Be\"", "[1] one\ntwo"], ["2", "1", "2", "plain", ""]])
    }

    func testTheListOfTranslationsHasTheThreeInTheAppAndManyMore() throws {
        let list = TranslationInfo.list(try Shared.text("quran/translations.tsv"))
        XCTAssertGreaterThan(list.count, 70)
        XCTAssertEqual(list.first { $0.key == "urdu_junagarhi" }?.isRightToLeft, true)
        XCTAssertEqual(list.first { $0.key == "english_saheeh" }?.isRightToLeft, false)
        XCTAssertNotNil(list.first { $0.key == "arabic_moyassar" })
    }

    func testASuraIsFoundHoweverItsNameIsSpelled() throws {
        let quran = try quran()
        let spellings = [
            "yasin": 36, "Yaseen": 36, "surah kahf": 18, "al kahf": 18, "mulk": 67, "baqara": 2, "Baqarah": 2, "rehman": 55,
            "ar-rahman": 55, "waqia": 56, "ikhlas": 112, "الكهف": 18, "سورة يس": 36, "كهف": 18, "کہف": 18, "36": 36,
            "yusuf": 12, "noor": 24, "nur": 24, "duha": 93,
        ]
        for (name, number) in spellings { XCTAssertTrue(quran.suras(named: name).contains { $0.number == number }, name) }
        XCTAssertEqual(quran.suras(named: " ").count, 114)
        XCTAssertTrue(quran.suras(named: "zzzzz").isEmpty)
    }

    func testAnAyahIsFoundByItsPlaceItsWordsAndItsMeaning() throws {
        let quran = try quran()
        let search = QuranSearch(
            quran, plainText: try Shared.text("quran/clean.txt"), meanings: try XCTUnwrap(Books.meanings).texts, topics: Topics("")
        )
        func first(_ question: String) -> [String] { search.ayahs(question).prefix(5).map(quran.reference) }
        XCTAssertEqual(first("2:255"), ["2:255"])
        for (question, place) in [
            "with hardship comes ease": "94:6", "ان مع العسر يسرا": "94:6",
            "hearts are assured by the remembrance": "13:28", "كرسيه السماوات": "2:255",
        ] { XCTAssertTrue(first(question).contains(place), question) }
        XCTAssertTrue(first("xylophone").isEmpty)
    }
}

final class HadithTests: XCTestCase {
    func testEveryHadithHasItsTextItsSourceAndItsGradeInEveryLanguage() throws {
        for (language, least) in ["en": 2_300, "ar": 3_500, "ur": 2_200] {
            let all = Hadiths(try Shared.text("hadith/\(language).tsv"), topics: Topics("")).all
            XCTAssertGreaterThanOrEqual(all.count, least)
            for hadith in all {
                let isWhole = ![hadith.text, hadith.source, hadith.grade].contains { $0.trimmingCharacters(in: .whitespaces).isEmpty }
                XCTAssertTrue(isWhole, "\(language) \(hadith.id)")
            }
        }
    }

    func testTheLessonBelongsToTheHadithThatWasOpened() throws {
        let file = try Shared.asset("hadith/en-more.tsv")
        for hadith in [Books.english.all.first, Books.english.all.last] {
            let lesson = Hadiths.lesson(in: file, id: try XCTUnwrap(hadith).id)
            XCTAssertGreaterThan(lesson?.explanation.count ?? 0, 40)
        }
        XCTAssertNil(Hadiths.lesson(in: file, id: 1))
    }

    func testAHadithIsFoundByItsWords() {
        XCTAssertEqual(Books.english.find("actions are judged by intentions").first?.text.contains("intention"), true)
        let angry = Books.english.find("strong man controls himself anger").prefix(3)
        XCTAssertTrue(angry.contains { $0.text.contains("anger") || $0.text.contains("angry") })
    }

    func testEverythingChosenForATopicExists() throws {
        let quran = try XCTUnwrap(Books.quran)
        XCTAssertEqual(Books.topics.all.count, 24)
        for topic in Books.topics.all {
            XCTAssertTrue(topic.ayahs.allSatisfy { quran.ayah($0) != nil }, topic.key)
            XCTAssertTrue(topic.hadiths.allSatisfy { Books.english[$0] != nil }, topic.key)
            XCTAssertTrue(topic.ayahs.count >= 3 && topic.hadiths.count >= 3, topic.key)
        }
    }

    func testQuestionsInEverydayWordsLeadToTheRightTopicInEveryLanguage() {
        let questions = [
            "I feel so depressed and alone": "sadness", "how do I stop watching porn": "desire", "i got angry at my son": "anger",
            "i am addicted": "desire", "cant sleep because of stress": "worry", "my mother and I argue": "parents",
            "will Allah forgive me": "repentance", "I sinned again": "repentance", "lost my job": "money",
            "أنا حزين": "sadness", "غض البصر": "desire", "كيف أتوب من الذنوب": "repentance",
            "مجھے بہت غصہ آتا ہے": "anger", "گناہ کی معافی": "repentance", "نماز میں سستی": "prayer",
        ]
        for (question, topic) in questions {
            let found = Books.topics.about(question).prefix(3).map(\.key)
            XCTAssertTrue(found.contains(topic), "\(question): \(found)")
        }
    }
}

final class SearchTests: XCTestCase {
    private func wishes(_ question: String) -> [Wish] { Topics("").wishes(question) }

    func testWordsThatDifferOnlyInSpellingOrEndingAreOne() {
        for (one, other) in [
            ("Allāh’s mercy", "allah's MERCY"), ("prays praying prayed", "pray pray pray"), ("stopping", "stop"),
            ("الصَّلَاةُ", "صلاة"), ("الإحسان", "احسان"), ("کہف", "كهف"),
        ] { XCTAssertEqual(Words.of(one), Words.of(other)) }
        XCTAssertEqual(Words.ofQuestion("How do I stop being so angry?"), Words.of("angry"))
        XCTAssertEqual(Words.ofQuestion("who are you"), Words.of("who are you"))
    }

    func testATextThatAnswersMoreOfTheQuestionComesFirst() {
        let index = SearchIndex(["fasting fasting fasting", "the fasting of a traveller", "a horse"])
        XCTAssertEqual(index.find(wishes("fasting traveller")), [1, 0])
    }

    func testAWordIsFoundWhileItIsStillBeingTyped() {
        let index = SearchIndex(["patience is light", "charity"])
        XCTAssertEqual(index.find(wishes("patie")), [0])
        XCTAssertEqual(index.find(wishes("patie"), isTyping: false), [])
    }

    func testEverydayWordsLeadToTheTopic() {
        let topics = Topics("# note\nsadness\tsad, grief, depressed, حزن\t94:5\t12\nanger\tanger, angry\t3:134\t7\n")
        XCTAssertEqual(topics.about("I feel depressed").first?.key, "sadness")
        XCTAssertTrue(SearchIndex(["a cure for grief", "a horse"]).find(topics.wishes("depressed")).contains(0))
    }
}

final class DailyCardsTests: XCTestCase {
    private func cards(_ day: Int, _ hardest: Trigger? = nil) throws -> [Card] {
        DailyCards.of(day, hardest: hardest, topics: Books.topics, quran: try XCTUnwrap(Books.quran), hadiths: Books.english)
    }

    func testEveryDayHasItsSevenDifferentCardsForEveryKindOfDay() throws {
        for day in 20_000...20_060 {
            for hardest in Trigger.allCases + [nil] {
                XCTAssertEqual(Set(try cards(day, hardest)).count, DailyCards.count, "day \(day)")
            }
        }
    }

    func testTheSameDayHasTheSameCardsAndTheNextDayHasOthers() throws {
        XCTAssertEqual(try cards(20_000), try cards(20_000))
        for day in 20_000...20_060 { XCTAssertNotEqual(try cards(day), try cards(day + 1)) }
    }

    func testNothingOnHomeTellsWhatSomeoneFightsWithAndThereIsAlwaysSomething() throws {
        let quran = try XCTUnwrap(Books.quran)
        let own = Books.topics.all.filter { ["desire", "marriage", "alcohol"].contains($0.key) }
        let ayahs = (own.flatMap(\.ayahs) + ["2:187", "3:135"]).compactMap(quran.ayah)
        XCTAssertTrue(ayahs.contains(try XCTUnwrap(quran.ayah("17:32"))))
        let kept = Set(ayahs.map(Card.ayah) + own.flatMap(\.hadiths).map(Card.hadith))
        let visits = (0..<40).map { home(quran, visit: $0) }
        for home in visits {
            XCTAssertGreaterThan(home.count, 100)
            XCTAssertTrue(kept.isDisjoint(with: home))
        }
        XCTAssertGreaterThan(Set(visits.compactMap(\.first)).count, 30, "every visit has other words")
        let gaze = try XCTUnwrap(quran.ayah("24:30"))
        for day in 20_000...20_060 { XCTAssertFalse(try cards(day).contains(.ayah(gaze)), "day \(day)") }
    }

    private func home(_ quran: Quran, visit: Int) -> [Card] {
        var chance = Chance(visit)
        return DailyCards.forHome(topics: Books.topics, quran: quran, hadiths: Books.english, using: &chance)
    }

    func testAnAyahThatOnlyFinishesTheSentenceOfOthersNeverStandsAlone() throws {
        let quran = try XCTUnwrap(Books.quran), parts = Set(["25:70", "103:1", "114:4"].compactMap(quran.ayah).map(Card.ayah))
        XCTAssertEqual(parts.count, 3)
        for day in 20_000...20_200 { XCTAssertTrue(parts.isDisjoint(with: try cards(day)), "day \(day)") }
        XCTAssertTrue(parts.isDisjoint(with: home(quran, visit: 1)))
    }

    func testTheWordsThatWereOnHomeOpenFirstAndNeverTwice() throws {
        let today = try cards(20_000), onHome = try XCTUnwrap(home(try XCTUnwrap(Books.quran), visit: 3).first)
        XCTAssertEqual(DailyCards.after(onHome, today).first, onHome)
        XCTAssertEqual(DailyCards.after(onHome, today).count, DailyCards.count)
        XCTAssertEqual(Set(DailyCards.after(today[4], today)), Set(today))
        XCTAssertEqual(DailyCards.after(nil, today), today)
    }

    func testWhoeverFindsItHardestAloneGetsWordsAboutItEveryDay() throws {
        let quran = try XCTUnwrap(Books.quran)
        let fitting = Books.topics.all.filter { ["loneliness", "desire", "trust"].contains($0.key) }
        let helpful = Set(fitting.flatMap { $0.ayahs.compactMap(quran.ayah).map(Card.ayah) + $0.hadiths.map(Card.hadith) })
        for day in 20_000...20_060 { XCTAssertTrue(helpful.contains(try XCTUnwrap(try cards(day, .alone).first)), "day \(day)") }
    }
}
