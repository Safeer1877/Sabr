import XCTest
@testable import Sabr

final class HadithFeedTests: XCTestCase {
    private static let subjects = Subjects((try? Shared.text("hadith/subjects.tsv")) ?? "", topics: Books.topics)
    private static let feed = HadithFeed(Books.english, Books.topics, subjects)
    private var feed: HadithFeed { Self.feed }

    private func forYou(_ taste: HadithTaste, _ luck: Int = 1, before: Set<Int> = []) -> [FeedCard] {
        var chance = Chance(luck)
        return feed.cards(taste, helpful: [], before: before, using: &chance)
    }

    private func taste(_ subject: String, _ signal: Signal, times: Int = 1) -> HadithTaste {
        var taste = HadithTaste()
        for _ in 0..<times { taste.learn([subject], signal, today: 9) }
        return taste
    }

    private func count(_ subject: String, _ taste: HadithTaste, _ days: ClosedRange<Int>) -> Int {
        days.flatMap { forYou(taste, $0) }.filter { feed.subjects(of: $0.id).contains(subject) }.count
    }

    func testEveryNeedHasEnoughToReadInEveryLanguage() throws {
        XCTAssertTrue(Books.topics.all.allSatisfy { Self.subjects.all.contains($0.key) })
        for language in ["en", "ar", "ur"] {
            let feed = HadithFeed(Hadiths(try Shared.text("hadith/\(language).tsv"), topics: Books.topics), Books.topics, Self.subjects)
            for need in Self.subjects.all {
                let cards = feed.cards(for: [need], HadithTaste(), before: [])
                XCTAssertGreaterThanOrEqual(cards.count, 3, "\(language) \(need)")
                XCTAssertEqual(Set(cards.map(\.id)).count, cards.count)
            }
        }
    }

    func testSeveralNeedsTakeTurnsAndWhatWasChosenByHandComesFirst() {
        let needs = ["patience", "money"]
        let cards = feed.cards(for: needs, HadithTaste(), before: [], count: 6)
        XCTAssertEqual(cards.map(\.subject), needs + needs + needs)
        XCTAssertTrue(cards.allSatisfy { card in Books.topics.all.contains { $0.hadiths.contains(card.id) } })
        let next = feed.cards(for: needs, HadithTaste(), before: Set(cards.map(\.id)), count: 6)
        XCTAssertTrue(Set(next.map(\.id)).isDisjoint(with: cards.map(\.id)))
    }

    func testWhatOnlyHasTheWordsOfANeedComesOnceTheOthersHaveRunOut() throws {
        let topic = try XCTUnwrap(Books.topics.all.first { $0.key == "patience" })
        var came: [Int] = []
        while true {
            let next = feed.cards(for: [topic.key], HadithTaste(), before: Set(came)).map(\.id)
            if next.isEmpty { break }
            came += next
        }
        XCTAssertEqual(Set(came).count, came.count)
        let isSure = came.map { topic.hadiths.contains($0) || feed.subjects(of: $0).contains(topic.key) }
        XCTAssertEqual(isSure, isSure.filter { $0 } + isSure.filter { !$0 })
        let byWord = Books.english.find(topic.words[0]).filter {
            $0.text.utf16.count <= HadithFeed.longest && Self.subjects.isForAll($0)
        }
        XCTAssertTrue(Set(byWord.map(\.id)).isSubset(of: came))
        XCTAssertTrue(isSure.contains(false))
    }

    func testNobodyIsShownPunishmentsOrWarfareWithoutHavingAsked() {
        let shown = Set((1...60).flatMap { forYou(HadithTaste(), $0) }.map(\.id)).compactMap { Books.english[$0] }
        XCTAssertGreaterThan(shown.count, 200)
        let harsh: Set = [224, 226, 227, 230, 556, 558, 403, 581]
        for hadith in shown {
            XCTAssertTrue(Self.subjects.isByHand(hadith) || harsh.isDisjoint(with: hadith.categories), hadith.title)
            XCTAssertLessThanOrEqual(hadith.text.utf16.count, HadithFeed.longest)
        }
    }

    func testTheFeedBringsMoreOfWhatIsLikedAndStillOtherThings() {
        let liked = taste("parents", .liked, times: 4)
        XCTAssertGreaterThan(count("parents", liked, 1...20), count("parents", HadithTaste(), 1...20) * 3)
        for luck in 1...20 {
            XCTAssertGreaterThanOrEqual(forYou(liked, luck).filter { !feed.subjects(of: $0.id).contains("parents") }.count, 3)
        }
        XCTAssertLessThan(count("paradise", taste("paradise", .notNow), 1...30), count("paradise", HadithTaste(), 1...30) / 3)
    }

    func testNothingComesTwiceUntilEverythingWasSeen() {
        var taste = HadithTaste(), shown: Set<Int> = []
        for part in 0..<20 {
            let cards = forYou(taste, part, before: shown)
            XCTAssertEqual(cards.count, HadithFeed.part)
            XCTAssertTrue(shown.isDisjoint(with: cards.map(\.id)))
            shown.formUnion(cards.map(\.id))
            cards.forEach { taste.see($0.id, today: 9) }
        }
        XCTAssertTrue(shown.isDisjoint(with: forYou(taste, 99).map(\.id)), "not on the days after either")
        let all = HadithTaste(seen: Dictionary(uniqueKeysWithValues: Books.english.all.map { ($0.id, 1) }))
        XCTAssertEqual(forYou(all).count, HadithFeed.part)
    }

