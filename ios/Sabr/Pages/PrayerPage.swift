import SwiftUI

struct PrayerPage: View {
    @EnvironmentObject private var prayers: PrayerStore
    @EnvironmentObject private var router: Router
    @Environment(\.room) private var room

    var body: some View {
        PlacePage(tab: .prayer) {
            StageSpace(above: room.placeTop).accessibilityHidden(true)
            if let settings = prayers.settings {
                times(settings)
            } else {
                UnderStage(title: Say.text("tab_prayer"), detail: Say.text("prayer_intro"))
                PrimaryButton(text: Say.text("prayer_choose_city")) { router.open(.city(forReminders: false)) }.padding(Spacing.lg)
            }
        }
    }

    @ViewBuilder private func times(_ settings: PrayerSettings) -> some View {
        let day = prayers.day
        UnderStage(title: nextPrayer(day), detail: hijri(day.now)).padding(.bottom, Spacing.md)
        if isAway(settings, day.now) {
            Notice(Say.text("prayer_away", [settings.city.name])) { router.open(.city(forReminders: false)) }
        }
        ForEach(day.times, id: \.name) { time in
            TimeLine(time: time, isPast: time.at <= day.now, isNext: time.at == day.next?.at)
        }
        Spacer(minLength: Spacing.md)
        SettingRow(title: Say.text("qibla_title"), detail: Say.text("qibla_row")) { router.open(.qibla) }
        RemindersRow()
        SettingRow(
            title: Say.text("prayer_settings"),
            detail: Say.text("prayer_settings_row", [settings.city.name, Say.text(settings.method.textKey)])
        ) { router.open(.prayerSettings) }
        Paragraph(Say.text("prayer_note")).padding(.top, Spacing.md)
    }

    private func nextPrayer(_ day: PrayerDay) -> String {
        guard let next = day.next else { return Say.text("prayer_no_times") }
        let name = Say.text(next.name.textKey), hours = day.minutesLeft / 60, minutes = day.minutesLeft % 60
        return hours == 0
            ? Say.text("prayer_begins_minutes", [name, minutes])
            : Say.text("prayer_begins_hours", [name, hours, minutes])
    }

    private func hijri(_ now: Date) -> String {
        let date = HijriDate(now)
        let plain = IntegerFormatStyle<Int>(locale: .current).grouping(.never)
        return "\(date.day.formatted(plain)) \(Say.text("hijri_month_\(date.month)")) \(date.year.formatted(plain))"
    }

    /// The phone's clock and the chosen city's clock differ, so the user has probably travelled.
    private func isAway(_ settings: PrayerSettings, _ now: Date) -> Bool {
        guard let zone = TimeZone(identifier: settings.city.timeZone) else { return false }
        return zone.secondsFromGMT(for: now) != TimeZone.current.secondsFromGMT(for: now)
    }
}

@MainActor
func openSabrInSettings() {
    if let url = URL(string: UIApplication.openSettingsURLString) { UIApplication.shared.open(url) }
}

/// What has passed steps back, and the next prayer stands out by size alone.
private struct TimeLine: View {
    let time: PrayerTime
    let isPast: Bool
    let isNext: Bool
    @Environment(\.windowColors) private var colors

    var body: some View {
        HStack {
            Text(Say.text(time.name.textKey))
            Spacer(minLength: Spacing.md)
            Text(Clock.text(time.at))
        }
        .type(isNext ? .headlineSmall : .titleMedium, weight: isNext ? 800 : isPast ? 500 : 700)
        .foregroundColor(isPast ? colors.inkSoft : colors.ink)
        .padding(.horizontal, Spacing.lg)
        .padding(.vertical, 11)
        .frame(minHeight: 50)
        .accessibilityElement(children: .combine)
        .accessibilityAddTraits(isNext ? .isSelected : [])
    }
}

struct PrayerSettingsPage: View {
    private static let most = 30

    @EnvironmentObject private var prayers: PrayerStore
    @EnvironmentObject private var router: Router
    /// The method in use when the page opened comes first, so it is always in view.
    @State private var methods: [PrayerMethod] = []

    var body: some View {
        ScreenColumn {
            ScreenHeader(title: Say.text("prayer_settings")) { router.back() }
            if let settings = prayers.settings {
                SettingRow(title: Say.text("city_title"), detail: "\(settings.city.name), \(settings.city.country)") {
                    router.open(.city(forReminders: false))
                }
                SectionTitle(Say.text("prayer_method"))
                Paragraph(Say.text("prayer_method_detail"))
                ChoicePills(
                    options: methods.isEmpty ? PrayerMethod.allCases : methods, selected: settings.method,
                    label: { Say.text($0.textKey) }
                ) { method in change { $0.method = method } }
                SectionTitle(Say.text("prayer_asr_rule"))
                ChoicePills(options: AsrRule.allCases, selected: settings.asrRule, label: { Say.text($0.textKey) }) { rule in
                    change { $0.asrRule = rule }
                }
                SectionTitle(Say.text("prayer_adjust"))
                Paragraph(Say.text("prayer_adjust_detail"))
                ForEach(PrayerName.allCases.filter(\.isPrayer), id: \.self) { adjust($0, settings) }
            }
        }
        .onAppear {
            guard let used = prayers.settings?.method else { return }
            methods = [used] + PrayerMethod.allCases.filter { $0 != used }
        }
    }

    private func change(_ edit: (inout PrayerSettings) -> Void) {
        guard var next = prayers.settings else { return }
        edit(&next)
        prayers.save(next)
    }

