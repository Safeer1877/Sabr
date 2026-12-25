import SwiftUI

/// The way through the Qur'an in one row, for the place of the Qur'an: the lantern under way, and all thirty small.
struct WayGlimpse: View {
    let way: QuranWay
    let onOpen: () -> Void
    @Environment(\.windowColors) private var colors

    var body: some View {
        let now = way.current
        Button {
            Touch.tap()
            onOpen()
        } label: {
            VStack(alignment: .leading, spacing: Spacing.md) {
                HStack(spacing: Spacing.lg) {
                    LanternView(share: Double(now.share), isCurrent: true).frame(width: 56, height: 78)
                    VStack(alignment: .leading, spacing: 0) {
                        Text(Say.text("quran_journey")).type(.titleLarge)
                        Text(Say.text("way_part", [now.juz]) + "\n" + Say.text("way_pages", [now.read, now.pages.count]))
                            .type(.bodyLarge)
                            .foregroundColor(colors.inkSoft)
                    }
                    .multilineTextAlignment(.leading)
                    .frame(maxWidth: .infinity, alignment: .leading)
                    Chevron()
                }
                Canvas { context, size in
                    for (index, part) in way.parts.enumerated() {
                        let x = size.width * (1 - (CGFloat(index) + 0.5) / CGFloat(way.parts.count))
                        context.leaf(CGPoint(x: x, y: size.height / 2), CGSize(width: 5, height: 9), Double(part.share), colors)
                    }
                }
                .frame(height: 14)
                // It already begins on the right, whichever way Sabr is read.
                .environment(\.layoutDirection, .leftToRight)
                .accessibilityHidden(true)
            }
            .padding(Spacing.lg)
        }
        .buttonStyle(RowPress())
        .accessibilityHint(Say.text("way_open"))
    }
}

/// The way through the Qur'an: thirty lanterns on a string of light, one for each part. A lantern fills as
/// its pages are read, and the string behind it begins to shine. Nothing here is ever taken away or compared.
struct WayPage: View {
    @EnvironmentObject private var practices: PracticeStore
    @EnvironmentObject private var reader: ReaderStore
    @EnvironmentObject private var router: Router
    @Environment(\.room) private var room
    /// The part whose pages are shown. Nil until the user has touched one: then the one they are in.
    @State private var opened: Int?

    /// Lower than other pages give the number, because there is much to see below it.
    static func share(_ room: Room) -> CGFloat { room.stageShare - 0.1 }

    var body: some View {
        ScreenColumn(spacing: 0) {
            ScreenHeader(title: Say.text("quran_journey"), isLow: true) { router.back() }
            if let quran = reader.book?.quran {
                let practice = practices.practice, way = QuranWay(quran, practice, today: Day.today), open = opened ?? way.current.juz
                // The pages that were read float here as a number.
                StageSpace(above: room.top + 72, share: Self.share(room))
                Today(way: way, rounds: practice.rounds) { router.open(.reader(nil)) }
                // Thirty lanterns that burn are much to draw. Only those on the screen are there.
                LazyVStack(spacing: 0) {
                    ForEach(way.parts) { part in
                        Stop(quran: quran, way: way, index: part.juz - 1) {
                            withAnimation(.easeOut(duration: 0.3)) { opened = open == part.juz ? 0 : part.juz }
                        }
                        if open == part.juz {
                            PartPages(part: part, read: practice.pages) { router.open(.reader(quran.ayahs(ofPage: $0).lowerBound)) }
                                .transition(.opacity)
                        }
                }
                }
            }
        }
        .task(id: reader.look.shown) { await reader.open() }
    }
}

/// What today asks for, the seven days behind it, and where this pace leads.
private struct Today: View {
    let way: QuranWay
    let rounds: Int
    let onRead: () -> Void
    @EnvironmentObject private var practices: PracticeStore

