import Metal
import UIKit
import XCTest
@testable import Sabr

/// What the user meets when they turn focus on and off, from the button down to what iPhone is told.
@MainActor
final class ProtectionModelTests: XCTestCase {
    func testProtectionTurnsOnOnlyWithScreenTimeAccess() async {
        let memory = Memory()
        memory.shields.willAllow = false
        let model = memory.open()
        XCTAssertFalse(model.isOnboarded)
        await model.turnOn()
        XCTAssertFalse(model.isOnboarded)
        XCTAssertTrue(model.wasDeclined)

        memory.shields.willAllow = true
        await model.turnOn()
        XCTAssertTrue(model.isOnboarded && model.isOn && !model.wasDeclined)
        XCTAssertEqual(memory.shields.applied.last?.isOn, true)
        XCTAssertEqual(model.starCount, 1)
    }

    func testStrongerIsInstantAndWeakerWaitsForTheWholeCountdown() async throws {
        let memory = Memory(isAuthorized: true)
        try memory.saveFocus(days: 3)
        let model = memory.open()
        await model.change { $0.useFamilyDNS = true }
        XCTAssertTrue(model.settings.useFamilyDNS && !model.isCoolingDown)

        await model.change { $0.isOn = false }
        XCTAssertTrue(model.isOn && model.isCoolingDown && model.pendingTurnsOff)
        XCTAssertEqual(model.secondsLeft, 420)
        memory.clock.pass(minutes: 6.9)
        await model.confirmCooldown()
        XCTAssertTrue(model.isOn && model.isCoolingDown)
        XCTAssertEqual(memory.shields.applied.last?.isOn, true)

        memory.clock.pass(minutes: 0.2)
        await model.confirmCooldown()
        XCTAssertFalse(model.isOn || model.isCoolingDown)
        XCTAssertEqual(memory.shields.applied.last?.isOn, false)
        XCTAssertEqual(model.starCount, 4, "The stars that were earned stay")
    }

    func testClosingSabrEndsTheCountdown() async throws {
        let memory = Memory(isAuthorized: true)
        try memory.saveFocus(days: 3)
        await memory.open().change { $0.isOn = false }
        memory.clock.pass(minutes: 30)
        let reopened = memory.open()
        XCTAssertFalse(reopened.isCoolingDown)
        await reopened.confirmCooldown()
        XCTAssertTrue(reopened.isOn)
    }

    func testForgedSettingsFallBackToTheStrongest() async throws {
        let memory = Memory(isAuthorized: true)
        try memory.saveFocus(days: 3)
        memory.keys.key = nil
        let model = memory.open()
        XCTAssertTrue(model.isTampered && model.isOnboarded && model.isOn)
        XCTAssertEqual(model.settings.cooldownMinutes, 60)
        await model.refresh()
        XCTAssertEqual(memory.shields.applied.last?.isOn, true)
    }

    func testTheFirstTimeSetsTheWaitAndNothingElseCanShortenIt() async {
        let memory = Memory()
        let model = memory.open()
        await model.turnOn(waiting: 23)
        XCTAssertEqual(model.settings.cooldownMinutes, 23)
        await model.turnOn(waiting: 7)
        XCTAssertEqual(model.settings.cooldownMinutes, 23)
        await model.change { $0.cooldownMinutes = 7 }
        XCTAssertTrue(model.isCoolingDown)
        XCTAssertEqual(model.settings.cooldownMinutes, 23)
    }

    func testTheWelcomeAsksForNothingAndProtectionWaitsInTheSettings() async {
        let memory = Memory()
        let model = memory.open()
        await model.welcome()
        XCTAssertTrue(model.isOnboarded)
        XCTAssertFalse(model.isOn || model.settings.hasBegun || model.needsUser)
        XCTAssertEqual(memory.shields.applied.last?.isOn, false)

        memory.shields.willAllow = false
        await model.turnOn(waiting: 23)
        XCTAssertTrue(model.wasDeclined && !model.settings.hasBegun)
        memory.shields.willAllow = true
        await model.turnOn(waiting: 23)
        XCTAssertTrue(model.isOn && model.settings.hasBegun)
        XCTAssertEqual(model.dayNumber, 1)
        XCTAssertEqual(model.settings.cooldownMinutes, 23)
        // Turned off is not the same as never begun.
        await model.welcome()
        XCTAssertTrue(model.isOn)
    }