    private func adjust(_ name: PrayerName, _ settings: PrayerSettings) -> some View {
        let minutes = settings[adjustment: name]
        return HStack {
            Text(Say.text(name.textKey)).type(.titleMedium).frame(maxWidth: .infinity, alignment: .leading)
            QuietButton(text: Say.text("minus_one")) { change { $0[adjustment: name] = max(-Self.most, minutes - 1) } }
            Text(Say.text("strength_cooldown_minutes", [minutes])).type(.bodyLarge)
            QuietButton(text: Say.text("plus_one")) { change { $0[adjustment: name] = min(Self.most, minutes + 1) } }
        }
        .padding(.horizontal, Spacing.lg)
        .accessibilityElement(children: .ignore)
        .accessibilityLabel(Say.text(name.textKey))
        .accessibilityValue(Say.text("strength_cooldown_minutes", [minutes]))
        .accessibilityAdjustableAction { direction in
            let step = direction == .increment ? 1 : -1
            change { $0[adjustment: name] = min(Self.most, max(-Self.most, minutes + step)) }
        }
    }
}

struct CityPage: View {
    /// Whether reminders are to be on as soon as there is a city.
    let isForReminders: Bool
    @EnvironmentObject private var prayers: PrayerStore
    @EnvironmentObject private var router: Router

    var body: some View {
        CityChoice { city in
            prayers.pick(city)
            if isForReminders { prayers.remind(true) }
            router.back()
        } onBack: { router.back() }
    }
}

/// Finds the user's city by name, offline. Offers the big cities in the phone's time zone first.
struct CityChoice: View {
    let onPick: (City) -> Void
    let onBack: () -> Void
    @State private var query = ""
    @State private var results: [City] = []

    var body: some View {
        ScreenColumn {
            ScreenHeader(title: Say.text("city_title"), onBack: onBack)
            Paragraph(Say.text("city_intro"))
            WritingField(label: Say.text("city_field"), text: $query)
            ForEach(Array(results.enumerated()), id: \.offset) { _, city in
                SettingRow(title: city.name, detail: city.country) { onPick(city) }
            }
            Paragraph(Say.text("city_credit"))
        }
        .task(id: query) { results = await Atlas.shared.find(query) }
    }
}

/// The city list is large, so it is read once and searched away from the screen's own work.
private actor Atlas {
    static let shared = Atlas()
    private var cities: CityDirectory?

    func find(_ query: String) -> [City] {
        let cities = cities ?? CityDirectory(bundledText("cities.tsv"))
        self.cities = cities
        let isBlank = query.trimmingCharacters(in: .whitespaces).isEmpty
        return isBlank ? cities.inTimeZone(TimeZone.current.identifier) : cities.search(query)
    }
}

/// Points to the Ka'bah. The bearing is worked out from the city; the phone's compass turns the arrow.
struct QiblaPage: View {
    private static let facingDegrees = 5.0
    private static let share: CGFloat = 0.4

    @EnvironmentObject private var prayers: PrayerStore
    @EnvironmentObject private var router: Router
    @EnvironmentObject private var stage: WindowStage
    @State private var way: Way?

    private enum Way { case right, left, facing }

    var body: some View {
        ScreenColumn(alignment: .center) {
            ScreenHeader(title: Say.text("qibla_title")) { router.back() }
            if let settings = prayers.settings {
                let bearing = PrayerCalculator(settings: settings).qiblaDegrees
                Text(Say.text("qibla_bearing", [Int(bearing.rounded()), settings.city.name]))
                    .type(.titleMedium).multilineTextAlignment(.center).padding(.horizontal, Spacing.lg)
                if PhoneMotion.hasCompass {
                    StageSpace(share: Self.share).accessibilityHidden(true)
                    Text(way.map(words) ?? " ").type(.headlineSmall)
                    Paragraph(Say.text("qibla_note")).multilineTextAlignment(.center)
                        .onAppear { follow(bearing, settings.city) }
                } else {
                    Paragraph(Say.text("qibla_no_compass")).multilineTextAlignment(.center)
                }
            }
        }
        .onChange(of: way) { way in
            guard let way else { return }
            if way == .facing { Touch.done() }
            UIAccessibility.post(notification: .announcement, argument: words(way))
        }
        .onDisappear {
            PhoneMotion.shared.compass(nil)
            stage.needle = nil
        }
    }

    private func words(_ way: Way) -> String {
        switch way {
        case .facing: return Say.text("qibla_facing")
        case .right: return Say.text("qibla_turn_right")
        case .left: return Say.text("qibla_turn_left")
        }
    }

    private func follow(_ bearing: Double, _ city: City) {
        let year = Double(Calendar(identifier: .gregorian).component(.year, from: Date()))
        // How far the magnetic needle is from true north at the city.
        let declination = Magnetism(bundledText("magnetism.cof"))?
            .declination(latitude: city.latitude, longitude: city.longitude, year: year) ?? 0
        PhoneMotion.shared.compass { heading in
            var turn = (bearing - heading - declination).truncatingRemainder(dividingBy: 360)
            if turn > 180 { turn -= 360 }
            if turn < -180 { turn += 360 }
            let isFacing = abs(turn) <= Self.facingDegrees
            stage.needle = .needle(turn: Float(turn), isFacing: isFacing)
            let now: Way = isFacing ? .facing : turn > 0 ? .right : .left
            if way != now { way = now }
        }
    }
}