    func testWhatWasLearnedFadesAndIsNeverWithoutEnd() {
        var much = taste("dhikr", .kept, times: 50)
        XCTAssertEqual(much.weights["dhikr"], HadithTaste.strongest)
        much.learn(["prayer"], .liked, today: 9 + 60)
        XCTAssertLessThan(much.weights["dhikr"] ?? 9, 1.2)
        XCTAssertEqual(taste("prayer", .liked).dearest, ["prayer"])
    }

    func testWithoutLeaveTheFeedLearnsNothingAndItCanForgetEverythingButTheHearts() throws {
        var still = HadithTaste(isLearning: false)
        still.learn(["prayer"], .liked, today: 9)
        still.toggleLike(4)
        XCTAssertEqual(still, HadithTaste(liked: [4], isLearning: false))
        var known = taste("prayer", .liked)
        known.see(5, today: 9)
        known.toggleLike(4)
        XCTAssertEqual(try JSONDecoder().decode(HadithTaste.self, from: JSONEncoder().encode(known)), known)
        known.forget()
        XCTAssertEqual(known, HadithTaste(liked: [4]))
        known.toggleLike(4)
        XCTAssertTrue(known.liked.isEmpty)
    }
}

final class SpokenTests: XCTestCase {
    private func said(_ text: String) -> [String] { Spoken.parts(text).map { String(text[$0]) } }

    func testWhatIsSaidStandsBetweenQuotationMarksOfAnyKind() {
        XCTAssertEqual(said("He said: \"Actions are by intentions.\" Agreed."), ["\"Actions are by intentions.\""])
        XCTAssertEqual(said("قال: «الدين النصيحة»"), ["«الدين النصيحة»"])
        XCTAssertEqual(said("He said: \"With the wrong end.”"), ["\"With the wrong end.”"])
        XCTAssertTrue(said("Nobody says anything").isEmpty)
        XCTAssertTrue(said("He said: \"never closed at all").isEmpty)
    }

    func testEveryHadithCanBeCutIntoPartsWithoutLosingOrSplittingAWord() throws {
        for language in ["en", "ar", "ur"] {
            for hadith in Hadiths(try Shared.text("hadith/\(language).tsv"), topics: Books.topics).all {
                let parts = Spoken.inParts(hadith.text, most: 500)
                func words(_ text: String) -> [Substring] { text.split { $0.isWhitespace } }
                XCTAssertEqual(words(parts.joined()).joined(), words(hadith.text).joined(), "\(hadith.id)")
                // Two sentences may be written without a space between them. Nothing else may be split.
                XCTAssertLessThanOrEqual(parts.reduce(0) { $0 + words($1).count } - words(hadith.text).count, parts.count)
            }
        }
    }

    func testASentenceIsNeverStoppedInTheMiddleHoweverLongItIs() {
        let first = "There is no god but Allah, and this goes on for long.", second = "Then it ends."
        XCTAssertEqual(Spoken.inParts("\(first) \(second)", most: 20), [first, second])
        XCTAssertEqual(Spoken.inParts("\(first) \(second)", most: 200), ["\(first) \(second)"])
    }
}

final class SceneKindTests: XCTestCase {
    func testNoCardHasTheSceneOfTheCardBeforeItAndTheSameCardsKeepTheirs() {
        let cards = (0..<200).map { FeedCard(id: $0 * 7, subject: ["patience", "heart", "unknown"][$0 / 5 % 3]) }
        let scenes = SceneKind.of(cards)
        XCTAssertEqual(scenes.count, cards.count)
        XCTAssertTrue(zip(scenes, scenes.dropFirst()).allSatisfy { $0 != $1 })
        XCTAssertEqual(scenes, SceneKind.of(cards))
    }

    func testEveryNeedHasScenesOfItsOwn() {
        for need in Subjects((try? Shared.text("hadith/subjects.tsv")) ?? "", topics: Books.topics).all {
            XCTAssertGreaterThan(SceneKind.fitting[need]?.count ?? 0, 1, need)
        }
    }
}

final class FeelingsTests: XCTestCase {
    private var short: [[Pulse]] {
        [
            Feelings.tap, Feelings.turnedOn, Feelings.turnedOff, Feelings.place, Feelings.word, Feelings.ayah, Feelings.page,
            Feelings.kept, Feelings.letGo, Feelings.decided, Feelings.roundDone, Feelings.milestone, Feelings.qiblaFound,
        ] + [0, 0.6, 1.6, 9].map(Feelings.drop) + (0...40).map { Feelings.bead($0, of: 33) } + [-1, 0, 1, 2].map(Feelings.qiblaNear)
    }

    private func length(_ feeling: [Pulse]) -> Int { feeling.reduce(0) { $0 + $1.after } }

    func testEveryStrengthCanBePlayedAndNothingThatIsTouchedGoesOnLongerThanAMoment() {
        for feeling in short + [Feelings.breathIn, Feelings.breathOut] {
            XCTAssertTrue(feeling.allSatisfy { (0...1).contains($0.strength) && $0.after >= 0 }, "\(feeling)")
        }
        for feeling in short { XCTAssertLessThanOrEqual(length(feeling), 500, "\(feeling)") }
        XCTAssertTrue((3_500...4_000).contains(length(Feelings.breathIn)))
        XCTAssertTrue((5_400...6_000).contains(length(Feelings.breathOut)))
    }

    func testBeadsGrowFirmerTowardsTheEndOfTheRound() {
        let strengths = (1...33).map { Feelings.bead($0, of: 33)[0].strength }
        XCTAssertTrue(zip(strengths, strengths.dropFirst()).allSatisfy { $0 < $1 })
    }
}
