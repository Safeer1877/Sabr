import MetalKit
import SwiftUI
import UIKit.UIGestureRecognizerSubclass

/// The window every screen is seen through. Where it cannot be drawn in three dimensions, the same
/// place is painted flat: the window is only beautiful, never needed.
struct SabrWindow: View {
    let stage: WindowStage
    let outlook: Outlook
    @State private var hasFailed = false

    var body: some View {
        if hasFailed {
            PaintedWindow(scene: outlook.scene)
        } else {
            LiveWindow(stage: stage, outlook: outlook) { hasFailed = true }
        }
    }
}

private struct LiveWindow: UIViewRepresentable {
    let stage: WindowStage
    let outlook: Outlook
    let onFailed: () -> Void

    func makeUIView(context: Context) -> WindowSurface {
        let surface = WindowSurface(stage: stage)
        if surface.isBroken { DispatchQueue.main.async(execute: onFailed) }
        return surface
    }

    func updateUIView(_ surface: WindowSurface, context: Context) { stage.outlook = outlook }
}

/// Draws only when there is something new to see: every frame while something moves, thirty a second
/// while the air drifts, and none at all once everything is still.
final class WindowSurface: MTKView, MTKViewDelegate {
    private static let widest: CGFloat = 1_200
    /// A little less than a thirtieth of a second, so that rounding never skips a picture.
    private static let driftGap = 0.03

    private let stage: WindowStage
    private var painter: WindowPainter?
    private var motion: WindowMotion?
    private var pace = Pace()
    private var link: CADisplayLink?
    private var needsFrame = true
    private var wasMoving = false
    private var last = 0.0
    private var isAsleep = false
    private let finger: FingerWatcher

    var isBroken: Bool { painter == nil }

