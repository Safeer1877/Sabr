import SwiftUI

/// The window, and in front of it whichever screen is open.
struct RootView: View {
    private static let needleShare: CGFloat = 0.4
    private static let rollAfter: UInt64 = 700_000_000

    private let all: Everything
    private let firstStep: WelcomePage.Step
    @ObservedObject private var model: ProtectionModel
    @ObservedObject private var appearance: AppearanceStore
    @ObservedObject private var prayers: PrayerStore
    @ObservedObject private var practices: PracticeStore
    @ObservedObject private var reminders: ReminderStore
    @ObservedObject private var router: Router
    @Environment(\.scenePhase) private var phase
    @Environment(\.layoutDirection) private var direction
    @Environment(\.accessibilityReduceMotion) private var isStill
    @State private var isSavingPower = ProcessInfo.processInfo.isLowPowerModeEnabled
    @State private var room = Room()
    @State private var shownDay: Int?
    @ScaledMetric(relativeTo: .body) private var letters: CGFloat = 1

    private let minute = Timer.publish(every: 10, on: .main, in: .common).autoconnect()
    private let power = NotificationCenter.default.publisher(for: .NSProcessInfoPowerStateDidChange)

    init(_ all: Everything, welcome step: WelcomePage.Step = .hello) {
        self.all = all
        firstStep = step
        model = all.model
        appearance = all.appearance
        prayers = all.prayers
        practices = all.practices
        reminders = all.reminders
        router = all.router
    }

    var body: some View {
        ZStack(alignment: .top) {
            SabrWindow(stage: all.stage, outlook: outlook).ignoresSafeArea()
            if model.isOnboarded {
                places.behind(router.page != nil || model.isCoolingDown, isCalm: router.page == .calm || model.isCoolingDown)
                ForEach(Array(router.pages.enumerated()), id: \.offset) { index, page in
                    PageView(page: page)
                        .environment(\.isOnTop, index == router.pages.count - 1 && !model.isCoolingDown)
                        .behind(index < router.pages.count - 1 || model.isCoolingDown, isCalm: model.isCoolingDown)
                        .transition(page == .calm ? .calm : step)
                }
                if model.isCoolingDown { CooldownPage().transition(.calm) }
                horizon
                LookSheet(day: Numerals.sculpted(day))
                ShareSheet()
            } else {
                WelcomePage(startAt: firstStep) { hopes in
                    practices.change { $0.hope(for: hopes) }
                    Task { await model.welcome() }
                }
                .transition(.calm)
            }
        }
        .foregroundColor(colors.ink)
        .animation(isStill ? nil : .easeInOut(duration: 0.7), value: light)
        .animation(.spring(response: 0.45, dampingFraction: 1), value: router.pages)
        .animation(.easeOut(duration: 0.36), value: model.isCoolingDown)
        .animation(.easeOut(duration: 0.36), value: model.isOnboarded)
        .modifier(Surroundings(colors: colors, light: light, room: room))
        .with(all)
        .background(RoomReader(room: $room))
        .preferredColorScheme(light.isDark ? .dark : .light)
        .task(id: model.isOnboarded ? today : 0) { await rollToToday() }
        .onReceive(minute) { _ in
            prayers.refresh()
            comeBy()
        }
        .onReceive(power) { _ in
            Task { @MainActor in isSavingPower = ProcessInfo.processInfo.isLowPowerModeEnabled }
        }
        .onChange(of: phase) { phase in
            feelTheHand()
            if phase == .background {
                practices.save()
                all.tastes.save()
            }
            guard phase != .inactive else { return }
            prayers.refresh()
            if phase == .active {
                practices.wake()
                all.journeys.wake()
                all.tastes.wake()
            }
            Task {
                if phase == .active { await model.refresh() }
                await all.planReminders()
            }
            comeBy()
        }
        // Whatever changes about the reminders counts at once.
        .onChange(of: reminders.settings) { _ in Task { await all.planReminders() } }
        .onChange(of: prayers.settings) { _ in Task { await all.planReminders() } }
        .onChange(of: model.isOnboarded) { _ in
            Task { await all.planReminders() }
            comeBy()
        }
        .onChange(of: practices.practice.beads) { all.stage.beads.show($0) }
        .onChange(of: isStill) { _ in feelTheHand() }
        .onChange(of: isSavingPower) { _ in feelTheHand() }
        .task {
            feelTheHand()
            all.stage.beads.show(practices.practice.beads)
            comeBy()
            await model.refresh()
            // Also when Sabr speaks another language from now on.
            if model.isOnboarded { await all.planReminders() }
        }
    }

