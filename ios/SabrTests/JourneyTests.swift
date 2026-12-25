import XCTest
@testable import Sabr

final class StarsTests: XCTestCase {
    private let start = Date(timeIntervalSince1970: 1_000_000)

    private func on(since: Date) -> ProtectionSettings {
        var settings = ProtectionSettings.protectedDefaults(now: since)
        settings.isOn = true
        return settings
    }

    private func after(days: Double) -> Date { start.addingTimeInterval(days * 86_400) }

    func testEveryDayBringsAStarAndNoneIsLostWhenFocusIsTurnedOff() {
        let settings = on(since: start)
        var off = settings
        off.isOn = false
        XCTAssertEqual(Stars().total(settings, now: start), 1)
        XCTAssertEqual(Stars().total(settings, now: after(days: 22.5)), 23)
        let kept = Stars().afterChange(from: settings, to: off, now: after(days: 22.5))
        XCTAssertEqual(kept.total(off, now: after(days: 40)), 23)
        XCTAssertEqual(kept.total(on(since: after(days: 40)), now: after(days: 42.5)), 26)
    }

    func testTurningFocusOffAndOnAgainDoesNotMakeANewDay() {
        let settings = on(since: start)
        var off = settings
        off.isOn = false
        let kept = Stars().afterChange(from: settings, to: off, now: after(days: 4.5))
        XCTAssertEqual(kept.total(on(since: after(days: 4.6)), now: after(days: 4.7)), 5)
    }

    func testOtherChangesDoNotTouchTheStars() {
        let settings = on(since: start)
        var stronger = settings
        stronger.useFamilyDNS = true
        XCTAssertEqual(Stars().afterChange(from: settings, to: stronger, now: after(days: 9)), Stars())
    }

    func testMilestones() {
        for (day, next) in [1: 7, 7: 7, 8: 21, 366: 400, 400: 400, 401: 500] {
            XCTAssertEqual(Milestones.next(from: day), next)
        }
    }
}

final class JourneyTests: XCTestCase {
    private func calendar() throws -> Calendar {
        var calendar = Calendar(identifier: .gregorian)
        calendar.timeZone = try XCTUnwrap(TimeZone(identifier: "UTC"))
        return calendar
    }

    func testAPatternIsShownOnlyWhenThereIsEnoughToSaySoHonestly() throws {
        let night = Moment(at: Date(timeIntervalSince1970: 23 * 3_600), kind: .slipped, trigger: .alone)
        let three = Journey(moments: Array(repeating: night, count: 3))
        let now = Date(timeIntervalSince1970: 9 * 86_400)
        XCTAssertNil(three.hardestTime(in: try calendar(), now: now))
        var four = three
        four.note(night)
        XCTAssertEqual(four.hardestTime(in: try calendar(), now: now), .lateNight)
        XCTAssertEqual(four.usualTrigger(now: now), .alone)
        let later = now.addingTimeInterval(90 * 86_400)
        XCTAssertNil(four.usualTrigger(now: later), "nobody is held to how they were")
        XCTAssertNil(four.hardestTime(in: try calendar(), now: later))
        XCTAssertEqual(four.overcame, 0)
    }

    func testTheIntentionIsTrimmedAndTheNotesStayFew() {
        var journey = Journey(moments: Array(repeating: Moment(at: Date(), kind: .overcame), count: 500))
        journey.begin(with: "  For Allah \n")
        XCTAssertEqual(journey.intention, "For Allah")
        journey.begin(with: String(repeating: "a", count: 900))
        XCTAssertEqual(journey.intention.count, Journey.maxIntention)
        journey.note(Moment(at: Date(), kind: .slipped))
        XCTAssertEqual(journey.moments.count, 500)
        XCTAssertEqual(journey.overcame, 499)
    }
}

final class SayTests: XCTestCase {
    func testArabicHasItsSixForms() {
        let expected: [Int: PluralForm] = [
            0: .zero, 1: .one, 2: .two, 3: .few, 10: .few, 11: .many, 99: .many, 100: .other, 101: .other, 103: .few,
        ]
        for (count, form) in expected { XCTAssertEqual(PluralForm.of(count, language: "ar"), form, "\(count)") }
        XCTAssertEqual(PluralForm.of(1, language: "ur"), .one)
        XCTAssertEqual(PluralForm.of(0, language: "en"), .other)
    }

    func testOnlyAMixedSentenceThatBeginsWithANameNeedsTheMark() {
        XCTAssertTrue(Say.beginsWithName("iPhone کی سیٹنگز"))
        XCTAssertFalse(Say.beginsWithName("إعدادات iPhone"))
        XCTAssertFalse(Say.beginsWithName("ur"))
    }

    func testDigitsKeepTheirScript() {
        XCTAssertEqual(Numerals.sculpted("٢٣"), "٢٣")
        XCTAssertEqual(Numerals.sculpted("۲۳۴"), "٢٣۴")
        XCTAssertEqual(Numerals.sculpted("२३"), "23")
        XCTAssertEqual(Numerals.sculptedTime("\u{200F}٤:١٢ م"), "٤:١٢")
        XCTAssertEqual(Numerals.sculptedTime("4:12 PM"), "4:12")
    }
}
