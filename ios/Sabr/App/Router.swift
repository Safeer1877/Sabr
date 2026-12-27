import SwiftUI

/// The five places in Sabr. Everything else is one step inside one of them.
enum Tab: Int, CaseIterable, Identifiable {
    case home, prayer, quran, hadith, heart

    var id: Int { rawValue }
    var textKey: String {
        switch self {
        case .home: return "tab_home"
        case .prayer: return "tab_prayer"
        case .quran: return "tab_quran"
        case .hadith: return "tab_hadith"
        case .heart: return "tab_heart"
        }
    }
}

enum Page: Hashable {
    case settings, credits, calm, guarding
    /// The one question iPhone asks before it lets Sabr filter.
    case allowing(minutes: Int)
    case reminders, prayerSettings, mosque, qibla
    /// Whoever switched prayer reminders on without a city chooses it first, and then they are on.
    case city(forReminders: Bool)
    case tawbah, adhkar, beads, dhikr, journey, moment, years, move
    /// At an ayah, or where the user stopped.
    case reader(Int?)
    case find, way, translations, reciters
    /// What the Prophet, peace be upon him, said about something, asked for in the user's own words.
    case ask, feed
    case kept(Saved.Kind)
}

/// Where the user is: in one of the five places, or some steps further in.
@MainActor
final class Router: ObservableObject {
    @Published var tab: Tab = .home
    @Published private(set) var pages: [Page] = []
    @Published var isLookOpen = false
    /// What is being shared, in front of whichever page is open. It stays while its sheet goes down.
    @Published private(set) var shared: Shareable?
    @Published var isSharing = false
    private(set) var breathSince = 0.0

    var page: Page? { pages.last }

    func open(_ page: Page) {
        guard self.page != page else { return }
        if page == .calm { breathSince = CACurrentMediaTime() }
        pages.append(page)
    }

    func share(_ what: Shareable) {
        shared = what
        isSharing = true
    }

    func back() { if !pages.isEmpty { pages.removeLast() } }

    func go(to place: Tab) {
        pages = []
        tab = place
    }

    /// From the list of what can be said to the beads, which are often where the user came from.
    func openBeads() { pages = pages.filter { ![.dhikr, .beads].contains($0) } + [.beads] }

    func goHome() { go(to: .home) }

    /// The light is chosen in front of the number it changes.
    func openLook() {
        goHome()
        isLookOpen = true
    }

    /// Where a reminder leads that was tapped.
    func answer(_ reminder: DailyReminder) {
        go(to: reminder == .moment ? .home : .heart)
        open(reminder == .moment ? .moment : .adhkar)
    }
}
