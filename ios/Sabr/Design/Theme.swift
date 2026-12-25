import SwiftUI
import UIKit

extension Color {
    /// A colour from the shared themes, which are plain 0xRRGGBB numbers.
    init(hex: Int) {
        self.init(
            .sRGB, red: Double(hex >> 16 & 0xFF) / 255, green: Double(hex >> 8 & 0xFF) / 255, blue: Double(hex & 0xFF) / 255
        )
    }

    /// `part` of `top` laid over `bottom`.
    init(_ top: Int, over bottom: Int, part: Double) {
        func channel(_ shift: Int) -> Double {
            (Double(top >> shift & 0xFF) * part + Double(bottom >> shift & 0xFF) * (1 - part)) / 255
        }
        self.init(.sRGB, red: channel(16), green: channel(8), blue: channel(0))
    }
}

/// The colours the screens need of the light they are seen in.
struct WindowColors: Equatable {
    let isDark: Bool
    let ink: Color, inkSoft: Color, onInk: Color
    let ground: Color, groundInk: Color
    let light: Color, rim: Color, solid: Color, solidDeep: Color
    let alarm: Color
    /// For words on something made of `solid`.
    let onSolid: Color
    /// What a ball looks like while it rests in its groove.
    let dull: Color

    /// Ink so thin that the window shows through: for grooves and fields.
    var groove: Color { ink.opacity(0.14) }

    init(_ light: Light, onGround: Bool = false) {
        let colors = light.colors
        isDark = light.isDark
        // A sheet laid over the window has the same words and controls, in the colours of the ground.
        ink = Color(hex: onGround ? colors.groundInk : colors.ink)
        inkSoft = onGround ? Color(colors.groundInk, over: colors.ground, part: 0.74) : Color(hex: colors.inkSoft)
        onInk = Color(hex: onGround ? colors.ground : colors.onInk)
        ground = Color(hex: colors.ground)
        groundInk = Color(hex: colors.groundInk)
        self.light = Color(hex: colors.light)
        rim = Color(hex: colors.rimOne)
        solid = Color(hex: colors.solid)
        solidDeep = Color(hex: colors.solidDeep)
        alarm = Color(hex: colors.alarm)
        let isBright = Self.brightness(colors.solid) >= 0.4
        onSolid = isBright ? Color(hex: light.isDark ? colors.onInk : colors.ink) : .white
        dull = Color(onGround ? colors.groundInk : colors.inkSoft, over: colors.ground, part: 0.5)
    }

    private static func brightness(_ hex: Int) -> Double {
        func linear(_ shift: Int) -> Double {
            let part = Double(hex >> shift & 0xFF) / 255
            return part <= 0.04045 ? part / 12.92 : pow((part + 0.055) / 1.055, 2.4)
        }
        return 0.2126 * linear(16) + 0.7152 * linear(8) + 0.0722 * linear(0)
    }
}

/// The size of the whole screen, and the parts of it that the phone keeps for itself.
struct Room: Equatable {
    var size = CGSize(width: 390, height: 844)
    var top: CGFloat = 47
    var bottom: CGFloat = 34

    /// Where the five places begin, just below the title.
    var placeTop: CGFloat { top + 46 }
    /// The number sits a little higher on a small phone, so that the words below it are still in view.
    var stageShare: CGFloat { size.height < 700 ? 0.47 : 0.56 }

    /// On a small phone the objects keep a little below the edge, so that they do not reach into the title.
    var stageTop: CGFloat { size.height < 700 ? Self.lowTop : 0 }
    /// Large letters make the title higher too.
    static let largeLetters: CGFloat = 1.3, lowTop: CGFloat = 34

    /// How round the phone's own corners are. iPhone does not say, but the room it keeps at the top tells its shape.
    var corner: Float {
        if size.width > 600 { return 18 }
        if bottom <= 0 { return 34 }
        switch top {
        case ..<47: return 39
        case ..<52: return 46
        case ..<61: return 55
        default: return 62
        }
    }
}

private struct ColorsKey: EnvironmentKey { static let defaultValue = WindowColors(.fajr) }
private struct LightKey: EnvironmentKey { static let defaultValue = Light.fajr }
private struct RoomKey: EnvironmentKey { static let defaultValue = Room() }

extension EnvironmentValues {
    var windowColors: WindowColors {
        get { self[ColorsKey.self] }
        set { self[ColorsKey.self] = newValue }
    }
    var windowLight: Light {
        get { self[LightKey.self] }
        set { self[LightKey.self] = newValue }
    }
    var room: Room {
        get { self[RoomKey.self] }
        set { self[RoomKey.self] = newValue }
    }
}

