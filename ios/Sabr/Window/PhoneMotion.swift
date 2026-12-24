import CoreMotion
import UIKit

/// Feels how the phone leans, so the number turns with the hand like something real behind the glass,
/// and where its top points, for the qibla. Nothing it feels is kept.
final class PhoneMotion {
    static let shared = PhoneMotion()
    private static let settle = 0.006
    private static let gain = 1.5
    private static let most = 0.55

    private let manager = CMMotionManager()
    private weak var stage: WindowStage?
    private var onHeading: ((Double) -> Void)?
    private var rest: SIMD2<Double>?

    static var hasCompass: Bool {
        CMMotionManager.availableAttitudeReferenceFrames().contains(.xMagneticNorthZVertical)
    }

    func tilt(_ stage: WindowStage, isOn: Bool) {
        self.stage = isOn ? stage : nil
        if !isOn { stage.tilt = SIMD2(0, 0) }
        restart()
    }

    /// Tells `heading` in degrees from magnetic north until it is called with nil.
    func compass(_ onHeading: ((Double) -> Void)?) {
        self.onHeading = onHeading
        restart()
    }

    private func restart() {
        manager.stopDeviceMotionUpdates()
        rest = nil
        guard manager.isDeviceMotionAvailable, stage != nil || onHeading != nil else { return }
        manager.deviceMotionUpdateInterval = 0.02
        manager.showsDeviceMovementDisplay = onHeading != nil
        let north = onHeading != nil && Self.hasCompass
        manager.startDeviceMotionUpdates(
            using: north ? .xMagneticNorthZVertical : .xArbitraryZVertical, to: .main
        ) { [weak self] motion, _ in
            if let motion { self?.feel(motion) }
        }
    }

    private func feel(_ motion: CMDeviceMotion) {
        if let stage { stage.tilt = lean(motion.gravity) }
        if let onHeading {
            // The second row says where the top of the phone points: how far north, and how far west.
            let turn = motion.attitude.rotationMatrix
            let degrees = atan2(-turn.m22, turn.m21) * 180 / .pi
            onHeading(degrees < 0 ? degrees + 360 : degrees)
        }
    }

    /// However the phone is held, that soon counts as straight; only a change from there tilts the number.
    private func lean(_ gravity: CMAcceleration) -> SIMD2<Float> {
        let now = upright(gravity)
        var middle = rest ?? now
        middle += (now - middle) * Self.settle
        rest = middle
        func part(_ change: Double) -> Float { Float(min(Self.most, max(-Self.most, change * Self.gain))) }
        return SIMD2(part(now.x - middle.x), part(middle.y - now.y))
    }

    /// The pull of the earth along the screen as the user sees it, also on an iPad that lies on its side.
    private func upright(_ gravity: CMAcceleration) -> SIMD2<Double> {
        let scenes = UIApplication.shared.connectedScenes
        switch (scenes.first as? UIWindowScene)?.interfaceOrientation {
        case .landscapeLeft: return SIMD2(gravity.y, -gravity.x)
        case .landscapeRight: return SIMD2(-gravity.y, gravity.x)
        case .portraitUpsideDown: return SIMD2(-gravity.x, -gravity.y)
        default: return SIMD2(gravity.x, gravity.y)
        }
    }
}