    var body: some View {
        VStack(alignment: .leading, spacing: 0) {
            Text(Say.text("way_pages", [way.pagesRead, Quran.pages])).type(.headlineSmall).padding(.horizontal, Spacing.lg)
            Paragraph(way.goal > 0 ? Say.text("way_today", [way.pagesToday, way.goal]) : Say.text("way_today_free", [way.pagesToday]))
            Paragraph(way.partsDone == 0 ? Say.text("way_empty") : Say.text("way_lit", [way.partsDone, Quran.parts]))
            if rounds > 0 { Paragraph(Say.count("quran_rounds", rounds)) }
            WeekOfPages(way: way)
            PrimaryButton(text: Say.text("quran_continue"), action: onRead).padding(.horizontal, Spacing.lg).padding(.vertical, Spacing.md)
            SectionTitle(Say.text("way_goal"))
            ChoiceLines(options: QuranWay.goals, selected: way.goal, alignment: .leading) {
                $0 == 0 ? Say.text("way_goal_none") : Say.count("way_goal_pages", $0)
            } onSelect: { goal in practices.change { $0.pageGoal = goal } }
                .padding(.horizontal, Spacing.lg)
                .padding(.vertical, Spacing.sm)
            Paragraph(until.map { Say.text("way_until", [$0]) } ?? Say.text("way_goal_detail"))
        }
    }

    private var until: String? {
        way.daysLeft.flatMap { Calendar.current.date(byAdding: .day, value: $0, to: Date()) }
            .map { $0.formatted(Date.FormatStyle(date: .long, time: .omitted)) }
    }
}

/// Seven leaves, as full as the day was. The user's own goal is a full leaf; without one, a page is.
private struct WeekOfPages: View {
    let way: QuranWay
    @Environment(\.windowColors) private var colors

    var body: some View {
        let last = way.week.count - 1, full = Double(max(1, way.goal))
        HStack(spacing: 0) {
            ForEach(Array(way.week.enumerated()), id: \.offset) { index, pages in
                VStack(spacing: 0) {
                    Canvas { context, size in
                        context.leaf(CGPoint(x: size.width / 2, y: size.height / 2), CGSize(width: 18, height: 26), Double(pages) / full, colors)
                    }
                    .frame(width: 60, height: 66)
                    .padding(.vertical, -10)
                    .padding(.horizontal, -13)
                    .accessibilityHidden(true)
                    Text(name(last - index))
                        .type(.labelSmall, weight: index == last ? 800 : nil)
                        .foregroundColor(index == last ? colors.ink : colors.inkSoft)
                        .lineLimit(1)
                        .minimumScaleFactor(0.7)
                }
                .frame(maxWidth: .infinity)
            }
        }
        .padding(.horizontal, Spacing.md)
        .padding(.vertical, Spacing.md)
    }

    private func name(_ daysAgo: Int) -> String {
        let day = Calendar.current.date(byAdding: .day, value: -daysAgo, to: Date()) ?? Date()
        return day.formatted(.dateTime.weekday(.abbreviated))
    }
}

/// One lantern on the string, with its name on the side where there is room.
private struct Stop: View {
    private static let height: CGFloat = 158, lantern: CGFloat = 76, tall: CGFloat = 1.4

    let quran: Quran
    let way: QuranWay
    let index: Int
    let onOpen: () -> Void
    @Environment(\.windowColors) private var colors
    @Environment(\.layoutDirection) private var direction

    var body: some View {
        let part = way.parts[index], isCurrent = part.juz == way.current.juz
        let across = Self.swing(index), isLeft = across > 0.5
        Button {
            Touch.tap()
            onOpen()
        } label: {
            GeometryReader { area in
                let room = area.size.width - Self.lantern
                Canvas { context, size in string(context, size) }
                LanternView(share: Double(part.share), isCurrent: isCurrent)
                    .frame(width: Self.lantern, height: Self.lantern * Self.tall)
                    .offset(x: room * across, y: Self.height - Self.lantern * Self.tall)
                words(part, isCurrent)
                    .environment(\.layoutDirection, direction)
                    .multilineTextAlignment(isLeft == (direction == .leftToRight) ? .leading : .trailing)
                    .padding(.horizontal, Spacing.lg)
                    .frame(width: area.size.width * 0.58, height: Self.height, alignment: isLeft ? .leading : .trailing)
                    .offset(x: isLeft ? 0 : area.size.width * 0.42)
            }
            .frame(height: Self.height)
            // The string hangs the same way in every language; only the words follow theirs.
            .environment(\.layoutDirection, .leftToRight)
        }
        .buttonStyle(RowPress())
        .accessibilityElement(children: .combine)
        .accessibilityAddTraits(.isButton)
    }

