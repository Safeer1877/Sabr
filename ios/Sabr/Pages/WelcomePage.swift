import SwiftUI

/// The welcome, one thing at a time. It invites, and asks for no permission: whatever needs one waits in the
/// settings until the user wants it.
struct WelcomePage: View {
    private static let cities = 3
    /// What the choices and the button need, for the window to have the rest.
    private static let hopesHeight: CGFloat = 530, cityHeight: CGFloat = 560, lights: CGFloat = 20

    enum Step: Int { case hello, hopes, city, firstDay }

    let onDone: (Set<Hope>) -> Void
    @EnvironmentObject private var prayers: PrayerStore
    @EnvironmentObject private var stage: WindowStage
    @Environment(\.room) private var room
    @Environment(\.layoutDirection) private var direction
    @Environment(\.accessibilityReduceMotion) private var isStill
    @State private var step: Step
    @State private var isForward = true
    @State private var hopes: Set<Hope> = []
    @State private var last = Hope.prayer
    @State private var around: [City] = []
    @State private var isPickingCity = false

    init(startAt step: Step = .hello, onDone: @escaping (Set<Hope>) -> Void) {
        _step = State(initialValue: step)
        self.onDone = onDone
    }

    var body: some View {
        ZStack {
            if isPickingCity {
                CityChoice { city in
                    prayers.pick(city)
                    isPickingCity = false
                } onBack: { isPickingCity = false }
            } else {
                page.id(step).transition(turning)
            }
        }
        .animation(.easeOut(duration: 0.36), value: step)
        .animation(.easeOut(duration: 0.3), value: isPickingCity)
        .modifier(GreetingPage(page: CGFloat((step == .city ? Tab.prayer : place(of: last)).rawValue), stage: stage))
        .animation(isStill ? nil : .spring(response: 0.7, dampingFraction: 1), value: last)
        .onChange(of: step) { step in
            stage.pageScroll = 0
            if step == .firstDay { stage.spins += 1 }
        }
        .task(id: greeting) { greeting.show(in: stage) }
        .task { around = await Atlas.shared.find("") }
    }

    // MARK: - The way through

    /// Only whoever hopes to pray on time is asked for a city.
    private var steps: [Step] {
        hopes.contains(.prayer) || step == .city ? [.hello, .hopes, .city, .firstDay] : [.hello, .hopes, .firstDay]
    }

    private func go(_ by: Int) {
        let steps = steps, next = (steps.firstIndex(of: step) ?? 0) + by
        guard steps.indices.contains(next) else { return }
        isForward = by > 0
        step = steps[next]
    }

    private var turning: AnyTransition {
        if isStill { return .opacity }
        let aside = room.size.width / 4 * (isForward ? 1 : -1) * (direction == .rightToLeft ? -1 : 1)
        return .asymmetric(
            insertion: .offset(x: aside).combined(with: .opacity), removal: .offset(x: -aside).combined(with: .opacity)
        )
    }

    private var buttonKey: String {
        switch step {
        case .hello: return "welcome_begin"
        case .hopes, .city: return "setup_continue"
        case .firstDay: return "welcome_start"
        }
    }

    private var page: some View {
        StepPage(
            place: steps.firstIndex(of: step) ?? 0, count: steps.count, button: buttonKey,
            onBack: step == .hello ? nil : { go(-1) }
        ) {
            if step == .firstDay { onDone(hopes) } else { go(1) }
        } content: {
            switch step {
            case .hello: hello
            case .hopes: wishes
            case .city: city
            case .firstDay: firstDay
            }
        }
    }

    // MARK: - The steps

    @ViewBuilder private var hello: some View {
        space
            .onTapGesture(coordinateSpace: .global) { finger in
                Touch.play(Feelings.drop(1.2))
                stage.drop(finger, weight: 1.2, in: room)
            }
            .accessibilityHidden(true)
        StepHeading("home_greeting", "welcome_intro")
        ChoiceLines(options: Language.allCases, selected: Languages.spoken, label: \.ownName) { Speech.shared.choose($0) }
            .padding(.horizontal, Spacing.lg)
    }

