import SwiftUI
import UIKit

/// What the reader wants from the page: the light that goes with them, if they chose one, and what a tap does.
struct PageGuide {
    let lamp: Lamp
    let isLit: Bool
    /// Turning pages needs the same movement as the light, so there the light waits for a finger that rests.
    let waitsForHold: Bool
    let onAyah: (Int) -> Void
    /// The finger was lifted: the light may have come so low that the page should move on.
    var onRest: () -> Void = {}
}

/// Ayahs that light up word by word. What is still to come waits in a softer ink, which can be read just
/// as well. A finger drawn along a line takes the light with it; a tap brings it to a word; the sign at
/// the end of an ayah opens its meaning.
struct LitAyahs: UIViewRepresentable {
    let quran: Quran
    let ayahs: ClosedRange<Int>
    let size: CGFloat
    let recited: Int
    let guide: PageGuide
    @ObservedObject private var lamp: Lamp
    @Environment(\.windowColors) private var colors
    @Environment(\.accessibilityReduceMotion) private var isStill

    init(quran: Quran, ayahs: ClosedRange<Int>, size: CGFloat, recited: Int, guide: PageGuide) {
        self.quran = quran
        self.ayahs = ayahs
        self.size = size
        self.recited = recited
        self.guide = guide
        lamp = guide.lamp
    }

    func makeUIView(context: Context) -> LitView { LitView() }

    func updateUIView(_ view: LitView, context: Context) {
        view.guide = guide
        view.write(quran, ayahs, Script(size: size, ink: colors.ink), colors)
        view.recite(recited)
        view.shine(guide.isLit ? lamp.light : nil, moves: !isStill)
    }

    func sizeThatFits(_ proposal: ProposedViewSize, uiView: LitView, context: Context) -> CGSize? {
        guard let width = proposal.width, width > 0, width.isFinite else { return nil }
        return CGSize(width: width, height: uiView.height(width))
    }
}

/// Sets and draws the text itself, because only then the light can move on without anything being laid out again.
final class LitView: UIView, UIGestureRecognizerDelegate {
    private static let dim: Float = 0.25, kindle = 0.19

