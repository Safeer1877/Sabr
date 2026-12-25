import SwiftUI

/// The time with Sabr: the days one came by, the stations on the way, and what it all added up to. It is a
/// ladder with one person on it. Whoever comes back after a year finds it exactly as they left it.
struct YearsPage: View {
    private static let header: CGFloat = 72

    @EnvironmentObject private var journeys: JourneyStore
    @EnvironmentObject private var model: ProtectionModel
    @EnvironmentObject private var practices: PracticeStore
    @EnvironmentObject private var router: Router
    @Environment(\.room) private var room

    var body: some View {
        let story = Story(practices.practice, today: Day.today)
        ScreenColumn(spacing: 0) {
            ScreenHeader(title: Say.text("years_title"), isLow: true) { router.back() }
            // The days one came by float here as a number.
            StageSpace(above: room.top + Self.header, share: WayPage.share(room)).accessibilityHidden(true)
            UnderStage(title: Say.count("years_days", story.daysCame), detail: Say.text("years_since", [since(story.since)]))
                .accessibilityElement(children: .ignore)
                .accessibilityLabel("\(story.daysCame.formatted()) \(Say.count("years_days", story.daysCame)). \(Say.text("years_since", [since(story.since)]))")
            SectionTitle(Say.text("years_stations"))
            Paragraph(Say.text("years_stations_detail"))
            Stations(story: story).padding(.top, Spacing.sm)
            sum(story)
            PrimaryButton(text: Say.text("years_share")) { share(story.daysCame) }
                .padding(.horizontal, Spacing.lg)
                .padding(.top, Spacing.lg)
            Paragraph(Say.text("years_share_detail"))
            SettingRow(title: Say.text("move_title"), detail: Say.text("move_row_detail")) { router.open(.move) }
        }
    }

    private func since(_ day: Int) -> String {
        // Days are counted where the user is, so noon in Greenwich is always the right date.
        var style = Date.FormatStyle(date: .long, time: .omitted)
        style.timeZone = TimeZone(secondsFromGMT: 0) ?? .current
        return Date(timeIntervalSince1970: (Double(day) + 0.5) * 86_400).formatted(style)
    }

    /// What there is nothing of yet is left out, so that a new user does not meet a row of zeros.
    @ViewBuilder private func sum(_ story: Story) -> some View {
        let all = [
            Total(id: "years_stars", number: model.starCount), Total(id: "years_pages", number: story.pages),
            Total(id: "years_rounds", number: practices.practice.rounds), Total(id: "years_dhikr", number: story.dhikr),
            Total(id: "years_overcame", number: journeys.journey.overcame),
        ].filter { $0.number > 0 }
        if !all.isEmpty {
            SectionTitle(Say.text("years_sum"))
            ForEach(all) { $0 }
            Paragraph(Say.text("years_sum_detail"))
        }
    }

    private func share(_ days: Int) { Pass.on([Picture.days(days, Say.count("years_picture", days))], named: "sabr-days") }
}

private struct Total: View, Identifiable {
    /// The key of its words.
    let id: String
    let number: Int

    var body: some View {
        HStack(alignment: .firstTextBaseline, spacing: Spacing.md) {
            Text(number.formatted()).type(.headlineSmall).lineLimit(1).fixedSize().frame(minWidth: 96, alignment: .leading)
            Text(Say.count(id, number)).type(.bodyLarge).frame(maxWidth: .infinity, alignment: .leading)
        }
        .padding(.horizontal, Spacing.lg)
        .padding(.vertical, Spacing.sm)
        .accessibilityElement(children: .combine)
    }
}

/// The lights that were reached, and only the one that comes next: ten years are not a debt on the first day.
private struct Stations: View {
    let story: Story

    var body: some View {
        let next = story.next, shown = story.reached + [next].compactMap { $0 }
        VStack(spacing: 0) {
            ForEach(shown, id: \.self) { days in
                Station(
                    title: Say.text("station_\(days)"),
                    detail: days == next ? Say.count("years_next", days - story.daysCame) : nil,
                    isFirst: days == shown.first, isLast: days == shown.last, isReached: days != next
                )
            }
        }
    }
}

/// A light on a string. The string shines as far as one has come.
private struct Station: View {
    let title: String
    let detail: String?
    let isFirst: Bool
    let isLast: Bool
    let isReached: Bool
    @Environment(\.windowColors) private var colors

    var body: some View {
        HStack(spacing: 14) {
            Canvas(rendersAsynchronously: false, renderer: draw).frame(width: 40).accessibilityHidden(true)
            VStack(alignment: .leading, spacing: 2) {
                Text(title).type(.titleMedium, weight: isReached ? 800 : nil).foregroundColor(isReached ? colors.ink : colors.inkSoft)
                if let detail { Text(detail).type(.bodyMedium).foregroundColor(colors.inkSoft) }
            }
            .padding(.vertical, Spacing.sm)
            .frame(maxWidth: .infinity, minHeight: 64, alignment: .leading)
        }
        .padding(.horizontal, Spacing.md)
        .accessibilityElement(children: .combine)
    }

    private func draw(_ context: inout GraphicsContext, _ size: CGSize) {
        let shine = colors.isDark ? colors.light : colors.ink, middle = CGPoint(x: size.width / 2, y: size.height / 2)
        func string(_ from: CGFloat, _ to: CGFloat, _ color: Color) {
            var line = Path()
            line.move(to: CGPoint(x: middle.x, y: from))
            line.addLine(to: CGPoint(x: middle.x, y: to))
            context.stroke(line, with: .color(color), lineWidth: 2.5)
        }
        if !isFirst { string(0, middle.y - 13, isReached ? shine : colors.ink.opacity(0.26)) }
        if !isLast { string(middle.y + 13, size.height, shine) }
        if isReached {
            context.glow(middle, 18, colors.light, 0.8)
            context.fill(Path(centre: middle, radius: 7), with: .color(shine))
        } else {
            context.stroke(Path(centre: middle, radius: 7), with: .color(colors.ink), lineWidth: 2)
        }
    }
}
