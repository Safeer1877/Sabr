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
        guard language == "en" else { return }
        try await places("duha", try phone(.duha))
        for other in [Light.asr, .maghrib, .isha, .ward, .lulu] { try await picture("home-\(other.rawValue)", try phone(other)) }
    }

    private func walk(_ language: String, _ light: Light) async throws {
        let memory = Memory(isAuthorized: true)
        try await picture("\(language)-1-welcome", everything(memory, light))

        let all = try phone(light)
        try await places(language, all)
        for (index, page) in [Page.settings, .prayerSettings, .city, .qibla, .tawbah, .adhkar, .journey, .calm].enumerated() {
            all.router.goHome()
            all.router.open(page)
            try await picture("\(language)-3-\(index)-\(page)", all)
        }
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
        all.journeys.saveIntention("To stand in prayer with a clean heart")
        for trigger in [Trigger.alone, .alone, .tired, .scrolling, .alone] { all.journeys.record(.overcame, trigger: trigger) }
        return all
    }

    private func everything(_ memory: Memory, _ light: Light) -> Everything {
        let appearance = AppearanceStore(defaults: memory.defaults)
        appearance.look.light = light
        let file = FileManager.default.temporaryDirectory.appending(path: "journey-\(UUID().uuidString)")
        return Everything(
            model: memory.open(), appearance: appearance,
            prayers: PrayerStore(defaults: memory.defaults, reminders: nil),
            journeys: JourneyStore(file: file, keys: memory.keys)
        )
    }

    private func picture(_ name: String, _ all: Everything) async throws {
        if shown !== all {
            shown = all
            let scene = try XCTUnwrap(UIApplication.shared.connectedScenes.compactMap { $0 as? UIWindowScene }.first)
            for other in scene.windows { other.isHidden = true }
            let window = UIWindow(windowScene: scene)
            window.rootViewController = UIHostingController(rootView: RootView(all))
            window.makeKeyAndVisible()
            self.window = window
        }
        try await Task.sleep(nanoseconds: 2_000_000_000)
        let wanted = Self.folder.appending(path: "\(name).wanted"), done = Self.folder.appending(path: "\(name).done")
        try Data().write(to: wanted)
        for _ in 0..<150 where !FileManager.default.fileExists(atPath: done.path) { try await Task.sleep(nanoseconds: 100_000_000) }
        XCTAssertTrue(FileManager.default.fileExists(atPath: done.path), "\(name) was not photographed")
    }
}
