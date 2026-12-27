import SwiftUI

/// One of the five places.
struct PlaceView: View {
    let tab: Tab

    var body: some View {
        switch tab {
        case .home: HomePage()
        case .prayer: PrayerPage()
        case .quran: QuranPage()
        case .hadith: HadithPage()
        case .heart: HeartPage()
        }
    }
}

/// Every page that is one step inside a place. It can also be drawn back from the edge of the screen.
struct PageView: View {
    private static let far: CGFloat = 90

    let page: Page
    @EnvironmentObject private var model: ProtectionModel
    @EnvironmentObject private var router: Router
    @Environment(\.layoutDirection) private var direction
    @GestureState private var pulled: CGFloat = 0

    var body: some View {
        content
            .offset(x: direction == .rightToLeft ? -pulled : pulled)
            .opacity(Double(1 - pulled / 600))
            .animation(.spring(response: 0.3), value: pulled == 0)
            .overlay(alignment: .leading) {
                Color.clear.frame(width: isReadFromEdge ? 0 : 22).contentShape(Rectangle()).gesture(pull).accessibilityHidden(true)
            }
            .accessibilityAction(.escape) { router.back() }
    }

    /// Where the user's own language begins on the right, a thumb that sets out there to lead the light would
    /// close the book instead.
    private var isReadFromEdge: Bool {
        if case .reader = page { return direction == .rightToLeft }
        return false
    }

    @ViewBuilder private var content: some View {
        switch page {
        case .settings: SettingsPage()
        case .credits: CreditsPage()
        case .calm: CalmPage()
        case .guarding:
            // Whoever never turned protection on is led through it first.
            if model.settings.hasBegun { GuardPage().transition(.opacity) } else { ProtectPage().transition(.opacity) }
        case .allowing(let minutes): AllowPage(minutes: minutes)
        case .reminders: RemindersPage()
        case .prayerSettings: PrayerSettingsPage()
        case .mosque: MosquePage()
        case .qibla: QiblaPage()
        case .city(let forReminders): CityPage(isForReminders: forReminders)
        case .tawbah: TawbahPage()
        case .adhkar: AdhkarPage()
        case .beads: BeadsPage()
        case .dhikr: DhikrPage()
        case .journey: DiaryPage()
        case .moment: MomentPage()
        case .years: YearsPage()
        case .move: MovePage()
        case .reader(let ayah): ReaderPage(startAt: ayah)
        case .find: FindPage()
        case .way: WayPage()
        case .ask: AskPage()
        case .feed: FeedPage()
        case .kept(let kind): KeptPage(kind: kind)
        case .translations: TranslationsPage()
        case .reciters: RecitersPage()
        }
    }

    private var pull: some Gesture {
        DragGesture(minimumDistance: 6, coordinateSpace: .global)
            .updating($pulled) { finger, pulled, _ in pulled = max(0, inward(finger.translation.width)) }
            .onEnded { finger in if inward(finger.predictedEndTranslation.width) > Self.far { router.back() } }
    }

    private func inward(_ width: CGFloat) -> CGFloat { direction == .rightToLeft ? -width : width }
}

/// The name of the place, and from everywhere the way to the settings.
struct TopBar: View {
    @ObservedObject var position: PlacePosition
    @EnvironmentObject private var model: ProtectionModel
    @EnvironmentObject private var router: Router
    @Environment(\.windowColors) private var colors

    var body: some View {
        HStack(spacing: 0) {
            Text(title)
                .type(.titleMedium)
                .lineLimit(1)
                .accessibilityAddTraits(.isHeader)
                .id(title)
                .transition(.opacity)
                .frame(maxWidth: .infinity, alignment: .leading)
            Button {
                Touch.tap()
                router.open(.settings)
            } label: {
                Image(systemName: "gearshape.fill")
                    .font(.system(size: 21, weight: .semibold))
                    .frame(width: 48, height: 48)
                    .overlay(alignment: .topTrailing) { if model.needsUser { NeedsYou().padding(6) } }
                    .contentShape(Rectangle())
            }
            .accessibilityLabel(Say.text(model.needsUser ? "settings_needs_you" : "settings_title"))
        }
        .buttonStyle(PressDepth())
        .foregroundColor(colors.ink)
        .dynamicTypeSize(...DynamicTypeSize.accessibility1)
        .animation(.easeOut(duration: 0.25), value: title)
        .padding(.leading, Spacing.lg)
        .padding(.trailing, Spacing.sm)
        .padding(.top, Spacing.sm)
    }

    private var title: String {
        let tab = position.nearest
        return Say.text(tab == .home ? "home_greeting" : tab.textKey)
    }
}

/// A small light at the gear, only while something in the settings needs the user.
private struct NeedsYou: View {
    @Environment(\.windowColors) private var colors

    var body: some View {
        Canvas { context, size in
            Ball.draw(in: context, at: CGPoint(x: size.width / 2, y: size.height / 2), radius: 5, lit: 1, colors: colors)
        }
        .frame(width: 16, height: 16)
        .accessibilityHidden(true)
    }
}

/// A page below one of the five objects, between the title and the horizon. It must end there, not run
/// on behind them: whoever jumps to a button with VoiceOver would otherwise find it covered.
struct PlacePage<Content: View, Foot: View>: View {
    private static var fadeBottom: CGFloat { 60 }

    let tab: Tab
    /// The page is as high as the screen, and its last part stands at the bottom.
    var fills = false
    @ViewBuilder let content: () -> Content
    /// Stands above the horizon, however far the page has been scrolled.
    @ViewBuilder let foot: () -> Foot
    @EnvironmentObject private var stage: WindowStage
    @Environment(\.room) private var room
    @State private var footHeight: CGFloat = 0

    var body: some View {
        let height = max(0, room.size.height - room.placeTop - room.bottom - HorizonBar.height - footHeight)
        VStack(spacing: 0) {
            words(height)
            foot()
                .frame(maxWidth: Spacing.widest)
                .underWater(stage)
                .onHeight { footHeight = $0 }
        }
        .padding(.top, room.placeTop)
        .padding(.bottom, room.bottom + HorizonBar.height)
    }

    private func words(_ height: CGFloat) -> some View {
        ScrollView(showsIndicators: false) {
            VStack(alignment: .leading, spacing: 0, content: content)
                .padding(.bottom, fills ? 0 : Self.fadeBottom)
                .frame(maxWidth: Spacing.widest, minHeight: fills ? height : 0, alignment: .top)
                .frame(maxWidth: .infinity)
                .onScroll { [stage, tab] in stage.scrolls[tab.rawValue] = $0 }
        }
        .coordinateSpace(name: "page")
        .stillIfItFits()
        .mask(EdgeFade(top: 42, bottom: fills ? Spacing.sm : Self.fadeBottom))
        .frame(height: height)
    }
}

extension PlacePage where Foot == EmptyView {
    init(tab: Tab, fills: Bool = false, @ViewBuilder content: @escaping () -> Content) {
        self.init(tab: tab, fills: fills, content: content) { EmptyView() }
    }
}
