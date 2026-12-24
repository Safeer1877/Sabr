import SwiftUI

/// The way to all reminders, wherever they are talked about.
struct RemindersRow: View {
    @EnvironmentObject private var prayers: PrayerStore
    @EnvironmentObject private var reminders: ReminderStore
    @EnvironmentObject private var router: Router

    var body: some View {
        SettingRow(
            title: Say.text("reminders_title"), detail: Say.text(prayers.isReminding ? "reminders_row_on" : "reminders_row_off")
        ) { router.open(.reminders) }
        if reminders.isBlocked { Notice(Say.text("remind_blocked")) { openSabrInSettings() } }
    }
}

/// Everything Sabr may remind of, all of it chosen here and nowhere else.
struct RemindersPage: View {
    @EnvironmentObject private var prayers: PrayerStore
    @EnvironmentObject private var reminders: ReminderStore
    @EnvironmentObject private var router: Router
    @Environment(\.windowColors) private var colors
    @StateObject private var sample = Sample()

    var body: some View {
        ScreenColumn {
            ScreenHeader(title: Say.text("reminders_title")) { router.back() }
            Paragraph(Say.text("reminders_intro"))
            if reminders.isBlocked { Notice(Say.text("remind_blocked")) { openSabrInSettings() } }
            forPrayers
            SectionTitle(Say.text("reminders_daily"))
            Paragraph(Say.text("reminders_daily_detail"))
            ForEach(DailyReminder.allCases, id: \.self) { DailyRow(kind: $0) }
        }
        .onDisappear { sample.stop() }
    }

    @ViewBuilder private var forPrayers: some View {
        SwitchRow(
            title: Say.text("reminders_prayers"),
            detail: Say.text(prayers.settings == nil ? "guard_pause_prayer_city" : "remind_detail"), isOn: prayers.isReminding
        ) { isOn in if prayers.settings == nil { router.open(.city(forReminders: true)) } else { prayers.remind(isOn) } }
        if prayers.isReminding {
            let settings = reminders.settings
            TogglePills(
                options: PrayerName.allCases.filter(\.isPrayer), chosen: settings.prayers, label: { Say.text($0.textKey) }
            ) { chosen in reminders.change { $0.prayers = chosen } }
            SectionTitle(Say.text("reminders_sound"))
            ForEach(ReminderSound.allCases, id: \.self) { row($0, isChosen: $0 == settings.sound) }
            if settings.sound == .adhan { Paragraph(Say.text("sound_adhan_fajr")) }
            SectionTitle(Say.text("reminders_before"))
            ChoicePills(
                options: ReminderSettings.beforeChoices, selected: settings.minutesBefore,
                label: { $0 == 0 ? Say.text("reminders_before_none") : Say.text("strength_cooldown_minutes", [$0]) }
            ) { minutes in reminders.change { $0.minutesBefore = minutes } }
            Paragraph(Say.text("reminders_before_detail"))
        }
    }

    /// The user can choose with their ears.
    private func row(_ sound: ReminderSound, isChosen: Bool) -> some View {
        ChoiceRow(title: Say.text(sound.textKey), detail: Say.text(sound.detailKey), isSelected: isChosen) {
            reminders.change { $0.sound = sound }
        } trailing: {
            if sound != .silent {
                let isPlaying = sample.playing == sound
                RoundButton(icon: isPlaying ? "stop.fill" : "play.fill", label: Say.text(isPlaying ? "sound_stop" : "sound_try")) {
                    sample.toggle(sound)
                }
            }
        }
    }
}

private extension ReminderSound {
    var detailKey: String {
        switch self {
        case .silent: return "sound_silent_detail"
        case .chime: return "sound_chime_detail"
        case .adhan: return "adhan_aaqib_azeez"
        }
    }
}

/// One of the small reminders that have nothing to do with a prayer time, and the time the user likes for it.
struct DailyRow: View {
    let kind: DailyReminder
    @EnvironmentObject private var reminders: ReminderStore

    var body: some View {
        let minute = reminders.settings.daily[kind]
        SwitchRow(title: Say.text(kind.titleKey), detail: Say.text(kind.detailKey), isOn: minute != nil) { isOn in
            reminders.change { $0.daily[kind] = isOn ? kind.usualMinute : nil }
        }
        if let minute {
            TimeRow(title: Say.text("reminders_time"), minute: minute) { picked in reminders.change { $0.daily[kind] = picked } }
        }
    }
}
