import SwiftUI

/// Arabic and Urdu readers read the Arabic script, so Latin letters would only be in the way.
var needsTransliteration: Bool { Say.text("content_language") == "en" }

/// Words of the Qur'an or of dhikr, from right to left whatever language Sabr speaks.
struct Passage: View {
    let arabic: String

    var body: some View {
        Text(arabic.keepingMarks)
            .multilineTextAlignment(.leading)
            .frame(maxWidth: .infinity, alignment: .leading)
            .scripture()
    }
}

/// The meaning in the reader's language. Arabic readers see only the original.
struct MeaningText: View {
    let meaning: Meaning

    init(_ meaning: Meaning) { self.meaning = meaning }

    var body: some View {
        let language = Say.text("content_language")
        if let text = meaning.inLanguage(language) {
            // Some meanings exist only in English, and those are read from left to right.
            let isUrdu = language == "ur" && text == meaning.urdu && meaning.urdu != meaning.english
            Text(text).environment(\.layoutDirection, isUrdu ? .rightToLeft : .leftToRight)
        }
    }
}

struct VersePassage: View {
    var startAt: String?
    @Environment(\.windowColors) private var colors
    @State private var index: Int?

    var body: some View {
        let verses = ReflectionLibrary.bundled.verses
        if !verses.isEmpty {
            let shown = index ?? verses.firstIndex { $0.reference == startAt } ?? 0
            let verse = verses[shown % verses.count]
            VStack(alignment: .leading, spacing: Spacing.md) {
                VStack(alignment: .leading, spacing: Spacing.md) {
                    Passage(arabic: verse.arabic)
                    MeaningText(verse.meaning).type(.bodyLarge)
                    VStack(alignment: .leading, spacing: 2) {
                        Text(Say.text("reflection_reference", [verse.reference])).type(.label)
                        if Say.text("content_language") != "ar" {
                            Text(Say.text("reflection_attribution")).type(.labelSmall).foregroundColor(colors.inkSoft)
                        }
                    }
                }
                .id(shown)
                .transition(.opacity)
                QuietButton(text: Say.text("reflection_next")) {
                    withAnimation(.easeOut(duration: 0.4)) { index = shown + 1 }
                }
                .frame(maxWidth: .infinity, alignment: .trailing)
            }
        }
    }
}

/// Dhikr to count in a hard moment, on one large bead.
struct TasbihCounter: View {
    private static let round = 33

    @Environment(\.windowColors) private var colors
    @State private var index = 0
    @State private var count = 0

    var body: some View {
        let all = ReflectionLibrary.bundled.remembrances
        if !all.isEmpty {
            let remembrance = all[index % all.count]
            VStack(spacing: Spacing.sm) {
                Text(remembrance.arabic).scripture(27)
                if needsTransliteration { Text(remembrance.transliteration).type(.titleMedium) }
                MeaningText(remembrance.meaning).type(.bodyMedium).foregroundColor(colors.inkSoft)
                bead
                QuietButton(text: Say.text("tasbih_next")) {
                    index += 1
                    count = 0
                }
            }
            .multilineTextAlignment(.center)
            .frame(maxWidth: .infinity)
        }
    }

    private var bead: some View {
        Button {
            count += 1
            if count % Self.round == 0 { Touch.done() } else { Touch.tap() }
        } label: {
            ZStack {
                BeadFace(solid: colors.solid, deep: colors.solidDeep)
                VStack(spacing: 2) {
                    Text(Say.text("tasbih_count", [count]))
                        .type(.displaySmall)
                        .id(count)
                        .transition(.asymmetric(
                            insertion: .offset(y: 16).combined(with: .opacity),
                            removal: .offset(y: -16).combined(with: .opacity)
                        ))
                    Text(Say.text("tasbih_tap")).type(.labelSmall)
                }
                .foregroundColor(colors.onSolid)
                .dynamicTypeSize(...DynamicTypeSize.xxLarge)
            }
            .frame(width: 156, height: 156)
            .contentShape(Circle())
        }
        .buttonStyle(PressDepth())
        .animation(.easeOut(duration: 0.18), value: count)
        .padding(.vertical, Spacing.sm)
        .accessibilityLabel(Say.text("tasbih_tap"))
        .accessibilityValue(Say.text("tasbih_count", [count]))
    }
}

/// A large bead to press, like one bead of a misbaha.
private struct BeadFace: View {
    let solid: Color
    let deep: Color

    var body: some View {
        ZStack {
            Circle().fill(solid)
            Circle().fill(RadialGradient(
                stops: [
                    .init(color: .white.opacity(0.35), location: 0), .init(color: .clear, location: 0.62),
                    .init(color: deep.opacity(0.7), location: 1),
                ],
                center: UnitPoint(x: 0.35, y: 0.325), startRadius: 0, endRadius: 117
            ))
            Circle().fill(RadialGradient(
                colors: [.white.opacity(0.6), .clear], center: UnitPoint(x: 0.325, y: 0.275), startRadius: 0, endRadius: 35
            ))
            Circle().strokeBorder(
                LinearGradient(colors: [.white.opacity(0.7), .white.opacity(0.05)], startPoint: .top, endPoint: .bottom),
                lineWidth: 1.5
            )
        }
        .accessibilityHidden(true)
    }
}
