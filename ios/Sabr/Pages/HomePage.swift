import SwiftUI

/// Home holds only what matters in the moment: the days, floating in the window; a hand to hold in a hard
/// moment; and, quietly, the way to turn focus off.
struct HomePage: View {
    @EnvironmentObject private var model: ProtectionModel
    @EnvironmentObject private var router: Router
    @EnvironmentObject private var stage: WindowStage
    @Environment(\.room) private var room

    var body: some View {
        PlacePage(tab: .home, fills: true) {
            // Where the number floats. A tap spins it, only because it is lovely to touch.
            StageSpace(above: room.placeTop)
                .onTapGesture {
                    Touch.tap()
                    stage.spins += 1
                }
                .accessibilityHidden(true)
            UnderStage(title: title, detail: detail)
                .accessibilityElement(children: .ignore)
                .accessibilityLabel("\(spoken). \(detail)")
                .padding(.bottom, Spacing.md)
            if model.isAccessMissing { AccessNotice() }
            if model.isTampered { Notice(Say.text("home_status_tampered")) }
            Spacer(minLength: 0)
            buttons
        }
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
                HoldToTurnOff(text: Say.text("home_hold")) { [stage] in stage.held = $0 } onDone: {
                    Task { await model.change { $0.isOn = false } }
                }
            } else {
                PrimaryButton(text: Say.text("home_turn_on")) { Task { await model.turnOn() } }
                SoftButton(text: Say.text("home_struggling")) { router.open(.calm) }
            }
        }
        .padding(Spacing.lg)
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
