import XCTest
@testable import Sabr

final class PracticeTests: XCTestCase {
    private func visited(_ days: Int...) -> Practice {
        var practice = Practice()
        for day in days { practice.visit(day) }
        return practice
    }

    func testEverythingIsReadBackAsItWasWritten() throws {
        var practice = visited(20_000, 20_001)
        practice.count(20_001, "subhanallah", seconds: 40)
        practice.change(20_001) {
            $0.hadMorning = true
            $0.ayahs = 12
        }
        practice.toggleSaved(.ayah, 4_111, at: Date(timeIntervalSince1970: 5))
        practice.readPage(1, of: 604)
        practice.lastAyah = 255
        practice.beads = BeadPlace(remembrance: 4, count: 12, isOwn: true)
        XCTAssertEqual(try JSONDecoder().decode(Practice.self, from: JSONEncoder().encode(practice)), practice)
    }

    func testWhatAnOlderSabrWroteIsStillRead() throws {
        var practice = visited(20_000)
        practice.lastAyah = 255
        var written = try XCTUnwrap(JSONSerialization.jsonObject(with: JSONEncoder().encode(practice)) as? [String: Any])
        written["lastWord"] = nil
        written["pageGoal"] = nil
        var days = try XCTUnwrap(written["days"] as? [String: [String: Any]])
        days["20000"]?["pages"] = nil
        written["days"] = days
        XCTAssertEqual(try JSONDecoder().decode(Practice.self, from: JSONSerialization.data(withJSONObject: written)), practice)
    }

    func testDhikrAddsUpAndALongRestIsNotCountedAsTime() {
        var practice = Practice()
        practice.count(1, "subhanallah", seconds: 2)
        practice.count(1, "subhanallah", seconds: 900)
        practice.count(2, "subhanallah")
        XCTAssertEqual(practice.total(of: "subhanallah"), 3)
        XCTAssertEqual(practice.on(1).dhikrSeconds, 2)
        XCTAssertEqual(practice.total(of: "allahuakbar"), 0)
    }

    func testVisitsInARowForgiveOneMissedDayInSeven() {
        XCTAssertEqual(Practice().visitsInARow(10), 0)
        XCTAssertEqual(visited(8, 9, 10).visitsInARow(10), 3)
        XCTAssertEqual(visited(8, 9).visitsInARow(10), 2, "yesterday still counts before today's visit")
        XCTAssertEqual(visited(6, 7, 9, 10).visitsInARow(10), 4, "one day missed")
        XCTAssertEqual(visited(5, 6, 9, 10).visitsInARow(10), 2, "two days missed")
        XCTAssertEqual(visited(5, 7, 9, 10).visitsInARow(10), 3, "missed twice in one week")
        XCTAssertEqual(visited(8, 10).week(10), [false, false, false, false, true, false, true])
    }

    func testSavingTwiceTakesItAwayAgain() {
        var practice = Practice()
        practice.toggleSaved(.ayah, 7, at: Date())
        XCTAssertTrue(practice.isSaved(.ayah, 7))
        XCTAssertFalse(practice.isSaved(.hadith, 7))
        practice.toggleSaved(.ayah, 7, at: Date())
        XCTAssertEqual(practice, Practice())
    }

    func testReadingTheLastPageCountsTheRoundAndBeginsANewOne() {
        var practice = Practice()
        for page in 1...603 { practice.readPage(page, of: 604) }
        practice.readPage(5, of: 604)
        XCTAssertEqual(practice.pages.count, 603)
        practice.readPage(604, of: 604)
        XCTAssertEqual(practice.rounds, 1)
        XCTAssertTrue(practice.pages.isEmpty)
    }

    func testTheBeadsGoThroughTheThreeOrStayWithTheOneThatWasChosen() {
        func after(_ steps: Int, _ start: BeadPlace) -> BeadPlace { (0..<steps).reduce(start) { place, _ in place.next() } }
        XCTAssertEqual(after(33, BeadPlace()), BeadPlace(remembrance: 0, count: 33))
        XCTAssertEqual(after(34, BeadPlace()), BeadPlace(remembrance: 1, count: 1))
        XCTAssertEqual(after(100, BeadPlace()), BeadPlace(remembrance: 0, count: 1))
        let own = BeadPlace(remembrance: 4, count: 0, isOwn: true)
        XCTAssertEqual(after(34, own), BeadPlace(remembrance: 4, count: 1, isOwn: true))
    }

