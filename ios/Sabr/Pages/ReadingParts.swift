import SwiftUI

extension Sura {
    /// The name as the user knows it: in Arabic letters, or in Latin ones.
    var name: String { needsTransliteration ? latin : arabic }
}

extension Quran {
    /// Such as "Al-Baqara 2:255".
    func place(_ ayah: Int) -> String { Say.text("quran_place", [sura(of: ayah).name, reference(ayah)]) }
}

extension Hadith {
    /// Where it stands and how sound it is, such as "Narrated by Muslim (Authentic)".
    var origin: String {
        let ends = CharacterSet(charactersIn: ".۔ ")
        return Say.text("hadith_source", [source.trimmingCharacters(in: ends), grade.trimmingCharacters(in: ends)])
    }

    /// The number is a name to look it up by, so it stands there as 3298 and not as 3,298.
    var credit: String {
        Say.text("hadith_credit", [id]).replacingOccurrences(of: Say.number(id), with: id.formatted(.number.grouping(.never).locale(Languages.locale)))
    }
    /// Whole, as it is sent to someone.
    var asText: String { "\(text)\n\n\(source)\n\(grade)\n\n\(credit)" }
}

extension String {
    /// Whether the first letter that has a direction is an Arabic one.
    var isRightToLeft: Bool {
        for sign in unicodeScalars where sign.properties.isAlphabetic {
            switch sign.value {
            case 0x590...0x8FF, 0xFB1D...0xFDFF, 0xFE70...0xFEFC: return true
            default: return false
            }
        }
        return false
    }
}

/// Words in whichever language they were written or published, from the side where that language begins.
struct Written: View {
    let text: String
    var alignment = TextAlignment.leading
    /// The number of a note, such as [12], stands back so that it does not disturb.
    var hasNotes = false
    @Environment(\.windowColors) private var colors

    init(_ text: String, alignment: TextAlignment = .leading, hasNotes: Bool = false) {
        self.text = text
        self.alignment = alignment
        self.hasNotes = hasNotes
    }

    var body: some View {
        (hasNotes ? withQuietNotes : Text(text))
            .multilineTextAlignment(alignment)
            // Where a page lacks a hair of height iPhone would leave out the end of the text.
            .fixedSize(horizontal: false, vertical: true)
            .frame(maxWidth: .infinity, alignment: alignment == .center ? .center : .leading)
            .environment(\.layoutDirection, text.isRightToLeft ? .rightToLeft : .leftToRight)
    }

    private var withQuietNotes: Text {
        var rest = text[...], whole = Text("")
        while let note = rest.range(of: #"\[\d+\]"#, options: .regularExpression) {
            whole = whole + Text(rest[..<note.lowerBound])
                + Text(rest[note]).font(Font(Typeface.font(10, weight: 500))).foregroundColor(colors.inkSoft)
            rest = rest[note.upperBound...]
        }
        return whole + Text(rest)
    }
}

/// An ayah, or another long passage of the Qur'an or of dhikr.
struct AyahText: View {
    let words: String
    var size: CGFloat = 25
    var alignment = NSTextAlignment.right
    @Environment(\.windowColors) private var colors
    @ScaledMetric(relativeTo: .body) private var unit: CGFloat = 1

    var body: some View {
        ArabicText(text: Script(size: size * min(unit, 1.7), ink: colors.ink, alignment: alignment).write(words))
            .accessibilityLabel(words)
    }
}

struct Waiting: View {
    @Environment(\.windowColors) private var colors

    var body: some View { ProgressView().tint(colors.ink).frame(maxWidth: .infinity, maxHeight: .infinity) }
}

struct RoundFace: View {
    let icon: String

    var body: some View {
        Image(systemName: icon).font(.system(size: 20, weight: .semibold)).frame(width: 48, height: 48).contentShape(Circle())
    }
}

struct RoundButton: View {
    let icon: String
    let label: String
    var feeling = Feelings.tap
    let action: () -> Void

    var body: some View {
        Button {
            Touch.play(feeling)
            action()
        } label: { RoundFace(icon: icon) }
            .buttonStyle(PressDepth())
            .accessibilityLabel(label)
    }
}

/// Begins a talk in the group people already have, about the very words, with their source beside them.
struct TalkRow: View {
    let words: String

    var body: some View {
        SettingRow(title: Say.text("talk_title"), detail: Say.text("talk_detail")) {
            Pass.on(["\(words)\n\n\(Say.text("talk_questions"))"])
        }
    }
}

/// Keeps an ayah or a hadith for later, or lets it go again.
struct KeepButton: View {
    let kind: Saved.Kind
    let id: Int
    /// Hears that it was kept.
    var onKept: () -> Void = {}
    @EnvironmentObject private var practices: PracticeStore