    /// The settings were lost, but iPhone still lets Sabr filter: it must not stop guarding in silence.
    func testAPhoneThatWasGuardedStaysGuarded() async {
        let memory = Memory(isAuthorized: true)
        let model = memory.open()
        await model.welcome()
        XCTAssertTrue(model.isOn && !model.isAccessMissing)
        XCTAssertEqual(memory.shields.applied.last?.isOn, true)
    }

    func testAskingForAccessAgainKeepsTheDays() async throws {
        let memory = Memory()
        try memory.saveFocus(days: 22.5)
        let model = memory.open()
        await model.refresh()
        XCTAssertTrue(model.isAccessMissing, "The user must be told that nothing is filtered")
        await model.turnOn()
        XCTAssertFalse(model.isAccessMissing)
        XCTAssertEqual(model.dayNumber, 23)
    }
}

@MainActor
final class InTurnTests: XCTestCase {
    func testAnOlderAndSlowerWishNeverArrivesLast() async {
        let turns = InTurn()
        var wanted = "weaker", hasBegun = false, told: [String] = []
        let older = Task {
            await turns.run {
                hasBegun = true
                let wish = wanted
                try? await Task.sleep(nanoseconds: 200_000_000)
                told.append(wish)
            }
        }
        while !hasBegun { await Task.yield() }
        wanted = "stronger"
        await turns.run { told.append(wanted) }
        await older.value
        XCTAssertEqual(told, ["weaker", "stronger"])
    }
}

@MainActor
final class JourneyStoreTests: XCTestCase {
    func testTheJournalIsKeptAndCannotBeReadWithoutTheKey() throws {
        let file = FileManager.default.temporaryDirectory.appending(path: "journey-\(UUID().uuidString)")
        let keys = MemoryKeys()
        let store = JourneyStore(SealedFile(file: file, keys: keys))
        store.change { $0.begin(with: "For the sake of Allah") }
        store.record(.slipped, trigger: .tired)
        let onDisk = String(decoding: try Data(contentsOf: file), as: UTF8.self)
        XCTAssertFalse(onDisk.contains("Allah") || onDisk.contains("tired"))

        let reopened = JourneyStore(SealedFile(file: file, keys: keys))
        XCTAssertEqual(reopened.journey.intention, "For the sake of Allah")
        XCTAssertEqual(reopened.journey.moments.count, 1)
        XCTAssertEqual(JourneyStore(SealedFile(file: file, keys: MemoryKeys())).journey, Journey())

        reopened.erase()
        XCTAssertFalse(FileManager.default.fileExists(atPath: file.path))
    }

    func testADiaryThatCannotBeReadYetIsNeverWrittenOver() {
        let file = FileManager.default.temporaryDirectory.appending(path: "journey-\(UUID().uuidString)")
        let keys = MemoryKeys()
        JourneyStore(SealedFile(file: file, keys: keys)).change { $0.begin(with: "For the sake of Allah") }

        keys.isLocked = true
        let early = JourneyStore(SealedFile(file: file, keys: keys))
        early.record(.overcame)
        XCTAssertEqual(early.journey.intention, "")

        keys.isLocked = false
        early.wake()
        XCTAssertEqual(early.journey.intention, "For the sake of Allah")
        XCTAssertEqual(early.journey.moments.count, 1)
        let reopened = JourneyStore(SealedFile(file: file, keys: keys))
        XCTAssertEqual(reopened.journey, early.journey)
    }

    func testFocusIsReadAgainAfterTheFirstUnlock() async throws {
        let memory = Memory(isAuthorized: true)
        try memory.saveFocus(days: 22)
        memory.keys.isLocked = true
        let model = memory.open()
        XCTAssertTrue(model.isOn, "What cannot be read counts as on")
        memory.keys.isLocked = false
        await model.refresh()
        XCTAssertFalse(model.isTampered)
        XCTAssertEqual(model.dayNumber, 23)
    }
}

