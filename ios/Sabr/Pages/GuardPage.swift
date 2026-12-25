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

/// The layers iPhone allows an app like Sabr to put around its user.
struct GuardPage: View {
    private static let header: CGFloat = 72
    /// The page has a title of its own above the arches, so they stand on a little less room.
    static func share(_ room: Room) -> CGFloat { room.stageShare - 0.06 }

    @EnvironmentObject private var journeys: JourneyStore
    @EnvironmentObject private var model: ProtectionModel
    @EnvironmentObject private var router: Router
    @Environment(\.room) private var room

    var body: some View {
        let layers = GuardLayers(model), settings = model.settings
        ScreenColumn(spacing: 0) {
            ScreenHeader(title: Say.text("heart_guard")) { router.back() }
            StageSpace(above: room.top + Self.header, share: Self.share(room)).accessibilityHidden(true)
            UnderStage(
                title: Say.text("guard_layers", [layers.lit, layers.all.count]), detail: Say.text("guard_layers_detail")
            )
            .padding(.bottom, Spacing.md)
            if !model.isOn { Notice(Say.text("guard_needs_focus")) { router.goHome() } }
            if model.isAccessMissing { AccessNotice() }
            if model.isOn, journeys.journey.needsLongerWait(than: settings.cooldownMinutes) {
                // The user's own notes say that the wait is too short for them.
                Notice(text: Say.text("suggest_longer")) {
                    SoftButton(text: Say.text("suggest_longer_do")) {
                        Task { await model.change { $0.cooldownMinutes = Journey.roomyWait } }
                    }
                }
            }
            SettingRow(title: Say.text("guard_websites"), detail: Say.text("filter_detail"))
            SwitchRow(
                title: Say.text("shield_title"), detail: Say.text("shield_detail"), isOn: settings.useFamilyDNS
            ) { isOn in Task { await model.change { $0.useFamilyDNS = isOn } } }
            if model.isOn, settings.useFamilyDNS, !model.isFamilyDNSEnabled { Notice(Say.text("shield_finish")) }
            SwitchRow(
                title: Say.text("removal_title"), detail: Say.text("removal_detail"), isOn: settings.lockAppRemoval
            ) { isOn in Task { await model.change { $0.lockAppRemoval = isOn } } }
            Paragraph(Say.text("limits")).padding(.top, Spacing.md)
        }
    }
}
