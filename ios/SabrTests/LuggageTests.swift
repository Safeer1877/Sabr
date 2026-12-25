import XCTest
@testable import Sabr

/// What `MoveTest` of the Android app packs, word for word.
enum Packing {
    static let now = Date(millis: 1_800_000_000_000)
    static let day = 86_400.0

    static var luggage: Luggage {
        var practice = Practice()
        practice.count(20_000, "subhanallah", 33, seconds: 40)
        practice.change(20_001) {
            $0.pages = 4
            $0.hadMorning = true
        }
        practice.toggleSaved(.ayah, 255, at: Date(millis: 5))
        practice.readPage(1, of: 604)
        practice.lastAyah = 9
        practice.lastWord = 2
        practice.pageGoal = 2
        var taste = HadithTaste()
        taste.learn(["patience"], .chosen, today: 20_000)
        taste.toggleLike(65)
        taste.see(65, today: 20_000)
        var prayer = PrayerSettings(city: City(
            name: "Al Madinah", countryCode: "SA", latitude: 24.47, longitude: 39.61, timeZone: "Asia/Riyadh"
        ))
        prayer[adjustment: .fajr] = 2
        prayer.mosque[.asr] = 990
        prayer.mosque.jumuah = 780
        return Luggage(
            practice: practice,
            journey: Journey(
                intention: "For Allah, and for my children. لله",
                moments: [Moment(at: Date(millis: 1_000), kind: .overcame, trigger: .alone)],
                entries: [DiaryEntry(at: Date(millis: 2_000), mood: .good, text: "First line\nsecond line")], isLocked: true
            ),
            taste: taste,
            steadfast: Steadfast(since: now.addingTimeInterval(-100 * day), stars: 130, writtenAt: now.addingTimeInterval(-day)),
            prayer: prayer, waitMinutes: 30
        )
    }
}

final class LuggageTests: XCTestCase {
    private var luggage: Luggage { Packing.luggage }

    func testEverythingArrivesAsItLeft() {
        XCTAssertEqual(Luggage(luggage.text), luggage)
        var full = luggage
        full.practice.habits.wake(20_001)
        full.practice.habits.offer(.pages, .evening, today: 20_001)
        full.practice.habits.take(.moment, .lateNight, today: 20_001)
        full.practice.change(20_002) { $0.openedKahf = true }
        full.practice.beads = BeadPlace(remembrance: 4, count: 12, isOwn: true)
        full.journey.intention = ""
        XCTAssertEqual(Luggage(full.text), full)
        for method in PrayerMethod.allCases {
            full.prayer?.method = method
            XCTAssertEqual(Luggage(full.text)?.prayer?.method, method)
        }
    }

    func testADamagedLineLosesOnlyItself() {
        XCTAssertNil(Luggage("something else"))
        XCTAssertEqual(Luggage("sabr-move-1\npractice ???\nwait 9\nlater 1 2 3\nsteadfast 1"), Luggage(waitMinutes: 9))
        let practice = Practice(text: "sabr-practice-1\nR 99999 1 fg\nD 7 1000 99999999999999999999 1 - 2\nD 8 1000 1 1 - 2\nR 9 3 02")
        XCTAssertEqual(practice?.days.keys.sorted(), [8])
        XCTAssertEqual(practice?.pages, [1])
        XCTAssertEqual(practice?.lastAyah, 9)
        XCTAssertNil(Practice(text: ""))
        XCTAssertNil(Journey(text: "sabr-journey-2"))
    }

    /// Android knows one reason that iPhone does not.
    func testAReasonOnlyAndroidKnowsIsLeftOpen() {
        let journey = Journey(text: "sabr-journey-2\n\n1000 LOOSENED NEEDS_SITE\n2000 SLIPPED -\nL")
        XCTAssertEqual(journey?.moments, [Moment(at: Date(millis: 1_000), kind: .loosened), Moment(at: Date(millis: 2_000), kind: .slipped)])
        XCTAssertEqual(journey?.isLocked, true)
    }

    func testProtectionOnlyBecomesStronger() {
        let now = Packing.now, mine = ProtectionSettings.protectedDefaults(now: now)
        let joined = luggage.strengthen(mine, now: now)
        XCTAssertFalse(ProtectionPolicy.weakens(from: mine, to: joined))
        XCTAssertEqual(joined.protectedSince, now.addingTimeInterval(-100 * Packing.day))
        XCTAssertEqual(joined.cooldownMinutes, 30)
        XCTAssertEqual(luggage.strengthen(joined, now: now), joined)
        var off = mine
        off.isOn = false
        XCTAssertEqual(luggage.strengthen(off, now: now).protectedSince, now, "the days begin when focus is on")
        XCTAssertFalse(luggage.strengthen(off, now: now).isOn)
        var patient = mine
        patient.cooldownMinutes = 60
        XCTAssertEqual(luggage.strengthen(patient, now: now).cooldownMinutes, 60)
    }

