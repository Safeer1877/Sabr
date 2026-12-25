import SwiftUI

/// The welcome, one thing at a time. What is chosen is set up at once, and one button that is always in
/// reach leads on.
struct WelcomePage: View {
    static let headerHeight: CGFloat = 56
    private static let wishesHeight: CGFloat = 530, lights: CGFloat = 20

    enum Step: Int { case hello, wishes, wait, reminders, turnOn }

    /// What the user hopes for. Guarding the eyes is what Sabr is for, so that is always part of it.
    private enum Hope: CaseIterable { case pictures, prayer, quran }

    @EnvironmentObject private var model: ProtectionModel
    @EnvironmentObject private var prayers: PrayerStore
    @EnvironmentObject private var reminders: ReminderStore
    @EnvironmentObject private var stage: WindowStage
    @Environment(\.room) private var room
    @Environment(\.layoutDirection) private var direction
    @Environment(\.accessibilityReduceMotion) private var isStill
    @State private var step: Step
    @State private var isForward = true
    @State private var hopes: Set<Hope> = [.pictures]
    @State private var last = Hope.pictures
    @State private var minutes = Cooldown.minimumMinutes
    @State private var isPickingCity = false

    init(startAt step: Step = .hello) { _step = State(initialValue: step) }

    var body: some View {
        ZStack {
            if isPickingCity {
                CityChoice { city in
                    prayers.pick(city)
                    prayers.remind(true)
                    isPickingCity = false
                } onBack: { isPickingCity = false }
            } else {
                page.id(step).transition(turning)
            }
        }
        .animation(.easeOut(duration: 0.36), value: step)
        .animation(.easeOut(duration: 0.3), value: isPickingCity)
        .modifier(GreetingPage(page: CGFloat((place(of: last) ?? .home).rawValue), stage: stage))
        .animation(isStill ? nil : .spring(response: 0.7, dampingFraction: 1), value: last)
        .onChange(of: step) { _ in stage.pageScroll = 0 }
        .task(id: greeting) { greeting.show(in: stage) }
    }

    // MARK: - The way through

