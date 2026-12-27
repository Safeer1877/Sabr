import Adhan
import Foundation

enum PrayerName: Int, CaseIterable, Codable {
    case fajr, sunrise, dhuhr, asr, maghrib, isha

    var isPrayer: Bool { self != .sunrise }
    var textKey: String { "prayer_\(self)" }
}

/// When a prayer begins, and when the user's own mosque prays it, if they have said so. On a Friday the
/// midday prayer is Jumu'ah. Its time begins with Dhuhr, but the sermon is when the mosque says it is.
struct PrayerTime: Equatable {
    let name: PrayerName
    let at: Date
    var mosqueAt: Date?
    var isJumuah = false

    /// What the day is arranged around: the start of the prayer, and on Fridays the sermon.
    var moment: Date { isJumuah ? mosqueAt ?? at : at }
    /// When the user stands up to pray, as far as Sabr knows.
    var prayedAt: Date { mosqueAt ?? at }
    var textKey: String { isJumuah ? "prayer_jumuah" : name.textKey }
}

/// The calculation conventions Sabr offers, named after the body that publishes each one.
enum PrayerMethod: String, CaseIterable, Codable {
    case muslimWorldLeague = "mwl", egyptian, karachi, ummAlQura = "umm_al_qura", dubai, kuwait, qatar, singapore
    case northAmerica = "north_america", moonsighting, turkey
    case malaysia, indonesia, morocco, tunisia, jordan, tehran, russia, france, portugal

    var textKey: String { "method_\(rawValue)" }

    /// The convention mosques in a country usually follow. The user can always change it.
    static func forCountry(_ code: String) -> PrayerMethod {
        switch code.uppercased() {
        case "PK", "IN", "BD", "AF", "LK", "NP": return .karachi
        case "SA", "YE": return .ummAlQura
        case "EG", "SD", "LY", "SY", "LB", "IQ", "PS": return .egyptian
        case "AE", "OM", "BH": return .dubai
        case "KW": return .kuwait
        case "QA": return .qatar
        case "SG", "BN", "TH", "PH": return .singapore
        case "US", "CA": return .northAmerica
        case "TR": return .turkey
        case "MY": return .malaysia
        case "ID": return .indonesia
        case "MA": return .morocco
        case "TN": return .tunisia
        case "JO": return .jordan
        case "IR": return .tehran
        case "RU": return .russia
        case "PT": return .portugal
        default: return .muslimWorldLeague
        }
    }

    /// How far the sun is below the horizon when Fajr and Isha begin, and the minutes each authority adds to
    /// be sure. `PrayerWorldTests` holds the results against the official calendars and an independent source.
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
        case .turkey: return Self.angles(18, 17, PrayerAdjustments(sunrise: -7, dhuhr: 5, asr: 4, maghrib: 7))
        case .malaysia: return Self.angles(18, 18, PrayerAdjustments(fajr: 2, sunrise: -1, dhuhr: 2, asr: 2, maghrib: 2, isha: 2))
        case .indonesia: return Self.angles(20, 18, PrayerAdjustments(fajr: 3, sunrise: -3, dhuhr: 3, asr: 3, maghrib: 3, isha: 3))
        case .morocco: return Self.angles(19, 17, PrayerAdjustments(dhuhr: 5, maghrib: 5))
        case .tunisia: return Self.angles(18, 18)
        case .jordan: return Self.angles(18, 18, PrayerAdjustments(maghrib: 5))
        case .tehran:
            // Maghrib waits until the redness in the east has passed.
            var parameters = Self.angles(17.7, 14)
            parameters.maghribAngle = 4.5
            return parameters
        case .russia: return Self.angles(16, 15)
        case .france: return Self.angles(12, 12)
        case .portugal:
            var parameters = Self.angles(18, 0, PrayerAdjustments(dhuhr: 5, maghrib: 3))
            parameters.ishaInterval = 80
            return parameters
        }
    }

    private static func angles(_ fajr: Double, _ isha: Double, _ margins: PrayerAdjustments = PrayerAdjustments()) -> CalculationParameters {
        var parameters = CalculationMethod.other.params
        parameters.fajrAngle = fajr
        parameters.ishaAngle = isha
        parameters.adjustments = margins
        return parameters
    }
}

/// When the user's own mosque prays, as minutes since midnight on its clock. Maghrib moves with the sun
/// everywhere, so for it this is how many minutes after it begins.
struct MosqueTimes: Codable, Equatable {
    static let usualJumuah = 13 * 60 + 30
    static let jumuahChoices = [13 * 60, 13 * 60 + 15, usualJumuah, 13 * 60 + 45, 14 * 60]

    private(set) var prayers: [Int: Int] = [:]
    var jumuah: Int?

    var isEmpty: Bool { prayers.isEmpty && jumuah == nil }

    subscript(name: PrayerName) -> Int? {
        get { prayers[name.rawValue] }
        set { prayers[name.rawValue] = newValue }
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

    var country: String { Languages.locale.localizedString(forRegionCode: countryCode) ?? countryCode }
}

struct PrayerSettings: Codable, Equatable {
    var city: City
    var method: PrayerMethod
    var asrRule: AsrRule
    /// Minutes to add or subtract so that a prayer matches the user's own mosque.
    var adjustments: [Int: Int] = [:]
    var remind = false
    var mosque = MosqueTimes()