    private func words(_ part: QuranWay.Part, _ isCurrent: Bool) -> some View {
        let isLeft = Self.swing(index) > 0.5
        return VStack(alignment: isLeft == (direction == .leftToRight) ? .leading : .trailing, spacing: 2) {
            Text(Say.text("way_part", [part.juz])).type(.titleLarge, weight: isCurrent ? 800 : nil)
            Text(Say.text("way_from", [quran.place(quran.ayahs(ofPage: part.pages.lowerBound).lowerBound)]))
                .type(.bodyMedium)
                .foregroundColor(colors.inkSoft)
            if part.read > 0 { Text(Say.text("way_pages", [part.read, part.pages.count])).type(.bodyMedium) }
        }
    }

    /// The string from the foot of the lantern above to the ring of this one. Behind a finished part it shines.
    private func string(_ context: GraphicsContext, _ size: CGSize) {
        let ring = size.height - Self.lantern * Self.tall + 2, room = size.width - Self.lantern
        func hangs(_ at: Int) -> CGFloat { Self.lantern / 2 + room * Self.swing(at) }
        let here = hangs(index), above = index == 0 ? here : hangs(index - 1)
        let string = Path { path in
            path.move(to: CGPoint(x: above, y: 0))
            path.addCurve(to: CGPoint(x: here, y: ring), control1: CGPoint(x: above, y: ring * 0.7), control2: CGPoint(x: here, y: ring * 0.3))
        }
        let isLit = index > 0 && way.parts[index - 1].isDone
        let color = isLit ? (colors.isDark ? colors.light : colors.ink) : colors.ink.opacity(0.28)
        context.stroke(string, with: .color(color), style: StrokeStyle(lineWidth: isLit ? 3 : 2, lineCap: .round))
    }

    /// Where a lantern hangs, from the left edge at 0 to the right at 1: two on one side, two on the other.
    private static func swing(_ index: Int) -> CGFloat {
        let lean = 0.1 * CGFloat(index % 2)
        return index / 2 % 2 == 0 ? 0.78 + lean : 0.22 - lean
    }
}

/// The pages of one part, from right to left. A tap opens one.
private struct PartPages: View {
    let part: QuranWay.Part
    let read: Set<Int>
    let onPage: (Int) -> Void
    @Environment(\.windowColors) private var colors

    var body: some View {
        LazyVGrid(columns: Array(repeating: GridItem(.flexible(), spacing: 0), count: 7), spacing: 0) {
            ForEach(Array(part.pages), id: \.self) { page in
                let isRead = read.contains(page)
                Button {
                    Touch.tap()
                    onPage(page)
                } label: {
                    Text(verbatim: "\(page)")
                        .type(.labelSmall)
                        .dynamicTypeSize(...DynamicTypeSize.large)
                        .foregroundColor(isRead ? colors.onInk : colors.ink)
                        .frame(width: 32, height: 42)
                        .background(isRead ? (colors.isDark ? colors.light : colors.ink) : colors.ink.opacity(0.16), in: RoundedRectangle(cornerRadius: 5))
                        .frame(maxWidth: .infinity, minHeight: 56)
                        .contentShape(Rectangle())
                }
                .buttonStyle(PressDepth())
                .accessibilityLabel(Say.text("quran_page", [page]))
            }
        }
        .environment(\.layoutDirection, .rightToLeft)
        .padding(Spacing.md)
    }
}