    private var steps: [Step] {
        let hasReminders = hopes.contains(.prayer) || hopes.contains(.quran) || step == .reminders
        return hasReminders ? [.hello, .wishes, .wait, .reminders, .turnOn] : [.hello, .wishes, .wait, .turnOn]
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
        case .turnOn: return "welcome_turn_on"
        default: return "setup_continue"
        }
    }

    private var page: some View {
        VStack(spacing: 0) {
            ZStack {
                StepLights(place: steps.firstIndex(of: step) ?? 0, count: steps.count)
                if step != .hello {
                    RoundButton(icon: "chevron.backward", label: Say.text("back")) { go(-1) }
                        .frame(maxWidth: .infinity, alignment: .leading)
                        .padding(.leading, Spacing.xs)
                }
            }
            .frame(height: Self.headerHeight)
            ScrollView(showsIndicators: false) {
                VStack(alignment: .leading, spacing: 0) { content }
                    .padding(.bottom, Spacing.md)
                    .frame(maxWidth: Spacing.widest)
                    .frame(maxWidth: .infinity)
                    .onScroll { [stage] in stage.pageScroll = $0 }
            }
            .coordinateSpace(name: "page")
            .stillIfItFits()
            .mask(EdgeFade(top: 8, bottom: 24))
            PrimaryButton(text: Say.text(buttonKey)) {
                if step == .turnOn { Task { await model.turnOn(waiting: minutes) } } else { go(1) }
            }
            .padding(.horizontal, Spacing.lg)
            .padding(.bottom, Spacing.lg)
            .frame(maxWidth: Spacing.widest)
        }
    }

    @ViewBuilder private var content: some View {
        switch step {
        case .hello: hello
        case .wishes: wishes
        case .wait: wait
        case .reminders: firstReminders
        case .turnOn: turnOn
        }
    }

    // MARK: - The steps

    private func heading(_ title: String, _ detail: String) -> some View {
        UnderStage(title: Say.text(title), detail: Say.text(detail)).underWater(stage).padding(.bottom, Spacing.md)
    }

    @ViewBuilder private var hello: some View {
        StageSpace(above: room.top + Self.headerHeight, share: share)
            .onTapGesture(coordinateSpace: .global) { finger in
                Touch.play(Feelings.drop(1.2))
                stage.drop(finger, weight: 1.2, in: room)
            }
            .accessibilityHidden(true)
        heading("onboarding_title", "welcome_intro")
        Paragraph(Say.text("welcome_touch")).frame(maxWidth: .infinity).multilineTextAlignment(.center).accessibilityHidden(true)
    }

    @ViewBuilder private var wishes: some View {
        if hasRoomForWishes {
            StageSpace(above: room.top + Self.headerHeight, share: share).accessibilityHidden(true)
        } else {
            Color.clear.frame(height: Spacing.xl)
        }
        heading("welcome_wishes", "welcome_wishes_detail")
        wish(.pictures, "wish_pictures", "wish_pictures_detail")
        wish(.prayer, "wish_prayer", "wish_prayer_detail")
        wish(.quran, "wish_quran", "wish_quran_detail")
    }

    private func wish(_ hope: Hope, _ title: String, _ detail: String) -> some View {
        SwitchRow(title: Say.text(title), detail: Say.text(detail), isOn: hopes.contains(hope)) { isOn in
            last = hope
            if isOn || hope == .pictures {
                hopes.insert(hope)
                stage.nudges += 1
            } else {
                hopes.remove(hope)
            }
        }
    }

    @ViewBuilder private var wait: some View {
        StageSpace(above: room.top + Self.headerHeight, share: share).accessibilityHidden(true)
        heading("welcome_wait", "welcome_wait_detail")
        WaitChoice(minutes: minutes, alignment: .center) { minutes = $0 }.frame(maxWidth: .infinity)
    }

    @ViewBuilder private var firstReminders: some View {
        Color.clear.frame(height: Spacing.xl)
        heading("welcome_reminders", "welcome_reminders_detail")
        SwitchRow(
            title: Say.text("reminders_prayers"), detail: prayers.settings?.city.name ?? Say.text("prayer_choose_city"),
            isOn: prayers.isReminding
        ) { isOn in if prayers.settings == nil { isPickingCity = true } else { prayers.remind(isOn) } }
        DailyRow(kind: .moment)
        if reminders.isBlocked { Notice(Say.text("remind_blocked")) { openSabrInSettings() } }
    }

    @ViewBuilder private var turnOn: some View {
        Color.clear.frame(height: Spacing.md)
        heading("welcome_ready", "welcome_ready_detail")
        QuestionSketch()
        if model.wasDeclined { Notice(Say.text("welcome_declined")) }
        FactRow(icon: "info.circle.fill", text: Say.text("limits"))
        FactRow(icon: "heart.fill", text: Say.text("welcome_exit"))
    }

    // MARK: - What the window shows

    /// On a small phone the hopes need the whole page.
    private var hasRoomForWishes: Bool { room.size.height >= 780 }

    private var share: CGFloat {
        switch step {
        case .hello: return 0.58
        // As much as the three hopes and the button leave over.
        case .wishes: return min(0.42, 1 - Self.wishesHeight / max(1, room.size.height))
        default: return 0.5
        }
    }

    /// The name of Sabr greets, and the time of the wait can be seen while it is chosen.
    private var greeting: Greeting {
        var greeting = Greeting(height: Float(room.size.height * share))
        guard !isPickingCity else { return greeting }
        switch step {
        case .hello: greeting.subject = .word
        case .wishes where hasRoomForWishes:
            greeting.subject = place(of: last) == nil ? .arches : .places
            greeting.top = Float(room.top + Self.lights)
        case .wait: greeting.subject = .number(Numerals.sculpted(minutes))
        case .wishes, .reminders, .turnOn: break
        }
        return greeting
    }

    /// The place in Sabr where a hope is at home. The arches of the guard have none among the five.
    private func place(of hope: Hope) -> Tab? {
        switch hope {
        case .pictures: return nil
        case .prayer: return .prayer
        case .quran: return .quran
        }
    }
}

/// What the window shows next to a step, and where.
private struct Greeting: Equatable {
    var subject = Subject.nothing
    var height: Float
    var top: Float = 0

