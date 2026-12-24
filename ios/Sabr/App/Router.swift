import SwiftUI

/// The four places in Sabr. Everything else is one step inside one of them.
enum Tab: Int, CaseIterable, Identifiable {
    case home, guarding, prayer, heart

    var id: Int { rawValue }
    var textKey: String {
        switch self {
        case .home: return "tab_home"
        case .guarding: return "tab_guard"
        case .prayer: return "tab_prayer"
        case .heart: return "tab_heart"
        }
    }
}

enum Page: Hashable {
    case settings, prayerSettings, qibla, city, tawbah, adhkar, journey, credits, calm
}

/// Where the user is: in one of the four places, or some steps further in.
@MainActor
final class Router: ObservableObject {
    @Published var tab: Tab = .home
    @Published private(set) var pages: [Page] = []
    @Published var isLookOpen = false
    private(set) var breathSince = 0.0

    var page: Page? { pages.last }

    func open(_ page: Page) {
        guard self.page != page else { return }
        if page == .calm { breathSince = CACurrentMediaTime() }
        pages.append(page)
    }

    func back() { if !pages.isEmpty { pages.removeLast() } }

    func goHome() {
        pages = []
        tab = .home
    }

    /// The light is chosen in front of the number it changes.
    func openLook() {
        goHome()
        isLookOpen = true
    }
}