    func testADayIsCountedWhereTheUserIs() throws {
        let karachi = try XCTUnwrap(TimeZone(identifier: "Asia/Karachi"))
        let london = try XCTUnwrap(TimeZone(identifier: "Europe/London"))
        let late = Date(timeIntervalSince1970: 20 * 3_600)
        XCTAssertEqual(Day.of(late, zone: karachi), 1)
        XCTAssertEqual(Day.of(late.addingTimeInterval(200 * 86_400 + 3.5 * 3_600), zone: london), 201)
    }

    func testEveryAdhkarFindsTheRemembranceItBeginsWith() throws {
        let library = ReflectionLibrary(
            verses: "", remembrances: try Shared.text("remembrances.tsv"), adhkar: try Shared.text("adhkar.tsv")
        )
        XCTAssertEqual(Set(library.remembrances.map(\.key)).count, library.remembrances.count)
        XCTAssertGreaterThan(library.adhkar.filter { library.remembrance(in: $0) != nil }.count, 3)
        XCTAssertEqual(Practice.key("La ilaha illa-llah"), "lailahaillallah")
    }
}

final class DiaryTests: XCTestCase {
    private var calendar: Calendar {
        var calendar = Calendar(identifier: .gregorian)
        calendar.timeZone = TimeZone(identifier: "UTC") ?? .current
        return calendar
    }

    private func day(_ text: String) -> Date { ISO8601DateFormatter().date(from: "\(text)T20:00:00Z") ?? Date() }

    func testAPageIsAddedChangedAndRemoved() {
        var journey = Journey()
        journey.write(DiaryEntry(at: day("2026-03-02"), mood: .good, text: "  second "))
        journey.write(DiaryEntry(at: day("2026-03-01"), mood: .low, text: "first"))
        XCTAssertEqual(journey.entries.map(\.text), ["first", "second"])
        journey.write(DiaryEntry(at: day("2026-03-01"), mood: .light, text: "better"))
        XCTAssertEqual(journey.entries.map(\.text), ["better", "second"])
        journey.remove(journey.entries[0])
        XCTAssertEqual(journey.entries.map(\.text), ["second"])
        journey.write(DiaryEntry(at: day("2026-03-03"), mood: .calm, text: String(repeating: "a", count: 9_000)))
        XCTAssertEqual(journey.entries.last?.text.count, Journey.maxEntry)
    }

    func testAMemoryIsFromTheSameDayAndTheOldestCountsMost() {
        var journey = Journey()
        XCTAssertNil(journey.memory(now: day("2026-08-15"), in: calendar))
        for (date, text) in [("2026-08-08", "a week"), ("2026-08-14", "yesterday"), ("2025-08-15", "a year"), ("2026-02-15", "")] {
            journey.write(DiaryEntry(at: day(date), mood: .good, text: text))
        }
        XCTAssertEqual(journey.memory(now: day("2026-08-15"), in: calendar)?.text, "a year")
        XCTAssertEqual(journey.memory(now: day("2026-08-21"), in: calendar)?.text, "yesterday")
        XCTAssertNil(journey.memory(now: day("2026-08-25"), in: calendar))
    }

    func testWhatWasWrittenBeforeThereWasADiaryCanStillBeRead() throws {
        let old = #"{"intention":"For Allah","moments":[{"at":0,"kind":"slipped","trigger":"alone"}]}"#
        let journey = try JSONDecoder().decode(Journey.self, from: Data(old.utf8))
        XCTAssertEqual(journey.intention, "For Allah")
        XCTAssertEqual(journey.moments.first?.trigger, .alone)
        XCTAssertTrue(journey.entries.isEmpty)
        XCTAssertFalse(journey.isLocked)
        var next = journey
        next.write(DiaryEntry(at: Date(timeIntervalSince1970: 9), mood: .light, text: "x"))
        next.isLocked = true
        XCTAssertEqual(try JSONDecoder().decode(Journey.self, from: JSONEncoder().encode(next)), next)
    }

    func testALongerWaitIsOfferedOnlyToWhoeverTurnedFocusOffMoreThanOnce() {
        var journey = Journey()
        journey.note(Moment(at: Date(), kind: .loosened))
        XCTAssertFalse(journey.needsLongerWait(than: 7))
        journey.note(Moment(at: Date(), kind: .loosened))
        XCTAssertTrue(journey.needsLongerWait(than: 7))
        XCTAssertFalse(journey.needsLongerWait(than: 15))
    }
}

final class ReminderTests: XCTestCase {
    private let zone = TimeZone(identifier: "Asia/Karachi") ?? .current
    /// Ten in the morning in Lahore.
    private let now = Date(timeIntervalSince1970: 1_773_118_800)

