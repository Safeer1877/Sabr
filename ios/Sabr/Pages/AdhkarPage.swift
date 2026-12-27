import SwiftUI

/// Morning and evening remembrances, one at a time. A tap below or on the words counts; the next one
/// follows by itself.
struct AdhkarPage: View {
    private static let countHigh: CGFloat = 88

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
        VStack(alignment: .leading, spacing: Spacing.xs) {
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
                let dhikr = adhkar[index], count = { say(dhikr, isLast: index == adhkar.count - 1) }
                // Each one begins at its top, however far the one before it was scrolled.
                ScrollView(showsIndicators: false) {
                    VStack(alignment: .leading, spacing: 0) {
                        words(dhikr, count)
                        Paragraph(Say.text("adhkar_source", [dhikr.source])).padding(.bottom, Spacing.xl)
                    }
                }
                .mask(EdgeFade())
                .id([isMorning ? 1 : 0, index])
                foot(dhikr, count)
            } else {
                // A moment of rest in the middle of the page, before one goes on with the day.
                Text(Say.text("adhkar_complete"))
                    .type(.headlineSmall).multilineTextAlignment(.center).padding(.horizontal, Spacing.xl)
                    .frame(maxWidth: .infinity, maxHeight: .infinity)
                PrimaryButton(text: Say.text("after_off_done")) { router.back() }.padding(.horizontal, Spacing.lg).padding(.bottom, Spacing.sm)
            }
        }
        .frame(maxWidth: Spacing.widest, maxHeight: .infinity, alignment: .top)
        .frame(maxWidth: .infinity)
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

    private func words(_ dhikr: Dhikr, _ count: @escaping () -> Void) -> some View {
        Button(action: count) {
            VStack(alignment: .leading, spacing: Spacing.md) {
                Passage(arabic: dhikr.arabic)
                if needsTransliteration {
                    Text(dhikr.transliteration).type(.bodyMedium).foregroundColor(colors.inkSoft)
                }
                MeaningText(dhikr.meaning).type(.bodyLarge)
            }
            .multilineTextAlignment(.leading)
            .padding(.horizontal, Spacing.lg)
            .padding(.vertical, Spacing.md)
        }
        .buttonStyle(RowPress())
        .accessibilityHint(Say.text("tasbih_tap"))
    }

    /// Where the thumb is: a wide button that counts, and next to it the way past this one.
    private func foot(_ dhikr: Dhikr, _ say: @escaping () -> Void) -> some View {
        HStack(spacing: Spacing.sm) {
            SoftButton(text: Say.text("adhkar_skip")) { next(isLast: false) }.frame(maxWidth: 112)
            Button(action: say) {
                VStack(spacing: 2) {
                    Text(Say.text("tasbih_tap")).type(.label)
                    Text(Say.text("adhkar_count", [count, dhikr.times])).type(.titleLarge)
                }
                .multilineTextAlignment(.center)
                .foregroundColor(colors.onInk)
                .padding(.horizontal, Spacing.md)
                .padding(.vertical, Spacing.sm)
                .frame(maxWidth: .infinity, minHeight: Self.countHigh)
                .background(colors.ink, in: RoundedRectangle(cornerRadius: 26, style: .continuous))
            }
            .buttonStyle(PressDepth())
        }
        .dynamicTypeSize(...DynamicTypeSize.accessibility2)
        .padding(.horizontal, Spacing.lg)
        .padding(.bottom, Spacing.sm)
    }

    private func say(_ dhikr: Dhikr, isLast: Bool) {
        if let known = ReflectionLibrary.bundled.remembrance(in: dhikr) { practices.countDhikr(known.key) }
        if count + 1 >= dhikr.times {
            Touch.play(Feelings.roundDone)
            next(isLast: isLast)
        } else {
            Touch.play(Feelings.bead(count + 1, of: dhikr.times))
            count += 1
        }
    }

    /// Only the last one that was said to its end finishes them, not a last one that was skipped.
    private func next(isLast: Bool) {
        index += 1
        count = 0
        guard isLast else { return }
        practices.changeToday { if isMorning { $0.hadMorning = true } else { $0.hadEvening = true } }
    }
}
