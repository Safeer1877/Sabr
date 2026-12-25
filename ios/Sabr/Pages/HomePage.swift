import SwiftUI

/// Home holds only what matters in the moment: the days, floating in the window; the words of today; and,
/// quietly, the way to turn focus off. The number gives way to the words, so that all of it is in view
/// without scrolling.
struct HomePage: View {
    /// The number keeps at least this much of its room. Only what then still does not fit has to scroll.
    private static let least: CGFloat = 0.62
    private static let tapWeight: Float = 0.55

    @EnvironmentObject private var model: ProtectionModel
    @EnvironmentObject private var router: Router
    @EnvironmentObject private var stage: WindowStage
    @Environment(\.room) private var room
    @State private var words: CGFloat = 0
    @State private var bottomHeight: CGFloat = 0

    var body: some View {
        let height = numberHeight
        PlacePage(tab: .home, fills: true) {
            // Where the number floats. A tap spins it, only because it is lovely to touch.
            Color.clear
                .frame(height: height)
                .contentShape(Rectangle())
                .onTapGesture(coordinateSpace: .global) { finger in
                    Touch.play(Feelings.drop(Self.tapWeight))
                    stage.spins += 1
                    stage.drop(finger, weight: Self.tapWeight, in: room)
                }
                .accessibilityHidden(true)
            VStack(alignment: .leading, spacing: 0) {
                Button {
                    Touch.tap()
                    router.open(.years)
                } label: { UnderStage(title: title, detail: detail).contentShape(Rectangle()) }
                    .buttonStyle(RowPress())
                    .accessibilityElement(children: .ignore)
                    .accessibilityAddTraits(.isButton)
                    .accessibilityLabel("\(spoken). \(detail)")
                    .accessibilityHint(Say.text("years_open"))
                    .accessibilityAction { router.open(.years) }
                    .underWater(stage)
                    .padding(.bottom, Spacing.sm)
                if model.isAccessMissing { AccessNotice() }
                if model.isTampered { Notice(Say.text("home_status_tampered")) }
            }
            .onHeight { words = $0 + bottomHeight }
            Spacer(minLength: 0)
            VStack(spacing: Spacing.sm) {
                // What needs the user comes first, and the words wait behind the button.
                MomentOfToday(isMain: model.isOn, hasRoom: !model.isAccessMissing && !model.isTampered)
                focus
            }
            .padding(.horizontal, Spacing.lg)
            .padding(.bottom, Spacing.sm)
            .underWater(stage)
            .onHeight { [old = bottomHeight] in
                bottomHeight = $0
                words += $0 - old
            }
        }
        .onAppear { stage.heights[Tab.home.rawValue] = Float(room.placeTop + height) }
        .onChange(of: height) { stage.heights[Tab.home.rawValue] = Float(room.placeTop + $0) }
    }

    private var numberHeight: CGFloat {
        let most = max(0, room.size.height * room.stageShare - room.placeTop)
        let page = room.size.height - room.placeTop - room.bottom - HorizonBar.height
        return min(most, max(most * Self.least, page - words))
    }

    private var spoken: String {
        model.isOn ? Say.count("home_streak", model.dayNumber) : Say.text("home_status_off")
    }

    private var title: String {
        model.isOn ? Say.count("home_streak_label", model.dayNumber) : Say.text("home_status_off")
    }

    private var detail: String {
        guard model.isOn else { return Say.text("home_off_detail") }
        let day = model.dayNumber, milestone = Milestones.next(from: day)
        if milestone == day { return Say.text("home_milestone_reached", [day]) }
        let left = milestone - day
        return Say.count("home_stars", model.starCount) + " " + Say.count("home_milestone_left", left, [left, milestone])
    }

    @ViewBuilder private var focus: some View {
        if model.isOn {
            HoldToTurnOff(text: Say.text("home_hold")) { [stage] in stage.held = $0 } onPulse: { [stage, room] place, held in
                stage.drop(place, weight: 0.6 + held, in: room)
            } onDone: {
                Task { await model.change { $0.isOn = false } }
            }
        } else {
            PrimaryButton(text: Say.text("home_turn_on")) { Task { await model.turnOn() } }
        }
    }
}

/// What Home is for: the words of the day, and a light for each of the last seven days the user was here. A
/// day without light is only dark. Nothing is lost by it, and nothing is said about it. A tap opens them
/// whole. Below them stands the one good thing that fits now.
private struct MomentOfToday: View {
    /// On a lower screen the words wait behind the button.
    private static let roomy: CGFloat = 780

    let isMain: Bool
    let hasRoom: Bool
    @EnvironmentObject private var journeys: JourneyStore
    @EnvironmentObject private var practices: PracticeStore
    @EnvironmentObject private var reader: ReaderStore
    @EnvironmentObject private var router: Router
    @Environment(\.room) private var room
    @Environment(\.windowColors) private var colors
    /// Large letters need more of the screen, so they count like a lower one.
    @ScaledMetric(relativeTo: .body) private var letters: CGFloat = 1