    var guide: PageGuide? { didSet { hold.isEnabled = guide?.waitsForHold == true; draws.isEnabled = !hold.isEnabled } }
    private(set) var lit: LitText?
    private let setter = Setter()
    private let face = Face()
    private let glow = CAShapeLayer(), base = CAShapeLayer()
    private var written: [AnyHashable] = []
    private var word: Range<Int>?
    private lazy var draws = UIPanGestureRecognizer(target: self, action: #selector(drawn))
    private lazy var hold = UILongPressGestureRecognizer(target: self, action: #selector(drawn))
    private var finger: Finger?

    init() {
        super.init(frame: .zero)
        backgroundColor = .clear
        layer.addSublayer(glow)
        layer.addSublayer(base)
        base.lineWidth = 2
        base.lineCap = .round
        base.fillColor = nil
        face.setter = setter
        addSubview(face)
        draws.maximumNumberOfTouches = 1
        draws.delegate = self
        hold.minimumPressDuration = 0.3
        addGestureRecognizer(draws)
        addGestureRecognizer(hold)
        addGestureRecognizer(UITapGestureRecognizer(target: self, action: #selector(tapped)))
    }

    @available(*, unavailable)
    required init?(coder: NSCoder) { fatalError("Made only in code") }

    // MARK: - What it shows

    func write(_ quran: Quran, _ ayahs: ClosedRange<Int>, _ script: Script, _ colors: WindowColors) {
        let next: [AnyHashable] = [ayahs, script.size, UIColor(colors.ink), UIColor(colors.light), colors.isDark]
        guard next != written else { return }
        written = next
        let lit = LitText(quran, ayahs)
        self.lit = lit
        setter.storage.setAttributedString(script.write(ayahs, of: quran))
        face.first = 0
        face.last = nil
        face.recited = nil
        face.light = UIColor(colors.light)
        glow.fillColor = UIColor(colors.light).withAlphaComponent(0.34).cgColor
        base.strokeColor = UIColor(colors.isDark ? colors.light : colors.ink).cgColor
        word = nil
        glow.path = nil
        base.path = nil
        accessibilityElements = ayahs.map { ayah in Voiced(self, ayah, quran.words(ayah)) }
        invalidateIntrinsicContentSize()
        face.setNeedsDisplay()
    }

    /// The ayah that is being recited lies in light.
    func recite(_ ayah: Int) {
        let next = lit?.whole(ayah)
        guard next != face.recited else { return }
        face.recited = next
        face.setNeedsDisplay()
    }

    func shine(_ light: ReadingLight?, moves: Bool) {
        guard let lit else { return }
        let first = light.map { lit.end($0.begin) } ?? 0, last = light.map { lit.end($0.place) }
        if first != face.first || (last == nil) != (face.last == nil) {
            face.setNeedsDisplay()
        } else if let last, let before = face.last, last != before {
            face.setNeedsDisplay(setter.lines(min(last, before)..<max(last, before)))
        }
        face.first = first
        face.last = last
        let next = light.flatMap { lit.word($0.place) }
        guard next != word else { return }
        let isFirst = word == nil
        word = next
        place(next, moves: moves && !isFirst)
    }

    /// The glow comes up when the light reaches another word.
    private func place(_ word: Range<Int>?, moves: Bool) {
        CATransaction.begin()
        CATransaction.setDisableActions(true)
        defer { CATransaction.commit() }
        guard bounds.width > 0, let word, let area = setter.areas(word).first else {
            glow.path = nil
            base.path = nil
            return
        }
        // The line is much higher than its letters, because the signs above them need the room.
        let box = CGRect(x: area.minX, y: area.minY + area.height * 0.16, width: area.width, height: area.height * 0.72).insetBy(dx: -3, dy: -3)
        let round = min(10, box.width / 2, box.height / 2)
        glow.path = CGPath(roundedRect: box, cornerWidth: round, cornerHeight: round, transform: nil)
        let line = CGMutablePath()
        line.move(to: CGPoint(x: box.maxX - round / 2, y: box.maxY + 1))
        line.addLine(to: CGPoint(x: box.minX + round / 2, y: box.maxY + 1))
        base.path = line
        guard moves else { return }
        for (layer, key) in [(glow, "opacity"), (base, "strokeEnd")] {
            let rise = CABasicAnimation(keyPath: key)
            rise.fromValue = Self.dim
            rise.toValue = 1
            rise.duration = Self.kindle
            rise.timingFunction = CAMediaTimingFunction(name: .easeOut)
            layer.add(rise, forKey: key)
        }
    }

    // MARK: - Where things stand

    func height(_ width: CGFloat) -> CGFloat { setter.height(width) }

    /// The line at `place`. Nil when that is not in this text.
    func line(_ place: WordPlace) -> CGRect? {
        guard let lit, lit.ayahs.contains(place.ayah), bounds.width > 0 else { return nil }
        let end = max(0, lit.end(place) - 1)
        return setter.lines(end..<end + 1)
    }

    fileprivate func area(ofAyah ayah: Int) -> CGRect {
        guard let whole = lit?.whole(ayah) else { return .zero }
        return setter.areas(whole).reduce(CGRect.null) { $0.union($1) }
    }

    override func layoutSubviews() {
        super.layoutSubviews()
        guard face.frame != bounds else { return }
        face.frame = bounds
        _ = setter.height(bounds.width)
        face.setNeedsDisplay()
        place(word, moves: false)
    }

    // MARK: - The finger

    @objc private func tapped(_ tap: UITapGestureRecognizer) {
        guard let guide, let lit else { return }
        let (place, isSign) = lit.at(setter.index(tap.location(in: self)))
        if isSign || !guide.isLit {
            Touch.tap()
            guide.onAyah(place.ayah)
        } else {
            guide.lamp.lead(to: place)
        }
    }

    @objc private func drawn(_ draw: UIGestureRecognizer) {
        guard let guide, guide.isLit, let lit else { return }
        let at = draw.location(in: self)
        switch draw.state {
        case .began:
            let from = (draw as? UIPanGestureRecognizer).map { CGPoint(x: at.x - $0.translation(in: self).x, y: at.y - $0.translation(in: self).y) }
            finger = Finger(setter, from: from ?? at)
        case .changed:
            if let place = finger?.move(to: at, lit) { guide.lamp.lead(to: place) }
        case .ended, .cancelled, .failed:
            finger = nil
            guide.onRest()
        default: break
        }
    }

    override func gestureRecognizerShouldBegin(_ gesture: UIGestureRecognizer) -> Bool {
        guard gesture === draws else { return super.gestureRecognizerShouldBegin(gesture) }
        guard guide?.isLit == true else { return false }
        let way = draws.translation(in: self)
        return abs(way.x) > abs(way.y)
    }

    /// The page only scrolls once it is clear that nobody is drawing along a line.
    func gestureRecognizer(_ gesture: UIGestureRecognizer, shouldBeRequiredToFailBy other: UIGestureRecognizer) -> Bool {
        gesture === draws && other.view is UIScrollView
    }

    /// Follows one line at a time, although no finger moves quite straight, and never runs backwards by accident.
    private struct Finger {
        private static let slop: CGFloat = 8, loose: CGFloat = 0.55

        private let setter: Setter
        private let from: CGPoint
        private var line: (area: CGRect, last: Int)
        private var furthest: WordPlace?

        init(_ setter: Setter, from: CGPoint) {
            self.setter = setter
            self.from = from
            line = setter.line(at: from)
        }

        mutating func move(to: CGPoint, _ lit: LitText) -> WordPlace? {
            // A line is read from right to left. The other way nothing happens.
            if furthest == nil, from.x - to.x < Self.slop { return nil }
            let area = line.area, give = area.height * Self.loose
            if to.y < area.minY - give || to.y > area.maxY + give { line = setter.line(at: to) }
            let place = lit.at(min(line.last, setter.index(CGPoint(x: to.x, y: line.area.midY)))).place
            if let furthest, place <= furthest { return nil }
            furthest = place
            return place
        }
    }

    /// One ayah for VoiceOver, which finds it, reads it and opens it.
    private final class Voiced: UIAccessibilityElement {
        private let ayah: Int
        private weak var page: LitView?

        init(_ page: LitView, _ ayah: Int, _ words: String) {
            self.ayah = ayah
            self.page = page
            super.init(accessibilityContainer: page)
            accessibilityLabel = words
            accessibilityLanguage = "ar"
            accessibilityTraits = .button
        }

        override var accessibilityFrameInContainerSpace: CGRect {
            get { page?.area(ofAyah: ayah) ?? .zero }
            set {}
        }

        override func accessibilityActivate() -> Bool {
            page?.guide?.onAyah(ayah)
            return true
        }
    }
}

/// Lays the text out, and knows where each of its letters stands.
private final class Setter {
    let storage = NSTextStorage()
    private let manager = NSLayoutManager()
    private let container = NSTextContainer(size: CGSize(width: 0, height: CGFloat.greatestFiniteMagnitude))

    init() {
        container.lineFragmentPadding = 0
        manager.addTextContainer(container)
        storage.addLayoutManager(manager)
    }

    func height(_ width: CGFloat) -> CGFloat {
        if container.size.width != width { container.size.width = width }
        manager.ensureLayout(for: container)
        return manager.usedRect(for: container).height.rounded(.up)
    }

    func draw(_ area: CGRect) { manager.drawGlyphs(forGlyphRange: manager.glyphRange(forBoundingRect: area, in: container), at: .zero) }

    /// One area for each line that the letters stand on.
    func areas(_ letters: Range<Int>) -> [CGRect] {
        var areas: [CGRect] = []
        manager.enumerateEnclosingRects(
            forGlyphRange: glyphs(letters), withinSelectedGlyphRange: NSRange(location: NSNotFound, length: 0), in: container
        ) { area, _ in areas.append(area) }
        return areas
    }

    /// All the lines that the letters stand on, in their full width.
    func lines(_ letters: Range<Int>) -> CGRect {
        var whole = CGRect.null
        manager.enumerateLineFragments(forGlyphRange: glyphs(letters)) { area, _, _, _, _ in whole = whole.union(area) }
        return whole
    }

    func line(at place: CGPoint) -> (area: CGRect, last: Int) {
        guard storage.length > 0 else { return (.zero, 0) }
        var range = NSRange()
        let area = manager.lineFragmentRect(forGlyphAt: manager.glyphIndex(for: place, in: container), effectiveRange: &range)
        let letters = manager.characterRange(forGlyphRange: range, actualGlyphRange: nil)
        return (area, max(letters.location, letters.location + letters.length - 2))
    }

    func index(_ place: CGPoint) -> Int {
        manager.characterIndex(for: place, in: container, fractionOfDistanceBetweenInsertionPoints: nil)
    }

    private func glyphs(_ letters: Range<Int>) -> NSRange {
        let all = letters.clamped(to: 0..<storage.length)
        return manager.glyphRange(forCharacterRange: NSRange(all), actualCharacterRange: nil)
    }
}

/// The ink. Only the lines that change are drawn again.
private final class Face: UIView {
    /// What is still to come is quieter, but can be read ahead.
    private static let ahead: CGFloat = 0.58
    private static let recitedLight: CGFloat = 0.3

    var setter: Setter?
    var light = UIColor.clear
    /// The letters from `first` to `last` stand in full ink. With no `last` all of them do.
    var first = 0
    var last: Int?
    var recited: Range<Int>?

    init() {
        super.init(frame: .zero)
        backgroundColor = .clear
        isOpaque = false
        isUserInteractionEnabled = false
        contentMode = .redraw
    }

    @available(*, unavailable)
    required init?(coder: NSCoder) { fatalError("Made only in code") }

    override func draw(_ area: CGRect) {
        guard let setter, let page = UIGraphicsGetCurrentContext() else { return }
        if let recited {
            light.withAlphaComponent(Self.recitedLight).setFill()
            setter.areas(recited).filter { $0.intersects(area) }.forEach { page.fill($0) }
        }
        guard let last else { return setter.draw(area) }
        page.saveGState()
        page.setAlpha(Self.ahead)
        page.beginTransparencyLayer(in: area, auxiliaryInfo: nil)
        setter.draw(area)
        page.endTransparencyLayer()
        page.restoreGState()
        let read = first < last ? setter.areas(first..<last).filter { $0.intersects(area) } : []
        guard !read.isEmpty else { return }
        page.saveGState()
        page.clip(to: read)
        setter.draw(area)
        page.restoreGState()
    }
}
