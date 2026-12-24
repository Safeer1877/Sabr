import SwiftUI

/// Where the light is chosen. The window above the sheet changes at once, so there is nothing to
/// imagine and nothing to confirm.
struct LookSheet: View {
    private static let far: CGFloat = 90

    let day: String
    @EnvironmentObject private var router: Router
    @Environment(\.room) private var room
    @Environment(\.windowLight) private var light
    @Environment(\.accessibilityReduceMotion) private var isStill
    @GestureState private var pulled: CGFloat = 0

    var body: some View {
        let isOpen = router.isLookOpen
        ZStack(alignment: .bottom) {
            if isOpen {
                Color.clear.contentShape(Rectangle()).onTapGesture { router.isLookOpen = false }.accessibilityHidden(true)
                sheet.transition(isStill ? .opacity : .move(edge: .bottom))
            }
        }
        .ignoresSafeArea()
        .animation(.spring(response: 0.42, dampingFraction: 0.82), value: isOpen)
    }

    private var sheet: some View {
        let colors = WindowColors(light, onGround: true)
        return VStack(alignment: .leading, spacing: 0) {
            Text(Say.text("look_title"))
                .type(.headlineSmall)
                .accessibilityAddTraits(.isHeader)
                .padding(.horizontal, Spacing.lg)
                .padding(.top, Spacing.lg)
                .padding(.bottom, Spacing.md)
                .frame(maxWidth: .infinity, alignment: .leading)
                .contentShape(Rectangle())
                .gesture(pull)
            ViewThatFits(in: .vertical) {
                choices
                ScrollView(showsIndicators: false) { choices }
            }
            PrimaryButton(text: Say.text("after_off_done")) { router.isLookOpen = false }
                .padding(.horizontal, Spacing.lg)
                .padding(.top, Spacing.lg)
                .padding(.bottom, max(room.bottom, Spacing.md) + Spacing.sm)
        }
        .foregroundColor(colors.ink)
        .environment(\.windowColors, colors)
        .frame(maxWidth: Spacing.widest)
        .frame(maxHeight: room.size.height * 0.73)
        .fixedSize(horizontal: false, vertical: true)
        .background(alignment: .top) {
            // Longer than the sheet itself, so that nothing shows below it when it springs.
            RoundedRectangle(cornerRadius: 34, style: .continuous).fill(colors.ground).padding(.bottom, -120)
        }
        .offset(y: pulled)
        .animation(.spring(response: 0.3), value: pulled == 0)
        .accessibilityAddTraits(.isModal)
        .accessibilityAction(.escape) { router.isLookOpen = false }
    }

    private var choices: some View {
        VStack(alignment: .leading, spacing: 0) {
            Lights(day: day)
            Materials()
        }
    }

    private var pull: some Gesture {
        DragGesture(minimumDistance: 6, coordinateSpace: .global)
            .updating($pulled) { finger, pulled, _ in pulled = max(0, finger.translation.height) }
            .onEnded { if $0.predictedEndTranslation.height > Self.far { router.isLookOpen = false } }
    }
}

private struct Lights: View {
    let day: String
    @EnvironmentObject private var appearance: AppearanceStore
    @Environment(\.windowLight) private var shown

    var body: some View {
        ScrollView(.horizontal, showsIndicators: false) {
            HStack(alignment: .top, spacing: 14) {
                ForEach(Light.allCases, id: \.self) { light in choice(light) }
            }
            .padding(.horizontal, Spacing.lg)
        }
        SwitchRow(
            title: Say.text("look_follow"), detail: Say.text("look_follow_detail"), isOn: appearance.look.followsSky
        ) { appearance.look = Look(light: shown, followsSky: $0) }
    }

