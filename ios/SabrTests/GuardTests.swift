import Metal
import UIKit
import XCTest
@testable import Sabr

/// What the user meets when they turn focus on and off, from the button down to what iPhone is told.
@MainActor
final class ProtectionModelTests: XCTestCase {
    func testFocusTurnsOnOnlyWithScreenTimeAccess() async {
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
final class JourneyStoreTests: XCTestCase {
    func testTheJournalIsKeptAndCannotBeReadWithoutTheKey() throws {
        let file = FileManager.default.temporaryDirectory.appending(path: "journey-\(UUID().uuidString)")
        let keys = MemoryKeys()
        let store = JourneyStore(file: file, keys: keys)
        store.saveIntention("For the sake of Allah")
        store.record(.slipped, trigger: .tired)
        let onDisk = String(decoding: try Data(contentsOf: file), as: UTF8.self)
        XCTAssertFalse(onDisk.contains("Allah") || onDisk.contains("tired"))

        let reopened = JourneyStore(file: file, keys: keys)
        XCTAssertEqual(reopened.journey.intention, "For the sake of Allah")
        XCTAssertEqual(reopened.journey.moments.count, 1)
        XCTAssertEqual(JourneyStore(file: file, keys: MemoryKeys()).journey, Journey())

        reopened.erase()
        XCTAssertFalse(FileManager.default.fileExists(atPath: file.path))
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

    func testTheTypefaceIsThere() { XCTAssertNotNil(UIFont(name: "Alexandria-Regular", size: 16)) }

    func testTheWindowCanBePainted() throws {
        let device = try XCTUnwrap(MTLCreateSystemDefaultDevice())
        let url = try XCTUnwrap(Bundle.main.url(forResource: "shapes.bin", withExtension: nil))
        XCTAssertNotNil(WindowPainter(device: device, shapes: try Shapes.read(Data(contentsOf: url))))
    }
}
