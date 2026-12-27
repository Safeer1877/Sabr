import SwiftUI

/// The hadiths one below the other, each a card of its own. After some of them the feed rests and asks
/// whether to go on, because it is there to be taken into the day and not to hold anyone.
struct FeedPage: View {
    private enum Opened { case hadith, more, sound, learned }

    @EnvironmentObject private var store: FeedStore
    @EnvironmentObject private var tastes: TasteStore
    @EnvironmentObject private var bed: BedPlayer
    @EnvironmentObject private var recitation: RecitationPlayer
    @EnvironmentObject private var router: Router
    @Environment(\.scenePhase) private var phase
    @Environment(\.isOnTop) private var isOnTop
    @State private var sheet: Opened?
    /// The card a sheet is about. It stays while the sheet goes down.
    @State private var card: FeedCard?
    @State private var looked: Int?
    @State private var watch = Watch()

    var body: some View {
        VStack(spacing: 0) {
            header
            if let feed = store.feed { cards(feed) } else { Waiting() }
        }
        .overlay {
            HadithSheet(isOpen: isOpen(.hadith), hadith: card.flatMap { store.feed?.hadiths[$0.id] }) {
                if let card { store.learn(card, .kept) }
            }
        }
        .overlay { CardMenu(isOpen: isOpen(.more), card: card) }
        .overlay { BedSheet(isOpen: isOpen(.sound)) }
        .overlay { LearnedSheet(isOpen: isOpen(.learned)) }
        .onAppear {
            store.keep(Say.text("content_language"))
            sound(isHeard)
        }
        .onChange(of: isHeard, perform: sound)
        .onDisappear { bed.stop() }
    }

    /// Only while the feed is really in front of the user, and never under the Qur'an.
    private var isHeard: Bool { phase == .active && isOnTop && !recitation.isPlaying }

    private func sound(_ isHeard: Bool) {
        if isHeard { bed.start() } else { bed.stop(isForRecitation: recitation.isPlaying) }
    }

    private func isOpen(_ one: Opened) -> Binding<Bool> { Binding { sheet == one } set: { if !$0, sheet == one { sheet = nil } } }

    private func open(_ one: Opened, _ card: FeedCard) {
        self.card = card
        sheet = one
    }

    private var header: some View {
        let needs = FeedStore.allNeeds.filter(store.needs.contains)
        return HStack(spacing: 0) {
            RoundButton(icon: "chevron.backward", label: Say.text("back"), action: router.back)
            Text(needs.isEmpty ? Say.text("feed_for_you") : needs.map { Say.text("topic_\($0)") }.joined(separator: Say.text("feed_comma")))
                .type(.titleLarge)
                .lineLimit(1)
                .accessibilityAddTraits(.isHeader)
                .padding(.horizontal, Spacing.sm)
                .frame(maxWidth: .infinity, alignment: .leading)
            SignButton(sign: "sound", label: Say.text("bed_title"), isLit: bed.bed != .none) { sheet = .sound }
            SignButton(sign: "tune", label: Say.text("feed_learned_title"), isLit: false) { sheet = .learned }
        }
        .dynamicTypeSize(...DynamicTypeSize.accessibility1)
        .padding(.horizontal, Spacing.sm)
        .padding(.top, Spacing.sm)
        .padding(.bottom, Spacing.xs)
    }

