import Foundation

/// What the floating number is made of.
enum Material: Int, CaseIterable, Codable {
    case porcelain, pearl, ember
}

/// Every colour of one kind of light, as 0xRRGGBB. The Android app has the same numbers in Light.kt.
struct LightColors: Equatable {
    let skyTop: Int, skyMiddle: Int, skyBottom: Int, cloudOne: Int, cloudTwo: Int
    let light: Int, rimOne: Int, rimTwo: Int, solid: Int, solidDeep: Int
    let ink: Int, inkSoft: Int, onInk: Int
    /// The ground below the horizon, and every sheet that is laid over the window.
    let ground: Int, groundInk: Int
    let star: Int
    /// For what cannot be undone, and for a mistake in a field. Readable on the sky and on the ground.
    let alarm: Int
}

/// The light Sabr is seen in. Five are the times of the day; Ward is a rose and Lulu a pearl.
enum Light: String, CaseIterable, Codable {
    case fajr, duha, asr, maghrib, isha, ward, lulu

    var isDark: Bool { self == .fajr || self == .maghrib || self == .isha }

    /// What suits this light best.
    var material: Material {
        switch self {
        case .maghrib: return .ember
        case .lulu: return .pearl
        default: return .porcelain
        }
    }

    var colors: LightColors {
        switch self {
        case .fajr: return LightColors(
            skyTop: 0x070D33, skyMiddle: 0x1B2F86, skyBottom: 0x5A47A0, cloudOne: 0x1C37A4, cloudTwo: 0xA5527A,
            light: 0xFFC9A3, rimOne: 0x8FA6FF, rimTwo: 0xFFB58F, solid: 0xDFE6FF, solidDeep: 0x5A6FD0,
            ink: 0xFFFFFF, inkSoft: 0xEEF1FF, onInk: 0x101A48, ground: 0x0B1131, groundInk: 0xEAEEFF,
            star: 0xFFFFFF, alarm: 0xFFD3D0
        )
        case .duha: return LightColors(
            skyTop: 0xEAF4FF, skyMiddle: 0xD3E7FC, skyBottom: 0xFFF0DC, cloudOne: 0xB9D8FA, cloudTwo: 0xFFE3BD,
            light: 0xFFFFFF, rimOne: 0x6FB0F5, rimTwo: 0xFFC98A, solid: 0x2F6FE4, solidDeep: 0x0D3AA8,
            ink: 0x0C2247, inkSoft: 0x3D5580, onInk: 0xFFFFFF, ground: 0xF8FBFF, groundInk: 0x0C2247,
            star: 0x2F7BE8, alarm: 0x9B1233
        )
        case .asr: return LightColors(
            skyTop: 0xFFE9B0, skyMiddle: 0xFFD679, skyBottom: 0xFFEECB, cloudOne: 0xFFC04D, cloudTwo: 0xFFB27A,
            light: 0xFFFBE6, rimOne: 0xFF9C33, rimTwo: 0xFFF0B8, solid: 0x8A2F12, solidDeep: 0x4A1206,
            ink: 0x3B1408, inkSoft: 0x6B3618, onInk: 0xFFF3D6, ground: 0xFFF2D2, groundInk: 0x3B1408,
            star: 0xC2540C, alarm: 0x8E0B22
        )
        case .maghrib: return LightColors(
            skyTop: 0x2B0D3F, skyMiddle: 0x6F1B4F, skyBottom: 0x9C2A42, cloudOne: 0x7F1F55, cloudTwo: 0xBD4A34,
            light: 0xFFC27A, rimOne: 0xFF6F7D, rimTwo: 0xFFB155, solid: 0xFFE0C9, solidDeep: 0xC93A55,
            ink: 0xFFFFFF, inkSoft: 0xFFF2EE, onInk: 0x4A1040, ground: 0x260A33, groundInk: 0xFFEAE3,
            star: 0xFFE9D2, alarm: 0xFFE3B8
        )
        case .isha: return LightColors(
            skyTop: 0x000000, skyMiddle: 0x04060D, skyBottom: 0x0B1120, cloudOne: 0x101A33, cloudTwo: 0x060912,
            light: 0xC9D8FF, rimOne: 0x7F93C9, rimTwo: 0x2D3A63, solid: 0xEEF2FF, solidDeep: 0x6D7CA8,
            ink: 0xF4F6FF, inkSoft: 0xA9B3CF, onInk: 0x0A0E1C, ground: 0x000000, groundInk: 0xE6EBFB,
            star: 0xFFFFFF, alarm: 0xFFB3AE
        )
        case .ward: return LightColors(
            skyTop: 0xFDEEF2, skyMiddle: 0xF9D9E3, skyBottom: 0xFFF4F1, cloudOne: 0xF5BDD0, cloudTwo: 0xE6D5F7,
            light: 0xFFFFFF, rimOne: 0xF083A5, rimTwo: 0xC5A3EE, solid: 0xB0174F, solidDeep: 0x6A0630,
            ink: 0x460A26, inkSoft: 0x7C3556, onInk: 0xFFF3F6, ground: 0xFFF6F8, groundInk: 0x460A26,
            star: 0xCF2F6D, alarm: 0x9C0A20
        )
        case .lulu: return LightColors(
            skyTop: 0xF3F3F7, skyMiddle: 0xE9EBF2, skyBottom: 0xF8F6F4, cloudOne: 0xD8E6F2, cloudTwo: 0xECDCF0,
            light: 0xFFFFFF, rimOne: 0xA5B7E8, rimTwo: 0xF0B9CF, solid: 0xF1EFF5, solidDeep: 0x8F8FB8,
            ink: 0x191A26, inkSoft: 0x525468, onInk: 0xFFFFFF, ground: 0xFBFBFD, groundInk: 0x191A26,
            star: 0x6F7CC8, alarm: 0x9B1233
        )
        }
    }

    /// The light that begins with this time of the day. Duha begins with the sunrise.
    static func of(_ name: PrayerName) -> Light {
        switch name {
        case .fajr: return .fajr
        case .sunrise, .dhuhr: return .duha
        case .asr: return .asr
        case .maghrib: return .maghrib
        case .isha: return .isha
        }
    }

    /// The light of the sky outside at `now`. Nil before the first of `times`.
    static func of(_ times: [PrayerTime], now: Date) -> Light? {
        times.last { $0.at <= now }.map { of($0.name) }
    }

    /// For someone who has not chosen a city, so the true times are not known.
    static func of(hour: Int) -> Light {
        switch hour {
        case 5..<8: return .fajr
        case 8..<15: return .duha
        case 15..<17: return .asr
        case 17..<19: return .maghrib
        default: return .isha
        }
    }
}
