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
    /// How large the phone's letters are set, if not as usual.
    private var letters: UIContentSizeCategory?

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
        for step in [WelcomePage.Step.hello, .hopes, .city, .firstDay] {
            try await picture("\(language)-1-\(step.rawValue)-\(step)", everything(memory, light), welcome: step)
        }

        // Whoever turns protection on for the first time.
        let new = everything(Memory(), light)
        await new.model.welcome()
        try await picture("\(language)-1-4-home", new)
        new.router.open(.settings)
        try await picture("\(language)-1-5-settings", new)
        new.router.open(.guarding)
        try await picture("\(language)-1-6-protect", new)
        new.router.open(.allowing(minutes: 7))
        try await picture("\(language)-1-7-allow", new)

        let all = try phone(light)
        try await places(language, all)
        let pages: [(String, Page)] = [
            ("settings", .settings), ("prayers", .prayerSettings), ("city", .city(forReminders: false)), ("qibla", .qibla),
            ("reminders", .reminders), ("tawbah", .tawbah), ("adhkar", .adhkar), ("beads", .beads), ("dhikr", .dhikr), ("diary", .journey),
            ("moment", .moment), ("reader", .reader(nil)), ("find", .find), ("way", .way), ("guard", .guarding),
            ("feed", .feed), ("ask", .ask), ("kept", .kept(.ayah)), ("mosque", .mosque), ("translations", .translations),
            ("reciters", .reciters), ("calm", .calm), ("years", .years), ("move", .move),
        ]
        // A simulated iPad paints so slowly that a few pages have to stand for all.
        let isPad = UIDevice.current.userInterfaceIdiom == .pad
        for (index, page) in pages.enumerated() where !isPad || index % 5 == 0 {
            all.router.goHome()
            all.router.open(page.1)
            try await picture("\(language)-3-\(String(format: "%02d", index))-\(page.0)", all)
        }
        try await feed(language, all)
        try save(.days(1_204, Say.count("years_picture", 1_204)), .story, "\(language)-6-share-days")
        let book = try XCTUnwrap(all.reader.book), throne = 262
        let ayah = Shareable.ayah(
            book.quran.words(throne), meaning: book.meaning?[throne].text, place: book.quran.place(throne), credit: book.credit,
            look: PictureLook(kind: .night, seed: 7)
        )
        for shape in PictureShape.allCases { try save(ayah, shape, "\(language)-6-share-ayah-\(shape)") }
        all.router.goHome()
        all.router.open(.reader(throne))
        all.router.share(ayah)
        try await picture("\(language)-6-share-sheet", all)
        all.router.isSharing = false
        all.reader.look.translation = ReaderLook.none
        all.router.goHome()
        all.router.open(.reader(1))
        try await picture("\(language)-3-reader-arabic", all)
        all.router.goHome()
        all.router.openLook()
        try await picture("\(language)-4-look", all)
        all.router.isLookOpen = false
        await all.model.change { $0.isOn = false }
        XCTAssertTrue(all.model.isOn, "Turning protection off must wait")
        try await picture("\(language)-5-countdown", all)
        if !isPad { try await largeLetters(language, light) }
    }

    /// For whoever has set the phone to large letters, nothing may be cut off or covered.
    private func largeLetters(_ language: String, _ light: Light) async throws {
        let all = try phone(light)
        letters = .accessibilityMedium
        for tab in Tab.allCases {
            all.router.tab = tab
            try await picture("\(language)-7-large-\(tab)", all)
        }
        for (name, page) in [("years", Page.years), ("move", .move), ("moment", .moment), ("beads", .beads), ("adhkar", .adhkar), ("reader", .reader(nil))] {
            all.router.goHome()
            all.router.open(page)
            try await picture("\(language)-7-large-\(name)", all)
        }
        letters = nil
    }

    /// The feed for two chosen needs, further down each time, so that different scenes are seen.
    private func feed(_ language: String, _ all: Everything) async throws {
        all.router.goHome()
        all.feed.needs = ["patience", "paradise"]
        all.router.tab = .hadith
        try await picture("\(language)-2-hadith-chosen", all)
        all.feed.open(language)
        all.router.open(.feed)
        try await picture("\(language)-3-feed-chosen", all)
        // The picture above was taken two seconds after the feed was opened. By then it has to be there.
        let cards = try XCTUnwrap(all.feed.feed, "The feed is still loading").cards
        XCTAssertGreaterThan(cards.count, 2)
        for (index, card) in cards.prefix(2).enumerated() {
            let feed = try XCTUnwrap(all.feed.feed), hadith = try XCTUnwrap(feed.hadiths[card.id])
            let what = Shareable.hadith(hadith, sign: card.subject, look: PictureLook(kind: feed.scenes[index], seed: card.id))
            for shape in PictureShape.allCases { try save(what, shape, "\(language)-6-share-\(index)-\(shape)") }
        }
        all.feed.needs = []
    }

    private func save(_ what: Shareable, _ shape: PictureShape, _ name: String) throws {
        let painted = try XCTUnwrap(what.paint(what.look, shape, isFull: true, original: nil).first?.pngData())
        try painted.write(to: Self.folder.appending(path: "\(name).png"))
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
            for day in (0...23).filter({ $0 != 3 }) { practice.visit(Day.today - day) }
            for page in 1...48 { practice.readPage(page, of: Quran.pages) }
            practice.lastAyah = 262
            practice.toggleSaved(.ayah, 262, at: Date())
            practice.pageGoal = 4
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
            tastes: TasteStore(SealedFile(file: folder.appending(path: "taste-\(UUID().uuidString)"), keys: memory.keys)),
            reminders: ReminderStore(defaults: memory.defaults, centre: nil), reader: ReaderStore(defaults: memory.defaults),
            bed: BedPlayer(defaults: memory.defaults), router: Router()
        )
    }

    private func picture(_ name: String, _ all: Everything, welcome step: WelcomePage.Step = .hello) async throws {
        if shown !== all {
            shown = all
            let scene = try XCTUnwrap(UIApplication.shared.connectedScenes.compactMap { $0 as? UIWindowScene }.first)
            for other in scene.windows { other.isHidden = true }
            let window = UIWindow(windowScene: scene)
            let sabr = UIHostingController(rootView: Speaking { RootView(all, welcome: step) }.environment(\.scenePhase, .active)), phone = UIViewController()
            phone.addChild(sabr)
            phone.setOverrideTraitCollection(letters.map { UITraitCollection(preferredContentSizeCategory: $0) }, forChild: sabr)
            sabr.view.frame = phone.view.bounds
            sabr.view.autoresizingMask = [.flexibleWidth, .flexibleHeight]
            phone.view.addSubview(sabr.view)
            sabr.didMove(toParent: phone)
            window.rootViewController = phone
            window.makeKeyAndVisible()
            self.window = window
        }
        try await Task.sleep(nanoseconds: 2_000_000_000)
        let wanted = Self.folder.appending(path: "\(name).wanted"), done = Self.folder.appending(path: "\(name).done")
        try Data().write(to: wanted)
        for _ in 0..<3_600 where !FileManager.default.fileExists(atPath: done.path) { try await Task.sleep(nanoseconds: 100_000_000) }
        XCTAssertTrue(FileManager.default.fileExists(atPath: done.path), "\(name) was not photographed")
    }
}