    func testTheStarsGoOnCountingAndAreNeverFewer() throws {
        let now = Packing.now, stars = try XCTUnwrap(luggage.stars(mine: 3, now: now))
        let settings = luggage.strengthen(.protectedDefaults(now: now), now: now)
        XCTAssertEqual(stars.total(settings, now: now), 131)
        XCTAssertEqual(stars.total(settings, now: now.addingTimeInterval(10 * Packing.day)), 141)
        XCTAssertNil(luggage.stars(mine: 200, now: now))
    }

    func testWhatWasHereIsJoinedAndTwiceIsTheSameAsOnce() {
        var here = Practice()
        here.count(20_001, "subhanallah", 10)
        here.visit(20_002)
        here.lastAyah = 40
        let joined = here.joined(luggage.practice)
        XCTAssertEqual(joined.days.keys.sorted(), [20_000, 20_001, 20_002])
        XCTAssertEqual(joined.total(of: "subhanallah"), 43)
        XCTAssertEqual(joined.on(20_001).pages, 4)
        XCTAssertEqual(joined.lastAyah, 40)
        XCTAssertEqual(joined.joined(luggage.practice), joined)

        let journey = Journey(entries: [DiaryEntry(at: Date(millis: 9_000), mood: .calm, text: "Here")]), both = journey.joined(luggage.journey)
        XCTAssertEqual(both.entries.count, 2)
        XCTAssertEqual(both.intention, luggage.journey.intention)
        XCTAssertTrue(both.isLocked)
        XCTAssertEqual(both.joined(luggage.journey), both)

        var liking = HadithTaste()
        liking.toggleLike(1)
        let taste = liking.joined(luggage.taste)
        XCTAssertEqual(taste.liked, [1, 65])
        XCTAssertEqual(taste.joined(luggage.taste), taste)
    }

    /// iPhone's clock is finer than what the file keeps.
    func testTheFileOfThisVeryPhoneBringsNothingTwice() throws {
        let now = Date(timeIntervalSince1970: 1_772_791_200.123456)
        let journey = Journey(moments: [Moment(at: now, kind: .overcame, trigger: .sad)], entries: [DiaryEntry(at: now, mood: .good, text: "One")])
        XCTAssertEqual(journey.joined(try XCTUnwrap(Journey(text: journey.text))), journey)
    }

    func testANewPhoneKnowsTheHabitsOfTheOldOne() {
        var old = Practice(), new = Practice()
        old.habits.take(.pages, .evening, today: 20_000)
        new.visit(20_001)
        new.habits.offer(.moment, .morning, today: 20_001)
        let joined = new.joined(old).habits
        XCTAssertEqual(joined.weights, old.habits.weights)
        XCTAssertEqual(joined.offers, new.habits.offers)
        XCTAssertEqual(joined.day, 20_001)
    }
}

final class StoryTests: XCTestCase {
    /// Ten years, with one page and 33 remembrances each day.
    private static let decade: Practice = {
        var practice = Practice()
        for day in 0..<3_650 {
            practice.change(20_000 + day) {
                $0.pages = 1
                $0.dhikr = ["subhanallah": 33]
            }
        }
        return practice
    }()

    func testNothingIsLostAfterYears() throws {
        let practice = Self.decade, story = Story(practice, today: 23_649)
        XCTAssertEqual(practice.days.count, Practice.maxDays)
        XCTAssertEqual([story.since, story.daysCame, story.pages, story.dhikr], [20_000, 3_650, 3_650, 3_650 * 33])
        XCTAssertEqual(practice.total(of: "subhanallah"), 3_650 * 33)
        XCTAssertEqual(story.reached, Story.stations)
        XCTAssertNil(story.next)
        XCTAssertEqual(Practice(text: practice.text), practice)
        XCTAssertEqual(try JSONDecoder().decode(Practice.self, from: JSONEncoder().encode(practice)), practice)
    }

    func testYearsThatAreOnlyKeptAsASumAreNotCountedTwice() {
        var here = Practice()
        here.visit(23_649)
        here.visit(23_650)
        let joined = here.joined(Self.decade)
        XCTAssertEqual(Story(joined, today: 23_650).daysCame, 3_651)
        XCTAssertEqual(Story(joined.joined(Self.decade), today: 23_650).daysCame, 3_651)
    }

    func testADayAwayTakesNothingBackAndSomeoneNewBeginsToday() {
        var practice = Practice()
        for day in [10, 11, 40] { practice.visit(day) }
        let story = Story(practice, today: 60), new = Story(Practice(), today: 7)
        XCTAssertEqual([story.daysCame, story.since, story.next], [3, 10, 7])
        XCTAssertEqual(story.reached, [1])
        XCTAssertEqual([new.since, new.daysCame, new.next], [7, 0, 1])
    }
}

final class NextStepTests: XCTestCase {
    /// 6 March 2026.
    private let friday = 20_518
    private let utc = TimeZone(identifier: "UTC") ?? .current

    private func at(_ day: Int, _ hour: Int, _ minute: Int) -> Date {
        Date(timeIntervalSince1970: Double(day) * 86_400 + Double(hour * 60 + minute) * 60)
    }

