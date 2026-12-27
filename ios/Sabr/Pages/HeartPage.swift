import SwiftUI

/// Help for the heart: a hand in a hard moment, beads to count on, the way back after a slip, and the diary.
struct HeartPage: View {
    @EnvironmentObject private var journeys: JourneyStore
    @EnvironmentObject private var practices: PracticeStore
    @EnvironmentObject private var router: Router
    @EnvironmentObject private var stage: WindowStage

    var body: some View {
        let today = practices.today
        PlacePage(tab: .heart) {
            BeadSpace()
            VStack(alignment: .leading, spacing: 0) {
                BeadWords()
                SettingRow(title: Say.text("tawbah_row"), detail: Say.text("tawbah_row_detail")) { router.open(.tawbah) }
                SettingRow(title: Say.text("adhkar_title"), detail: Say.text(adhkar(today))) { router.open(.adhkar) }
                SettingRow(title: Say.text("diary_title"), detail: diary) { router.open(.journey) }
                SettingRow(title: Say.text("years_title"), detail: Say.text("years_row_detail")) { router.open(.years) }
                Paragraph(Say.text("heart_intro")).padding(.top, Spacing.md)
            }
            .underWater(stage)
        } foot: {
            // What is reached for most, where the thumb is: the beads, and help, which nobody must have to look for.
            HStack(spacing: Spacing.sm) {
                SoftButton(text: Say.text("beads_open")) { router.open(.beads) }.frame(maxWidth: 124)
                PrimaryButton(text: Say.text("home_struggling")) { router.open(.calm) }
            }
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

/// The string of beads floats here. A tap counts the first one and opens the room where one goes on with a thumb.
private struct BeadSpace: View {
    private static let lower: CGFloat = 0.06, lowest: CGFloat = 0.14

    @EnvironmentObject private var practices: PracticeStore
    @EnvironmentObject private var router: Router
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
                practices.countBead(stage, at: finger, in: room)
                router.open(.beads)
            }
            .accessibilityElement()
            .accessibilityLabel(Say.text("tasbih_tap"))
            .accessibilityValue(Say.text("tasbih_count", [practices.practice.beads.count]))
            .accessibilityAddTraits([.isButton, .updatesFrequently])
            .accessibilityAction {
                practices.countBead(stage)
                router.open(.beads)
            }
    }
}

/// What is being said, how much of it today, and the way to the record and the other remembrances.
private struct BeadWords: View {
    @EnvironmentObject private var router: Router

    var body: some View {
        Button {
            Touch.tap()
            router.open(.dhikr)
        } label: {
            VStack(spacing: Spacing.xs) {
                SaidOnBeads(firstWords: Say.text("heart_beads"))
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
            ) { choose(nil) }
            ForEach(Array(ReflectionLibrary.bundled.remembrances.enumerated()), id: \.offset) { index, remembrance in
                let ever = practice.total(of: remembrance.key)
                DhikrRow(
                    title: remembrance.arabic,
                    detail: ever == 0
                        ? remembrance.meaning.inLanguage(Say.text("content_language")) ?? Say.text("dhikr_not_yet")
                        : Say.text("dhikr_counts", [today.dhikr[remembrance.key] ?? 0, ever]),
                    latin: needsTransliteration ? remembrance.transliteration : nil, isArabic: true,
                    isSelected: practice.beads.isOwn && practice.beads.remembrance == index
                ) { choose(index) }
            }
            Paragraph(Say.text("dhikr_private")).padding(.top, Spacing.md)
        }
    }

    /// To the beads with it, which are often where the user came from.
    private func choose(_ index: Int?) {
        practices.chooseDhikr(index)
        router.openBeads()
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