    private func choice(_ light: Light) -> some View {
        let isSelected = light == shown
        return Button {
            Touch.tap()
            // Its own material suits a light best, so choosing the light chooses that too.
            appearance.look = Look(light: light)
        } label: {
            VStack(spacing: 6) {
                LittleWindow(light: light, day: day, isSelected: isSelected)
                Text(Say.text(light.textKey))
                    .type(.label, weight: isSelected ? 800 : 600)
                    .lineLimit(1)
                    .minimumScaleFactor(0.7)
            }
            .frame(width: 88)
        }
        .buttonStyle(PressDepth())
        .accessibilityLabel(Say.text(light.textKey))
        .accessibilityAddTraits(isSelected ? .isSelected : [])
    }
}

/// A small view into the same window in another light.
private struct LittleWindow: View {
    let light: Light
    let day: String
    let isSelected: Bool
    @Environment(\.windowColors) private var here

    var body: some View {
        let colors = light.colors
        let glow = Color(hex: colors.light).opacity(light.isDark ? 0.7 : 1)
        let rim = Color(hex: colors.rimOne).opacity(0.6)
        ZStack {
            LinearGradient(
                stops: [
                    .init(color: Color(hex: colors.skyTop), location: 0),
                    .init(color: Color(hex: colors.skyMiddle), location: 0.58),
                    .init(color: Color(hex: colors.skyBottom), location: 1),
                ],
                startPoint: .top, endPoint: .bottom
            )
            RadialGradient(
                colors: [glow, glow.opacity(0)], center: UnitPoint(x: 0.5, y: 0.47), startRadius: 0, endRadius: 48
            )
            RoundedRectangle(cornerRadius: 24, style: .continuous).stroke(rim, lineWidth: 12).blur(radius: 5)
            Text(day)
                .font(Font(Typeface.font(day.count > 2 ? 27 : 40, weight: 900)))
                .foregroundColor(Color(hex: colors.solid))
                .lineLimit(1)
        }
        .clipShape(RoundedRectangle(cornerRadius: 24, style: .continuous))
        .scaleEffect(isSelected ? 0.93 : 1)
        .padding(3)
        .overlay(
            RoundedRectangle(cornerRadius: 27, style: .continuous).strokeBorder(here.ink, lineWidth: 3).opacity(isSelected ? 1 : 0)
        )
        .frame(height: 130)
        .animation(.spring(response: 0.35, dampingFraction: 0.5), value: isSelected)
    }
}

private struct Materials: View {
    @EnvironmentObject private var appearance: AppearanceStore
    @EnvironmentObject private var stage: WindowStage
    @Environment(\.windowLight) private var light
    @Environment(\.windowColors) private var colors

    var body: some View {
        Text(Say.text("look_material"))
            .type(.titleMedium)
            .padding(.horizontal, Spacing.lg)
            .padding(.top, Spacing.sm)
            .padding(.bottom, 10)
        HStack(spacing: 4) {
            ForEach(Material.allCases, id: \.self) { material in choice(material) }
        }
        .padding(4)
        .background(colors.groove, in: RoundedRectangle(cornerRadius: 18, style: .continuous))
        .padding(.horizontal, Spacing.lg)
    }

    private func choice(_ material: Material) -> some View {
        let isSelected = material == (appearance.look.material ?? light.material)
        return Button {
            Touch.tap()
            appearance.look.material = material
            stage.spins += 1
        } label: {
            Text(Say.text("material_\(material)"))
                .type(.label)
                .lineLimit(1)
                .minimumScaleFactor(0.7)
                .foregroundColor(isSelected ? colors.onInk : colors.ink)
                .frame(maxWidth: .infinity, minHeight: 48)
                .background(isSelected ? colors.ink : .clear, in: RoundedRectangle(cornerRadius: 14, style: .continuous))
                .contentShape(Rectangle())
        }
        .buttonStyle(PressDepth())
        .accessibilityAddTraits(isSelected ? .isSelected : [])
        .animation(.easeOut(duration: 0.2), value: isSelected)
    }
}

private extension Light {
    var textKey: String {
        switch self {
        case .fajr: return "prayer_fajr"
        case .duha: return "light_duha"
        case .asr: return "prayer_asr"
        case .maghrib: return "prayer_maghrib"
        case .isha: return "prayer_isha"
        case .ward: return "light_ward"
        case .lulu: return "light_lulu"
        }
    }
}
