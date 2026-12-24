import SwiftUI

/// A sheet of solid ground that rises from below, over at most `highest` of the screen. A tap beside it
/// or a pull down closes it.
struct Sheet<Content: View>: View {
    private static var far: CGFloat { 90 }

    @Binding var isOpen: Bool
    let title: String
    /// 0.73 leaves the window above the sheet in view. A sheet that is read may be higher.
    var highest: CGFloat = 0.73
    @ViewBuilder let content: () -> Content
    @Environment(\.room) private var room
    @Environment(\.windowLight) private var light
    @Environment(\.accessibilityReduceMotion) private var isStill
    @GestureState private var pulled: CGFloat = 0
    @State private var height: CGFloat = 0

    var body: some View {
        ZStack(alignment: .bottom) {
            if isOpen {
                Color.clear.contentShape(Rectangle()).onTapGesture { isOpen = false }.accessibilityHidden(true)
                sheet.transition(isStill ? .opacity : .move(edge: .bottom))
            }
        }
        .ignoresSafeArea()
        .animation(.spring(response: 0.42, dampingFraction: 0.82), value: isOpen)
    }

    private var sheet: some View {
        let colors = WindowColors(light, onGround: true)
        return VStack(alignment: .leading, spacing: 0) {
            Text(title)
                .type(.headlineSmall)
                .accessibilityAddTraits(.isHeader)
                .padding(.horizontal, Spacing.lg)
                .padding(.top, Spacing.lg)
                .padding(.bottom, Spacing.md)
                .frame(maxWidth: .infinity, alignment: .leading)
                .contentShape(Rectangle())
                .gesture(pull)
            ScrollView(showsIndicators: false) {
                VStack(alignment: .leading, spacing: 0, content: content)
                    .padding(.bottom, max(room.bottom, Spacing.md) + Spacing.sm)
                    .frame(maxWidth: .infinity, alignment: .leading)
                    .onHeight { height = $0 }
            }
            .frame(height: min(height, room.size.height * highest - 72))
            .stillIfItFits()
        }
        .foregroundColor(colors.ink)
        .environment(\.windowColors, colors)
        .frame(maxWidth: Spacing.widest)
        .background(alignment: .top) {
            // Longer than the sheet itself, so that nothing shows below it when it springs.
            RoundedRectangle(cornerRadius: 34, style: .continuous).fill(colors.ground).padding(.bottom, -120)
        }
        .offset(y: pulled)
        .animation(.spring(response: 0.3), value: pulled == 0)
        .accessibilityAddTraits(.isModal)
        .accessibilityAction(.escape) { isOpen = false }
    }

    private var pull: some Gesture {
        DragGesture(minimumDistance: 6, coordinateSpace: .global)
            .updating($pulled) { finger, pulled, _ in pulled = max(0, finger.translation.height) }
            .onEnded { if $0.predictedEndTranslation.height > Self.far { isOpen = false } }
    }
}
