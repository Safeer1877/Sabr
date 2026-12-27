import SwiftUI

/// The two shapes a picture can have: the whole screen of a phone, or a post.
enum PictureShape: CaseIterable {
    case story, post

    /// In points of a card that is 380 wide.
    var size: CGSize { CGSize(width: 380, height: self == .story ? 380 * 16 / 9 : 475) }
    var textKey: String { "share_\(self)" }
    /// Apps lay their own buttons over the top and the foot of a story, so nothing may stand there.
    var top: CGFloat { self == .story ? 164 : 92 }
    var foot: CGFloat { self == .story ? 172 : 106 }
    var room: CGFloat { size.height - top - foot }
}

/// What a picture says. Without `arabic` or without `meaning` the other stands alone.
struct PictureWords {
    let arabic: String?
    let meaning: String?
    let source: String
    var credit = ""
    var isQuran = false
    var sign: String?
}

/// Paints words as a picture that can be sent to others. They are always there to the last one, with their
/// source. What is too long goes on in a second picture.
@MainActor
struct Picture {
    private static let sizes: [CGFloat] = [30, 27, 24, 22, 20, 18, 16, 15, 14]
    private static let smaller: [CGFloat] = [14, 13, 12, 11, 10, 9]
    /// The words of the Qur'an rather go on in one more picture than become small.
    private static let quranParts: [CGFloat] = [18, 16, 14, 12]
    private static let width: CGFloat = 328, between: CGFloat = 22, shortestPart = 80, smallestMeaning: CGFloat = 13
    /// The second of its life at which a drawing is taken.
    private static let moment = 6.0
    /// 1080 pixels wide, as the apps that show such pictures want them.
    private static let scale: CGFloat = 1_080 / 380

    let words: PictureWords
    let look: PictureLook
    let shape: PictureShape

    @MainActor
    struct Page {
        var arabic: NSAttributedString?
        var text: NSAttributedString?

        var height: CGFloat {
            let words = [arabic, text].compactMap { $0 }
            return words.map(Picture.height).reduce(0, +) + (words.count > 1 ? Picture.between : 0)
        }
    }

    /// The largest letters with which everything fits on one picture, or else the smallest on several.
    var pages: [Page] {
        for size in Self.sizes {
            // The meaning of an ayah stands back behind its own words.
            let below = words.isQuran && words.arabic != nil ? max((size * 2 / 3).rounded(), Self.smallestMeaning) : size
            let page = Page(arabic: words.arabic.map { original($0, size) }, text: words.meaning.map { Self.write($0, below) })
            if page.height <= shape.room { return [page] }
        }
        let cut = words.isQuran ? Quran.inParts : Spoken.inParts
        return (words.arabic.map { fit($0, words.isQuran ? Self.quranParts : Self.smaller, cut, original) } ?? []).map { Page(arabic: $0) }
            + (words.meaning.map { fit($0, Self.smaller, Spoken.inParts, Self.write) } ?? []).map { Page(text: $0) }
    }

    /// The words as they were said, and those of the Qur'an in the letters they have in the reader.
    private func original(_ text: String, _ size: CGFloat) -> NSAttributedString {
        words.isQuran ? CardText.write(ayah: text, size: size) : Self.write(text, size * 1.08)
    }

    /// Cuts only where `cut` allows it, into as few parts as fit. One long sentence is never cut, so for it the
    /// letters become smaller than anywhere else.
    private func fit(
        _ text: String, _ sizes: [CGFloat], _ cut: (String, Int) -> [String], _ write: (String, CGFloat) -> NSAttributedString
    ) -> [NSAttributedString] {
        for size in Self.sizes {
            let whole = write(text, size)
            if Self.height(whole) <= shape.room { return [whole] }
        }
        for size in sizes {
            var most = text.unicodeScalars.count
            while most > Self.shortestPart {
                let parts = cut(text, most).map { write($0, size) }
                if parts.allSatisfy({ Self.height($0) <= shape.room }) { return parts }
                most = most * 4 / 5
            }
        }
        return cut(text, Self.shortestPart).map { write($0, sizes[sizes.count - 1]) }
    }