    init(city: City) {
        self.city = city
        method = .forCountry(city.countryCode)
        asrRule = .forCountry(city.countryCode)
    }

    /// What an older Sabr wrote knows nothing of the mosque.
    init(from decoder: Decoder) throws {
        let kept = try decoder.container(keyedBy: CodingKeys.self)
        city = try kept.decode(City.self, forKey: .city)
        method = try kept.decode(PrayerMethod.self, forKey: .method)
        asrRule = try kept.decode(AsrRule.self, forKey: .asrRule)
        adjustments = try kept.decodeIfPresent([Int: Int].self, forKey: .adjustments) ?? [:]
        remind = try kept.decodeIfPresent(Bool.self, forKey: .remind) ?? false
        mosque = try kept.decodeIfPresent(MosqueTimes.self, forKey: .mosque) ?? MosqueTimes()
    }

    subscript(adjustment name: PrayerName) -> Int {
        get { adjustments[name.rawValue] ?? 0 }
        set { adjustments[name.rawValue] = newValue == 0 ? nil : newValue }
    }
}

/// Prayer times, worked out on the phone with no network. The astronomy
/// is Batoul Apps' widely used Adhan library, as on Android; this only chooses its settings.
struct PrayerCalculator {
    private static let highLatitude = 48.0, latitudeStep = 0.5, friday = 6
    private static let longestIsha = 6.0 * 3_600
    let settings: PrayerSettings

    /// Degrees clockwise from true north to the Ka'bah.
    var qiblaDegrees: Double { Qibla(coordinates: coordinates(settings.city.latitude)).direction }

    /// The day's times in order.
    func times(on date: Date, in zone: TimeZone) -> [PrayerTime] {
        let day = Self.gregorian(zone).dateComponents([.year, .month, .day, .weekday], from: date)
        guard let sun = sun(day) else { return [] }
        let begins = PrayerName.allCases.map { name in
            sun.times[name.rawValue].addingTimeInterval(Double(settings[adjustment: name]) * 60)
        }
        return PrayerName.allCases.map { name in
            let at = begins[name.rawValue], isJumuah = day.weekday == Self.friday && name == .dhuhr
            // The last chance of a prayer is the start of the next. Isha has the night.
            let end = begins.indices.contains(name.rawValue + 1) ? begins[name.rawValue + 1] : at.addingTimeInterval(Self.longestIsha)
            // A time that the season has overtaken would send someone to pray too early or too late.
            let mosqueAt = mosqueTime(name, day, at, isJumuah).flatMap { $0 >= at && $0 < end ? $0 : nil }
            return PrayerTime(name: name, at: at, mosqueAt: mosqueAt, isJumuah: isJumuah)
        }
    }

    /// Near the poles the sun does not rise or set on some days. The prayers are then estimated by the
    /// nearest place on the same meridian where it does, which is what most scholars there follow.
    func isEstimated(on date: Date, in zone: TimeZone) -> Bool {
        sun(Self.gregorian(zone).dateComponents([.year, .month, .day], from: date))?.latitude != settings.city.latitude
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
        times(from: -1, to: 1, now: now, in: zone).first { $0.name.isPrayer && $0.moment > now }
    }

    private func coordinates(_ latitude: Double) -> Coordinates {
        Coordinates(latitude: latitude, longitude: settings.city.longitude)
    }

    /// The beginnings of the day at the nearest latitude that has all of them.
    private func sun(_ day: DateComponents) -> (latitude: Double, times: [Date])? {
        let city = settings.city.latitude, date = DateComponents(year: day.year, month: day.month, day: day.day)
        for step in 0...Int(abs(city) / Self.latitudeStep) {
            let latitude = step == 0 ? city : (abs(city) - Double(step) * Self.latitudeStep) * (city < 0 ? -1 : 1)
            guard let found = PrayerTimes(coordinates: coordinates(latitude), date: date, calculationParameters: parameters(date, latitude))
            else { continue }
            let times = [found.fajr, found.sunrise, found.dhuhr, found.asr, found.maghrib, found.isha]
            // Where the sun only just shows itself, the prayers of the day run into each other.
            if times == times.sorted() { return (latitude, times) }
        }
        return nil
    }

    private func mosqueTime(_ name: PrayerName, _ day: DateComponents, _ at: Date, _ isJumuah: Bool) -> Date? {
        guard let minute = isJumuah ? settings.mosque.jumuah : settings.mosque[name] else { return nil }
        if name == .maghrib { return at.addingTimeInterval(Double(minute) * 60) }
        // The minutes of a clock, not of a day: on the days when the clocks change they are not the same.
        let clock = Self.gregorian(TimeZone(identifier: settings.city.timeZone) ?? .current)
        return clock.date(from: DateComponents(year: day.year, month: day.month, day: day.day, hour: minute / 60, minute: minute % 60))
    }

    private func parameters(_ day: DateComponents, _ latitude: Double) -> CalculationParameters {
        var parameters = settings.method.parameters
        parameters.madhab = settings.asrRule == .hanafi ? .hanafi : .shafi
        // Android's edition of the library rounds every method to the nearest minute.
        parameters.rounding = .nearest
        parameters.highLatitudeRule = abs(latitude) >= Self.highLatitude ? .seventhOfTheNight : .middleOfTheNight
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
