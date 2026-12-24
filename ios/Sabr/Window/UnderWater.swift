import SwiftUI

/// Words and buttons lie under the same water as the window behind them, so the rings of a drop bend
/// them too. This needs iOS 17. On an older iPhone the rings run through the window alone.
///
/// Only drawn views can be bent this way. Whatever UIKit draws, such as a field to write in or the
/// scrolling page itself, must stay outside of it.
private struct UnderWater: ViewModifier {
    /// A little more than the rings ever shift anything.
    private static let farthest = CGSize(width: 26, height: 26)

    @ObservedObject var water: Rings
    @Environment(\.accessibilityReduceMotion) private var isStill

    func body(content: Content) -> some View {
        if #available(iOS 17.0, *) {
            TimelineView(.animation(paused: !water.isMoving)) { _ in
                let isMoving = water.isMoving && !isStill
                let rings = isMoving ? numbers : [], farthest = Self.farthest
                content.visualEffect { content, place in
                    content.distortionEffect(
                        ShaderLibrary.underWater(.float2(place.frame(in: .global).origin), .floatArray(rings)),
                        maxSampleOffset: farthest, isEnabled: isMoving
                    )
                }
            }
        } else {
            content
        }
    }

    private var numbers: [Float] {
        Water.numbers(water.drops, now: CACurrentMediaTime()).flatMap { [$0.x, $0.y, $0.z, $0.w] }
    }
}

extension View {
    func underWater(_ stage: WindowStage) -> some View { modifier(UnderWater(water: stage.water)) }
}
