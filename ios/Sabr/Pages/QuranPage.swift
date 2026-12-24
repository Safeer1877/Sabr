import SwiftUI

/// The place of the Qur'an: the book that turns as the user reads, and the way back into it.
struct QuranPage: View {
    @EnvironmentObject private var practices: PracticeStore
    @EnvironmentObject private var reader: ReaderStore
    @EnvironmentObject private var player: RecitationPlayer
    @EnvironmentObject private var router: Router
    @EnvironmentObject private var stage: WindowStage
    @Environment(\.room) private var room

    var body: some View {
        let practice = practices.practice, last = practice.lastAyah
        PlacePage(tab: .quran) {
            // The book floats here. A tap opens it.
            StageSpace(above: room.placeTop)
                .onTapGesture(coordinateSpace: .global) { finger in
                    Touch.tap()
                    stage.drop(finger, weight: 0.8, in: room)
                    router.open(.reader(nil))
                }
                .accessibilityElement()
                .accessibilityLabel(Say.text("quran_open"))
                .accessibilityAddTraits(.isButton)
                .accessibilityAction { router.open(.reader(nil)) }
            VStack(alignment: .leading, spacing: 0) {
                if last > 0, let quran = reader.book?.quran {
                    UnderStage(title: quran.place(last), detail: Say.text("quran_page_part", [quran.page(of: last), quran.juz(of: last)]))
                } else {
                    UnderStage(title: Say.text("quran_begin"), detail: Say.text("quran_begin_detail"))
                }
                PrimaryButton(text: Say.text(last == 0 ? "quran_start" : "quran_continue")) { router.open(.reader(nil)) }
                    .padding(.horizontal, Spacing.lg)
                    .padding(.vertical, Spacing.md)
            }
            .underWater(stage)
            if player.isOpen { RecitationBar().padding(.bottom, Spacing.sm) }
            SettingRow(title: Say.text("quran_find"), detail: Say.text("quran_find_detail")) { router.open(.find(.ayah)) }
            SettingRow(title: Say.text("hadith_find"), detail: Say.text("hadith_find_detail")) { router.open(.find(.hadith)) }
            SettingRow(title: Say.text("kept_title"), detail: kept(practice.saved.count)) { router.open(.kept) }
            SectionTitle(Say.text("quran_journey"))
            Paragraph(journey(practice))
            if let quran = reader.book?.quran {
                PagesOfLight(quran: quran, read: practice.pages) { router.open(.reader(quran.ayahs(ofPage: $0).lowerBound)) }
                    .padding(.horizontal, Spacing.lg)
                    .padding(.vertical, Spacing.sm)
            }
        }
        .task(id: reader.look.shown) { await reader.open() }
    }

    private func kept(_ count: Int) -> String { count == 0 ? Say.text("kept_none") : Say.count("kept_count", count) }

    private func journey(_ practice: Practice) -> String {
        if !practice.pages.isEmpty { return Say.count("quran_pages_read", practice.pages.count, [practice.pages.count, Quran.pages]) }
        return practice.rounds > 0 ? Say.count("quran_rounds", practice.rounds) : Say.text("quran_journey_empty")
    }
}

/// The whole Qur'an as 604 small lights, one row for each of its thirty parts, from right to left. A page
/// that was read glows, so the way through it fills with light in whatever order it is read. A tap on a
/// light opens its page.
private struct PagesOfLight: View {
    private static let rowHeight: CGFloat = 19

    let read: Set<Int>
    let onOpen: (Int) -> Void
    private let rows: [ClosedRange<Int>]
    private let widest: Int
    @Environment(\.windowColors) private var colors
    @State private var width: CGFloat = 1

    init(quran: Quran, read: Set<Int>, onOpen: @escaping (Int) -> Void) {
        self.read = read
        self.onOpen = onOpen
        rows = (1...Quran.parts).map(quran.pages(ofJuz:))
        widest = rows.map(\.count).max() ?? 1
    }

    var body: some View {
        Canvas { context, size in
            for (line, pages) in rows.enumerated() {
                for (place, page) in pages.enumerated() {
                    let x = size.width * (1 - (CGFloat(place) + 0.5) / CGFloat(widest))
                    draw(context, CGPoint(x: x, y: (CGFloat(line) + 0.5) * Self.rowHeight), isRead: read.contains(page))
                }
            }
        }
        .frame(height: Self.rowHeight * CGFloat(rows.count))
        .background(GeometryReader { area in
            Color.clear.onAppear { width = area.size.width }.onChange(of: area.size.width) { width = $0 }
        })
        .contentShape(Rectangle())
        .onTapGesture { finger in
            let row = rows[min(rows.count - 1, max(0, Int(finger.y / Self.rowHeight)))]
            let place = Int((1 - finger.x / max(1, width)) * CGFloat(widest))
            Touch.tap()
            onOpen(min(row.upperBound, row.lowerBound + max(0, place)))
        }
        // It is already placed from right to left, whichever way Sabr is read.
        .environment(\.layoutDirection, .leftToRight)
        .accessibilityElement()
        .accessibilityLabel(Say.count("quran_pages_read", read.count, [read.count, Quran.pages]))
    }

