import Adhan
import Foundation

enum PrayerName: Int, CaseIterable, Codable {
    case fajr, sunrise, dhuhr, asr, maghrib, isha

    var isPrayer: Bool { self != .sunrise }
    var textKey: String { "prayer_\(self)" }
}

struct PrayerTime: Equatable {
    let name: PrayerName
    let at: Date
}

/// The calculation conventions Sabr offers, named after the body that publishes each one.
enum PrayerMethod: String, CaseIterable, Codable {
    case muslimWorldLeague = "mwl", egyptian, karachi, ummAlQura = "umm_al_qura", dubai, kuwait, qatar, singapore
    case northAmerica = "north_america", moonsighting, turkey

    var textKey: String { "method_\(rawValue)" }

    /// The convention mosques in a country usually follow. The user can always change it.
    static func forCountry(_ code: String) -> PrayerMethod {
        switch code.uppercased() {
        case "PK", "IN", "BD", "AF", "LK", "NP": return .karachi
        case "SA", "YE": return .ummAlQura
        case "EG", "SD", "LY", "SY", "LB", "IQ", "JO", "PS": return .egyptian
        case "AE", "OM", "BH": return .dubai
        case "KW": return .kuwait
        case "QA": return .qatar
        case "SG", "MY", "ID", "BN", "TH", "PH": return .singapore
        case "US", "CA": return .northAmerica
        case "TR": return .turkey
        default: return .muslimWorldLeague
        }
    }

    fileprivate var parameters: CalculationParameters {
        switch self {
        case .muslimWorldLeague: return CalculationMethod.muslimWorldLeague.params
        case .egyptian: return CalculationMethod.egyptian.params
        case .karachi: return CalculationMethod.karachi.params
        case .ummAlQura: return CalculationMethod.ummAlQura.params
        case .dubai: return CalculationMethod.dubai.params
        case .kuwait: return CalculationMethod.kuwait.params
        case .qatar: return CalculationMethod.qatar.params
        case .singapore: return CalculationMethod.singapore.params
        case .northAmerica: return CalculationMethod.northAmerica.params
        case .moonsighting: return CalculationMethod.moonsightingCommittee.params
        case .turkey:
            var parameters = CalculationMethod.other.params
            parameters.fajrAngle = 18
            parameters.ishaAngle = 17
            return parameters
        }
    }
}

/// When Asr begins: at one shadow length (most schools) or two (Hanafi).
enum AsrRule: String, CaseIterable, Codable {
    case standard, hanafi

    var textKey: String { "asr_\(rawValue)" }

    static func forCountry(_ code: String) -> AsrRule {
        ["PK", "IN", "BD", "AF"].contains(code.uppercased()) ? .hanafi : .standard
    }
}

struct City: Codable, Equatable {
    let name: String
    let countryCode: String
    let latitude: Double
    let longitude: Double
    let timeZone: String

    var country: String { Locale.current.localizedString(forRegionCode: countryCode) ?? countryCode }
}

struct PrayerSettings: Codable, Equatable {
    var city: City
    var method: PrayerMethod
    var asrRule: AsrRule
    /// Minutes to add or subtract so that a prayer matches the user's own mosque.
    var adjustments: [Int: Int] = [:]
    var remind = false

    init(city: City) {
        self.city = city
        method = .forCountry(city.countryCode)
        asrRule = .forCountry(city.countryCode)
    }

    subscript(adjustment name: PrayerName) -> Int {
        get { adjustments[name.rawValue] ?? 0 }
        set { adjustments[name.rawValue] = newValue == 0 ? nil : newValue }
    }
}

/// Prayer times, worked out on the phone with no network and no location permission. The astronomy
/// is Batoul Apps' widely used Adhan library, as on Android; this only chooses its settings.
struct PrayerCalculator {
    private static let highLatitude = 48.0
    let settings: PrayerSettings

    private var coordinates: Coordinates {
        Coordinates(latitude: settings.city.latitude, longitude: settings.city.longitude)
    }

    /// Degrees clockwise from true north to the Ka'bah.
    var qiblaDegrees: Double { Qibla(coordinates: coordinates).direction }

    /// The day's times in order. Empty where the sun does not rise or set that day (polar regions).
    func times(on date: Date, in zone: TimeZone) -> [PrayerTime] {
        let day = Self.gregorian(zone).dateComponents([.year, .month, .day], from: date)
        guard let times = PrayerTimes(coordinates: coordinates, date: day, calculationParameters: parameters(day)) else {
            return []
        }
        return PrayerName.allCases.map { name in
            let moment: Date
            switch name {
            case .fajr: moment = times.fajr
            case .sunrise: moment = times.sunrise
            case .dhuhr: moment = times.dhuhr
            case .asr: moment = times.asr
            case .maghrib: moment = times.maghrib
            case .isha: moment = times.isha
            }
            return PrayerTime(name: name, at: moment.addingTimeInterval(Double(settings[adjustment: name]) * 60))
        }
    }

    /// The times of the days from `first` to `last`, counted from today.
    func times(from first: Int, to last: Int, now: Date, in zone: TimeZone) -> [PrayerTime] {
        let calendar = Self.gregorian(zone)
        return (first...last)
            .compactMap { calendar.date(byAdding: .day, value: $0, to: now) }
            .flatMap { times(on: $0, in: zone) }
            .sorted { $0.at < $1.at }
    }

    func next(after now: Date, in zone: TimeZone) -> PrayerTime? {
        times(from: -1, to: 1, now: now, in: zone).first { $0.name.isPrayer && $0.at > now }
    }

    private func parameters(_ day: DateComponents) -> CalculationParameters {
        var parameters = settings.method.parameters
        parameters.madhab = settings.asrRule == .hanafi ? .hanafi : .shafi
        // Android's edition of the library rounds every method to the nearest minute.
        parameters.rounding = .nearest
        parameters.highLatitudeRule =
            abs(settings.city.latitude) >= Self.highLatitude ? .seventhOfTheNight : .middleOfTheNight
        // Umm al-Qura sets Isha 90 minutes after Maghrib, and 120 minutes in Ramadan.
        if settings.method == .ummAlQura, HijriDate(day)?.month == HijriDate.ramadan { parameters.ishaInterval = 120 }
        return parameters
    }

    private static func gregorian(_ zone: TimeZone) -> Calendar {
        var calendar = Calendar(identifier: .gregorian)
        calendar.timeZone = zone
        return calendar
    }
}

/// A date in the Umm al-Qura calendar. Local moon sighting can differ by a day.
struct HijriDate: Equatable {
    static let ramadan = 9
    let year: Int, month: Int, day: Int

    init(year: Int, month: Int, day: Int) {
        self.year = year
        self.month = month
        self.day = day
    }

    /// The Hijri date of a civil day, wherever that day is.
    init?(_ civil: DateComponents) {
        guard let zone = TimeZone(identifier: "UTC") else { return nil }
        var gregorian = Calendar(identifier: .gregorian)
        gregorian.timeZone = zone
        let noon = DateComponents(year: civil.year, month: civil.month, day: civil.day, hour: 12)
        guard let date = gregorian.date(from: noon) else { return nil }
        self.init(date, in: zone)
    }

    init(_ date: Date, in zone: TimeZone = .current) {
        var hijri = Calendar(identifier: .islamicUmmAlQura)
        hijri.timeZone = zone
        let parts = hijri.dateComponents([.year, .month, .day], from: date)
        self.init(year: parts.year ?? 0, month: parts.month ?? 1, day: parts.day ?? 1)
    }
}
