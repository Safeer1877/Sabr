import SwiftUI

/// Help for the heart, and everything that is the user's own: a hand in a hard moment, beads to count on, the
/// way back after a slip, the diary, and the guard and the settings.
struct HeartPage: View {
    @EnvironmentObject private var model: ProtectionModel
    @EnvironmentObject private var journeys: JourneyStore
    @EnvironmentObject private var practices: PracticeStore
    @EnvironmentObject private var router: Router
    @EnvironmentObject private var stage: WindowStage

    var body: some View {
        let today = practices.today, layers = GuardLayers(model)
        PlacePage(tab: .heart) {
            BeadSpace()
            VStack(alignment: .leading, spacing: 0) {
                BeadWords()
                SettingRow(title: Say.text("tawbah_row"), detail: Say.text("tawbah_row_detail")) { router.open(.tawbah) }
                SettingRow(title: Say.text("adhkar_title"), detail: Say.text(adhkar(today))) { router.open(.adhkar) }
                SettingRow(title: Say.text("diary_title"), detail: diary) { router.open(.journey) }
                SettingRow(title: Say.text("years_title"), detail: Say.text("years_row_detail")) { router.open(.years) }
                SectionTitle(Say.text("heart_own"))
                SettingRow(
                    title: Say.text("heart_guard"), detail: Say.text("guard_layers", [layers.lit, layers.all.count])
                ) { router.open(.guarding) }
                SettingRow(title: Say.text("heart_settings"), detail: Say.text("heart_settings_detail")) { router.open(.settings) }
                Paragraph(Say.text("heart_intro")).padding(.top, Spacing.md)
            }
            .underWater(stage)
        } foot: {
            // Always in reach: whoever needs it must not have to look for it.
            PrimaryButton(text: Say.text("home_struggling")) { router.open(.calm) }
                .padding(.horizontal, Spacing.lg)
                .padding(.bottom, Spacing.sm)
        }
    }

    private func adhkar(_ today: PracticeDay) -> String {
        switch (today.hadMorning, today.hadEvening) {
        case (true, true): return "adhkar_both_done"
        case (true, false): return "adhkar_morning_done"
        case (false, true): return "adhkar_evening_done"
        case (false, false): return "adhkar_row"
        }
    }

    private var diary: String {
        let journey = journeys.journey
        if !journey.entries.isEmpty { return Say.count("diary_pages", journey.entries.count) }
        return journey.overcame > 0 ? Say.count("journey_overcame", journey.overcame) : Say.text("diary_row_empty")
    }
}

/// The string of beads floats here. Each tap anywhere on it moves one bead along and lets it light up.
private struct BeadSpace: View {
    private static let lower: CGFloat = 0.06, lowest: CGFloat = 0.14

    @EnvironmentObject private var practices: PracticeStore
    @EnvironmentObject private var stage: WindowStage
    @Environment(\.room) private var room
    @ScaledMetric(relativeTo: .body) private var letters: CGFloat = 1

    /// The beads give room, most with large letters, so that the words below them are in view.
    private var share: CGFloat { room.stageShare - (letters >= Room.largeLetters ? Self.lowest : Self.lower) }

    var body: some View {
        StageSpace(above: room.placeTop, share: share)
            .onAppear { stage.heights[Tab.heart.rawValue] = Float(room.size.height * share) }
            .onChange(of: Float(room.size.height * share)) { stage.heights[Tab.heart.rawValue] = $0 }
            .onTapGesture(coordinateSpace: .global) { finger in
                stage.drop(finger, weight: count() ? 1.4 : 0.35, in: room)
            }
            .accessibilityElement()
            .accessibilityLabel(Say.text("tasbih_tap"))
            .accessibilityValue(Say.text("tasbih_count", [practices.practice.beads.count]))
            .accessibilityAddTraits([.isButton, .updatesFrequently])
            .accessibilityAction { _ = count() }
    }

    /// True for the last bead of a round.
    private func count() -> Bool {
        practices.nextBead(.bundled)
        stage.nudges += 1
        let place = practices.practice.beads
        Touch.play(place.isRoundDone ? Feelings.roundDone : Feelings.bead(place.count, of: BeadPlace.round))
        return place.isRoundDone
    }
}

/// What is being said, how much of it today, and the way to the record and the other remembrances.
private struct BeadWords: View {
    @EnvironmentObject private var practices: PracticeStore
    @EnvironmentObject private var router: Router
    @Environment(\.windowColors) private var colors

