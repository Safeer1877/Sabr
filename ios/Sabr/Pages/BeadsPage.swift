import SwiftUI
import UIKit

/// A quiet room for counting. The beads hang at the top, where the eye is, and the whole page below them
/// counts, so that a thumb finds it without looking. It stays lit while one counts.
struct BeadsPage: View {
    private static let header: CGFloat = 72, bead: CGFloat = 176, smallest: CGFloat = 72
    private static let lit: UInt64 = 60_000_000_000

    /// A little lower than on other pages, because the words and the bead need their room.
    static func share(_ room: Room) -> CGFloat { room.stageShare - 0.06 }

    @EnvironmentObject private var practices: PracticeStore
    @EnvironmentObject private var router: Router
    @EnvironmentObject private var stage: WindowStage
    @Environment(\.room) private var room
    @Environment(\.windowColors) private var colors
    @State private var isPressed = false

    var body: some View {
        ZStack(alignment: .top) {
            Counting(isPressed: $isPressed) { practices.countBead(stage, at: $0, in: room) }
                .ignoresSafeArea()
                .accessibilityElement()
                .accessibilityLabel(Say.text("tasbih_tap"))
                .accessibilityValue(Say.text("tasbih_count", [practices.practice.beads.count]))
                .accessibilityAddTraits([.isButton, .updatesFrequently])
                .accessibilityAction { practices.countBead(stage) }
            VStack(spacing: 0) {
                HStack(spacing: 0) {
                    ScreenHeader(title: Say.text("beads_open"), isLow: true) { router.back() }
                    QuietButton(text: Say.text("beads_change")) { router.open(.dhikr) }.padding(.trailing, Spacing.md)
                }
                StageSpace(above: room.top + Self.header, share: Self.share(room)).allowsHitTesting(false).accessibilityHidden(true)
                words.layoutPriority(1)
                ThumbBead(isPressed: isPressed)
                    .frame(minWidth: Self.smallest, maxWidth: Self.bead, minHeight: Self.smallest, maxHeight: Self.bead)
                    .frame(maxHeight: .infinity)
                    .allowsHitTesting(false)
                Text(Say.text("beads_anywhere"))
                    .type(.titleMedium)
                    .padding(.bottom, Spacing.md)
                    .allowsHitTesting(false)
                    .accessibilityHidden(true)
            }
        }
        .task(id: practices.today.dhikrCount) {
            UIApplication.shared.isIdleTimerDisabled = true
            try? await Task.sleep(nanoseconds: Self.lit)
            if !Task.isCancelled { UIApplication.shared.isIdleTimerDisabled = false }
        }
        .onDisappear { UIApplication.shared.isIdleTimerDisabled = false }
    }

    /// Very large letters may need more room than there is. Then the words can be scrolled, and a tap on them
    /// counts all the same.
    private var words: some View {
        ViewThatFits(in: .vertical) {
            said.allowsHitTesting(false)
            ScrollView(showsIndicators: false) { said }
                .onTapGesture(coordinateSpace: .global) { practices.countBead(stage, at: $0, in: room) }
        }
    }

    private var said: some View {
        VStack(spacing: Spacing.xs) { SaidOnBeads() }
            .multilineTextAlignment(.center)
            .frame(maxWidth: Spacing.widest)
            .padding(.horizontal, Spacing.lg)
    }
}

/// What is to be said now, and how much of it was said today. When a round is over, that is already the next one.
struct SaidOnBeads: View {
    var firstWords = ""
    @EnvironmentObject private var practices: PracticeStore
    @Environment(\.windowColors) private var colors

    var body: some View {
        let place = practices.practice.beads, remembrance = ReflectionLibrary.bundled.at(place.isRoundDone ? place.next() : place)
        Text(remembrance.arabic).scripture(27)
        if needsTransliteration { Text(remembrance.transliteration).type(.titleMedium) }
        Text(told(place, practices.today.dhikr[remembrance.key] ?? 0)).type(.bodyMedium).foregroundColor(colors.inkSoft)
    }

    private func told(_ place: BeadPlace, _ said: Int) -> String {
        if place.isRoundDone { return Say.text(place.isOwn ? "beads_round_done" : "beads_next") }
        return said == 0 ? firstWords : Say.count("dhikr_today", said)
    }
}

extension PracticeStore {
    /// The next bead: it moves along the string, falls on the glass and is felt.
    func countBead(_ stage: WindowStage, at finger: CGPoint? = nil, in room: Room = Room()) {
        nextBead(.bundled)
        stage.nudges += 1
        let place = practice.beads
        Touch.play(place.isRoundDone ? Feelings.roundDone : Feelings.bead(place.count, of: BeadPlace.round))
        if let finger { stage.drop(finger, weight: place.isRoundDone ? 1.4 : 0.35, in: room) }
    }
}

/// Shows where the thumb goes. It gives way under it, wherever on the page the thumb really is.
private struct ThumbBead: View {
    let isPressed: Bool
    @Environment(\.windowColors) private var colors

    var body: some View {
        Canvas { context, size in
            Ball.draw(
                in: context, at: CGPoint(x: size.width / 2, y: size.height / 2), radius: min(size.width, size.height) / 4, lit: 1, colors: colors
            )
        }
        .scaleEffect(isPressed ? 0.88 : 1)
        .animation(.spring(response: 0.2, dampingFraction: 0.6), value: isPressed)
        .accessibilityHidden(true)
    }
}

/// Every finger that is lifted counts one, also when the next one is already down, as with two thumbs that
/// take turns. A finger that moved away meant something else, such as the way back from the edge.
private struct Counting: UIViewRepresentable {
    @Binding var isPressed: Bool
    let onTap: (CGPoint) -> Void

    func makeUIView(context: Context) -> Pad { Pad() }

    func updateUIView(_ pad: Pad, context: Context) {
        pad.onPress = { isPressed = $0 }
        pad.onTap = onTap
    }

    final class Pad: UIView {
        private static let stray: CGFloat = 40

        var onPress: (Bool) -> Void = { _ in }
        var onTap: (CGPoint) -> Void = { _ in }
        private var downs: [ObjectIdentifier: CGPoint] = [:] {
            didSet { if downs.isEmpty != oldValue.isEmpty { onPress(!downs.isEmpty) } }
        }

        init() {
            super.init(frame: .zero)
            backgroundColor = .clear
            isMultipleTouchEnabled = true
        }

        @available(*, unavailable)
        required init?(coder: NSCoder) { fatalError("Made only in code") }

        override func touchesBegan(_ touches: Set<UITouch>, with event: UIEvent?) {
            for touch in touches { downs[ObjectIdentifier(touch)] = touch.location(in: nil) }
        }

        override func touchesEnded(_ touches: Set<UITouch>, with event: UIEvent?) {
            for touch in touches {
                let at = touch.location(in: nil)
                guard let from = downs.removeValue(forKey: ObjectIdentifier(touch)) else { continue }
                if hypot(at.x - from.x, at.y - from.y) < Self.stray { onTap(at) }
            }
        }

        override func touchesCancelled(_ touches: Set<UITouch>, with event: UIEvent?) {
            for touch in touches { downs[ObjectIdentifier(touch)] = nil }
        }
    }
}
