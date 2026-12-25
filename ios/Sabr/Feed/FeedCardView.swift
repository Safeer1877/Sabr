import SwiftUI

/// One hadith of the feed: its words over a drawing that lives while it is looked at, and what can be done with it.
struct FeedCardView: View {
    private static let high: CGFloat = 1.2, corner: CGFloat = 30

    let card: FeedCard
    let hadith: Hadith
    let scene: LivingScene
    let isLooked: Bool
    /// As wide as the screen, or as words may run.
    let width: CGFloat
    let onOpen: () -> Void
    let onShare: () -> Void
    let onMore: () -> Void
    @EnvironmentObject private var feed: FeedStore
    @EnvironmentObject private var tastes: TasteStore
    @State private var hearts: [CGPoint] = []

    var body: some View {
        let isLiked = tastes.taste.liked.contains(card.id)
        VStack(spacing: 0) {
            words
                .background { SceneView(scene: scene, isLooked: isLooked) }
                .clipShape(RoundedRectangle(cornerRadius: Self.corner, style: .continuous))
                .overlay { ForEach(Array(hearts.enumerated()), id: \.offset) { _, at in GivenHeart(at: at) } }
                .contentShape(Rectangle())
                .onTapGesture(count: 2, coordinateSpace: .local) { at in
                    hearts.append(at)
                    Touch.play(Feelings.kept)
                    if !isLiked { feed.toggleLike(card) }
                }
                .onTapGesture {
                    Touch.tap()
                    onOpen()
                }
                .accessibilityElement(children: .combine)
                .accessibilityAddTraits(.isButton)
                .accessibilityAction { onOpen() }
            HStack(spacing: 0) {
                RoundButton(
                    icon: isLiked ? "heart.fill" : "heart", label: Say.text(isLiked ? "feed_unlike" : "feed_like"),
                    feeling: isLiked ? Feelings.letGo : Feelings.kept
                ) { feed.toggleLike(card) }
                KeepButton(kind: .hadith, id: card.id) { feed.learn(card, .kept) }
                RoundButton(icon: "square.and.arrow.up", label: Say.text("share"), action: onShare)
                Spacer(minLength: 0)
                QuietButton(text: Say.text("feed_explain"), action: onOpen)
                RoundButton(icon: "ellipsis", label: Say.text("feed_more_of_card"), action: onMore)
            }
            .dynamicTypeSize(...DynamicTypeSize.accessibility1)
            .padding(.vertical, Spacing.xs)
        }
        .padding(.horizontal, 12)
    }

    private var words: some View {
        let text = hadith.text.beginning(CardText.longest), light = Color(CardText.light), ink = Color(CardText.ink)
        // What hangs or stands at the top of these needs room above the words.
        let isTall = [.lanterns, .night, .sea].contains(scene.kind)
        return VStack(alignment: .leading, spacing: 0) {
            HStack(spacing: 10) {
                SignView(key: card.subject, size: 26, color: light)
                Text(Say.text("topic_\(card.subject)")).type(.label).foregroundColor(light)
            }
            Spacer(minLength: isTall ? 62 : 26)
            CardWords(text: text)
            Spacer(minLength: 22)
            if text != hadith.text { Text(Say.text("feed_read_all")).type(.label).foregroundColor(light).padding(.bottom, Spacing.xs) }
            Text(hadith.origin).type(.labelSmall).foregroundColor(ink.opacity(CardText.quiet))
        }
        .multilineTextAlignment(.leading)
        .padding(.horizontal, 24)
        .padding(.vertical, 22)
        .frame(maxWidth: .infinity, minHeight: (width - 24) * Self.high, alignment: .leading)
    }
}

private struct CardWords: View {
    let text: String
    @ScaledMetric(relativeTo: .body) private var unit: CGFloat = 1

    var body: some View {
        let size = CardText.size(text.unicodeScalars.count) * min(unit, 1.7), ink = Color(CardText.ink)
        let said = Typeface.font(size, weight: 700), around = Typeface.font(size, weight: 500)
        CardText.pieces(text).reduce(Text("")) { whole, piece in
            whole + Text(piece.text).font(Font(piece.isSaid ? said : around)).foregroundColor(piece.isSaid ? ink : ink.opacity(CardText.quiet))
        }
        .lineSpacing(max(0, size * CardText.line(text) - said.lineHeight))
        .multilineTextAlignment(.leading)
        // Never shortened by iPhone, however little room there is.
        .fixedSize(horizontal: false, vertical: true)
        .frame(maxWidth: .infinity, alignment: .leading)
        .environment(\.layoutDirection, text.isRightToLeft ? .rightToLeft : .leftToRight)
    }
}

/// Draws the scene anew only while it is looked at, and not more often than the eye needs for what is so slow.
private struct SceneView: View {
    private static let still = 6.0

    let scene: LivingScene
    let isLooked: Bool
    @Environment(\.accessibilityReduceMotion) private var isStill
    @Environment(\.layoutDirection) private var direction
    @State private var clock = Clock()

    /// The age of the drawing. It stands still while nobody looks.
    private final class Clock {
        private var age = 0.0
        private var last: Date?

        func tick(_ now: Date, isRunning: Bool) -> Double {
            if isRunning, let last { age += min(0.1, max(0, now.timeIntervalSince(last))) }
            last = isRunning ? now : nil
            return age
        }
    }

    var body: some View {
        let runs = isLooked && !isStill
        TimelineView(.animation(minimumInterval: 1 / 40, paused: !runs)) { now in
            let time = isStill ? Self.still : clock.tick(now.date, isRunning: runs)
            Canvas { context, size in
                scene.draw(context, size, time: time, isMirrored: direction == .rightToLeft)
                scene.veil(context, size)
            }
        }
        .accessibilityHidden(true)
    }
}

/// A heart that rises from where the finger tapped twice.
private struct GivenHeart: View {
    let at: CGPoint
    @State private var risen = 0.0

    var body: some View {
        HeartFace(risen: risen)
            .frame(width: 200, height: 200)
            .position(x: at.x, y: at.y - 46 * risen)
            .allowsHitTesting(false)
            .accessibilityHidden(true)
            .onAppear { withAnimation(.easeOut(duration: 0.9)) { risen = 1 } }
    }
}

private struct HeartFace: View, Animatable {
    var risen: Double

    var animatableData: Double {
        get { risen }
        set { risen = newValue }
    }

    var body: some View {
        Canvas { context, size in
            guard risen < 1, let heart = Signs.of("heart") else { return }
            let side = 96 * min(1, risen * 4), centre = CGPoint(x: size.width / 2, y: size.height / 2)
            context.fill(Path(centre: centre, radius: side), with: .color(Color(CardText.light).opacity((1 - risen) * 0.35)))
            var here = context
            here.translateBy(x: centre.x - side / 2, y: centre.y - side / 2)
            here.scaleBy(x: side / Signs.box, y: side / Signs.box)
            here.fill(heart, with: .color(.white.opacity(min(1, (1 - risen) * 2))))
        }
    }
}
