import SwiftUI

/// The times on the board of the user's own mosque.
struct MosquePage: View {
    private static let maghribChoices: [Int?] = [nil, 0, 3, 5, 10, 15]
    private static let leastWait = 10, quarter = 15, minutesPerDay = 1_440

    @EnvironmentObject private var prayers: PrayerStore
    @EnvironmentObject private var router: Router
    @State private var isOther = false

    var body: some View {
        ScreenColumn {
            ScreenHeader(title: Say.text("mosque_title")) { router.back() }
            if let mosque = prayers.settings?.mosque {
                Paragraph(Say.text("mosque_intro"))
                SectionTitle(Say.text("prayer_jumuah"))
                JumuahPills(chosen: mosque.jumuah) { minute in
                    isOther = false
                    change { $0.jumuah = minute }
                } onOther: {
                    isOther = true
                    if mosque.jumuah == nil { change { $0.jumuah = MosqueTimes.usualJumuah } }
                }
                if let minute = mosque.jumuah, isOther || !MosqueTimes.jumuahChoices.contains(minute) {
                    TimeRow(title: Say.text("prayer_jumuah"), minute: minute) { picked in change { $0.jumuah = picked } }
                }
                SectionTitle(Say.text("prayer_maghrib"))
                Paragraph(Say.text("mosque_maghrib"))
                ChoicePills(
                    options: Self.maghribChoices, selected: .some(mosque[.maghrib]),
                    label: { $0.map { Say.text("strength_cooldown_minutes", [$0]) } ?? Say.text("mosque_not_set") }
                ) { minutes in change { $0[.maghrib] = minutes } }
                SectionTitle(Say.text("mosque_others"))
                ForEach(prayers.day.times.filter { $0.name.isPrayer && $0.name != .maghrib }, id: \.name) { row($0, mosque[$0.name]) }
            }
        }
    }

    /// A tap sets a time to begin with. From then on it can be moved, or taken away again.
    @ViewBuilder private func row(_ time: PrayerTime, _ minute: Int?) -> some View {
        let name = Say.text(time.name.textKey)
        if let minute {
            HStack(spacing: 0) {
                TimeRow(title: name, minute: minute) { picked in change { $0[time.name] = picked } }
                RoundButton(icon: "xmark", label: Say.text("mosque_remove", [name])) { change { $0[time.name] = nil } }
                    .padding(.trailing, 10)
            }
        } else {
            SettingRow(title: name, detail: Say.text("mosque_not_set")) { change { $0[time.name] = suggestion(time) } }
        }
    }

    /// The next quarter of an hour at least ten minutes after the prayer begins.
    private func suggestion(_ time: PrayerTime) -> Int {
        let begins = Calendar.current.dateComponents([.hour, .minute], from: time.at)
        let earliest = (begins.hour ?? 0) * 60 + (begins.minute ?? 0) + Self.leastWait
        return (earliest + Self.quarter - 1) / Self.quarter * Self.quarter % Self.minutesPerDay
    }

    private func change(_ edit: (inout MosqueTimes) -> Void) {
        guard var next = prayers.settings else { return }
        edit(&next.mosque)
        prayers.save(next)
    }
}

/// When Jumu'ah is prayed: the usual times with one tap, and the way to any other.
struct JumuahPills: View {
    private static let other = -1

    let chosen: Int?
    let onChoose: (Int) -> Void
    let onOther: () -> Void

    var body: some View {
        let isOther = chosen.map { !MosqueTimes.jumuahChoices.contains($0) } ?? false
        ChoicePills(
            options: MosqueTimes.jumuahChoices + [Self.other], selected: isOther ? Self.other : chosen,
            label: { minute in
                if minute != Self.other { return Clock.text(minute: minute) }
                return isOther ? chosen.map(Clock.text(minute:)) ?? "" : Say.text("mosque_other_time")
            }
        ) { minute in if minute == Self.other { onOther() } else { onChoose(minute) } }
    }
}