    init(stage: WindowStage) {
        self.stage = stage
        finger = FingerWatcher(stage)
        let device = MTLCreateSystemDefaultDevice()
        super.init(frame: .zero, device: device)
        if
            let device, let file = Bundle.main.url(forResource: "shapes", withExtension: "bin"),
            let shapes = (try? Data(contentsOf: file)).flatMap({ try? Shapes.read($0) }) {
            painter = WindowPainter(device: device, shapes: shapes)
            motion = WindowMotion(shapes: shapes)
        }
        isPaused = true
        enableSetNeedsDisplay = false
        autoResizeDrawable = false
        colorPixelFormat = WindowPainter.colorFormat
        depthStencilPixelFormat = WindowPainter.depthFormat
        sampleCount = WindowPainter.samples
        delegate = self
        isUserInteractionEnabled = false
        isAccessibilityElement = false
        stage.onWake = { [weak self] in self?.wake() }
        let notes = NotificationCenter.default
        notes.addObserver(self, selector: #selector(goToSleep), name: UIApplication.didEnterBackgroundNotification, object: nil)
        notes.addObserver(self, selector: #selector(wakeUp), name: UIApplication.willEnterForegroundNotification, object: nil)
    }

    @available(*, unavailable)
    required init(coder: NSCoder) { fatalError("Made only in code") }

    override func layoutSubviews() {
        super.layoutSubviews()
        guard bounds.width > 0 else { return }
        // Beyond this the eye sees no difference, but the battery does.
        let scale = min(window?.screen.scale ?? 2, Self.widest / bounds.width)
        let size = CGSize(width: (bounds.width * scale).rounded(), height: (bounds.height * scale).rounded())
        if drawableSize != size { drawableSize = size }
        wake()
    }

    override func didMoveToWindow() {
        super.didMoveToWindow()
        link?.invalidate()
        link = nil
        finger.view?.removeGestureRecognizer(finger)
        guard let window else { return }
        window.addGestureRecognizer(finger)
        let link = CADisplayLink(target: Ticker(self), selector: #selector(Ticker.tick(_:)))
        link.add(to: .main, forMode: .common)
        self.link = link
        wake()
    }

    @objc private func goToSleep() {
        isAsleep = true
        link?.isPaused = true
    }

    @objc private func wakeUp() {
        isAsleep = false
        wake()
    }

    private func wake() {
        needsFrame = true
        if !isAsleep { link?.isPaused = false }
    }

    fileprivate func tick(_ link: CADisplayLink) {
        let drifts = stage.scene.moves && stage.scene.drifts && !pace.isTooSlow
        if needsFrame || (drifts && link.timestamp - last >= Self.driftGap) { draw() }
        if !needsFrame && !drifts { link.isPaused = true }
        let wish: CAFrameRateRange = needsFrame
            ? CAFrameRateRange(minimum: 60, maximum: 120, preferred: 120)
            : CAFrameRateRange(minimum: 30, maximum: 60, preferred: 30)
        if link.preferredFrameRateRange != wish { link.preferredFrameRateRange = wish }
    }

    func mtkView(_ view: MTKView, drawableSizeWillChange size: CGSize) {}

    func draw(in view: MTKView) {
        guard let painter, let motion, bounds.width > 0 else { return }
        let now = CACurrentMediaTime()
        let gap = now - last
        last = now
        let seconds = Float(min(0.05, max(0, gap)))
        stage.step(seconds)
        var scene = stage.compose()
        if pace.isTooSlow { scene.moves = false }
        let pose = motion.step(
            scene, width: Float(bounds.width), height: Float(bounds.height), seconds: seconds, now: now
        )
        let frame = WindowPainter.Frame(density: Float(drawableSize.width / bounds.width), skyScale: pace.skyScale)
        let isPainted = painter.paint(pose, frame, in: self)
        let isMoving = motion.isMoving || stage.isMoving
        pace.note(gap, wasSteady: wasMoving && isMoving)
        wasMoving = isMoving
        needsFrame = isMoving || !isPainted
    }
}

/// The clock of the screen holds on to whoever it calls, so it calls this instead of the view.
private final class Ticker: NSObject {
    private weak var surface: WindowSurface?

    init(_ surface: WindowSurface) { self.surface = surface }

    @objc func tick(_ link: CADisplayLink) {
        guard let surface else { return link.invalidate() }
        surface.tick(link)
    }
}

/// The number leans towards a finger that moves over the glass. This only watches; every tap goes through.
private final class FingerWatcher: UIGestureRecognizer {
    private static let gain: Float = 0.9
    private weak var stage: WindowStage?

    init(_ stage: WindowStage) {
        self.stage = stage
        super.init(target: nil, action: nil)
        cancelsTouchesInView = false
        delaysTouchesBegan = false
        delaysTouchesEnded = false
    }

    override func canPrevent(_ other: UIGestureRecognizer) -> Bool { false }
    override func canBePrevented(by other: UIGestureRecognizer) -> Bool { false }

    override func touchesBegan(_ touches: Set<UITouch>, with event: UIEvent) { follow(touches) }
    override func touchesMoved(_ touches: Set<UITouch>, with event: UIEvent) { follow(touches) }
    override func touchesEnded(_ touches: Set<UITouch>, with event: UIEvent) { letGo() }
    override func touchesCancelled(_ touches: Set<UITouch>, with event: UIEvent) { letGo() }
    override func reset() { stage?.lean = SIMD2(0, 0) }

    private func follow(_ touches: Set<UITouch>) {
        guard let touch = touches.first, let view, view.bounds.width > 0 else { return }
        let place = touch.location(in: view)
        stage?.lean = SIMD2(
            (Float(place.x / view.bounds.width) - 0.5) * Self.gain, (Float(place.y / view.bounds.height) - 0.5) * Self.gain
        )
    }

    private func letGo() {
        stage?.lean = SIMD2(0, 0)
        state = .failed
    }
}

/// The same sky and light without the third dimension.
private struct PaintedWindow: View {
    let scene: Scene

    var body: some View {
        GeometryReader { room in
            let colors = scene.light.colors
            ZStack {
                LinearGradient(
                    stops: [
                        .init(color: Color(hex: colors.skyTop), location: 0),
                        .init(color: Color(hex: colors.skyMiddle), location: 0.55),
                        .init(color: Color(hex: colors.skyBottom), location: 1),
                    ],
                    startPoint: .top, endPoint: .bottom
                )
                if scene.isOn {
                    RadialGradient(
                        colors: [Color(hex: colors.light).opacity(scene.subject.hasObject ? 0.8 : 0.15), .clear],
                        center: UnitPoint(x: 0.5, y: 0.3), startRadius: 0, endRadius: room.size.width * 0.5
                    )
                }
                Text(text)
                    .font(Font(Typeface.font(150, weight: 900)))
                    .minimumScaleFactor(0.3)
                    .lineLimit(1)
                    .foregroundColor(Color(hex: colors.solid))
                    .padding(.horizontal, 40)
                    .position(x: room.size.width / 2, y: room.size.height * 0.3)
            }
        }
        .accessibilityHidden(true)
    }

    private var text: String {
        switch scene.subject {
        case .places: return scene.place.page < 0.5 ? scene.day : ""
        case .number(let text): return text
        default: return ""
        }
    }
}
