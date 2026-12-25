import SwiftUI
import UIKit

/// One stretch of the open book.
enum BookRow {
    case head(Sura, page: Int)
    case text(ClosedRange<Int>, page: Int)
    case end(Int)
    case credit(page: Int)

    var page: Int {
        switch self {
        case .head(_, let page), .text(_, let page), .end(let page), .credit(let page): return page
        }
    }
}

/// Some pages, or all, laid out one below the other. With a meaning under it every ayah stands alone.
struct BookRows {
    let rows: [BookRow]
    private let ofAyah: [Int: Int]

    init(_ quran: Quran, hasMeaning: Bool, pages: ClosedRange<Int>) {
        var rows: [BookRow] = [], ofAyah: [Int: Int] = [:]
        let isWhole = pages.count > 1
        for page in pages {
            let all = quran.ayahs(ofPage: page)
            var ayah = all.lowerBound
            while ayah <= all.upperBound {
                let sura = quran.sura(of: ayah)
                if ayah == sura.first { rows.append(.head(sura, page: page)) }
                let end = hasMeaning ? ayah : min(all.upperBound, sura.last)
                for one in ayah...end { ofAyah[one] = rows.count }
                rows.append(.text(ayah...end, page: page))
                ayah = end + 1
            }
            if isWhole { rows.append(.end(page)) }
        }
        if hasMeaning { rows.append(.credit(page: pages.upperBound)) }
        self.rows = rows
        self.ofAyah = ofAyah
    }

    func row(of ayah: Int) -> Int { ofAyah[ayah] ?? 0 }
}

/// What is seen of the book just now, whether it is one long page or its pages are turned.
@MainActor
final class BookSight: ObservableObject {
    /// Where the line that is being read stands best: with room to look back, and more to look ahead.
    static let readingHeight: CGFloat = 0.3
    private static let lowest: CGFloat = 0.66
    private static let patience = 60
    private static let glance: UInt64 = 25_000_000

    /// The page that most of the screen is given to.
    @Published var page: Int
    /// The reader looks at something elsewhere in the book, and the light still waits where they stopped.
    @Published private(set) var isAway = false
    var turnsPages = false
    private let quran: Quran
    private var tables: [Int: Table] = [:]
    private var whole: (hasMeaning: Bool, book: BookRows)?
    private var going: Task<Void, Never>?
    private var looking: Task<Void, Never>?

    private struct Table {
        weak var view: UITableView?
        let book: BookRows
    }

    init(_ quran: Quran, page: Int) {
        self.quran = quran
        self.page = page
    }

    /// One page, or all of them for 0. They stay the same while the book is open.
    func rows(_ page: Int, hasMeaning: Bool) -> BookRows {
        if page > 0 { return BookRows(quran, hasMeaning: hasMeaning, pages: page...page) }
        if let whole, whole.hasMeaning == hasMeaning { return whole.book }
        let book = BookRows(quran, hasMeaning: hasMeaning, pages: 1...Quran.pages)
        whole = (hasMeaning, book)
        return book
    }

    fileprivate func opened(_ view: UITableView, _ book: BookRows, page: Int) { tables[page] = Table(view: view, book: book) }

    private func table(_ page: Int) -> (view: UITableView, book: BookRows)? {
        guard let table = tables[turnsPages ? page : 0], let view = table.view, view.window != nil, view.bounds.height > 0 else { return nil }
        return (view, table.book)
    }

    var firstAyah: Int {
        if !turnsPages, let table = table(page) {
            for path in table.view.indexPathsForVisibleRows ?? [] {
                if case .text(let ayahs, _) = table.book.rows[path.row] { return ayahs.lowerBound }
            }
        }
        return quran.ayahs(ofPage: page).lowerBound
    }

    var isEndInView: Bool {
        guard let (view, book) = table(page) else { return false }
        if view.contentOffset.y + view.bounds.height >= view.contentSize.height - 1 { return true }
        return (view.indexPathsForVisibleRows ?? []).contains { path in
            if case .end(page) = book.rows[path.row] { return true }
            return false
        }
    }

    /// Where the line at `place` stands, from 0 at the top to 1 at the foot. Nil when it is not on the screen.
    func height(of place: WordPlace) -> CGFloat? {
        guard !turnsPages || quran.page(of: place.ayah) == page, let (view, book) = table(page),
              let cell = view.cellForRow(at: IndexPath(row: book.row(of: place.ayah), section: 0)),
              let text = Self.text(in: cell), let line = text.line(place) else { return nil }
        return (text.convert(line, to: view).midY - view.contentOffset.y) / view.bounds.height
    }

    /// Moves the page on once the light has come too low to read ahead of it.
    func follow(_ place: WordPlace) {
        if let height = height(of: place), (0...Self.lowest).contains(height) { return }
        bring(place, isSmooth: true)
    }

    /// Moves the page until the line at `place` stands where it is read best.
    func bring(_ place: WordPlace, isSmooth: Bool) {
        going?.cancel()
        going = Task { [weak self] in await self?.go(to: place, isSmooth: isSmooth) }
    }

