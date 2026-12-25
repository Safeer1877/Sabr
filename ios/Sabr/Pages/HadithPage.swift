import SwiftUI

/// The place of the hadiths, under its lamp. Someone touches what they need, one thing or several, and is
/// shown what the Prophet, peace be upon him, said about it. Whoever touches nothing gets a mixture.
struct HadithPage: View {
    /// The lamp hangs higher here than other objects, because there is much to choose from below it.
    private static let lower: CGFloat = 0.17

    @EnvironmentObject private var feed: FeedStore
    @EnvironmentObject private var practices: PracticeStore
    @EnvironmentObject private var router: Router
    @EnvironmentObject private var stage: WindowStage
    @Environment(\.room) private var room

    var body: some View {
        let share = room.stageShare - Self.lower
        PlacePage(tab: .hadith) {
            StageSpace(above: room.placeTop, share: share)
            VStack(spacing: 0) {
                UnderStage(title: Say.text("hadith_needs"), detail: Say.text("hadith_needs_detail"))
                Needs(chosen: $feed.needs)
            }
            .underWater(stage)
            SettingRow(title: Say.text("ask_title"), detail: Say.text("hadith_ask_detail")) { router.open(.ask) }
            SettingRow(title: Say.text("hadith_kept_title"), detail: kept(practices.practice, .hadith)) { router.open(.kept(.hadith)) }
        } foot: {
            // Always in reach, however many needs are in view.
            PrimaryButton(text: feed.needs.isEmpty ? Say.text("hadith_for_you") : Say.count("hadith_show", feed.needs.count)) {
                feed.open(Say.text("content_language"))
                router.open(.feed)
            }
            .padding(.horizontal, Spacing.lg)
            .padding(.bottom, Spacing.sm)
        }
        .onAppear { stage.heights[Tab.hadith.rawValue] = Float(room.size.height * share) }
        .onChange(of: room) { room in
            stage.heights[Tab.hadith.rawValue] = Float(room.size.height * (room.stageShare - Self.lower))
        }
    }
}

private struct Needs: View {
    private static let first = 12

    @Binding var chosen: Set<String>
    @State private var isAll = false
    @ScaledMetric(relativeTo: .body) private var letters: CGFloat = 1

    /// Large letters get fewer drops in a row, so that no word is broken.
    private var columns: [GridItem] {
        Array(repeating: GridItem(.flexible(), spacing: 0, alignment: .top), count: letters < 1.2 ? 4 : letters < 1.5 ? 3 : 2)
    }

    var body: some View {
        let all = FeedStore.allNeeds
        // Whatever is chosen stays in view.
        let shown = isAll ? all : all.enumerated().filter { $0.offset < Self.first || chosen.contains($0.element) }.map(\.element)
        VStack(spacing: Spacing.sm) {
            LazyVGrid(columns: columns, spacing: Spacing.md) {
                ForEach(shown, id: \.self) { need in
                    Need(key: need, isChosen: chosen.contains(need)) {
                        if chosen.remove(need) == nil { chosen.insert(need) }
                    }
                }
            }
            QuietButton(text: Say.text(isAll ? "hadith_needs_fewer" : "hadith_needs_more")) {
                withAnimation(.easeOut(duration: 0.3)) { isAll.toggle() }
            }
        }
        .padding(.horizontal, Spacing.md)
        .padding(.top, Spacing.md)
    }
}

/// A round drop. Light runs into it from its middle, and the window behind it makes rings.
private struct Need: View {
    private static let weight: Float = 0.55, size: CGFloat = 60

    let key: String
    let isChosen: Bool
    let onToggle: () -> Void
    @EnvironmentObject private var stage: WindowStage
    @Environment(\.room) private var room
    @State private var middle = Middle()

    /// Kept aside, so that scrolling does not draw every drop again.
    private final class Middle { var at = CGPoint.zero }

    var body: some View {
        Button {
            Touch.play(isChosen ? Feelings.letGo : Feelings.drop(Self.weight))
            if !isChosen { stage.drop(middle.at, weight: Self.weight, in: room) }
            onToggle()
        } label: {
            VStack(spacing: 6) {
                NeedDrop(key: key, filled: isChosen ? 1 : 0)
                    .frame(width: Self.size, height: Self.size)
                    .onMiddle { [middle] in middle.at = $0 }
                    .animation(.spring(response: 0.36, dampingFraction: 0.7), value: isChosen)
                Text(Say.text("topic_\(key)"))
                    .type(.labelSmall)
                    .multilineTextAlignment(.center)
                    .lineLimit(2)
                    .minimumScaleFactor(0.8)
            }
            .frame(maxWidth: .infinity)
            .contentShape(Rectangle())
        }
        .buttonStyle(PressDepth())
        .dynamicTypeSize(...DynamicTypeSize.accessibility1)
        .accessibilityAddTraits(isChosen ? .isSelected : [])
    }
}

private struct NeedDrop: View, Animatable {
    private static let wide: CGFloat = 1.45

    let key: String
    var filled: Double
    @Environment(\.windowColors) private var colors

    var animatableData: Double {
        get { filled }
        set { filled = newValue }
    }

    var body: some View {
        GeometryReader { area in
            let radius = area.size.width / 2, reach = radius * Self.wide
            Canvas { context, size in
                let centre = CGPoint(x: size.width / 2, y: size.height / 2), share = min(1, max(0, filled))
                context.glow(centre, reach, colors.light, 0.5 * share)
                context.fill(Path(centre: centre, radius: radius), with: .color(colors.groove))
                context.fill(Path(centre: centre, radius: radius * max(0, filled)), with: .color(colors.ink))
                let side = area.size.width * 0.46 * (1 + 0.08 * filled)
                // From the ink of the window to that of what is filled, without a grey moment in between.
                context.sign(key, side, centre, colors.ink.opacity(1 - share))
                context.sign(key, side, centre, colors.onInk.opacity(share))
            }
            .frame(width: reach * 2, height: reach * 2)
            .offset(x: radius - reach, y: radius - reach)
        }
        .accessibilityHidden(true)
    }
}