    private func cards(_ feed: Feed) -> some View {
        GeometryReader { area in
            let width = min(area.size.width, Spacing.widest)
            ScrollView(showsIndicators: false) {
                LazyVStack(spacing: Spacing.sm) {
                    ForEach(Array(feed.cards.enumerated()), id: \.element.id) { index, card in
                        if let hadith = feed.hadiths[card.id] {
                            FeedCardView(
                                card: card, hadith: hadith, scene: watch.scene(card, feed.scenes[index]),
                                isLooked: looked == card.id && isOnTop, width: width,
                                onOpen: {
                                    open(.hadith, card)
                                    store.learn(card, .opened)
                                },
                                onShare: {
                                    let look = PictureLook(kind: feed.scenes[index], seed: card.id)
                                    router.share(.hadith(hadith, sign: card.subject, look: look) { store.learn(card, .shared) })
                                }, onMore: { open(.more, card) }
                            )
                            .background { GeometryReader { place in
                                Color.clear.preference(key: Tops.self, value: [index: place.frame(in: .named("feed")).minY])
                            } }
                        }
                    }
                    Rest(hasMore: feed.hasMore)
                }
                .padding(.top, Spacing.xs)
                .padding(.bottom, Spacing.xl)
                .frame(width: width)
                .frame(maxWidth: .infinity)
            }
            .coordinateSpace(name: "feed")
            .mask(EdgeFade(top: 10))
            .onPreferenceChange(Tops.self) { tops in
                // The card that most of the eye is on.
                let index = tops.filter { $0.value <= area.size.height * 0.45 }.keys.max() ?? tops.keys.min()
                look(index.flatMap { feed.cards.indices.contains($0) ? feed.cards[$0] : nil }, feed)
            }
        }
    }

    /// Notices what is read and what is passed by, so that the feed can learn from it.
    private func look(_ next: FeedCard?, _ feed: Feed) {
        guard let next, next.id != looked else { return }
        if let (before, seconds) = watch.turn(to: next), let hadith = feed.hadiths[before.id],
           let signal = FeedStore.looked(at: hadith, for: seconds) { store.learn(before, signal) }
        looked = next.id
        store.saw(next)
    }
}

/// Kept aside, so that nothing is drawn again because of it.
private final class Watch {
    private var card: FeedCard?
    private var since = Date()
    private var scenes: [Int: LivingScene] = [:]

    /// The same drawing for the same card, as long as the feed is open.
    func scene(_ card: FeedCard, _ kind: SceneKind) -> LivingScene {
        if let scene = scenes[card.id], scene.kind == kind { return scene }
        let scene = LivingScene(kind, seed: card.id)
        scenes[card.id] = scene
        return scene
    }

    /// Which card was looked at until now, and for how long.
    func turn(to next: FeedCard) -> (FeedCard, Double)? {
        defer {
            card = next
            since = Date()
        }
        return card.map { ($0, Date().timeIntervalSince(since)) }
    }
}

/// How far below the top of the feed each card begins that is on the screen.
private struct Tops: PreferenceKey {
    static let defaultValue: [Int: CGFloat] = [:]
    static func reduce(value: inout [Int: CGFloat], nextValue: () -> [Int: CGFloat]) { value.merge(nextValue()) { $1 } }
}

private struct SignButton: View {
    let sign: String
    let label: String
    let isLit: Bool
    let action: () -> Void
    @Environment(\.windowColors) private var colors

    var body: some View {
        Button {
            Touch.tap()
            action()
        } label: {
            Canvas { context, size in
                let centre = CGPoint(x: size.width / 2, y: size.height / 2)
                if isLit { context.glow(centre, 24, colors.light, 0.7) }
                context.sign(sign, 24, centre, colors.ink)
            }
            .frame(width: 48, height: 48)
            .contentShape(Circle())
        }
        .buttonStyle(PressDepth())
        .accessibilityLabel(label)
    }
}

/// The end of this part. Taking one hadith along is worth more than reading twelve others.
private struct Rest: View {
    let hasMore: Bool
    @EnvironmentObject private var store: FeedStore
    @EnvironmentObject private var router: Router
    @Environment(\.windowColors) private var colors

    var body: some View {
        VStack(spacing: Spacing.md) {
            Text(Say.text("feed_rest")).type(.headlineSmall).accessibilityAddTraits(.isHeader)
            Text(Say.text("feed_rest_detail")).type(.bodyLarge).foregroundColor(colors.inkSoft)
            PrimaryButton(text: Say.text("moment_done"), action: router.back)
            if hasMore { QuietButton(text: Say.text("feed_more"), action: store.more) }
        }
        .multilineTextAlignment(.center)
        .padding(.horizontal, Spacing.lg)
        .padding(.vertical, Spacing.xl)
    }
}