    func paint() -> [UIImage] {
        let whole = CGRect(origin: .zero, size: shape.size), pages = pages
        let ground = Self.ground(look, shape) { [words, shape] context, size in
            guard let sign = words.sign else { return }
            context.sign(sign, 34, CGPoint(x: size.width / 2, y: shape.top - 36), Color(CardText.light))
        }
        return pages.enumerated().map { index, page in
            Self.canvas(shape).image { _ in
                ground?.draw(in: whole)
                var top = shape.top + (shape.room - page.height) / 2
                for words in [page.arabic, page.text].compactMap({ $0 }) { top += draw(words, at: top) + Self.between }
                foot(pages.count > 1 ? "\(index + 1)/\(pages.count)" : nil)
            }
        }
    }

    /// The days with Sabr as a picture: only the number, and nothing of what was done in them.
    static func days(_ days: Int, _ words: String, _ look: PictureLook, _ shape: PictureShape) -> UIImage {
        let whole = CGRect(origin: .zero, size: shape.size)
        let ground = Self.ground(look, shape)
        // As large as it can be in one line, also after ten thousand days.
        let numbers = [110, 96, 84, 72, 60].map { line(Say.number(days), $0, CardText.ink) }
        let lines = [numbers.first { $0.size().width <= width } ?? numbers[numbers.count - 1], line(words, 24, CardText.ink)]
        return canvas(shape).image { _ in
            ground?.draw(in: whole)
            var top = (whole.height - lines.map(height).reduce(0, +)) / 2
            for words in lines { top += draw(words, at: top, in: shape) }
            _ = draw(line("Sabr", 18, CardText.light), at: whole.height - shape.foot, in: shape)
        }
    }

    private static func ground(
        _ look: PictureLook, _ shape: PictureShape, sign: @escaping (GraphicsContext, CGSize) -> Void = { _, _ in }
    ) -> UIImage? {
        let scene = LivingScene(look.kind, seed: look.seed)
        let drawing = ImageRenderer(content: Canvas { context, size in
            scene.draw(context, size, time: moment)
            scene.veil(context, size)
            sign(context, size)
        }.frame(width: shape.size.width, height: shape.size.height))
        drawing.scale = scale
        return drawing.uiImage
    }

    private static func canvas(_ shape: PictureShape) -> UIGraphicsImageRenderer {
        let format = UIGraphicsImageRendererFormat()
        format.scale = scale
        format.opaque = true
        return UIGraphicsImageRenderer(size: shape.size, format: format)
    }

    private func foot(_ part: String?) {
        var top = shape.size.height - shape.foot + 14
        let source = [words.source, part].compactMap { $0 }.joined(separator: "  ")
        for (text, size, color) in [
            (source, 12, CardText.ink), (words.credit, 9, CardText.ink.withAlphaComponent(CardText.quiet)), ("Sabr", 15, CardText.light),
        ] as [(String, CGFloat, UIColor)] where !text.isEmpty {
            top += draw(Self.line(text, size, color), at: top) + 5
        }
    }

    private static func line(_ text: String, _ size: CGFloat, _ color: UIColor) -> NSAttributedString {
        let form = NSMutableParagraphStyle()
        form.alignment = .center
        return NSAttributedString(string: text, attributes: [
            .font: Typeface.font(size, weight: 600), .foregroundColor: color, .paragraphStyle: form,
        ])
    }

    private func draw(_ words: NSAttributedString, at top: CGFloat) -> CGFloat { Self.draw(words, at: top, in: shape) }

    private static func draw(_ words: NSAttributedString, at top: CGFloat, in shape: PictureShape) -> CGFloat {
        let high = height(words)
        let place = CGRect(x: (shape.size.width - width) / 2, y: top, width: width, height: high)
        words.draw(with: place, options: [.usesLineFragmentOrigin, .usesFontLeading], context: nil)
        return high
    }

    private static func write(_ text: String, _ size: CGFloat) -> NSAttributedString {
        CardText.write(text, size: size, alignment: .center, hasShade: true)
    }

    private static func height(_ words: NSAttributedString) -> CGFloat {
        let most = CGSize(width: width, height: .greatestFiniteMagnitude)
        return words.boundingRect(with: most, options: [.usesLineFragmentOrigin, .usesFontLeading], context: nil).height.rounded(.up)
    }
}