enum Spacing {
    static let xs: CGFloat = 4
    static let sm: CGFloat = 8
    static let md: CGFloat = 16
    /// The margin at both sides of every page.
    static let lg: CGFloat = 24
    static let xl: CGFloat = 32
    /// Words do not run wider than this on an iPad.
    static let widest: CGFloat = 640
}

/// One family for every word, in Latin, Arabic and Urdu letters alike.
enum Typeface {
    private static let name = "Alexandria-Regular"
    /// "wght", the axis of the font that makes it bolder.
    private static let weightAxis = 0x7767_6874
    private static let tabular: [UIFontDescriptor.FeatureKey: Int] = [
        .type: kNumberSpacingType, .selector: kMonospacedNumbersSelector,
    ]
    private static let kept = NSCache<NSString, UIFont>()

    static func font(_ size: CGFloat, weight: Int) -> UIFont {
        let key = "\(weight)/\(size)" as NSString
        if let ready = kept.object(forKey: key) { return ready }
        let variation = UIFontDescriptor.AttributeName(rawValue: kCTFontVariationAttribute as String)
        let descriptor = UIFontDescriptor(fontAttributes: [
            .name: name,
            variation: [weightAxis: weight],
            // Digits of one width, so that a time does not shake as it runs.
            .featureSettings: [tabular],
        ])
        let made = UIFont(descriptor: descriptor, size: size)
        kept.setObject(made, forKey: key)
        return made
    }

    /// The hand of the mushaf, with every sign that the Qur'an is written with.
    static func quran(_ size: CGFloat) -> UIFont {
        UIFont(name: "AmiriQuran-Regular", size: size) ?? .systemFont(ofSize: size)
    }
}

/// The sizes of the type.
enum TypeStyle {
    case displaySmall, headlineLarge, headlineMedium, headlineSmall, titleLarge, titleMedium
    case bodyLarge, bodyMedium, bodySmall, label, labelSmall

    var measures: (size: CGFloat, line: CGFloat, weight: Int, tracking: CGFloat) {
        switch self {
        case .displaySmall: return (32, 41, 800, -0.6)
        case .headlineLarge: return (30, 39, 800, -0.5)
        case .headlineMedium: return (27, 35, 800, -0.4)
        case .headlineSmall: return (23, 31, 700, -0.2)
        case .titleLarge: return (21, 28, 700, -0.2)
        case .titleMedium: return (17, 23, 700, 0)
        case .bodyLarge: return (16, 25, 500, 0)
        case .bodyMedium: return (15, 22, 500, 0)
        case .bodySmall: return (13, 19, 500, 0)
        case .label: return (15, 20, 600, 0)
        case .labelSmall: return (13, 18, 600, 0)
        }
    }
}

private struct Typed: ViewModifier {
    let style: TypeStyle
    let weight: Int?
    /// More air between the lines, for Arabic with its vowel signs.
    let isRoomy: Bool
    /// Follows the text size the user chose for the phone.
    @ScaledMetric(relativeTo: .body) private var unit: CGFloat = 1

    func body(content: Content) -> some View {
        let measures = style.measures
        // Large type is easy to read already, so it need not grow as far as small type does.
        let grown = measures.size > 20 ? min(unit, 1.7) : unit
        let font = Typeface.font(measures.size * grown, weight: weight ?? measures.weight)
        content
            .font(Font(font))
            .tracking(isJoined ? 0 : measures.tracking)
            .lineSpacing(max(0, measures.line * (isRoomy ? 1.3 : 1) * grown - font.lineHeight))
    }

    /// Arabic and Urdu letters hold hands, and tracking would pull them apart.
    private var isJoined: Bool { Say.text("content_language") != "en" }
}

/// A few words of the Qur'an or of dhikr on one line. Longer ones are an `ArabicText`.
private struct Scripture: ViewModifier {
    let size: CGFloat
    @ScaledMetric(relativeTo: .body) private var unit: CGFloat = 1

    func body(content: Content) -> some View {
        content
            .font(Font(Typeface.quran(size * min(unit, 1.7))))
            .environment(\.layoutDirection, .rightToLeft)
            // Never shortened, however little room there is.
            .fixedSize(horizontal: false, vertical: true)
    }
}

extension View {
    func type(_ style: TypeStyle, weight: Int? = nil, isRoomy: Bool = false) -> some View {
        modifier(Typed(style: style, weight: weight, isRoomy: isRoomy))
    }
    func scripture(_ size: CGFloat = 25) -> some View { modifier(Scripture(size: size)) }
}
