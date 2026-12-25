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
                    Touch.play(Feelings.page)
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
            SettingRow(title: Say.text("quran_find"), detail: Say.text("quran_find_detail")) { router.open(.find) }
            SettingRow(title: Say.text("ayahs_kept_title"), detail: kept(practice, .ayah)) { router.open(.kept(.ayah)) }
            if let quran = reader.book?.quran {
                WayGlimpse(way: QuranWay(quran, practice, today: Day.today)) { router.open(.way) }
            }
        }
        .task(id: reader.look.shown) { await reader.open() }
    }
}

/// How many ayahs or hadiths were kept.
func kept(_ practice: Practice, _ kind: Saved.Kind) -> String {
    let count = practice.saved.filter { $0.kind == kind }.count
    return count == 0 ? Say.text("kept_none") : Say.count("kept_count", count)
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

/// The leaf of a page. It fills with light from below as the page is read, and glows once it was read to its end.
struct PageLight: View {
    let share: Float
    let label: String
    let onOpen: () -> Void

    var body: some View {
        Button {
            Touch.tap()
            onOpen()
        } label: {
            HStack(spacing: 10) {
                Text(label).type(.label)
                LitLeaf(share: Double(share))
                    .frame(width: 26, height: 26)
                    .animation(.spring(response: 0.5, dampingFraction: 0.8), value: share)
            }
            .padding(.horizontal, 10)
            .frame(minHeight: 48)
            .contentShape(Rectangle())
        }
        .buttonStyle(PressDepth())
    }
}

private struct LitLeaf: View, Animatable {
    /// The glow reaches beyond the leaf.
    private static let glow = 13.0

    var share: Double
    @Environment(\.windowColors) private var colors

    var animatableData: Double {
        get { share }
        set { share = newValue }
    }

    var body: some View {
        Canvas { context, size in
            context.leaf(CGPoint(x: size.width / 2, y: size.height / 2), CGSize(width: 11, height: 15), share, colors)
        }
        .padding(-Self.glow)
        .accessibilityHidden(true)
    }
}

extension GraphicsContext {
    /// One page as a small leaf, filled as high as `share`.
    func leaf(_ centre: CGPoint, _ size: CGSize, _ share: Double, _ colors: WindowColors, glows: Bool = true) {
        let filled = min(1, max(0, share))
        if glows, filled > 0 { glow(centre, size.height * 1.5, colors.light, 0.8 * filled * filled) }
        let area = CGRect(x: centre.x - size.width / 2, y: centre.y - size.height / 2, width: size.width, height: size.height)
        let leaf = Path(roundedRect: area, cornerRadius: size.width * 0.16)
        fill(leaf, with: .color(colors.ink.opacity(0.3)))
        let high = size.height * filled
        guard high >= 1 else { return }
        var part = self
        part.clip(to: Path(CGRect(x: area.minX, y: area.maxY - high, width: area.width, height: high)))
        part.fill(leaf, with: .color(colors.isDark ? colors.light : colors.ink))
    }
}
