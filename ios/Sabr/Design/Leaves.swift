import SwiftUI
import UIKit

/// Leaves of a book, turned with the finger. Only the ones around the open leaf exist, so there can be
/// as many as the Qur'an has pages. A book in Arabic opens on its right side whichever language Sabr
/// speaks, and iPhone's own pages cannot be trusted to know that.
struct Leaves<Leaf: View>: View {
    let count: Int
    let isRightToLeft: Bool
    /// The leaf that lies open. It changes once a leaf has settled, not on the way there.
    @Binding var index: Int
    /// Leaves beside the open one wait smaller and faint.
    var recede = false
    /// Where the finger is between the leaves.
    var onMove: (CGFloat) -> Void = { _ in }
    @ViewBuilder let leaf: (Int) -> Leaf
    /// A hosted leaf does not inherit anything by itself.
    @Environment(\.self) private var surroundings
    @Environment(\.accessibilityReduceMotion) private var isStill

    var body: some View {
        LeavesHost(
            count: count, isRightToLeft: isRightToLeft, index: $index, recede: recede && !isStill, moves: !isStill, onMove: onMove
        ) { [surroundings] in
            AnyView(leaf($0).environment(\.self, surroundings))
        }
    }
}

private struct LeavesHost: UIViewControllerRepresentable {
    let count: Int
    let isRightToLeft: Bool
    @Binding var index: Int
    let recede: Bool
    let moves: Bool
    let onMove: (CGFloat) -> Void
    let leaf: (Int) -> AnyView

    func makeUIViewController(context: Context) -> LeavesController {
        LeavesController(count: count, isRightToLeft: isRightToLeft, open: index)
    }

    func updateUIViewController(_ leaves: LeavesController, context: Context) {
        leaves.leaf = leaf
        leaves.recede = recede
        leaves.moves = moves
        leaves.onMove = onMove
        leaves.onSettle = { index = $0 }
        leaves.renew()
        leaves.show(index)
    }
}

private final class LeavesController: UIViewController, UIScrollViewDelegate {
    private static let fade = 0.75, shrink = 0.1

    var leaf: (Int) -> AnyView = { _ in AnyView(EmptyView()) }
    var recede = false
    var moves = true
    var onMove: (CGFloat) -> Void = { _ in }
    var onSettle: (Int) -> Void = { _ in }
    private let count: Int
    private let isRightToLeft: Bool
    private var open: Int
    private let scroller = UIScrollView()
    private var hosts: [Int: UIHostingController<AnyView>] = [:]

    init(count: Int, isRightToLeft: Bool, open: Int) {
        self.count = count
        self.isRightToLeft = isRightToLeft
        self.open = open
        super.init(nibName: nil, bundle: nil)
    }

    @available(*, unavailable)
    required init?(coder: NSCoder) { fatalError("Made only in code") }

    override func viewDidLoad() {
        super.viewDidLoad()
        view.backgroundColor = .clear
        scroller.isPagingEnabled = true
        scroller.showsHorizontalScrollIndicator = false
        scroller.showsVerticalScrollIndicator = false
        scroller.scrollsToTop = false
        scroller.contentInsetAdjustmentBehavior = .never
        scroller.semanticContentAttribute = .forceLeftToRight
        view.addSubview(scroller)
    }

    override func viewDidLayoutSubviews() {
        super.viewDidLayoutSubviews()
        let size = view.bounds.size
        guard size.width > 0, scroller.frame.size != size else { return }
        // While the size changes nothing has been turned.
        scroller.delegate = nil
        scroller.frame = CGRect(origin: .zero, size: size)
        scroller.contentSize = CGSize(width: size.width * CGFloat(count), height: size.height)
        scroller.contentOffset = CGPoint(x: offset(open), y: 0)
        scroller.delegate = self
        lay()
    }

    /// Shows what has changed on the leaves that are there.
    func renew() { for (index, host) in hosts { host.rootView = leaf(index) } }

    func show(_ index: Int) {
        guard index != open, (0..<count).contains(index) else { return }
        let isNext = abs(index - open) == 1
        open = index
        guard scroller.frame.width > 0 else { return }
        // This is called while SwiftUI is drawing; the leaves move right after that.
        DispatchQueue.main.async { [self] in
            scroller.setContentOffset(CGPoint(x: offset(index), y: 0), animated: moves && isNext)
            if !(moves && isNext) { lay() }
        }
    }

    private func offset(_ index: Int) -> CGFloat {
        CGFloat(isRightToLeft ? count - 1 - index : index) * scroller.bounds.width
    }

    private var place: CGFloat {
        let along = scroller.contentOffset.x / max(1, scroller.bounds.width)
        return isRightToLeft ? CGFloat(count - 1) - along : along
    }

    /// Keeps the open leaf and one on each side of it.
    private func lay() {
        let place = place, middle = min(count - 1, max(0, Int(place.rounded())))
        let near = max(0, middle - 1)...min(count - 1, middle + 1)
        for (index, host) in hosts where !near.contains(index) {
            host.willMove(toParent: nil)
            host.view.removeFromSuperview()
            host.removeFromParent()
            hosts[index] = nil
        }
        for index in near where hosts[index] == nil {
            let host = UIHostingController(rootView: leaf(index))
            host.view.backgroundColor = .clear
            if #available(iOS 16.4, *) { host.safeAreaRegions = [] }
            addChild(host)
            scroller.addSubview(host.view)
            host.didMove(toParent: self)
            hosts[index] = host
        }
        for (index, host) in hosts {
            let away = min(1, abs(place - CGFloat(index)))
            let area = CGRect(x: offset(index), y: 0, width: scroller.bounds.width, height: scroller.bounds.height)
            host.view.bounds = CGRect(origin: .zero, size: area.size)
            host.view.center = CGPoint(x: area.midX, y: area.midY)
            host.view.alpha = recede ? 1 - away * Self.fade : 1
            let scale = recede ? 1 - away * Self.shrink : 1
            host.view.transform = CGAffineTransform(scaleX: scale, y: scale)
            // VoiceOver reads the leaf that lies open, and turns with three fingers.
            host.view.accessibilityElementsHidden = index != middle
        }
    }

    func scrollViewDidScroll(_ scrollView: UIScrollView) {
        lay()
        onMove(min(CGFloat(count - 1), max(0, place)))
    }

    func scrollViewDidEndDecelerating(_ scrollView: UIScrollView) { settle() }
    func scrollViewDidEndScrollingAnimation(_ scrollView: UIScrollView) { settle() }
    func scrollViewDidEndDragging(_ scrollView: UIScrollView, willDecelerate: Bool) { if !willDecelerate { settle() } }

    private func settle() {
        open = min(count - 1, max(0, Int(place.rounded())))
        onSettle(open)
    }
}
