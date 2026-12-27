import SwiftUI

/// The scrolling page every screen sits in, clear of the notch and the home bar.
struct ScreenColumn<Content: View>: View {
    var alignment: HorizontalAlignment = .leading
    var spacing: CGFloat = Spacing.xs
    var sideMargin: CGFloat = 0
    /// Hears how far the page has been scrolled.
    var onScroll: (Float) -> Void = { _ in }
    @ViewBuilder let content: () -> Content
    @EnvironmentObject private var stage: WindowStage
    @Environment(\.isOnTop) private var isOnTop
    @State private var scrolled = Scrolled()

    var body: some View {
        ScrollView(showsIndicators: false) {
            VStack(alignment: alignment, spacing: spacing, content: content)
                .padding(.horizontal, sideMargin)
                .padding(.bottom, Spacing.xl)
                .frame(maxWidth: Spacing.widest, alignment: Alignment(horizontal: alignment, vertical: .top))
                .frame(maxWidth: .infinity)
                // What floats above the words moves up with them.
                .onScroll {
                    scrolled.by = $0
                    if isOnTop { stage.pageScroll = $0 }
                    onScroll($0)
                }
        }
        .coordinateSpace(name: "page")
        .scrollDismissesKeyboard(.interactively)
        .mask(EdgeFade())
        .onAppear { if isOnTop { stage.pageScroll = scrolled.by } }
        .onChange(of: isOnTop) { if $0 { stage.pageScroll = scrolled.by } }
    }
}

/// Kept aside, so that scrolling does not lay the page out again.
private final class Scrolled { var by: Float = 0 }

/// Room at the top of a page for what floats in the window. `above` is how far below the top of the
/// screen the page begins.
struct StageSpace: View {
    var above: CGFloat?
    var share: CGFloat?
    @Environment(\.room) private var room

    var body: some View {
        Color.clear
            .frame(maxWidth: .infinity)
            .frame(height: max(0, room.size.height * (share ?? room.stageShare) - (above ?? room.top)))
            .contentShape(Rectangle())
    }
}

/// The words right under what floats in the window: one line that says it, and one that explains it.
struct UnderStage: View {
    let title: String
    let detail: String
    @Environment(\.windowColors) private var colors

    var body: some View {
        VStack(spacing: Spacing.xs) {
            Text(title).type(.titleLarge).accessibilityAddTraits(.isHeader)
            Text(detail).type(.bodyMedium).foregroundColor(colors.inkSoft)
        }
        .multilineTextAlignment(.center)
        .frame(maxWidth: .infinity)
        .padding(.horizontal, Spacing.lg)
    }
}

struct SectionTitle: View {
    let text: String

    init(_ text: String) { self.text = text }

    var body: some View {
        Text(text)
            .type(.titleLarge)
            .accessibilityAddTraits(.isHeader)
            .padding(.horizontal, Spacing.lg)
            .padding(.top, 28)
            .padding(.bottom, Spacing.xs)
    }
}

struct Paragraph: View {
    let text: String
    @Environment(\.windowColors) private var colors

    init(_ text: String) { self.text = text }

    var body: some View {
        Text(text)
            .type(.bodyLarge)
            .foregroundColor(colors.inkSoft)
            .padding(.horizontal, Spacing.lg)
            .padding(.vertical, Spacing.xs)
    }
}

/// A line on the window: what it is, what it does, and on one side a switch or the way further in.
struct SettingRow: View {
    let title: String
    var detail = ""
    var action: (() -> Void)?

    var body: some View {
        if let action {
            Button {
                Touch.tap()
                action()
            } label: { RowLayout(title: title, detail: detail) { Chevron() } }
                .buttonStyle(RowPress())
        } else {
            RowLayout(title: title, detail: detail) { EmptyView() }
                .accessibilityElement(children: .combine)
        }
    }
}

/// A row whose whole width flips the switch, not only the switch itself.
struct SwitchRow: View {
    let title: String
    let detail: String
    let isOn: Bool
    let onChange: (Bool) -> Void

    var body: some View {
        Button {
            Touch.play(isOn ? Feelings.turnedOff : Feelings.turnedOn)
            onChange(!isOn)
        } label: { RowLayout(title: title, detail: detail) { SabrSwitch(isOn: isOn) } }
            .buttonStyle(RowPress())
            .accessibilityRepresentation {
                Toggle(title, isOn: Binding(get: { isOn }, set: onChange)).accessibilityHint(detail)
            }
    }
}

private struct RowLayout<Trailing: View>: View {
    let title: String
    let detail: String
    @ViewBuilder let trailing: () -> Trailing
    @Environment(\.windowColors) private var colors