@MainActor
final class PracticeStoreTests: XCTestCase {
    func testBeadsAreCountedAndKept() {
        let file = FileManager.default.temporaryDirectory.appending(path: "practice-\(UUID().uuidString)")
        let keys = MemoryKeys()
        let store = PracticeStore(SealedFile(file: file, keys: keys))
        for _ in 0..<33 { store.nextBead(.bundled) }
        XCTAssertTrue(store.practice.beads.isRoundDone)
        XCTAssertEqual(store.today.dhikrCount, 33)
        store.nextBead(.bundled)
        XCTAssertEqual(store.practice.beads.remembrance, 1)
        store.save()
        XCTAssertEqual(PracticeStore(SealedFile(file: file, keys: keys)).today.dhikrCount, 34)
    }
}

/// Every book is read from the app itself, just as on the user's phone.
@MainActor
final class LibraryTests: XCTestCase {
    func testTheBooksAreAllThere() async throws {
        let books = BookLibrary()
        let opened = await books.quran()
        let quran = try XCTUnwrap(opened)
        XCTAssertEqual(quran.reference(262), "2:255")
        for key in ["english_saheeh", "urdu_junagarhi", BookLibrary.explanation] {
            let translation = await books.translation(key)
            XCTAssertNotNil(translation, key)
        }
        for language in ["en", "ar", "ur"] {
            let found = await books.hadiths(language).all
            XCTAssertGreaterThan(found.count, 1_000, language)
            let lesson = await books.lesson(language, id: try XCTUnwrap(found.first).id)
            XCTAssertNotNil(lesson, language)
            let cards = await books.cards(20_000, hardest: .alone, language)
            XCTAssertEqual(cards.count, DailyCards.count, language)
        }
        XCTAssertGreaterThan(BookLibrary.offered.count, 50)
    }

    func testTheReaderRemembersHowTheUserLikesToRead() async {
        let memory = Memory()
        let reader = ReaderStore(defaults: memory.defaults)
        await reader.open()
        XCTAssertNotNil(reader.book)
        reader.look.size = 3
        reader.look.translation = ReaderLook.none
        await reader.open()
        XCTAssertNil(reader.book?.translation)
        XCTAssertEqual(ReaderStore(defaults: memory.defaults).look, reader.look)
    }
}

/// What is packed into the app itself, so a forgotten file shows here and not on someone's phone.
final class BundleTests: XCTestCase {
    func testTheTextsThatComeWithSabrAreThere() {
        let library = ReflectionLibrary.bundled
        XCTAssertGreaterThan(library.verses.count, 10)
        XCTAssertGreaterThan(library.remembrances.count, 3)
        XCTAssertTrue(library.adhkar.contains { $0.isForMorning } && library.adhkar.contains { $0.isForEvening })
        XCTAssertFalse(library.verses.contains { $0.arabic.isEmpty || $0.meaning.english.isEmpty || $0.meaning.urdu.isEmpty })
        XCTAssertGreaterThan(CityDirectory(bundledText("cities.tsv")).count, 20_000)
        XCTAssertNotNil(Magnetism(bundledText("magnetism.cof")))
        XCTAssertTrue(bundledText("credits.txt").contains("Tanzil"))
    }

    func testRowsSkipCommentsAndBrokenLines() {
        let rows = ReflectionLibrary.rows("# comment\n2:153\tArabic\tMeaning\nbad line\n", fields: 3)
        XCTAssertEqual(rows, [["2:153", "Arabic", "Meaning"]])
    }

    func testSabrSpeaksThreeLanguages() throws {
        for language in ["en", "ar", "ur"] {
            let path = try XCTUnwrap(Bundle.main.path(forResource: language, ofType: "lproj"), language)
            let text = try XCTUnwrap(Bundle(path: path)).localizedString(forKey: "content_language", value: nil, table: nil)
            XCTAssertEqual(text, language)
        }
    }

    func testTheTypefacesAreThere() {
        XCTAssertNotNil(UIFont(name: "Alexandria-Regular", size: 16))
        XCTAssertNotNil(UIFont(name: "AmiriQuran-Regular", size: 16))
    }

    func testTheSoundsAreThere() {
        for sound in ["chime", "adhan"] { XCTAssertNotNil(Bundle.main.url(forResource: sound, withExtension: "caf"), sound) }
    }

    func testTheWindowCanBePainted() throws {
        let device = try XCTUnwrap(MTLCreateSystemDefaultDevice())
        let url = try XCTUnwrap(Bundle.main.url(forResource: "shapes.bin", withExtension: nil))
        XCTAssertNotNil(WindowPainter(device: device, shapes: try Shapes.read(Data(contentsOf: url))))
    }
}