    /// Today has its light in the week as soon as Sabr is seen.
    private func comeBy() {
        guard phase != .background, model.isOnboarded, practices.practice.days[Day.today] == nil else { return }
        let today = Day.today
        practices.change { $0.visit(today) }
    }

    // MARK: - The screens

    private var places: some View {
        ZStack(alignment: .top) {
            Pager(tab: $router.tab, position: all.position, stage: all.stage, moves: !isStill && router.page == nil, isRightToLeft: isRightToLeft) {
                HStack(spacing: 0) {
                    ForEach(Tab.allCases) { tab in
                        PlaceView(tab: tab)
                            .frame(width: room.size.width, height: room.size.height)
                            .accessibilityHidden(tab != router.tab)
                    }
                }
                .foregroundColor(colors.ink)
                .animation(isStill ? nil : .easeInOut(duration: 0.7), value: light)
                .modifier(Surroundings(colors: colors, light: light, room: room))
                .with(all)
                // The pager holds its pages in a world of their own, which does not hear by itself whether Sabr is open.
                .environment(\.scenePhase, phase)
                .ignoresSafeArea()
            }
            .ignoresSafeArea()
            TopBar(position: all.position)
                .underWater(all.stage)
                .opacity(router.isLookOpen ? 0 : 1)
                .animation(.easeOut(duration: 0.2), value: router.isLookOpen)
        }
        .accessibilityHidden(router.isLookOpen)
    }

    private var horizon: some View {
        VStack {
            Spacer(minLength: 0)
            HorizonBar(position: all.position)
                .underWater(all.stage)
                .offset(y: isAtPlaces ? 0 : HorizonBar.height * 1.25 + room.bottom)
                .animation(isStill ? nil : .spring(response: 0.39, dampingFraction: 0.85), value: isAtPlaces)
                .allowsHitTesting(isAtPlaces)
                .accessibilityHidden(!isAtPlaces || router.isLookOpen)
        }
        .ignoresSafeArea()
    }

    private var step: AnyTransition {
        let aside = isStill ? 0 : room.size.width / 5 * (isRightToLeft ? -1 : 1)
        return .offset(x: aside).combined(with: .opacity)
    }

    // MARK: - What the window shows

    private var isRightToLeft: Bool { direction == .rightToLeft }
    private var light: Light { appearance.look.followsSky ? prayers.day.sky : appearance.look.light }
    private var colors: WindowColors { WindowColors(light) }
    private var isAtPlaces: Bool { model.isOnboarded && router.page == nil && !model.isCoolingDown }
    /// Protection is being turned on for the first time.
    private var isBeginning: Bool { router.page == .guarding && !model.settings.hasBegun && !model.isCoolingDown }
    /// Only the page of protection speaks of it. There the light is honest: it goes out while iPhone does not
    /// let Sabr filter.
    private var isShining: Bool { router.page != .guarding || isBeginning || model.isOn && !model.isAccessMissing }

    private var outlook: Outlook {
        Outlook(
            scene: scene,
            stageHeight: Float(room.size.height * stageShare),
            stageTop: Float(letters >= Room.largeLetters || router.page == .guarding ? Room.lowTop : room.stageTop),
            horizon: Float(room.size.height - room.bottom - HorizonBar.height),
            isRightToLeft: isRightToLeft,
            isAtPlaces: isAtPlaces,
            isWelcome: !model.isOnboarded || isBeginning,
            place: router.page == .beads && !model.isCoolingDown ? .heart : nil
        )
    }

    private var stageShare: CGFloat {
        switch router.page {
        case .qibla: return Self.needleShare
        case .guarding: return GuardPage.share(room)
        case .way, .years: return WayPage.share(room)
        case .beads: return BeadsPage.share(room)
        default: return room.stageShare
        }
    }

