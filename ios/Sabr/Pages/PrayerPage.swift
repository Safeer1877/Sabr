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
        if let next = day.next, next.isJumuah, settings.mosque.jumuah == nil { jumuah(next, settings) }
        if day.isEstimated { Notice(Say.text("prayer_estimated")) }
        ForEach(day.times, id: \.name) { time in
            TimeLine(time: time, isPast: time.moment <= day.now, isNext: time.at == day.next?.at)
            if isOvertaken(time, settings.mosque) { Notice(Say.text("prayer_mosque_stale")) { router.open(.mosque) } }
        }
        Spacer(minLength: Spacing.md)
        SettingRow(title: Say.text("qibla_title"), detail: Say.text("qibla_row")) { router.open(.qibla) }
        SettingRow(title: Say.text("mosque_title"), detail: Say.text("mosque_row")) { router.open(.mosque) }
        RemindersRow()
        SettingRow(
            title: Say.text("prayer_settings"),
            detail: Say.text("prayer_settings_row", [settings.city.name, Say.text(settings.method.textKey)])
        ) { router.open(.prayerSettings) }
        Paragraph(Say.text("prayer_note")).padding(.top, Spacing.md)
    }

    /// Shown on Fridays until it is answered, because the start of Dhuhr is not when anyone prays Jumu'ah.
    private func jumuah(_ time: PrayerTime, _ settings: PrayerSettings) -> some View {
        VStack(alignment: .leading, spacing: 0) {
            Paragraph(Say.text("prayer_jumuah_why", [Clock.text(time.at)]))
            Text(Say.text("prayer_jumuah_ask")).type(.titleMedium).padding(.horizontal, Spacing.lg).padding(.top, Spacing.sm)
            JumuahPills(chosen: nil) { minute in
                var next = settings
                next.mosque.jumuah = minute
                prayers.save(next)
            } onOther: { router.open(.mosque) }
        }
        .padding(.bottom, Spacing.md)
    }

    /// The mosque's time is known, but lies outside the prayer: the board must have changed since.
    private func isOvertaken(_ time: PrayerTime, _ mosque: MosqueTimes) -> Bool {
        time.mosqueAt == nil && (time.isJumuah ? mosque.jumuah : mosque[time.name]) != nil
    }

    private func nextPrayer(_ day: PrayerDay) -> String {
        guard let next = day.next else { return Say.text("prayer_no_times") }
        let name = Say.text(next.textKey), hours = day.minutesLeft / 60, minutes = day.minutesLeft % 60
        return hours == 0
            ? Say.text("prayer_begins_minutes", [name, minutes])
            : Say.text("prayer_begins_hours", [name, hours, minutes])
    }

    private func hijri(_ now: Date) -> String {
        let date = HijriDate(now)
        let plain = IntegerFormatStyle<Int>(locale: Languages.locale).grouping(.never)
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
        VStack(alignment: .leading, spacing: 2) {
            HStack {
                Text(Say.text(time.textKey))
                Spacer(minLength: Spacing.md)
                Text(Clock.text(time.moment))
            }
            .type(isNext ? .headlineSmall : .titleMedium, weight: isNext ? 800 : isPast ? 500 : 700)
            .foregroundColor(isPast ? colors.inkSoft : colors.ink)
            if let mosqueAt = time.mosqueAt {
                Text(time.isJumuah
                    ? Say.text("prayer_jumuah_begins", [Clock.text(time.at)]) : Say.text("prayer_at_mosque", [Clock.text(mosqueAt)]))
                    .type(.bodyLarge)
                    .foregroundColor(colors.inkSoft)
            }
        }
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
                SettingRow(title: Say.text("mosque_title"), detail: Say.text("mosque_row")) { router.open(.mosque) }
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
            HereRow(onPick: onPick)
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

/// Lets the phone find the city, for those who live in a place too small for the list.
private struct HereRow: View {
    let onPick: (City) -> Void
    @State private var isLooking = false
    @State private var hasFailed = false
    @State private var whereIAm = WhereIAm()

    var body: some View {
        SettingRow(
            title: Say.text(isLooking ? "city_here_looking" : "city_here"),
            detail: Say.text(hasFailed ? "city_here_failed" : "city_here_detail")
        ) { Task { await look() } }
        .disabled(isLooking)
    }

    private func look() async {
        isLooking = true
        var found: City?
        if let here = await whereIAm.find() { found = await Atlas.shared.nearest(here.latitude, here.longitude) }
        isLooking = false
        hasFailed = found == nil
        if let found { onPick(found) }
    }
}

/// The city list is large, so it is read once and searched away from the screen's own work.
actor Atlas {
    static let shared = Atlas()
    private var cities: CityDirectory?

    private func opened() -> CityDirectory {
        let opened = cities ?? CityDirectory(bundledText("cities.tsv"))
        cities = opened
        return opened
    }

    /// The nearest place that has a name, at the user's own coordinates to about a kilometre, which moves no
    /// prayer by more than a few seconds.
    func nearest(_ latitude: Double, _ longitude: Double) -> City? {
        func roughly(_ degrees: Double) -> Double { (degrees * 100).rounded() / 100 }
        return opened().nearest(latitude: latitude, longitude: longitude).map {
            City(
                name: $0.name, countryCode: $0.countryCode, latitude: roughly(latitude), longitude: roughly(longitude),
                timeZone: $0.timeZone
            )
        }
    }

    func find(_ query: String) -> [City] {
        let cities = opened()
        let isBlank = query.trimmingCharacters(in: .whitespaces).isEmpty
        return isBlank ? cities.inTimeZone(TimeZone.current.identifier) : cities.search(query)
    }
}

/// Points to the Ka'bah. The bearing is worked out from the city; the phone's compass turns the arrow.
struct QiblaPage: View {
    private static let facingDegrees = 5.0
    /// Within so many degrees the way can be felt, a little firmer with every step.
    private static let nearDegrees = 60.0, stepDegrees = 10.0
    private static let share: CGFloat = 0.4

    @EnvironmentObject private var prayers: PrayerStore
    @EnvironmentObject private var router: Router
    @EnvironmentObject private var stage: WindowStage
    @State private var way: Way?
    /// How many steps are left to the qibla, 0 when the phone points there.
    @State private var near = Int.max

    private enum Way { case right, left, facing }

    var body: some View {
        ScreenColumn(alignment: .center) {
            ScreenHeader(title: Say.text("qibla_title")) { router.back() }
            if let settings = prayers.settings {
                let bearing = PrayerCalculator(settings: settings).qiblaDegrees
                if PhoneMotion.hasCompass {
                    StageSpace(share: Self.share).accessibilityHidden(true)
                    Text(way.map(words) ?? " ").type(.headlineSmall)
                    // Below the arrow, which needs all the room under the header.
                    line(bearing, settings.city)
                    Paragraph(Say.text("qibla_note")).multilineTextAlignment(.center)
                        .onAppear { follow(bearing, settings.city) }
                } else {
                    line(bearing, settings.city)
                    Paragraph(Say.text("qibla_no_compass")).multilineTextAlignment(.center)
                }
            }
        }
        .onChange(of: way) { way in
            guard let way else { return }
            UIAccessibility.post(notification: .announcement, argument: words(way))
        }
        .onChange(of: near) { near in
            // The qibla can be found with the eyes closed.
            if near == 0 { Touch.play(Feelings.qiblaFound) }
            let nearness = 1 - Double(near) * Self.stepDegrees / Self.nearDegrees
            if near > 0, nearness > 0 { Touch.play(Feelings.qiblaNear(Float(nearness))) }
        }
        .onDisappear {
            PhoneMotion.shared.compass(nil)
            stage.needle = nil
        }
    }

    private func line(_ bearing: Double, _ city: City) -> some View {
        Text(Say.text("qibla_bearing", [Int(bearing.rounded()), city.name]))
            .type(.titleMedium).multilineTextAlignment(.center).padding(.horizontal, Spacing.lg)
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
            let steps = isFacing ? 0 : Int(abs(turn) / Self.stepDegrees) + 1
            if near != steps { near = steps }
        }
    }
}
