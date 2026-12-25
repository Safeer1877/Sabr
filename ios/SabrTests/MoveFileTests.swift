import XCTest
@testable import Sabr

final class MoveFileTests: XCTestCase {
    /// Written by Sabr for Android. If it no longer opens, the two no longer understand each other.
    func testAFileFromAndroidOpens() throws {
        let file = try Shared.data("core/src/test/resources/move/preview-9.sabr")
        guard case .content(let text) = MoveFile.open(file, password: "sabr jamil 12") else { return XCTFail("It stayed shut") }
        XCTAssertEqual(Luggage(text), Packing.luggage)
    }

    func testItOpensOnlyWithThePasswordAndNobodyCanReadItFromOutside() throws {
        let text = Packing.luggage.text, file = try MoveFile.seal(text, password: "صبر جميل 12")
        XCTAssertEqual(MoveFile.open(file, password: " صبر جميل 12 "), .content(text))
        XCTAssertEqual(MoveFile.open(file, password: "another one"), .wrongPassword)
        XCTAssertNil(file.range(of: Data("practice".utf8)))
        XCTAssertNotEqual(try MoveFile.seal(text, password: "صبر جميل 12"), file)
    }

    func testAFileThatWasChangedOrIsNotFromSabrIsRefused() throws {
        let file = try MoveFile.seal("text", password: "password")
        for place in [12, file.count - 1] {
            var changed = file
            changed[place] &+= 1
            XCTAssertEqual(MoveFile.open(changed, password: "password"), .wrongPassword, "byte \(place)")
        }
        for other in [Data(), Data(count: 500), file.prefix(30)] { XCTAssertEqual(MoveFile.open(other, password: "password"), .unknown) }
        XCTAssertFalse(MoveFile.isLongEnough("  seven77  "))
        XCTAssertTrue(MoveFile.isLongEnough("eight888"))
    }
}

@MainActor
final class MoverTests: XCTestCase {
    private struct Phone {
        let model: ProtectionModel, practices: PracticeStore, journeys: JourneyStore, tastes: TasteStore, prayers: PrayerStore
        var mover: Mover { Mover(model: model, practices: practices, journeys: journeys, tastes: tastes, prayers: prayers) }
    }

    private func phone(days: Double) throws -> Phone {
        let memory = Memory(isAuthorized: true), folder = FileManager.default.temporaryDirectory
        try memory.saveFocus(days: days)
        func file<Value>(_ name: String) -> SealedFile<Value> {
            SealedFile(file: folder.appending(path: "\(name)-\(UUID().uuidString)"), keys: memory.keys)
        }
        return Phone(
            model: memory.open(), practices: PracticeStore(file("practice")), journeys: JourneyStore(file("journey")),
            tastes: TasteStore(file("taste")), prayers: PrayerStore(defaults: memory.defaults)
        )
    }

    func testEverythingComesToTheNewPhoneAndNothingOnItIsLost() async throws {
        let old = try phone(days: 99.5), new = try phone(days: 0.5)
        old.practices.change { $0 = $0.joined(Packing.luggage.practice) }
        old.journeys.change { $0 = $0.joined(Packing.luggage.journey) }
        old.tastes.change { $0.toggleLike(65) }
        old.prayers.save(try XCTUnwrap(Packing.luggage.prayer))
        await old.model.change { $0.cooldownMinutes = 30 }
        new.practices.change { $0.visit(20_009) }

        let file = try await old.mover.pack("sabr jamil 12")
        let wrong = await new.mover.open(file, "sabr jamil 13")
        XCTAssertEqual(wrong, .wrongPassword)
        XCTAssertEqual(new.practices.practice.days.count, 1)
        // Twice is the same as once.
        for _ in 0..<2 {
            let result = await new.mover.open(file, "sabr jamil 12")
            XCTAssertEqual(result, .joined)
            XCTAssertEqual(new.practices.practice.days.keys.sorted(), [20_000, 20_001, 20_009])
            XCTAssertEqual(new.journeys.journey, old.journeys.journey)
            XCTAssertEqual(new.tastes.taste.liked, [65])
            XCTAssertEqual(new.prayers.settings, old.prayers.settings)
            XCTAssertEqual(new.model.dayNumber, 100)
            XCTAssertEqual(new.model.starCount, old.model.starCount)
            XCTAssertEqual(new.model.settings.cooldownMinutes, 30)
            XCTAssertTrue(new.model.isOn)
        }
        let other = await new.mover.open(Data(count: 900), "sabr jamil 12")
        XCTAssertEqual(other, .unknown)
    }
}