    var body: some View {
        let isKept = practices.practice.isSaved(kind, id)
        RoundButton(
            icon: isKept ? "bookmark.fill" : "bookmark", label: Say.text(isKept ? "keep_undo" : "keep"),
            feeling: isKept ? Feelings.letGo : Feelings.kept
        ) {
            practices.toggleSaved(kind, id)
            if !isKept { onKept() }
        }
    }
}

/// Opens the picture of an ayah or a hadith, to be sent to others.
struct ShareButton: View {
    let what: () -> Shareable
    @EnvironmentObject private var router: Router

    var body: some View { RoundButton(icon: "square.and.arrow.up", label: Say.text("share")) { router.share(what()) } }
}

/// An icon with its word beside it.
struct IconWord: View {
    let icon: String
    let text: String
    let action: () -> Void

    var body: some View {
        Button {
            Touch.tap()
            action()
        } label: {
            HStack(spacing: Spacing.sm) {
                Image(systemName: icon).font(.system(size: 18, weight: .semibold)).accessibilityHidden(true)
                Text(text).type(.label)
            }
            .padding(.horizontal, 10)
            .frame(minHeight: 48)
            .contentShape(Rectangle())
        }
        .buttonStyle(PressDepth())
    }
}

struct SearchField: View {
    private static let longest = 120

    let hint: String
    @Binding var text: String
    @Environment(\.windowColors) private var colors

    var body: some View {
        TextField(hint, text: $text, prompt: Text(hint).foregroundColor(colors.inkSoft))
            .type(.bodyLarge)
            .foregroundColor(colors.ink)
            .tint(colors.ink)
            .autocorrectionDisabled()
            .submitLabel(.search)
            .padding(.horizontal, 18)
            .frame(minHeight: 56)
            .background(colors.groove, in: RoundedRectangle(cornerRadius: 21, style: .continuous))
            .padding(.horizontal, Spacing.lg)
            .padding(.vertical, Spacing.sm)
            .onChange(of: text) { if $0.count > Self.longest { text = String($0.prefix(Self.longest)) } }
    }
}

/// A long list below a header that stays.
struct LongList<Content: View>: View {
    @ViewBuilder let content: () -> Content

    var body: some View {
        ScrollView(showsIndicators: false) {
            LazyVStack(alignment: .leading, spacing: 0, content: content)
                .padding(.bottom, Spacing.xl)
                .frame(maxWidth: Spacing.widest)
                .frame(maxWidth: .infinity)
        }
        .scrollDismissesKeyboard(.immediately)
        .mask(EdgeFade(top: 10))
    }
}

/// An ayah in a list: where it is, how it begins, and what it means.
struct AyahRow: View {
    let quran: Quran
    let ayah: Int
    let meaning: String?
    let onOpen: () -> Void
    @Environment(\.windowColors) private var colors

    var body: some View {
        Button {
            Touch.tap()
            onOpen()
        } label: {
            VStack(alignment: .leading, spacing: Spacing.sm) {
                Text(quran.place(ayah)).type(.titleMedium)
                Text(quran.beginning(ayah).keepingMarks)
                    .multilineTextAlignment(.leading)
                    .frame(maxWidth: .infinity, alignment: .leading)
                    .scripture(22)
                if let meaning {
                    Written(meaning.beginning(130), hasNotes: true).type(.bodyMedium).foregroundColor(colors.inkSoft)
                }
            }
            .padding(.horizontal, Spacing.lg)
            .padding(.vertical, 14)
        }
        .buttonStyle(RowPress())
    }
}

struct HadithRow: View {
    let hadith: Hadith
    let onOpen: () -> Void
    @Environment(\.windowColors) private var colors

    var body: some View {
        Button {
            Touch.tap()
            onOpen()
        } label: {
            VStack(alignment: .leading, spacing: Spacing.xs) {
                HadithWords(hadith.text.beginning(260), style: .bodyLarge)
                Text(hadith.origin).type(.labelSmall).foregroundColor(colors.inkSoft).multilineTextAlignment(.leading)
            }
            .padding(.horizontal, Spacing.lg)
            .padding(.vertical, 14)
        }
        .buttonStyle(RowPress())
    }
}

/// Arabic with its vowel signs needs more room between the lines than other words of the app.
struct HadithWords: View {
    let text: String
    let style: TypeStyle
    var alignment = TextAlignment.leading

    init(_ text: String, style: TypeStyle, alignment: TextAlignment = .leading) {
        self.text = text
        self.style = style
        self.alignment = alignment
    }

    var body: some View { Written(text, alignment: alignment).type(style, isRoomy: Say.text("content_language") != "en") }
}
