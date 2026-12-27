import SwiftUI

/// Lets the user see the picture before anyone else does, and choose how it looks.
struct ShareSheet: View {
    fileprivate static let highest: CGFloat = 0.92
    @EnvironmentObject private var router: Router

    var body: some View {
        Sheet(isOpen: $router.isSharing, title: Say.text("share_title"), highest: Self.highest) {
            if let what = router.shared { Choices(what: what).id(what.id) }
        }
    }
}

private struct Choices: View {
    private static let most: CGFloat = 330, least: CGFloat = 150
    /// What the title, the shapes and the three buttons need, and what a switch adds.
    private static let rest: CGFloat = 390, aSwitch: CGFloat = 90
    /// The sheet rises first, and whoever taps quickly through the choices gets only the last one.
    private static let first: UInt64 = 250_000_000, next: UInt64 = 60_000_000

    private struct Wish: Hashable {
        var look: PictureLook
        var shape = PictureShape.story
        /// An ayah comes with its meaning, unless the user leaves it out. A hadith gets its Arabic when they ask for it.
        var isFull: Bool
    }

    /// What is ready to be sent, and for which wish it was painted.
    private struct Painted {
        let wish: Wish
        let pictures: [UIImage]
    }

    let what: Shareable
    @EnvironmentObject private var reader: ReaderStore
    @EnvironmentObject private var router: Router
    @Environment(\.windowColors) private var colors
    @Environment(\.room) private var room
    @State private var wish: Wish
    @State private var original: String?
    @State private var painted: Painted?

    init(what: Shareable) {
        self.what = what
        var isAyah = false
        if case .ayah = what.what { isAyah = true }
        _wish = State(initialValue: Wish(look: what.look, isFull: isAyah))
    }

    var body: some View {
        VStack(alignment: .leading, spacing: 0) {
            preview
            ChoicePills(options: PictureShape.allCases, selected: wish.shape, label: { Say.text($0.textKey) }) { wish.shape = $0 }
            choice
            VStack(spacing: Spacing.sm) {
                SoftButton(text: Say.text("share_other_look")) { wish.look = wish.look.other }
                PrimaryButton(text: Say.text("share"), isEnabled: painted?.wish == wish, action: share)
                QuietButton(text: Say.text("feed_share_text")) { Pass.on([what.text], done: done) }
            }
            .padding(.horizontal, Spacing.lg)
            .padding(.top, Spacing.sm)
        }
        .task { await fetch() }
        .task(id: wish) { await paint() }
    }

    @ViewBuilder private var choice: some View {
        if case .ayah(_, .some, _, _) = what.what {
            SwitchRow(title: Say.text("share_meaning"), detail: Say.text("share_meaning_detail"), isOn: wish.isFull) { wish.isFull = $0 }
        } else if original != nil {
            SwitchRow(title: Say.text("share_arabic"), detail: Say.text("share_arabic_detail"), isOn: wish.isFull) { wish.isFull = $0 }
        }
    }

    private var hasSwitch: Bool {
        if case .ayah(_, .some, _, _) = what.what { return true }
        return original != nil
    }

    /// As much as the screen can spare, so that the button that shares is in view without scrolling.
    private var previewHeight: CGFloat {
        let spare = room.size.height * ShareSheet.highest - room.bottom - Self.rest - (hasSwitch ? Self.aSwitch : 0)
        return min(Self.most, max(Self.least, spare))
    }

    /// The last picture stays until the next one is ready, so that nothing flickers.
    private var preview: some View {
        let size = (painted?.wish.shape ?? .story).size, high = previewHeight, wide = high * size.width / size.height
        return ScrollView(.horizontal, showsIndicators: false) {
            HStack(spacing: Spacing.sm) {
                if painted == nil {
                    RoundedRectangle(cornerRadius: 18, style: .continuous).fill(colors.groove).frame(width: wide, height: high)
                }
                ForEach(Array((painted?.pictures ?? []).enumerated()), id: \.offset) { _, picture in
                    Image(uiImage: picture).resizable().frame(width: wide, height: high)
                        .clipShape(RoundedRectangle(cornerRadius: 18, style: .continuous))
                        .accessibilityLabel(Say.text("share_picture"))
                }
            }
            .padding(.horizontal, Spacing.lg)
            .padding(.vertical, Spacing.sm)
            .frame(minWidth: min(UIScreen.main.bounds.width, Spacing.widest))
        }
    }

    /// The words as they were said, for whoever reads them in another language.
    private func fetch() async {
        guard case .hadith(let hadith, _) = what.what, Say.text("content_language") != "ar" else { return }
        original = await reader.books.hadiths("ar")[hadith.id]?.text
    }

    private func paint() async {
        try? await Task.sleep(nanoseconds: painted == nil ? Self.first : Self.next)
        if Task.isCancelled { return }
        let pictures = what.paint(wish.look, wish.shape, isFull: wish.isFull, original: wish.isFull ? original : nil)
        withAnimation(.easeOut(duration: 0.25)) { painted = Painted(wish: wish, pictures: pictures) }
    }

    private func share() {
        guard let painted, painted.wish == wish else { return }
        Pass.on(painted.pictures, named: "sabr", done: done)
    }

    private func done() {
        what.onShared()
        router.isSharing = false
    }
}
