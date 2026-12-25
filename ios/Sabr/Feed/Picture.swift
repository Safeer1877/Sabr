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

/// Paints a hadith as a picture that can be sent to others. The hadith is always there to its last word, with
/// its source and how sound it is. One that is too long goes on in a second picture.
@MainActor
struct Picture {
    private static let sizes: [CGFloat] = [30, 27, 24, 22, 20, 18, 16, 15, 14]
    private static let smaller: [CGFloat] = [14, 13, 12, 11, 10, 9]
    private static let width: CGFloat = 328, between: CGFloat = 22, shortestPart = 80
    /// The second of its life at which a drawing is taken.
    private static let moment = 6.0
    /// 1080 pixels wide, as the apps that show such pictures want them.
    private static let scale: CGFloat = 1_080 / 380

    let hadith: Hadith
    /// The words of the original, to stand above their meaning.
    let arabic: String?
    let subject: String
    let scene: LivingScene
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
            let page = Page(arabic: arabic.map { Self.write($0, size * 1.08) }, text: Self.write(hadith.text, size))
            if page.height <= shape.room { return [page] }
        }
        return (arabic.map { fit($0, grown: 1.08) } ?? []).map { Page(arabic: $0) } + fit(hadith.text).map { Page(text: $0) }
    }

    /// Cuts only at the end of a sentence, into as few parts as fit. One long sentence is never cut, so for it
    /// the letters become smaller than anywhere else.
    private func fit(_ text: String, grown: CGFloat = 1) -> [NSAttributedString] {
        for size in Self.smaller {
            var most = text.unicodeScalars.count
            while most > Self.shortestPart {
                let parts = Spoken.inParts(text, most: most).map { Self.write($0, size * grown) }
                if parts.allSatisfy({ Self.height($0) <= shape.room }) { return parts }
                most = most * 4 / 5
            }
        }
        return Spoken.inParts(text, most: Self.shortestPart).map { Self.write($0, Self.smaller[Self.smaller.count - 1] * grown) }
    }

    func paint() -> [UIImage] {
        let whole = CGRect(origin: .zero, size: shape.size), pages = pages
        let ground = Self.ground(scene, shape) { [subject, shape] context, size in
            context.sign(subject, 34, CGPoint(x: size.width / 2, y: shape.top - 36), Color(CardText.light))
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
    static func days(_ days: Int, _ words: String) -> UIImage {
        let shape = PictureShape.story, whole = CGRect(origin: .zero, size: shape.size)
        let ground = Self.ground(LivingScene(.night, seed: days), shape)
        // As large as it can be in one line, also after ten thousand days.
        let numbers = [110, 96, 84, 72, 60].map { line(days.formatted(), $0, CardText.ink) }
        let lines = [numbers.first { $0.size().width <= width } ?? numbers[numbers.count - 1], line(words, 24, CardText.ink)]
        return canvas(shape).image { _ in
            ground?.draw(in: whole)
            var top = (whole.height - lines.map(height).reduce(0, +)) / 2
            for words in lines { top += draw(words, at: top, in: shape) }
            _ = draw(line("Sabr", 18, CardText.light), at: whole.height - shape.foot, in: shape)
        }
    }

    private static func ground(
        _ scene: LivingScene, _ shape: PictureShape, sign: @escaping (GraphicsContext, CGSize) -> Void = { _, _ in }
    ) -> UIImage? {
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
        let source = [hadith.origin, part].compactMap { $0 }.joined(separator: "  ")
        for (text, size, color) in [
            (source, 12, CardText.ink), (hadith.credit, 9, CardText.ink.withAlphaComponent(CardText.quiet)), ("Sabr", 15, CardText.light),
        ] as [(String, CGFloat, UIColor)] {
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

/// Lets the user see the picture before anyone else does.
struct ShareSheet: View {
    private struct Wanted: Hashable {
        let id: Int?
        let hasArabic: Bool
        let shape: PictureShape
        let isOpen: Bool
    }

    @Binding var isOpen: Bool
    let card: FeedCard?
    @EnvironmentObject private var feed: FeedStore
    @EnvironmentObject private var reader: ReaderStore
    @Environment(\.windowLight) private var light
    @State private var shape = PictureShape.story
    @State private var hasArabic = false
    @State private var arabic: Hadith?
    @State private var pictures: [UIImage] = []

    var body: some View {
        Sheet(isOpen: $isOpen, title: Say.text("share_title"), highest: 0.92) {
            preview
            ChoicePills(options: PictureShape.allCases, selected: shape, label: { Say.text($0.textKey) }) { shape = $0 }
            if arabic != nil {
                SwitchRow(title: Say.text("share_arabic"), detail: Say.text("share_arabic_detail"), isOn: hasArabic) { hasArabic = $0 }
            }
            PrimaryButton(text: Say.text("share"), isEnabled: !pictures.isEmpty, action: share)
                .padding(.horizontal, Spacing.lg)
                .padding(.vertical, Spacing.sm)
        }
        .task(id: Wanted(id: card?.id, hasArabic: hasArabic, shape: shape, isOpen: isOpen)) { await paint() }
    }

    private var preview: some View {
        let colors = WindowColors(light, onGround: true), size = CGSize(width: 330 * shape.size.width / shape.size.height, height: 330)
        return ScrollView(.horizontal, showsIndicators: false) {
            HStack(spacing: Spacing.sm) {
                if pictures.isEmpty { colors.groove.frame(width: size.width, height: size.height) }
                ForEach(Array(pictures.enumerated()), id: \.offset) { _, picture in
                    Image(uiImage: picture).resizable().frame(width: size.width, height: size.height)
                        .clipShape(RoundedRectangle(cornerRadius: 18, style: .continuous))
                        .accessibilityLabel(Say.text("share_picture"))
                }
            }
            .padding(.horizontal, Spacing.lg)
            .padding(.vertical, Spacing.sm)
            .frame(maxWidth: .infinity)
        }
    }

    private func paint() async {
        guard isOpen, let card, let feed = feed.feed, let hadith = feed.hadiths[card.id] else { return }
        pictures = []
        arabic = feed.language == "ar" ? nil : await reader.books.hadiths("ar")[card.id]
        // The sheet rises first.
        try? await Task.sleep(nanoseconds: 250_000_000)
        if Task.isCancelled { return }
        let index = feed.cards.firstIndex(of: card) ?? 0
        pictures = Picture(
            hadith: hadith, arabic: hasArabic ? arabic?.text : nil, subject: card.subject,
            scene: LivingScene(feed.scenes.indices.contains(index) ? feed.scenes[index] : .night, seed: card.id), shape: shape
        ).paint()
    }

    private func share() {
        guard let card else { return }
        Pass.on(pictures, named: "sabr-\(card.id)") {
            feed.learn(card, .shared)
            isOpen = false
        }
    }
}