    private func draw(_ context: GraphicsContext, _ centre: CGPoint, isRead: Bool) {
        let leaf = Path(CGRect(x: centre.x - 3.25, y: centre.y - 4.5, width: 6.5, height: 9))
        guard isRead else { return context.stroke(leaf, with: .color(colors.ink.opacity(0.3)), lineWidth: 1) }
        context.glow(centre, 11, colors.light, 0.75)
        context.fill(leaf, with: .color(colors.isDark ? colors.light : colors.ink))
    }
}

/// The voice: back, pause, on, how often each ayah is said, and an end to it.
struct RecitationBar: View {
    private static let repeats = [1, 3, 10]

    @EnvironmentObject private var player: RecitationPlayer
    @Environment(\.windowColors) private var colors

    var body: some View {
        HStack(spacing: 0) {
            RoundButton(icon: "xmark", label: Say.text("listen_stop"), action: player.close)
            if player.hasFailed {
                Text(Say.text("listen_failed")).type(.label).frame(maxWidth: .infinity, alignment: .leading)
                RoundButton(icon: "play.fill", label: Say.text("listen_again"), action: player.toggle)
            } else {
                Spacer(minLength: 0)
                RoundButton(icon: "chevron.backward", label: Say.text("listen_back")) { player.skip(-1) }
                Spacer(minLength: 0)
                playPause
                Spacer(minLength: 0)
                RoundButton(icon: "chevron.forward", label: Say.text("listen_next")) { player.skip(1) }
                Spacer(minLength: 0)
                times
            }
        }
        .padding(Spacing.xs)
        .background(colors.groove, in: RoundedRectangle(cornerRadius: 21, style: .continuous))
        .padding(.horizontal, 14)
    }

    private var playPause: some View {
        Button {
            Touch.tap()
            player.toggle()
        } label: {
            ZStack {
                Circle().fill(colors.ink)
                if player.isLoading {
                    ProgressView().tint(colors.onInk)
                } else {
                    Image(systemName: player.isPlaying ? "pause.fill" : "play.fill")
                        .font(.system(size: 20, weight: .bold))
                        .foregroundColor(colors.onInk)
                }
            }
            .frame(width: 52, height: 52)
        }
        .buttonStyle(PressDepth())
        .accessibilityLabel(Say.text(player.isPlaying ? "listen_pause" : "listen_play"))
    }

    /// Says every ayah once, three or ten times, for learning by heart.
    private var times: some View {
        Button {
            Touch.tap()
            let next = ((Self.repeats.firstIndex(of: player.times) ?? 0) + 1) % Self.repeats.count
            player.times = Self.repeats[next]
        } label: {
            Text(Say.text("listen_times_short", [player.times])).type(.titleMedium).frame(width: 48, height: 48).contentShape(Circle())
        }
        .buttonStyle(PressDepth())
        .accessibilityLabel(Say.text("listen_times", [player.times]))
    }
}

/// A light at the foot of every page. It glows once the page was read, and a tap changes it.
struct PageLight: View {
    let isRead: Bool
    let onToggle: () -> Void

    var body: some View {
        Button {
            Touch.tap()
            onToggle()
        } label: {
            HStack(spacing: 10) {
                Text(Say.text(isRead ? "page_read" : "page_mark")).type(.label)
                LitLeaf(lit: isRead ? 1 : 0)
                    .frame(width: 26, height: 26)
                    .animation(.spring(response: 0.5, dampingFraction: 0.6), value: isRead)
            }
            .padding(.horizontal, 10)
            .frame(minHeight: 48)
            .contentShape(Rectangle())
        }
        .buttonStyle(PressDepth())
        .accessibilityAddTraits(isRead ? .isSelected : [])
    }
}

private struct LitLeaf: View, Animatable {
    var lit: Double
    @Environment(\.windowColors) private var colors

    var animatableData: Double {
        get { lit }
        set { lit = newValue }
    }

    var body: some View {
        let lit = min(1, max(0, lit))
        ZStack {
            Circle()
                .fill(RadialGradient(colors: [colors.light.opacity(lit), colors.light.opacity(0)], center: .center, startRadius: 0, endRadius: 26))
                .frame(width: 52, height: 52)
            Rectangle().fill(colors.ink.opacity(0.3 * (1 - lit))).frame(width: 11, height: 15)
            Rectangle().fill((colors.isDark ? colors.light : colors.ink).opacity(lit)).frame(width: 11, height: 15)
        }
        .frame(width: 26, height: 26)
        .accessibilityHidden(true)
    }
}