    private var scene: Scene {
        var scene = Scene()
        scene.light = light
        scene.material = appearance.look.material
        scene.subject = subject
        scene.moves = !isStill
        scene.drifts = !isSavingPower
        scene.isOn = isShining
        scene.day = Numerals.sculpted(day)
        scene.stars = model.isOnboarded ? today : 0
        scene.layers = GuardLayers(model).all
        scene.sun = prayers.day.sun
        scene.read = Float(practices.practice.pages.count) / Float(Quran.pages)
        scene.isLookOpen = router.isLookOpen
        scene.corner = room.corner
        return scene
    }

    private var subject: Subject {
        if model.isCoolingDown { return .number(countdownText(model.secondsLeft)) }
        switch router.page {
        case nil, .beads: return .places
        case .calm: return .breath(since: router.breathSince)
        case .guarding: return .arches
        case .way: return .number(Numerals.sculpted(practices.practice.pages.count))
        case .years: return .number(Numerals.sculpted(Story(practices.practice, today: Day.today).daysCame))
        default: return .nothing
        }
    }

    // MARK: - The day

    /// The days the user came by, which nothing takes away.
    private var today: Int { max(1, Story(practices.practice, today: Day.today).daysCame) }

    /// When a new day has come since Sabr was last open, the user first sees the day they knew, and then
    /// watches it roll over.
    private var day: Int {
        if let shownDay { return shownDay }
        let last = appearance.lastSeenDay
        return last > 0 && last < today ? last : today
    }

    private func rollToToday() async {
        guard model.isOnboarded else { return }
        if day != today {
            shownDay = day
            try? await Task.sleep(nanoseconds: Self.rollAfter)
            if Task.isCancelled { return }
            if Story.stations.contains(today) {
                all.stage.spins += 1
                Touch.play(Feelings.milestone)
            }
        }
        shownDay = today
        appearance.lastSeenDay = today
    }

    private func feelTheHand() {
        PhoneMotion.shared.tilt(all.stage, isOn: phase == .active && !isStill && !isSavingPower)
    }
}

/// The colours, and the shape of the phone. A hosted page does not inherit them, so it is given them again.
private struct Surroundings: ViewModifier {
    let colors: WindowColors
    let light: Light
    let room: Room

    func body(content: Content) -> some View {
        content.environment(\.windowColors, colors).environment(\.windowLight, light).environment(\.room, room)
            .environment(\.locale, Languages.locale)
            .environment(\.layoutDirection, Languages.spoken.isRightToLeft ? .rightToLeft : .leftToRight)
    }
}

/// Measures the screen without the keyboard, which comes and goes.
private struct RoomReader: View {
    @Binding var room: Room

    var body: some View {
        GeometryReader { area in
            let around = area.safeAreaInsets
            let now = Room(
                size: CGSize(
                    width: area.size.width + around.leading + around.trailing,
                    height: area.size.height + around.top + around.bottom
                ),
                top: around.top, bottom: around.bottom
            )
            Color.clear
                .onAppear { room = now }
                .onChange(of: now) { room = $0 }
        }
        .ignoresSafeArea(.keyboard)
    }
}

private struct OnTopKey: EnvironmentKey { static let defaultValue = true }

extension EnvironmentValues {
    /// Whether the user is looking at this page, and not at one that was opened from it.
    var isOnTop: Bool {
        get { self[OnTopKey.self] }
        set { self[OnTopKey.self] = newValue }
    }
}

/// A page that another one was opened from stays as it was, out of sight, until the user comes back.
private struct Behind: ViewModifier {
    let isBehind: Bool
    let isCalm: Bool
    @Environment(\.accessibilityReduceMotion) private var isStill
    @Environment(\.layoutDirection) private var direction
    @Environment(\.room) private var room

    func body(content: Content) -> some View {
        let aside = room.size.width / 5 * (direction == .rightToLeft ? 1 : -1)
        content
            .opacity(isBehind ? 0 : 1)
            .offset(x: isBehind && !isCalm && !isStill ? aside : 0)
            .scaleEffect(isBehind && isCalm && !isStill ? 1.04 : 1)
            .allowsHitTesting(!isBehind)
            .accessibilityHidden(isBehind)
    }
}

private extension View {
    func behind(_ isBehind: Bool, isCalm: Bool) -> some View { modifier(Behind(isBehind: isBehind, isCalm: isCalm)) }
}

private extension AnyTransition {
    /// The calm moments rise gently into view.
    static var calm: AnyTransition { .scale(scale: 0.94).combined(with: .opacity) }
}