    var body: some View {
        let remembrance = ReflectionLibrary.bundled.at(practices.practice.beads)
        let said = practices.today.dhikr[remembrance.key] ?? 0
        Button {
            Touch.tap()
            router.open(.dhikr)
        } label: {
            VStack(spacing: Spacing.xs) {
                Text(remembrance.arabic).scripture(27)
                if needsTransliteration { Text(remembrance.transliteration).type(.titleMedium) }
                Text(said == 0 ? Say.text("heart_beads") : Say.count("dhikr_today", said))
                    .type(.bodyMedium)
                    .foregroundColor(colors.inkSoft)
                Text(Say.text("dhikr_open")).type(.label).padding(.top, Spacing.xs)
            }
            .multilineTextAlignment(.center)
            .frame(maxWidth: .infinity)
            .padding(.horizontal, Spacing.lg)
            .padding(.vertical, Spacing.sm)
        }
        .buttonStyle(RowPress())
    }
}

/// The record of every remembrance: today, for how long, and ever. A tap puts one on the beads.
struct DhikrPage: View {
    @EnvironmentObject private var practices: PracticeStore
    @EnvironmentObject private var router: Router

    var body: some View {
        let practice = practices.practice, today = practices.today
        ScreenColumn {
            ScreenHeader(title: Say.text("dhikr_title")) { router.back() }
            Paragraph(summary(today))
            SectionTitle(Say.text("dhikr_choose"))
            DhikrRow(
                title: Say.text("dhikr_after_prayer"), detail: Say.text("dhikr_after_prayer_detail"), isSelected: !practice.beads.isOwn
            ) { practices.chooseDhikr(nil) }
            ForEach(Array(ReflectionLibrary.bundled.remembrances.enumerated()), id: \.offset) { index, remembrance in
                let ever = practice.total(of: remembrance.key)
                DhikrRow(
                    title: remembrance.arabic,
                    detail: ever == 0
                        ? remembrance.meaning.inLanguage(Say.text("content_language")) ?? Say.text("dhikr_not_yet")
                        : Say.text("dhikr_counts", [today.dhikr[remembrance.key] ?? 0, ever]),
                    latin: needsTransliteration ? remembrance.transliteration : nil, isArabic: true,
                    isSelected: practice.beads.isOwn && practice.beads.remembrance == index
                ) { practices.chooseDhikr(index) }
            }
            Paragraph(Say.text("dhikr_private")).padding(.top, Spacing.md)
        }
    }

    private func summary(_ today: PracticeDay) -> String {
        if today.dhikrCount == 0 { return Say.text("dhikr_none_today") }
        let count = Say.count("dhikr_today", today.dhikrCount), minutes = (today.dhikrSeconds + 30) / 60
        return minutes == 0 ? count : count + "\n" + Say.count("dhikr_minutes", minutes)
    }
}

private struct DhikrRow: View {
    let title: String
    let detail: String
    var latin: String?
    var isArabic = false
    let isSelected: Bool
    let onSelect: () -> Void
    @Environment(\.windowColors) private var colors

    var body: some View {
        Button {
            Touch.tap()
            onSelect()
        } label: {
            HStack(spacing: Spacing.md) {
                VStack(alignment: .leading, spacing: Spacing.xs) {
                    if isArabic { Text(title).scripture(22) } else { Text(title).type(.titleLarge) }
                    if let latin { Text(latin).type(.titleMedium) }
                    Text(detail).type(.bodyMedium).foregroundColor(colors.inkSoft)
                }
                .multilineTextAlignment(.leading)
                .frame(maxWidth: .infinity, alignment: .leading)
                Chosen(isSelected: isSelected)
            }
            .padding(.horizontal, Spacing.lg)
            .padding(.vertical, 13)
        }
        .buttonStyle(RowPress())
        .accessibilityAddTraits(isSelected ? .isSelected : [])
    }
}

/// The one of several rows that is chosen has the light in its ring.
struct Chosen: View {
    let isSelected: Bool
    @Environment(\.windowColors) private var colors

    var body: some View {
        Canvas { context, size in
            let centre = CGPoint(x: size.width / 2, y: size.height / 2)
            if isSelected { Ball.draw(in: context, at: centre, radius: 9, lit: 1, colors: colors) }
            context.stroke(Path(centre: centre, radius: 11), with: .color(isSelected ? colors.ink : colors.inkSoft), lineWidth: 2)
        }
        .frame(width: 36, height: 36)
        .animation(.easeOut(duration: 0.2), value: isSelected)
        .accessibilityHidden(true)
    }
}

/// After a slip: no shame and no lost streak, only the way back. The user may note what led to it, or
/// not; Sabr never asks for details, because a sin Allah has covered is not Sabr's to uncover.
struct TawbahPage: View {
    private static let mercy = "39:53"

    @EnvironmentObject private var journeys: JourneyStore
    @EnvironmentObject private var router: Router
    @State private var trigger: Trigger?