    var body: some View {
        let practice = practices.practice, today = Day.today, hadMoment = practice.on(today).hadMoment
        VStack(spacing: Spacing.sm) {
            Button {
                Touch.tap()
                router.open(.moment)
            } label: {
                VStack(spacing: Spacing.sm) {
                    if let words = reader.wordsOfToday, hasRoom, room.size.height / letters >= Self.roomy {
                        VStack(spacing: Spacing.sm) {
                            if words.isQuran {
                                Text(words.text.keepingMarks).scripture(24)
                            } else {
                                Written(words.text, alignment: .center).type(.titleMedium)
                            }
                            Text(words.source).type(.labelSmall).foregroundColor(colors.inkSoft)
                        }
                        .multilineTextAlignment(.center)
                        .transition(.opacity)
                    }
                    Week(days: practice.week(today), isOpen: !hadMoment)
                        .frame(width: 168, height: 28)
                        .accessibilityElement()
                        .accessibilityLabel(Say.count("visits_in_a_row", practice.visitsInARow(today)))
                }
                .frame(maxWidth: .infinity, minHeight: 48)
                .contentShape(Rectangle())
            }
            .buttonStyle(RowPress())
            .accessibilityHint(Say.text("moment_open_today"))
            StepButton(isMain: isMain, hadMoment: hadMoment)
        }
        .animation(.easeOut(duration: 0.5), value: reader.wordsOfToday)
        .task(id: reader.look.shown) { await prepare() }
        .onChange(of: router.page) { page in if page == nil { Task { await prepare() } } }
    }

    private func prepare() async {
        await reader.open()
        await reader.chooseWordsOfToday(hardest: journeys.journey.usualTrigger())
    }
}

/// The single button of Home. What it says changes with the hour, and it always opens what it says.
private struct StepButton: View {
    private static let kahf = 18

    private struct Offered: Hashable {
        let step: HomeStep
        let part: DayPart
        let isSeen: Bool
    }

    let isMain: Bool
    let hadMoment: Bool
    @EnvironmentObject private var practices: PracticeStore
    @EnvironmentObject private var prayers: PrayerStore
    @EnvironmentObject private var reader: ReaderStore
    @EnvironmentObject private var router: Router
    @Environment(\.scenePhase) private var phase

    var body: some View {
        let next = NextStep(prayers.day.times, now: prayers.day.now), step = next.of(practices.practice)
        let offered = Offered(step: step, part: next.part, isSeen: phase == .active && router.tab == .home && router.page == nil)
        let open = { begin(step, next.part) }
        Group {
            if isMain, step != .moment || !hadMoment {
                PrimaryButton(text: label(step, next.prayer), action: open)
            } else {
                SoftButton(text: label(step, next.prayer), action: open)
            }
        }
        .task(id: offered) { offer(offered) }
    }

    private func label(_ step: HomeStep, _ prayer: PrayerTime?) -> String {
        switch step {
        case .prayer: return Say.text("step_prayer", [Say.text(prayer?.textKey ?? "tab_prayer")])
        case .morning: return Say.text("step_morning")
        case .evening: return Say.text("step_evening")
        case .kahf: return Say.text("step_kahf")
        case .pages: return Say.count("step_pages", practices.practice.pageGoal - practices.today.pages)
        case .moment: return Say.text(hadMoment ? "moment_open_again" : "moment_open_today")
        }
    }

    /// Only a change is written.
    private func offer(_ now: Offered) {
        guard now.isSeen else { return }
        let today = Day.today, old = practices.practice.habits
        var new = old
        new.offer(now.step, now.part, today: today)
        if new != old { practices.change { $0.habits.offer(now.step, now.part, today: today) } }
    }

    private func begin(_ step: HomeStep, _ part: DayPart) {
        let today = Day.today
        practices.change { $0.habits.take(step, part, today: today) }
        switch step {
        case .prayer: router.go(to: .prayer)
        case .morning, .evening: router.open(.adhkar)
        case .kahf: Task { await openKahf() }
        case .pages: router.open(.reader(nil))
        case .moment: router.open(.moment)
        }
    }

    private func openKahf() async {
        await reader.open()
        guard let quran = reader.book?.quran else { return }
        practices.changeToday { $0.openedKahf = true }
        router.open(.reader(quran.suras[Self.kahf - 1].first))
    }
}

/// Seven small lights, today last. Today keeps a ring around it until its moment was seen.
private struct Week: View {
    let days: [Bool]
    let isOpen: Bool
    @Environment(\.windowColors) private var colors

    var body: some View {
        Canvas { context, size in
            for (index, isLit) in days.enumerated() {
                let place = CGPoint(x: size.width * (CGFloat(index) + 0.5) / CGFloat(days.count), y: size.height / 2)
                if isLit { context.glow(place, 10, colors.light, 0.85) }
                let ink = isLit ? (colors.isDark ? colors.light : colors.ink) : colors.ink.opacity(0.26)
                context.fill(Path(centre: place, radius: isLit ? 4 : 2.5), with: .color(ink))
                if isOpen, index == days.count - 1 {
                    context.stroke(Path(centre: place, radius: 7.5), with: .color(colors.ink), lineWidth: 1.5)
                }
            }
        }
        .flipsForRightToLeftLayoutDirection(true)
    }
}

extension Path {
    init(centre: CGPoint, radius: CGFloat) {
        self.init(ellipseIn: CGRect(x: centre.x - radius, y: centre.y - radius, width: radius * 2, height: radius * 2))
    }
}

extension GraphicsContext {
    /// Light that fades away around `centre`.
    func glow(_ centre: CGPoint, _ radius: CGFloat, _ light: Color, _ strength: Double) {
        fill(Path(centre: centre, radius: radius), with: .radialGradient(
            Gradient(colors: [light.opacity(strength), light.opacity(0)]), center: centre, startRadius: 0, endRadius: radius
        ))
    }
}

/// iPhone does not let Sabr filter, so nothing is guarded. This must never go unseen.
struct AccessNotice: View {
    @EnvironmentObject private var model: ProtectionModel

    var body: some View {
        Notice(text: Say.text("access_missing")) {
            PrimaryButton(text: Say.text("access_allow")) { Task { await model.turnOn() } }
        }
    }
}
