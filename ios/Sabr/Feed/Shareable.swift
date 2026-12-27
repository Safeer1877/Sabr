import UIKit

/// The drawing behind the words: what it shows, and how chance has laid it out.
struct PictureLook: Hashable {
    let kind: SceneKind
    let seed: Int

    static var any: PictureLook { of(SceneKind.allCases) }

    /// Another drawing, never of the same kind.
    var other: PictureLook { Self.of(SceneKind.allCases.filter { $0 != kind }) }

    private static func of(_ kinds: [SceneKind]) -> PictureLook {
        PictureLook(kind: kinds.randomElement() ?? .night, seed: Int.random(in: 0...Int(Int32.max)))
    }
}

/// Something that can be sent to others, as a picture or as text.
struct Shareable: Identifiable {
    enum What {
        /// Always its own words, and their meaning below them when there is a translation.
        case ayah(arabic: String, meaning: String?, place: String, credit: String)
        case hadith(Hadith, sign: String?)
        /// The days with Sabr: only the number, and nothing of what was done in them.
        case days(Int, String)
    }

    let id = UUID()
    let what: What
    /// The drawing the picture begins with.
    var look = PictureLook.any
    var onShared: () -> Void = {}

    /// Whose translation it is belongs beside every translation.
    static func ayah(_ arabic: String, meaning: String?, place: String, credit: String?, look: PictureLook = .any) -> Shareable {
        Shareable(
            what: .ayah(arabic: arabic, meaning: meaning?.withoutNotes, place: place, credit: meaning == nil ? "" : credit ?? ""), look: look
        )
    }

    static func hadith(_ hadith: Hadith, sign: String? = nil, look: PictureLook = .any, onShared: @escaping () -> Void = {}) -> Shareable {
        Shareable(what: .hadith(hadith, sign: sign), look: look, onShared: onShared)
    }

    static func days(_ days: Int, _ words: String) -> Shareable { Shareable(what: .days(days, words)) }

    var text: String {
        switch what {
        case .ayah(let arabic, let meaning, let place, let credit):
            return [arabic, meaning, place, credit].compactMap { $0 }.filter { !$0.isEmpty }.joined(separator: "\n\n")
        case .hadith(let hadith, _): return hadith.asText
        case .days(let days, let words): return "\(Say.number(days)) \(words)"
        }
    }

    /// `isFull` says whether an ayah has its meaning below it. A hadith has its `original` above it, if there is one.
    @MainActor
    func paint(_ look: PictureLook, _ shape: PictureShape, isFull: Bool, original: String?) -> [UIImage] {
        switch what {
        case .ayah(let arabic, let meaning, let place, let credit):
            let isFull = isFull && meaning != nil
            return Picture(
                words: PictureWords(
                    arabic: arabic, meaning: isFull ? meaning : nil, source: place, credit: isFull ? credit : "", isQuran: true, sign: "quran"
                ),
                look: look, shape: shape
            ).paint()
        case .hadith(let hadith, let sign):
            return Picture(
                words: PictureWords(arabic: original, meaning: hadith.text, source: hadith.origin, credit: hadith.credit, sign: sign),
                look: look, shape: shape
            ).paint()
        case .days(let days, let words): return [Picture.days(days, words, look, shape)]
        }
    }
}

extension String {
    /// Without the numbers of notes, such as [12], where they cannot be opened.
    var withoutNotes: String { replacingOccurrences(of: #"\[\d+\]"#, with: "", options: .regularExpression) }
}