    @ViewBuilder private var wishes: some View {
        overChoices
        StepHeading("welcome_wishes", "welcome_wishes_detail")
        ForEach(Hope.allCases, id: \.self) { hope in
            SwitchRow(
                title: Say.text("wish_\(hope)"), detail: Say.text("wish_\(hope)_detail"), isOn: hopes.contains(hope)
            ) { isOn in
                last = hope
                if isOn {
                    hopes.insert(hope)
                    stage.nudges += 1
                } else {
                    hopes.remove(hope)
                }
            }
        }
    }

    /// The big cities around the user, one tap away. Nothing has to be allowed and nothing has to be typed.
    @ViewBuilder private var city: some View {
        let own = prayers.settings?.city
        overChoices
        StepHeading("welcome_city", "welcome_city_detail")
        ForEach(Array(([own].compactMap { $0 } + around.filter { $0.name != own?.name }).prefix(Self.cities)), id: \.name) { city in
            let isOwn = city == own
            ChoiceRow(title: city.name, detail: isOwn ? nextPrayer ?? city.country : city.country, isSelected: isOwn) {
                prayers.pick(city)
                stage.nudges += 1
            } trailing: { EmptyView() }
        }
        SettingRow(title: Say.text("welcome_city_other")) { isPickingCity = true }
    }

    /// What the choice of a city is good for, seen at once.
    private var nextPrayer: String? {
        guard let next = prayers.day.next else { return nil }
        return "\(Say.text(next.textKey))  \(Clock.text(next.moment))"
    }

    @ViewBuilder private var firstDay: some View {
        space.accessibilityHidden(true)
        StepHeading("welcome_first_day", "welcome_first_day_detail")
        FactRow(icon: "gearshape.fill", text: Say.text("welcome_gear"))
    }

    // MARK: - What the window shows

    private var space: some View { StageSpace(above: room.top + StepPage<EmptyView>.headerHeight, share: share) }

    /// On a small phone the choices need the whole page.
    private var hasRoom: Bool { room.size.height >= 780 }

    @ViewBuilder private var overChoices: some View {
        if hasRoom { space.accessibilityHidden(true) } else { Color.clear.frame(height: Spacing.xl) }
    }

    private var share: CGFloat {
        switch step {
        case .hello: return 0.58
        // As much as the choices and the button leave over.
        case .hopes: return min(0.42, 1 - Self.hopesHeight / max(1, room.size.height))
        case .city: return min(0.42, 1 - Self.cityHeight / max(1, room.size.height))
        case .firstDay: return 0.54
        }
    }

    /// The name of Sabr greets, then the places the user hopes for, and at the end the first day.
    private var greeting: Greeting {
        var greeting = Greeting(height: Float(room.size.height * share))
        guard !isPickingCity else { return greeting }
        switch step {
        case .hello: greeting.subject = .word
        case .hopes, .city:
            guard hasRoom else { return greeting }
            greeting.subject = .places
            greeting.top = Float(room.top + Self.lights)
        case .firstDay: greeting.subject = .number(Numerals.sculpted(1))
        }
        return greeting
    }

    /// The place in Sabr where a hope is at home.
    private func place(of hope: Hope) -> Tab {
        switch hope {
        case .prayer: return .prayer
        case .quran: return .quran
        case .dhikr: return .heart
        }
    }
}

/// Turns the window to the place that belongs to the hope that was touched last.
struct GreetingPage: ViewModifier, Animatable {
    var page: CGFloat
    let stage: WindowStage

    var animatableData: CGFloat {
        get { page }
        set {
            page = newValue
            let stage = stage
            DispatchQueue.main.async { stage.greetingPage = Float(newValue) }
        }
    }

    func body(content: Content) -> some View { content.onAppear { stage.greetingPage = Float(page) } }
}
