import SwiftUI
import UIKit

/// Where the finger is between the five places: 0 on the first, 0.5 halfway to the second.
final class PlacePosition: ObservableObject {
    @Published var at: CGFloat = 0
    /// A finger drawn along the horizon takes the pages with it.
    var drag: (CGFloat) -> Void = { _ in }
    var release: () -> Void = {}

    var nearest: Tab { Tab(rawValue: Int(at.rounded())) ?? .home }
}

/// The five places side by side, to swipe between. The window and the horizon follow the finger, not
/// only the page it ends on, which is more than iPhone's own pages can tell.
struct Pager<Pages: View>: UIViewControllerRepresentable {
    @Binding var tab: Tab
    let position: PlacePosition
    let stage: WindowStage
    let moves: Bool
    let isRightToLeft: Bool
    @ViewBuilder let pages: () -> Pages

    func makeUIViewController(context: Context) -> PagerController<Pages> {
        PagerController(pages: pages(), position: position, stage: stage)
    }

    func updateUIViewController(_ pager: PagerController<Pages>, context: Context) {
        pager.host.rootView = pages()
        pager.moves = moves
        pager.isRightToLeft = isRightToLeft
        pager.onSettle = { tab = $0 }
        pager.show(tab)
    }
}

final class PagerController<Pages: View>: UIViewController, UIScrollViewDelegate {
    let host: UIHostingController<Pages>
    var moves = true
    var isRightToLeft = false
    var onSettle: (Tab) -> Void = { _ in }
    private let position: PlacePosition
    private let stage: WindowStage
    private let scroller = UIScrollView()
    private var shown = Tab.home
    /// Where the pages are going by themselves. Nil while a finger moves them.
    private var goal: Tab?

    init(pages: Pages, position: PlacePosition, stage: WindowStage) {
        host = UIHostingController(rootView: pages)
        self.position = position
        self.stage = stage
        super.init(nibName: nil, bundle: nil)
        position.drag = { [weak self] place in self?.follow(place) }
        position.release = { [weak self] in self?.letGo() }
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
        scroller.delegate = self
        view.addSubview(scroller)
        addChild(host)
        host.view.backgroundColor = .clear
        if #available(iOS 16.4, *) { host.safeAreaRegions = [] }
        scroller.addSubview(host.view)
        host.didMove(toParent: self)
    }

    override func viewDidLayoutSubviews() {
        super.viewDidLayoutSubviews()
        let size = view.bounds.size
        guard size.width > 0, scroller.frame.size != size else { return }
        scroller.frame = CGRect(origin: .zero, size: size)
        let whole = CGSize(width: size.width * CGFloat(Tab.allCases.count), height: size.height)
        host.view.frame = CGRect(origin: .zero, size: whole)
        scroller.contentSize = whole
        scroller.contentOffset.x = offset(CGFloat(shown.rawValue))
    }

    /// Goes to `tab` if that is news, and not while the user is already on the way there.
    func show(_ tab: Tab) {
        guard tab != shown else { return }
        shown = tab
        // This is called while SwiftUI is drawing; the pages move right after that.
        DispatchQueue.main.async { [self] in go(to: tab) }
    }

    private func go(to tab: Tab) {
        goal = tab
        let target = CGPoint(x: offset(CGFloat(tab.rawValue)), y: 0)
        if scroller.contentOffset == target { return settle() }
        scroller.setContentOffset(target, animated: moves)
        if !moves { settle() }
    }

    private func follow(_ place: CGFloat) {
        goal = nil
        scroller.contentOffset.x = offset(place)
    }

    private func letGo() { go(to: position.nearest) }

    private func offset(_ place: CGFloat) -> CGFloat {
        (isRightToLeft ? CGFloat(Tab.allCases.count - 1) - place : place) * scroller.bounds.width
    }

    func scrollViewDidScroll(_ scrollView: UIScrollView) {
        guard scrollView.bounds.width > 0 else { return }
        let last = CGFloat(Tab.allCases.count - 1)
        let along = scrollView.contentOffset.x / scrollView.bounds.width
        let place = min(last, max(0, isRightToLeft ? last - along : along))
        if place != position.at { position.at = place }
        stage.page = Float(place)
    }

    func scrollViewWillBeginDragging(_ scrollView: UIScrollView) { goal = nil }
    func scrollViewDidEndDecelerating(_ scrollView: UIScrollView) { settle() }
    func scrollViewDidEndScrollingAnimation(_ scrollView: UIScrollView) { settle() }
    func scrollViewDidEndDragging(_ scrollView: UIScrollView, willDecelerate: Bool) { if !willDecelerate { settle() } }

    private func settle() {
        // A movement that was cut short, by a page that opened over it or by the next one, still arrives.
        if let goal { scroller.contentOffset.x = offset(CGFloat(goal.rawValue)) }
        shown = goal ?? position.nearest
        goal = nil
        onSettle(shown)
    }
}
