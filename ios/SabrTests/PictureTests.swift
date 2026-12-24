import SwiftUI
import XCTest
@testable import Sabr

/// Walks through Sabr and stops at every screen for scripts/ios-ci.sh to photograph the simulator, so
/// that the pictures show what the phone's own graphics chip paints. Only this test holds the made-up
/// phone it walks through; the app itself has no way to skip anything.
@MainActor
final class PictureTests: XCTestCase {
    private static let folder = URL(fileURLWithPath: "/tmp/sabr-pictures")
    private var window: UIWindow?
    private var shown: Everything?

    func testEveryScreen() async throws {
        try XCTSkipUnless(FileManager.default.fileExists(atPath: Self.folder.path), "Nobody is waiting for pictures")
        let language = Say.text("content_language")
        let light = ["ar": Light.maghrib, "ur": .isha][language] ?? .fajr
        try await walk(language, light)
        guard language == "en", UIDevice.current.userInterfaceIdiom == .phone else { return }
        try await places("duha", try phone(.duha))
        for other in [Light.asr, .maghrib, .isha, .ward, .lulu] { try await picture("home-\(other.rawValue)", try phone(other)) }
    }

    private func walk(_ language: String, _ light: Light) async throws {
        let memory = Memory(isAuthorized: true)
        for step in [WelcomePage.Step.hello, .wishes, .wait, .reminders, .turnOn] {
            try await picture("\(language)-1-\(step.rawValue)-\(step)", everything(memory, light), welcome: step)
        }

        let all = try phone(light)
        try await places(language, all)
        let pages: [(String, Page)] = [
            ("settings", .settings), ("prayers", .prayerSettings), ("city", .city(forReminders: false)), ("qibla", .qibla),
            ("reminders", .reminders), ("tawbah", .tawbah), ("adhkar", .adhkar), ("dhikr", .dhikr), ("diary", .journey),
            ("moment", .moment), ("reader", .reader(nil)), ("find", .find(.ayah)), ("hadith", .find(.hadith)), ("kept", .kept),
            ("translations", .translations), ("reciters", .reciters), ("calm", .calm),
        ]
        // A simulated iPad paints so slowly that a few pages have to stand for all.
        let isPad = UIDevice.current.userInterfaceIdiom == .pad
        for (index, page) in pages.enumerated() where !isPad || index % 5 == 0 {
            all.router.goHome()
            all.router.open(page.1)
            try await picture("\(language)-3-\(String(format: "%02d", index))-\(page.0)", all)
        }
        all.reader.look.translation = ReaderLook.none
        all.router.goHome()
        all.router.open(.reader(1))
        try await picture("\(language)-3-reader-arabic", all)
        all.router.goHome()
        all.router.openLook()
        try await picture("\(language)-4-look", all)
        all.router.isLookOpen = false
        await all.model.change { $0.isOn = false }
        XCTAssertTrue(all.model.isOn, "Turning focus off must wait")
        try await picture("\(language)-5-countdown", all)
    }

    private func places(_ name: String, _ all: Everything) async throws {
        for tab in Tab.allCases {
            all.router.goHome()
            all.router.tab = tab
            try await picture("\(name)-2-\(tab)", all)
        }
    }

    /// A phone on its twenty-third day.
    private func phone(_ light: Light) throws -> Everything {
        let memory = Memory(isAuthorized: true)
        try memory.saveFocus(days: 22.5)
        let all = everything(memory, light)
        all.appearance.lastSeenDay = 23
        let city = try XCTUnwrap(CityDirectory(bundledText("cities.tsv")).search("Karachi").first)
        all.prayers.pick(city)
        all.prayers.remind(true)
        all.journeys.change {
            $0.begin(with: "To stand in prayer with a clean heart")
            for (days, mood) in [(9, Mood.heavy), (7, .calm), (5, .low), (3, .good), (1, .light)] {
                $0.write(DiaryEntry(at: Date().addingTimeInterval(Double(-days) * 86_400), mood: mood, text: "I walked home and called my mother."))
            }
        }
        all.practices.change { practice in
            for day in [0, 1, 2, 4, 5] { practice.visit(Day.today - day) }
            for page in 1...48 { practice.readPage(page, of: Quran.pages) }
            practice.lastAyah = 262
            practice.toggleSaved(.ayah, 262, at: Date())
        }
        for _ in 0..<12 { all.practices.nextBead(.bundled) }
        for trigger in [Trigger.alone, .alone, .tired, .scrolling, .alone] { all.journeys.record(.overcame, trigger: trigger) }
        return all
    }

    private func everything(_ memory: Memory, _ light: Light) -> Everything {
        let appearance = AppearanceStore(defaults: memory.defaults)
        appearance.look.light = light
        let folder = FileManager.default.temporaryDirectory
        return Everything(
            model: memory.open(), appearance: appearance, prayers: PrayerStore(defaults: memory.defaults),
            journeys: JourneyStore(SealedFile(file: folder.appending(path: "journey-\(UUID().uuidString)"), keys: memory.keys)),
            practices: PracticeStore(SealedFile(file: folder.appending(path: "practice-\(UUID().uuidString)"), keys: memory.keys)),
            reminders: ReminderStore(defaults: memory.defaults, centre: nil), reader: ReaderStore(defaults: memory.defaults),
            router: Router()
        )
    }

    private func picture(_ name: String, _ all: Everything, welcome step: WelcomePage.Step = .hello) async throws {
        if shown !== all {
            shown = all
            let scene = try XCTUnwrap(UIApplication.shared.connectedScenes.compactMap { $0 as? UIWindowScene }.first)
            for other in scene.windows { other.isHidden = true }
            let window = UIWindow(windowScene: scene)
            window.rootViewController = UIHostingController(rootView: RootView(all, welcome: step))
            window.makeKeyAndVisible()
            self.window = window
        }
        try await Task.sleep(nanoseconds: 2_000_000_000)
        let wanted = Self.folder.appending(path: "\(name).wanted"), done = Self.folder.appending(path: "\(name).done")
        try Data().write(to: wanted)
        for _ in 0..<900 where !FileManager.default.fileExists(atPath: done.path) { try await Task.sleep(nanoseconds: 100_000_000) }
        XCTAssertTrue(FileManager.default.fileExists(atPath: done.path), "\(name) was not photographed")
    }
}