    private func step(_ hour: Int, _ minute: Int = 0, _ practice: Practice = Practice(), later: Int = 0, hasCity: Bool = true) -> HomeStep {
        let begins = [(5, 0), (6, 20), (12, 15), (15, 40), (18, 10), (19, 30)], day = friday + later
        let times = zip(PrayerName.allCases, begins).map { PrayerTime(name: $0, at: at(day, $1.0, $1.1)) }
        return NextStep(hasCity ? times : [], now: at(day, hour, minute), zone: utc).of(practice)
    }

    func testHomeOffersWhatFitsTheHourAndTheDay() {
        XCTAssertEqual(step(15, 50), .prayer)
        XCTAssertEqual(step(8), .morning)
        XCTAssertEqual(step(13), .kahf)
        XCTAssertEqual(step(16, 30), .evening)
        XCTAssertEqual(step(22), .moment)
        XCTAssertEqual(step(13, later: 1), .moment, "not a Friday")
        XCTAssertEqual(step(6, 25), .morning, "sunrise is not a prayer")
    }

    func testItWorksWithoutACityToo() {
        XCTAssertEqual(step(8, hasCity: false), .morning)
        XCTAssertEqual(step(17, hasCity: false), .evening)
        XCTAssertEqual(step(23, hasCity: false), .moment)
    }

    /// With summer time midday can be after one o'clock.
    func testTheMorningAdhkarLastUntilMidday() {
        func isMorning(_ hour: Int, _ minute: Int, noon: (Int, Int)?) -> Bool {
            let prayers = noon.map { [PrayerTime(name: .dhuhr, at: at(friday, $0.0, $0.1))] } ?? []
            return NextStep(prayers, now: at(friday, hour, minute), zone: utc).isBeforeMidday
        }
        XCTAssertTrue(isMorning(13, 5, noon: (13, 20)))
        XCTAssertFalse(isMorning(13, 20, noon: (13, 20)))
        XCTAssertTrue(isMorning(12, 30, noon: nil))
        XCTAssertFalse(isMorning(13, 5, noon: nil))
    }

    func testWhatTheUserHopesForInTheWelcomeIsSetUpAndComesFirst() {
        func hoping(_ hopes: Hope..., from start: Practice = Practice()) -> Practice {
            var practice = start
            practice.hope(for: Set(hopes))
            return practice
        }
        XCTAssertEqual(hoping(.prayer), Practice())
        let quran = hoping(.quran), all = hoping(.prayer, .quran, .dhikr)
        XCTAssertEqual(quran.pageGoal, 1)
        XCTAssertEqual(step(22, 0, quran), .pages, "A page instead of the moment")
        XCTAssertEqual(step(8, 0, all), .morning, "The adhkar have their time")
        XCTAssertEqual(step(16, 30, all), .evening)
        XCTAssertEqual(hoping(.quran, from: Practice(pageGoal: 4)).pageGoal, 4, "A larger goal stays")
    }

    func testWhoeverNeverTurnedProtectionOnHasNotBegun() {
        let new = ProtectionSettings.notBegun()
        XCTAssertFalse(new.isOn || new.hasBegun)
        var off = ProtectionSettings.protectedDefaults(now: Date())
        off.isOn = false
        XCTAssertTrue(off.hasBegun)
    }

    func testWhatIsDoneIsNotOfferedAgain() {
        var practice = Practice(pageGoal: 2)
        practice.change(friday) {
            $0.hadMorning = true
            $0.openedKahf = true
        }
        XCTAssertEqual(step(8, 0, practice), .pages)
        practice.change(friday) { $0.pages = 2 }
        XCTAssertEqual(step(8, 0, practice), .moment)
    }

    func testWhatSomeoneNeverTakesUpMakesRoomAndComesBackWhenTheyWantIt() {
        var practice = Practice()
        for day in 100..<112 {
            practice.habits.wake(day)
            practice.habits.offer(.morning, .morning, today: day)
        }
        XCTAssertEqual(step(8, 0, practice, later: 1), .moment)
        practice.habits.take(.morning, .morning, today: 111)
        practice.habits.wake(112)
        practice.habits.take(.morning, .morning, today: 112)
        XCTAssertEqual(step(8, 0, practice, later: 1), .morning)
    }

    func testNothingChangesUnderTheFinger() {
        var habits = Habits()
        habits.wake(5)
        let fresh = habits
        habits.offer(.pages, .evening, today: 5)
        habits.offer(.pages, .morning, today: 5)
        XCTAssertEqual(habits.weights, fresh.weights)
        XCTAssertEqual(habits.offers, [.pages: Offer(part: .evening, day: 5)])
        var next = habits
        next.wake(6)
        XCTAssertEqual(next.weights, [Habits.Place(step: .pages, part: .evening): -0.3], "what was left counts the next day")
        habits.take(.pages, .evening, today: 5)
        let taken = habits
        habits.offer(.pages, .evening, today: 5)
        XCTAssertEqual(habits, taken)
    }

    func testNoHabitIsStrongerThanAPrayerThatHasJustBegun() {
        var practice = Practice()
        for day in 1...50 { practice.habits.take(.moment, .afternoon, today: day) }
        XCTAssertEqual(step(15, 45, practice), .prayer)
    }
}