    var body: some View {
        HStack(spacing: 18) {
            VStack(alignment: .leading, spacing: 3) {
                Text(title).type(.titleMedium).foregroundColor(colors.ink)
                if !detail.isEmpty { Text(detail).type(.bodyMedium).foregroundColor(colors.inkSoft) }
            }
            .multilineTextAlignment(.leading)
            .frame(maxWidth: .infinity, alignment: .leading)
            trailing()
        }
        .padding(.horizontal, Spacing.lg)
        .padding(.vertical, 13)
        .frame(minHeight: 74)
    }
}

/// A time of day the user can change. `minute` counts from midnight.
struct TimeRow: View {
    let title: String
    let minute: Int
    let onPick: (Int) -> Void

    var body: some View {
        let calendar = Calendar.current
        let time = Binding {
            calendar.date(bySettingHour: minute / 60, minute: minute % 60, second: 0, of: Date()) ?? Date()
        } set: { picked in
            let parts = calendar.dateComponents([.hour, .minute], from: picked)
            onPick((parts.hour ?? 0) * 60 + (parts.minute ?? 0))
        }
        DatePicker(selection: time, displayedComponents: .hourAndMinute) { Text(title).type(.titleMedium) }
            .padding(.horizontal, Spacing.lg)
            .padding(.vertical, Spacing.sm)
    }
}

struct Chevron: View {
    @Environment(\.windowColors) private var colors

    var body: some View {
        Image(systemName: "chevron.forward").font(.system(size: 14, weight: .bold)).foregroundColor(colors.inkSoft)
            .accessibilityHidden(true)
    }
}

/// One plain fact with an icon in front.
struct FactRow: View {
    let icon: String
    let text: String

    var body: some View {
        HStack(alignment: .top, spacing: 18) {
            Image(systemName: icon).font(.system(size: 19, weight: .semibold)).frame(width: 24, height: 25)
                .accessibilityHidden(true)
            Text(text).type(.bodyLarge).frame(maxWidth: .infinity, alignment: .leading)
        }
        .padding(.horizontal, Spacing.lg)
        .padding(.vertical, 11)
    }
}

struct ScreenHeader: View {
    let title: String
    /// Where something floats right below it, the title becomes smaller instead of taking a second line.
    var isLow = false
    let onBack: () -> Void

    var body: some View {
        HStack(spacing: Spacing.xs) {
            Button {
                Touch.tap()
                onBack()
            } label: {
                Image(systemName: "chevron.backward").font(.system(size: 19, weight: .bold)).frame(width: 48, height: 48)
                    .contentShape(Rectangle())
            }
            .accessibilityLabel(Say.text("back"))
            Text(title)
                .type(.headlineSmall)
                .lineLimit(isLow ? 1 : nil)
                .minimumScaleFactor(isLow ? 0.5 : 1)
                .accessibilityAddTraits(.isHeader)
            Spacer(minLength: 0)
        }
        .padding(.leading, Spacing.sm)
        .padding(.trailing, Spacing.lg)
        .padding(.top, Spacing.md)
        .padding(.bottom, Spacing.sm)
    }
}

/// A piece of solid ground, for the one thing on a page that needs the user's attention.
struct Notice<Action: View>: View {
    let text: String
    var onTap: (() -> Void)?
    @ViewBuilder let action: () -> Action
    @Environment(\.windowLight) private var light

    var body: some View {
        let colors = WindowColors(light, onGround: true)
        VStack(alignment: .leading, spacing: 14) {
            HStack(spacing: 12) {
                // Never cut off, also where a page has little room for it: a sentence without its end helps nobody.
                Text(text).type(.label).fixedSize(horizontal: false, vertical: true)
                    .frame(maxWidth: .infinity, alignment: .leading)
                if onTap != nil { Chevron() }
            }
            action()
        }
        .foregroundColor(colors.ink)
        .padding(18)
        .background(colors.ground, in: RoundedRectangle(cornerRadius: 21, style: .continuous))
        .contentShape(Rectangle())
        .modifier(Tappable(action: onTap))
        .environment(\.windowColors, colors)
        .padding(.horizontal, Spacing.lg)
        .padding(.vertical, Spacing.xs)
    }
}

extension Notice where Action == EmptyView {
    init(_ text: String, onTap: (() -> Void)? = nil) {
        self.init(text: text, onTap: onTap) { EmptyView() }
    }
}

private struct Tappable: ViewModifier {
    let action: (() -> Void)?

    func body(content: Content) -> some View {
        if let action {
            Button {
                Touch.tap()
                action()
            } label: { content }
                .buttonStyle(PressDepth())
        } else {
            content
        }
    }
}