    @MainActor func show(in stage: WindowStage) {
        stage.greetingHeight = height
        stage.greetingTop = top
        // The websites are guarded in any case. The other two arches can be added later.
        stage.greetingLayers = [true, false, false]
        stage.greeting = subject
    }
}

/// Turns the window to the place that belongs to the hope that was touched last.
private struct GreetingPage: ViewModifier, Animatable {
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

/// A light for every step. The ones that are done stay lit.
private struct StepLights: View {
    let place: Int
    let count: Int
    @Environment(\.windowColors) private var colors

    var body: some View {
        HStack(spacing: Spacing.sm) {
            ForEach(0..<count, id: \.self) { index in
                ZStack {
                    Circle().fill(colors.ink.opacity(0.3)).frame(width: 6, height: 6)
                    Canvas { context, size in
                        let radius = index == place ? 5 : 3.5
                        Ball.draw(in: context, at: CGPoint(x: size.width / 2, y: size.height / 2), radius: radius, lit: 1, colors: colors)
                    }
                    .opacity(index <= place ? 1 : 0)
                }
                .frame(width: 20, height: 20)
            }
        }
        .accessibilityElement()
        .accessibilityLabel(Say.text("welcome_step", [place + 1, count]))
    }
}

/// A small picture of the question iPhone is about to ask, with a fingertip that shows where to tap. The
/// words next to it say the same, so VoiceOver passes it by.
private struct QuestionSketch: View {
    @Environment(\.windowColors) private var colors

    var body: some View {
        VStack(alignment: .leading, spacing: Spacing.md) {
            HStack(spacing: Spacing.sm) {
                Image(systemName: "hourglass").font(.system(size: 19, weight: .semibold))
                Text(verbatim: "Sabr").type(.titleMedium)
            }
            VStack(alignment: .leading, spacing: Spacing.sm) {
                Capsule().fill(colors.ink.opacity(0.22)).frame(height: 8)
                Capsule().fill(colors.ink.opacity(0.22)).frame(width: 170, height: 8)
            }
            Text(Say.text("setup_continue"))
                .type(.titleMedium)
                .foregroundColor(colors.onInk)
                .padding(.horizontal, Spacing.lg)
                .padding(.vertical, Spacing.sm)
                .background(colors.ink, in: RoundedRectangle(cornerRadius: 15, style: .continuous))
                .overlay { Fingertip().padding(-50).allowsHitTesting(false) }
                .frame(maxWidth: .infinity, alignment: .trailing)
        }
        .padding(Spacing.lg)
        .background(colors.groove, in: RoundedRectangle(cornerRadius: 28, style: .continuous))
        .padding(.horizontal, Spacing.xl)
        .padding(.vertical, Spacing.md)
        .accessibilityHidden(true)
    }
}

/// A fingertip that comes, presses and leaves a small wave behind.
private struct Fingertip: View {
    private static let loop = 4.2, touched = 0.27, over = 0.6

    @Environment(\.windowColors) private var colors
    @Environment(\.accessibilityReduceMotion) private var isStill

    var body: some View {
        if !isStill {
            TimelineView(.animation) { time in
                Canvas { context, size in
                    let now = time.date.timeIntervalSinceReferenceDate.truncatingRemainder(dividingBy: Self.loop) / Self.loop
                    draw(context, CGPoint(x: size.width / 2, y: size.height / 2 + 4), now)
                }
            }
        }
    }

    private func draw(_ context: GraphicsContext, _ target: CGPoint, _ now: Double) {
        guard now < Self.over else { return }
        let near = min(1, now / Self.touched), left = pow(1 - near, 2)
        let finger = CGPoint(x: target.x + 26 * left, y: target.y + 40 * left)
        let wave = min(1, max(0, (now - Self.touched) / (Self.over - Self.touched)))
        if wave > 0 {
            context.stroke(
                Path(centre: target, radius: 14 + 26 * wave), with: .color(colors.light.opacity(0.8 * (1 - wave))),
                lineWidth: 3 * (1 - wave) + 0.5
            )
        }
        let shown = min(near, 1 - wave)
        context.fill(Path(centre: finger, radius: 13), with: .color(colors.light.opacity(0.3 * shown)))
        context.stroke(Path(centre: finger, radius: 13), with: .color(colors.onInk.opacity(0.7 * shown)), lineWidth: 1.5)
    }
}
