import SwiftUI
import UIKit

/// What the finger feels.
enum Touch {
    private static let light = UIImpactFeedbackGenerator(style: .light)
    private static let firm = UIImpactFeedbackGenerator(style: .heavy)

    static func tap() { light.impactOccurred() }
    /// For the end of something: a round of beads, a hold, the qibla found.
    static func done() { firm.impactOccurred() }
}

/// Lets a page melt away at its top and bottom edge instead of being cut off.
struct EdgeFade: View {
    var top: CGFloat = 24
    var bottom: CGFloat = 40

    var body: some View {
        VStack(spacing: 0) {
            LinearGradient(colors: [.clear, .black], startPoint: .top, endPoint: .bottom).frame(height: top)
            Color.black
            LinearGradient(colors: [.black, .clear], startPoint: .top, endPoint: .bottom).frame(height: bottom)
        }
    }
}

private struct ScrollKey: PreferenceKey {
    static let defaultValue: CGFloat = 0
    static func reduce(value: inout CGFloat, nextValue: () -> CGFloat) { value += nextValue() }
}

extension View {
    /// Tells how far the scrolling page this is in has moved up. The page names its own space "page".
    func onScroll(_ tell: @escaping (Float) -> Void) -> some View {
        background(GeometryReader { place in
            Color.clear.preference(key: ScrollKey.self, value: -place.frame(in: .named("page")).minY)
        })
        .onPreferenceChange(ScrollKey.self) { tell(Float($0)) }
    }
}

/// A pressed control shrinks a touch under the finger, and springs back with a little life.
struct PressDepth: ButtonStyle {
    func makeBody(configuration: Configuration) -> some View {
        configuration.label
            .scaleEffect(configuration.isPressed ? 0.965 : 1)
            .animation(.spring(response: 0.24, dampingFraction: 0.45), value: configuration.isPressed)
    }
}

/// A row darkens a little while it is pressed.
struct RowPress: ButtonStyle {
    @Environment(\.windowColors) private var colors

    func makeBody(configuration: Configuration) -> some View {
        configuration.label
            .contentShape(Rectangle())
            .background(colors.ink.opacity(configuration.isPressed ? 0.1 : 0))
            .animation(.easeOut(duration: 0.15), value: configuration.isPressed)
    }
}