    var body: some View {
        ScreenColumn {
            ScreenHeader(title: Say.text("tawbah_title")) { router.back() }
            VersePassage(startAt: Self.mercy).padding(.horizontal, Spacing.lg)
            SectionTitle(Say.text("tawbah_steps_title"))
            FactRow(icon: "xmark", text: Say.text("tawbah_step_stop"))
            FactRow(icon: "heart.fill", text: Say.text("tawbah_step_regret"))
            FactRow(icon: "star.fill", text: Say.text("tawbah_step_pray"))
            FactRow(icon: "lock.fill", text: Say.text("tawbah_step_conceal"))
            SectionTitle(Say.text("tawbah_trigger_title"))
            Paragraph(Say.text("tawbah_trigger_detail"))
            ChoiceLines(options: Trigger.allCases, selected: trigger, alignment: .leading, label: { Say.text($0.textKey) }) {
                trigger = trigger == $0 ? nil : $0
            }
            .padding(.horizontal, Spacing.lg)
            .padding(.vertical, Spacing.sm)
            PrimaryButton(text: Say.text("tawbah_done")) {
                journeys.record(.slipped, trigger: trigger)
                router.back()
            }
            .padding(.horizontal, Spacing.lg)
            .padding(.vertical, Spacing.md)
        }
    }
}

/// Morning and evening remembrances, one at a time. Tap the words to count; the next one follows by itself.
struct AdhkarPage: View {
    @EnvironmentObject private var practices: PracticeStore
    @EnvironmentObject private var router: Router
    @Environment(\.windowColors) private var colors
    @EnvironmentObject private var prayers: PrayerStore
    /// Nil until the user has chosen: then what fits the hour.
    @State private var chosen: Bool?
    @State private var began = Date()
    @State private var index = 0
    @State private var count = 0

    var body: some View {
        let adhkar = ReflectionLibrary.bundled.adhkar.filter { isMorning ? $0.isForMorning : $0.isForEvening }
        ScreenColumn {
            ScreenHeader(title: Say.text("adhkar_title")) { router.back() }
            ChoicePills(
                options: [true, false], selected: isMorning,
                label: { Say.text($0 ? "adhkar_morning" : "adhkar_evening") }
            ) {
                chosen = $0
                index = 0
                count = 0
            }
            progress(Double(index) / Double(max(1, adhkar.count)))
            if adhkar.indices.contains(index) {
                let dhikr = adhkar[index]
                words(dhikr, isLast: index == adhkar.count - 1)
                SoftButton(text: Say.text("adhkar_skip")) { next(isLast: false) }
                    .padding(.horizontal, Spacing.lg)
                    .padding(.vertical, Spacing.sm)
                Paragraph(Say.text("adhkar_source", [dhikr.source]))
            } else {
                Paragraph(Say.text("adhkar_complete"))
                PrimaryButton(text: Say.text("after_off_done")) { router.back() }.padding(Spacing.lg)
            }
        }
    }

    private var isMorning: Bool { chosen ?? opened }

    /// Morning lasts until midday, which in summer may be long after noon. It is asked once, so that the page
    /// does not change under someone who is still reading.
    private var opened: Bool { NextStep(prayers.day.times, now: began).isBeforeMidday }

    private func progress(_ part: Double) -> some View {
        GeometryReader { area in
            Capsule().fill(colors.groove)
            Capsule().fill(colors.ink).frame(width: area.size.width * part)
        }
        .frame(height: 5)
        .animation(.spring(response: 0.4), value: part)
        .padding(.horizontal, Spacing.lg)
        .padding(.vertical, Spacing.sm)
        .accessibilityHidden(true)
    }

    private func words(_ dhikr: Dhikr, isLast: Bool) -> some View {
        Button {
            if let known = ReflectionLibrary.bundled.remembrance(in: dhikr) { practices.countDhikr(known.key) }
            if count + 1 >= dhikr.times {
                Touch.play(Feelings.roundDone)
                next(isLast: isLast)
            } else {
                Touch.play(Feelings.bead(count + 1, of: dhikr.times))
                count += 1
            }
        } label: {
            VStack(alignment: .leading, spacing: Spacing.md) {
                Passage(arabic: dhikr.arabic)
                if needsTransliteration {
                    Text(dhikr.transliteration).type(.bodyMedium).foregroundColor(colors.inkSoft)
                }
                MeaningText(dhikr.meaning).type(.bodyLarge)
                Text(Say.text("adhkar_count", [count, dhikr.times])).type(.titleLarge).frame(maxWidth: .infinity)
            }
            .multilineTextAlignment(.leading)
            .padding(.horizontal, Spacing.lg)
            .padding(.vertical, Spacing.md)
        }
        .buttonStyle(RowPress())
        .accessibilityHint(Say.text("tasbih_tap"))
    }

    /// Only the last one that was said to its end finishes them, not a last one that was skipped.
    private func next(isLast: Bool) {
        index += 1
        count = 0
        guard isLast else { return }
        practices.changeToday { if isMorning { $0.hadMorning = true } else { $0.hadEvening = true } }
    }
}
