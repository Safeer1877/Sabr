import SwiftUI

/// Home holds only what matters in the moment: the days, floating in the window; a hand to hold in a hard
/// moment; and, quietly, the way to turn focus off. The number gives way to the words, so that all of it
/// is in view without scrolling.
struct HomePage: View {
    /// The number keeps at least this much of its room. Only what then still does not fit has to scroll.
    private static let least: CGFloat = 0.62

    @EnvironmentObject private var model: ProtectionModel
    @EnvironmentObject private var router: Router
    @EnvironmentObject private var stage: WindowStage
    @Environment(\.room) private var room
    @State private var words: CGFloat = 0

    var body: some View {
        let height = numberHeight
        PlacePage(tab: .home, fills: true) {
            // Where the number floats. A tap spins it, only because it is lovely to touch.
            Color.clear
                .frame(height: height)
                .contentShape(Rectangle())
                .onTapGesture(coordinateSpace: .global) { finger in
                    Touch.tap()
                    stage.spins += 1
                    stage.drop(finger, weight: 0.55, in: room)
                }
                .accessibilityHidden(true)
            VStack(alignment: .leading, spacing: 0) {
                UnderStage(title: title, detail: detail)
                    .accessibilityElement(children: .ignore)
                    .accessibilityLabel("\(spoken). \(detail)")
                    .underWater(stage)
                    .padding(.bottom, Spacing.sm)
                if model.isAccessMissing { AccessNotice() }
                if model.isTampered { Notice(Say.text("home_status_tampered")) }
            }
            .onHeight { words = $0 + bottomHeight }
            Spacer(minLength: 0)
            VStack(spacing: 0) {
                TodayRow()
                buttons
            }
            .underWater(stage)
            .onHeight { [old = bottomHeight] in
                bottomHeight = $0
                words += $0 - old
            }
        }
        .onAppear { stage.homeHeight = Float(room.placeTop + height) }
        .onChange(of: height) { stage.homeHeight = Float(room.placeTop + $0) }
    }

    @State private var bottomHeight: CGFloat = 0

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

    private var buttons: some View {
        VStack(spacing: Spacing.sm) {
            if model.isOn {
                PrimaryButton(text: Say.text("home_struggling")) { router.open(.calm) }
                HoldToTurnOff(text: Say.text("home_hold")) { [stage] in stage.held = $0 } onPulse: { [stage, room] place, held in
                    stage.drop(place, weight: 0.6 + held, in: room)
                } onDone: {
                    Task { await model.change { $0.isOn = false } }
                }
            } else {
                PrimaryButton(text: Say.text("home_turn_on")) { Task { await model.turnOn() } }
                SoftButton(text: Say.text("home_struggling")) { router.open(.calm) }
            }
        }
        .padding(.horizontal, Spacing.lg)
        .padding(.vertical, Spacing.sm)
    }
}

/// A reason to come by today: the few words of the day, and a light for each of the last seven days the
/// user was here. A day without light is only dark. Nothing is lost by it, and nothing is said about it.
private struct TodayRow: View {
    @EnvironmentObject private var practices: PracticeStore
    @EnvironmentObject private var router: Router
    @Environment(\.windowColors) private var colors

    var body: some View {
        let practice = practices.practice, today = Day.today
        let visits = practice.visitsInARow(today), hadMoment = practice.on(today).hadMoment
        Button {
            Touch.tap()
            router.open(.moment)
        } label: {
            HStack(spacing: Spacing.md) {
                VStack(alignment: .leading, spacing: 2) {
                    Text(Say.text("moment_title")).type(.titleMedium)
                    Text(visits > 1 ? Say.count("visits_in_a_row", visits) : Say.text(hadMoment ? "moment_seen" : "moment_new"))
                        .type(.bodyMedium)
                        .foregroundColor(colors.inkSoft)
                }
                .multilineTextAlignment(.leading)
                .frame(maxWidth: .infinity, alignment: .leading)
                Week(days: practice.week(today), isOpen: !hadMoment).frame(width: 116, height: 28)
            }
            .padding(.horizontal, Spacing.lg)
            .frame(minHeight: 56)
        }
        .buttonStyle(RowPress())
        .accessibilityElement(children: .combine)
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
        .accessibilityHidden(true)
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
