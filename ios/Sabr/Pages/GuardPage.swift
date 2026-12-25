import SwiftUI

/// One arch for each layer of protection, lit only while that layer truly works.
struct GuardLayers {
    let all: [Bool]
    var lit: Int { all.filter { $0 }.count }

    @MainActor
    init(_ model: ProtectionModel) {
        let works = model.isOn && !model.isAccessMissing
        all = [
            works,
            model.isOn && model.settings.useFamilyDNS && model.isFamilyDNSEnabled,
            works && model.settings.lockAppRemoval,
        ]
    }
}

/// Everything about protection in one place: whether it is on, what needs the user, the layers iPhone allows
/// an app like Sabr, how firm they stand, and at the very end the way to turn it off.
struct GuardPage: View {
    private static let header: CGFloat = 72
    /// The page has a title of its own above the arches, so they stand on a little less room.
    static func share(_ room: Room) -> CGFloat { room.stageShare - 0.06 }

    @EnvironmentObject private var model: ProtectionModel
    @EnvironmentObject private var router: Router
    @Environment(\.room) private var room

    var body: some View {
        ScreenColumn(spacing: 0) {
            ScreenHeader(title: Say.text("protection_title")) { router.back() }
            StageSpace(above: room.top + Self.header, share: Self.share(room)).accessibilityHidden(true)
            UnderStage(title: status, detail: detail).padding(.bottom, Spacing.md)
            if !model.isOn {
                PrimaryButton(text: Say.text("home_turn_on")) { Task { await model.turnOn() } }
                    .padding(.horizontal, Spacing.lg)
                    .padding(.vertical, Spacing.sm)
                if model.wasDeclined { Notice(Say.text("welcome_declined")) }
            }
            if model.isAccessMissing { AccessNotice() }
            if model.isTampered { Notice(Say.text("home_status_tampered")) }
            Layers()
            Strength()
            Paragraph(Say.text("limits")).padding(.top, Spacing.md)
            if model.isOn { TurnOff() }
        }
    }

    private var layers: String {
        let layers = GuardLayers(model)
        return Say.text("guard_layers", [layers.lit, layers.all.count])
    }

    private var status: String {
        if model.isAccessMissing { return Say.text("home_status_error") }
        return model.isOn ? Say.count("protection_days", model.dayNumber) : Say.text("home_status_off")
    }

    private var detail: String {
        if model.isAccessMissing { return layers }
        return model.isOn ? Say.text("home_days_detail", [layers, Say.text("guard_layers_detail")]) : Say.text("home_off_detail")
    }
}

/// What stands around the user.
private struct Layers: View {
    @EnvironmentObject private var model: ProtectionModel

    var body: some View {
        let settings = model.settings
        SettingRow(title: Say.text("guard_websites"), detail: Say.text("filter_detail"))
        SwitchRow(title: Say.text("shield_title"), detail: Say.text("shield_detail"), isOn: settings.useFamilyDNS) { isOn in
            Task { await model.change { $0.useFamilyDNS = isOn } }
        }
        if model.isOn, settings.useFamilyDNS, !model.isFamilyDNSEnabled { Notice(Say.text("shield_finish")) }
        SwitchRow(title: Say.text("removal_title"), detail: Say.text("removal_detail"), isOn: settings.lockAppRemoval) { isOn in
            Task { await model.change { $0.lockAppRemoval = isOn } }
        }
    }
}

/// How long the wait before turning off is.
private struct Strength: View {
    @EnvironmentObject private var journeys: JourneyStore
    @EnvironmentObject private var model: ProtectionModel

    var body: some View {
        let minutes = model.settings.cooldownMinutes
        SectionTitle(Say.text("section_strength"))
        SettingRow(title: Say.text("strength_cooldown"), detail: Say.text("strength_cooldown_detail"))
        WaitChoice(minutes: minutes, onSelect: choose)
        if model.isOn, journeys.journey.needsLongerWait(than: minutes) {
            // The user's own notes say that the wait is too short for them.
            Notice(text: Say.text("suggest_longer")) {
                SoftButton(text: Say.text("suggest_longer_do")) { choose(Journey.roomyWait) }
            }
        }
        Paragraph(Say.text("strength_weakening_note"))
    }

    private func choose(_ minutes: Int) { Task { await model.change { $0.cooldownMinutes = minutes } } }
}

/// Nobody is trapped (invariant N1). The way out stands at the end, where nobody comes upon it by chance.
private struct TurnOff: View {
    @EnvironmentObject private var model: ProtectionModel
    @EnvironmentObject private var stage: WindowStage
    @Environment(\.room) private var room

    var body: some View {
        SectionTitle(Say.text("protection_turn_off_title"))
        Paragraph(Say.text("protection_turn_off_detail"))
        HoldToTurnOff(text: Say.text("home_hold")) { [stage] in stage.held = $0 } onPulse: { [stage, room] place, held in
            stage.drop(place, weight: 0.6 + held, in: room)
        } onDone: {
            Task { await model.change { $0.isOn = false } }
        }
        .padding(.horizontal, Spacing.lg)
        .padding(.vertical, Spacing.sm)
    }
}

/// iPhone does not let Sabr filter, so nothing is guarded. This must never go unseen.
private struct AccessNotice: View {
    @EnvironmentObject private var model: ProtectionModel

    var body: some View {
        Notice(text: Say.text("access_missing")) {
            PrimaryButton(text: Say.text("access_allow")) { Task { await model.turnOn() } }
        }
    }
}
