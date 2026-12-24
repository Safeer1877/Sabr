import SwiftUI

/// Help for the heart: beads to count on, the way back after a slip, daily remembrance and the user's reason.
struct HeartPage: View {
    @EnvironmentObject private var stage: WindowStage
    @EnvironmentObject private var journeys: JourneyStore
    @EnvironmentObject private var router: Router

    var body: some View {
        PlacePage(tab: .heart) {
            BeadSpace(beads: stage.beads)
            SettingRow(title: Say.text("tawbah_row"), detail: Say.text("tawbah_row_detail")) { router.open(.tawbah) }
                .padding(.top, Spacing.md)
            SettingRow(title: Say.text("adhkar_title"), detail: Say.text("adhkar_row")) { router.open(.adhkar) }
            SettingRow(title: Say.text("journey_title"), detail: summary) { router.open(.journey) }
            Paragraph(Say.text("heart_intro")).padding(.top, Spacing.md)
        }
    }

    private var summary: String {
        let journey = journeys.journey
        if journey.overcame > 0 { return Say.count("journey_overcame", journey.overcame) }
        return journey.intention.isEmpty ? Say.text("journey_row_empty") : journey.intention
    }
}

/// The string of beads floats here. Each tap anywhere on it moves one bead along.
private struct BeadSpace: View {
    @ObservedObject var beads: Beads
    @EnvironmentObject private var stage: WindowStage
    @Environment(\.windowColors) private var colors
    @Environment(\.room) private var room

    var body: some View {
        StageSpace(above: room.placeTop)
            .onTapGesture(perform: count)
            .accessibilityElement()
            .accessibilityLabel(Say.text("tasbih_tap"))
            .accessibilityValue(Say.text("tasbih_count", [beads.count]))
            .accessibilityAddTraits([.isButton, .updatesFrequently])
            .accessibilityAction { count() }
        let all = ReflectionLibrary.bundled.remembrances
        if !all.isEmpty {
            let remembrance = all[beads.remembrance % all.count], hint = Say.text("heart_beads")
            VStack(spacing: Spacing.xs) {
                Text(remembrance.arabic).scripture(27)
                Text(needsTransliteration ? "\(remembrance.transliteration)\n\(hint)" : hint)
                    .type(.bodyMedium)
                    .foregroundColor(colors.inkSoft)
            }
            .multilineTextAlignment(.center)
            .frame(maxWidth: .infinity)
            .padding(.horizontal, Spacing.lg)
        }
    }

    private func count() {
        stage.beads.next()
        stage.nudges += 1
        if stage.beads.isRoundDone { Touch.done() } else { Touch.tap() }
    }
}

/// The user's own reason, what their notes show, and a way to erase it all. Slips are never counted here.
struct JourneyPage: View {
    @EnvironmentObject private var journeys: JourneyStore
    @EnvironmentObject private var router: Router
    @Environment(\.windowColors) private var colors
    @State private var intention = ""
    @State private var asksToErase = false

    var body: some View {
        let journey = journeys.journey
        ScreenColumn {
            ScreenHeader(title: Say.text("journey_title")) { router.back() }
            Paragraph(Say.text("journey_intro"))
            WritingField(label: Say.text("journey_intention"), text: $intention, lines: 2)
                .onChange(of: intention) { if $0.count > Journey.maxIntention { intention = String($0.prefix(Journey.maxIntention)) } }
            PrimaryButton(
                text: Say.text("save"),
                isEnabled: intention.trimmingCharacters(in: .whitespacesAndNewlines) != journey.intention
            ) {
                journeys.saveIntention(intention)
                intention = journeys.journey.intention
                UIApplication.shared.sendAction(#selector(UIResponder.resignFirstResponder), to: nil, from: nil, for: nil)
            }
            .padding(.horizontal, Spacing.lg)
            if journey.overcame > 0 {
                SectionTitle(Say.text("journey_wins_title"))
                Paragraph(Say.count("journey_overcame", journey.overcame))
            }
            pattern(journey)
            SectionTitle(Say.text("about_privacy"))
            Paragraph(Say.text("journey_privacy"))
            QuietButton(text: Say.text(asksToErase ? "journey_erase_confirm" : "journey_erase"), color: colors.alarm) {
                if asksToErase {
                    journeys.erase()
                    intention = ""
                }
                asksToErase.toggle()
            }
            .padding(.horizontal, Spacing.md)
        }
        .onAppear { intention = journey.intention }
    }

    @ViewBuilder private func pattern(_ journey: Journey) -> some View {
        let time = journey.hardestTime(in: .current), trigger = journey.usualTrigger
        if time != nil || trigger != nil { SectionTitle(Say.text("journey_pattern_title")) }
        if let time { Paragraph(Say.text("journey_pattern_time", [Say.text(time.textKey)])) }
        if let trigger { Paragraph(Say.text("journey_pattern_trigger", [Say.text(trigger.textKey)])) }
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
            ChoicePills(options: Trigger.allCases, selected: trigger, label: { Say.text($0.textKey) }) {
                trigger = trigger == $0 ? nil : $0
            }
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
    @EnvironmentObject private var router: Router
    @Environment(\.windowColors) private var colors
    @State private var isMorning = Calendar.current.component(.hour, from: Date()) <= 12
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
                isMorning = $0
                index = 0
                count = 0
            }
            progress(Double(index) / Double(max(1, adhkar.count)))
            if adhkar.indices.contains(index) {
                let dhikr = adhkar[index]
                words(dhikr)
                SoftButton(text: Say.text("adhkar_skip")) { next() }
                    .padding(.horizontal, Spacing.lg)
                    .padding(.vertical, Spacing.sm)
                Paragraph(Say.text("adhkar_source", [dhikr.source]))
            } else {
                Paragraph(Say.text("adhkar_complete"))
                PrimaryButton(text: Say.text("after_off_done")) { router.back() }.padding(Spacing.lg)
            }
        }
    }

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

    private func words(_ dhikr: Dhikr) -> some View {
        Button {
            if count + 1 >= dhikr.times {
                Touch.done()
                next()
            } else {
                Touch.tap()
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

    private func next() {
        index += 1
        count = 0
    }
}