    private func go(to place: WordPlace, isSmooth: Bool) async {
        let wanted = quran.page(of: place.ayah)
        if turnsPages, wanted != page { page = wanted }
        for _ in 0..<Self.patience {
            if table(wanted) != nil { break }
            guard await wait() else { return }
        }
        guard let (view, book) = table(wanted) else { return }
        if height(of: place) == nil {
            view.scrollToRow(at: IndexPath(row: book.row(of: place.ayah), section: 0), at: .top, animated: false)
            view.layoutIfNeeded()
        }
        // What lies above was only guessed until it is drawn, so the place may still move a little.
        for turn in 0..<(isSmooth ? 1 : 3) {
            if turn > 0 { guard await wait() else { return } }
            for _ in 0..<Self.patience {
                if height(of: place) != nil { break }
                guard await wait() else { return }
            }
            guard let now = height(of: place) else { return }
            let least = -view.adjustedContentInset.top
            let most = max(least, view.contentSize.height + view.adjustedContentInset.bottom - view.bounds.height)
            let next = view.contentOffset.y + (now - Self.readingHeight) * view.bounds.height
            view.setContentOffset(CGPoint(x: 0, y: min(most, max(least, next))), animated: isSmooth && !UIAccessibility.isReduceMotionEnabled)
        }
    }

    private func wait() async -> Bool {
        try? await Task.sleep(nanoseconds: Self.glance)
        return !Task.isCancelled
    }

    fileprivate func scrolled(_ view: UITableView, _ book: BookRows) {
        guard !turnsPages, view.bounds.height > 0 else { return }
        let eye = CGPoint(x: view.bounds.midX, y: view.contentOffset.y + view.bounds.height * 0.4)
        if let row = view.indexPathForRow(at: eye)?.row, book.rows[row].page != page { page = book.rows[row].page }
    }

    /// Looks whether the light can still be seen. While the page moves on it may be out of sight for a moment.
    func look(for place: WordPlace) {
        let isAway = height(of: place).map { !(0...1).contains($0) } ?? true
        guard isAway != self.isAway else {
            looking?.cancel()
            looking = nil
            return
        }
        guard isAway else { return self.isAway = false }
        guard looking == nil else { return }
        looking = Task { [weak self] in
            try? await Task.sleep(nanoseconds: Lamp.rest)
            guard !Task.isCancelled, let self else { return }
            self.looking = nil
            self.isAway = true
        }
    }

    private static func text(in view: UIView) -> LitView? {
        if let text = view as? LitView { return text }
        for inner in view.subviews { if let text = text(in: inner) { return text } }
        return nil
    }
}

/// The rows of the book. iPhone's own table is used, because only that can open the long page at any ayah
/// without laying out all that stands before it.
struct BookTable<Row: View>: UIViewRepresentable {
    let book: BookRows
    /// The page this is, or 0 for the one long page.
    let page: Int
    let sight: BookSight
    let onScroll: () -> Void
    @ViewBuilder let row: (BookRow) -> Row
    /// A hosted row does not inherit anything by itself.
    @Environment(\.self) private var surroundings

    func makeUIView(context: Context) -> UITableView {
        let view = UITableView(frame: .zero, style: .plain)
        view.backgroundColor = .clear
        view.separatorStyle = .none
        view.allowsSelection = false
        view.showsVerticalScrollIndicator = false
        view.contentInsetAdjustmentBehavior = .never
        view.contentInset = UIEdgeInsets(top: Spacing.md, left: 0, bottom: Spacing.xl, right: 0)
        view.sectionHeaderTopPadding = 0
        view.estimatedRowHeight = 420
        view.scrollsToTop = false
        view.register(UITableViewCell.self, forCellReuseIdentifier: "row")
        context.coordinator.table = self
        view.dataSource = context.coordinator
        view.delegate = context.coordinator
        sight.opened(view, book, page: page)
        return view
    }

    func updateUIView(_ view: UITableView, context: Context) {
        context.coordinator.table = self
        for path in view.indexPathsForVisibleRows ?? [] {
            if let cell = view.cellForRow(at: path) { context.coordinator.fill(cell, path.row) }
        }
    }

    func makeCoordinator() -> Shelf { Shelf() }

    final class Shelf: NSObject, UITableViewDataSource, UITableViewDelegate {
        var table: BookTable?
        private var heights: [Int: CGFloat] = [:]

        func tableView(_ view: UITableView, numberOfRowsInSection section: Int) -> Int { table?.book.rows.count ?? 0 }

        func tableView(_ view: UITableView, cellForRowAt path: IndexPath) -> UITableViewCell {
            let cell = view.dequeueReusableCell(withIdentifier: "row", for: path)
            cell.backgroundConfiguration = .clear()
            fill(cell, path.row)
            return cell
        }

        func fill(_ cell: UITableViewCell, _ row: Int) {
            guard let table else { return }
            cell.contentConfiguration = UIHostingConfiguration {
                table.row(table.book.rows[row])
                    .frame(maxWidth: Spacing.widest)
                    .frame(maxWidth: .infinity)
                    .environment(\.self, table.surroundings)
            }
            .margins(.all, 0)
        }

        func tableView(_ view: UITableView, willDisplay cell: UITableViewCell, forRowAt path: IndexPath) { heights[path.row] = cell.bounds.height }

        func tableView(_ view: UITableView, estimatedHeightForRowAt path: IndexPath) -> CGFloat {
            if let height = heights[path.row] { return height }
            switch table?.book.rows[path.row] {
            case .head: return 200
            case .end, .credit, nil: return 64
            case .text(let ayahs, _): return table?.book.rows.count ?? 0 > 6_000 ? 260 : max(120, CGFloat(ayahs.count) * 90)
            }
        }

        func scrollViewDidScroll(_ view: UIScrollView) {
            guard let view = view as? UITableView, let table else { return }
            table.sight.scrolled(view, table.book)
            table.onScroll()
        }
    }
}