    private func prayer(remind: Bool) -> PrayerSettings {
        let lahore = City(name: "Lahore", countryCode: "PK", latitude: 31.55, longitude: 74.34, timeZone: "Asia/Karachi")
        var settings = PrayerSettings(city: lahore)
        settings.remind = remind
        return settings
    }

    private func plan(_ settings: ReminderSettings, _ prayer: PrayerSettings? = nil, today: PracticeDay = PracticeDay()) -> [Reminder] {
        ReminderPlan.make(settings, prayer: prayer, today: today, now: now, zone: zone)
    }

    func testNothingIsPlannedUntilSomethingIsChosen() {
        XCTAssertTrue(plan(ReminderSettings()).isEmpty)
        XCTAssertTrue(plan(ReminderSettings(), prayer(remind: false)).isEmpty)
    }

    func testThePlanFitsIntoWhatIPhoneKeeps() {
        let settings = ReminderSettings(minutesBefore: 10, daily: [.morning: 430, .evening: 1_050, .moment: 1_230])
        let plan = plan(settings, prayer(remind: true))
        XCTAssertEqual(plan.count, ReminderPlan.most)
        XCTAssertEqual(Set(plan.map(\.id)).count, plan.count)
        XCTAssertEqual(plan, plan.sorted { $0.at < $1.at })
        XCTAssertTrue(plan.allSatisfy { $0.at > now })
    }

    func testOnlyTheChosenPrayersAreCalled() {
        let plan = plan(ReminderSettings(prayers: [.asr], minutesBefore: 10), prayer(remind: true))
        guard case .beforePrayer(let first, 10) = plan[0].kind, case .prayer(let second) = plan[1].kind else { return XCTFail("\(plan[0])") }
        XCTAssertEqual([first.name, second.name], [.asr, .asr])
        XCTAssertEqual(plan[1].at.timeIntervalSince(plan[0].at), 600)
        XCTAssertFalse(plan.contains { if case .prayer(let time) = $0.kind { return time.name != .asr } else { return false } })
    }

    func testTheEarlyNoticeComesBeforeTheMosquePraysAndTheCallWhenTheTimeBegins() throws {
        var lahore = prayer(remind: true)
        lahore.mosque[.dhuhr] = 13 * 60
        let plan = plan(ReminderSettings(prayers: [.dhuhr], minutesBefore: 20), lahore)
        guard case .prayer(let called) = plan[0].kind, case .beforePrayer(let time, 20) = plan[1].kind else { return XCTFail("\(plan[0])") }
        XCTAssertEqual(called, time)
        XCTAssertEqual(plan[0].at, time.at)
        XCTAssertEqual(plan[1].at, try XCTUnwrap(time.mosqueAt).addingTimeInterval(-1_200))
    }

    func testDailyRemindersRestAfterThreeAndStayAwayWhenNotNeeded() {
        let settings = ReminderSettings(daily: [.moment: 1_230])
        let all = plan(settings)
        XCTAssertEqual(all.count, ReminderPlan.mostUnanswered)
        XCTAssertEqual(all[1].at.timeIntervalSince(all[0].at), 86_400)
        XCTAssertEqual(all[0].at.timeIntervalSince(now), 10.5 * 3_600)
        let done = plan(settings, today: PracticeDay(hadMoment: true))
        XCTAssertEqual(done.first?.at, all[1].at, "seen today already")
        XCTAssertEqual(plan(ReminderSettings(daily: [.moment: 610])).first?.at.timeIntervalSince(now), 86_400 + 600, "just here")
    }

    func testFajrNeverHasTheAdhanOfTheOtherPrayers() {
        XCTAssertEqual(Reminder.sound(.fajr, .adhan), .chime)
        XCTAssertEqual(Reminder.sound(.isha, .adhan), .adhan)
        XCTAssertEqual(Reminder.sound(.fajr, .silent), .silent)
        XCTAssertEqual(Reminder.daily(ofID: "evening-12"), .evening)
        XCTAssertNil(Reminder.daily(ofID: "prayer-12"))
    }

    func testTheSettingsAreReadBackAsTheyWereWritten() throws {
        let settings = ReminderSettings(prayers: [.fajr], minutesBefore: 5, sound: .adhan, daily: [.evening: 1_000])
        XCTAssertEqual(try JSONDecoder().decode(ReminderSettings.self, from: JSONEncoder().encode(settings)), settings)
    }
}
