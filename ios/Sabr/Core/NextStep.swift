import Foundation

/// What Home can offer.
enum HomeStep: String, CaseIterable, Codable {
    case prayer, morning, evening, kahf, pages, moment

    /// How much it matters before anything is known about the user.
    var worth: Float {
        switch self {
        case .prayer: return 100
        case .morning, .evening: return 3
        case .kahf: return 2.5
        case .pages: return 2
        case .moment: return 1
        }
    }
}

/// What someone hopes for from Sabr. Each answer sets something up, so that nobody has to look for it.
enum Hope: CaseIterable { case prayer, quran, dhikr }

extension Practice {
    /// Sets up what was hoped for. The prayer times need only a city.
    mutating func hope(for hopes: Set<Hope>) {
        if hopes.contains(.quran) {
            pageGoal = max(pageGoal, 1)
            habits.hope(for: .pages)
        }
        if hopes.contains(.dhikr) {
            habits.hope(for: .morning)
            habits.hope(for: .evening)
        }
    }
}

/// Something Home offered on `day`, which was not taken up yet.
struct Offer: Codable, Equatable {
    let part: DayPart
    let day: Int
}

/// What the user takes up when Home offers it, and what they leave. It decides only which of the good
/// things comes first. It fades, so that nobody is held to how they were, and it is kept on the phone.
///
/// What was left counts on the next day, so that nothing changes under the user's finger.
struct Habits: Codable, Equatable {
    struct Place: Hashable, Codable {
        let step: HomeStep
        let part: DayPart
    }

    static let strongest: Float = 2.6
    private static let takenUp: Float = 1, leftAlone: Float = -0.3, eachDay: Float = 0.97

    private(set) var weights: [Place: Float] = [:]
    private(set) var offers: [HomeStep: Offer] = [:]
    /// When each step was last taken up.
    private(set) var taken: [HomeStep: Int] = [:]
    /// The day up to which it has faded.
    private(set) var day = 0

    init(weights: [Place: Float] = [:], offers: [HomeStep: Offer] = [:], taken: [HomeStep: Int] = [:], day: Int = 0) {
        self.weights = weights
        self.offers = offers
        self.taken = taken
        self.day = day
    }

    func worth(of step: HomeStep, _ part: DayPart) -> Float { step.worth + (weights[Place(step: step, part: part)] ?? 0) }

    /// What the user said they hope for comes first, until what they take up says more.
    mutating func hope(for step: HomeStep) { for part in DayPart.allCases { add(step, part, Self.takenUp) } }

    /// A new day: yesterday's offers that were left count now, and everything fades a little.
    mutating func wake(_ today: Int) {
        guard today > day else { return }
        let rest = pow(Self.eachDay, Float(day == 0 ? 0 : min(today - day, 365)))
        weights = weights.mapValues { $0 * rest }
        day = today
        for (step, offer) in offers where offer.day < today {
            offers[step] = nil
            add(step, offer.part, Self.leftAlone)
        }
    }

    mutating func offer(_ step: HomeStep, _ part: DayPart, today: Int) {
        if step == .prayer || offers[step] != nil || taken[step] == today { return }
        offers[step] = Offer(part: part, day: today)
    }

    mutating func take(_ step: HomeStep, _ part: DayPart, today: Int) {
        offers[step] = nil
        taken[step] = today
        add(step, part, Self.takenUp)
    }

    /// This and `other` as one, such as after a change of phones. What was learned here counts more.
    func joined(_ other: Habits) -> Habits {
        Habits(
            weights: other.weights.merging(weights) { $1 }, offers: offers,
            taken: taken.merging(other.taken, uniquingKeysWith: max), day: max(day, other.day)
        )
    }

    private mutating func add(_ step: HomeStep, _ part: DayPart, _ weight: Float) {
        let place = Place(step: step, part: part)
        weights[place] = min(max((weights[place] ?? 0) + weight, -Self.strongest), Self.strongest)
    }
}

/// Finds the one thing that fits now: the hour, the day, what is done already, and what the user takes up.
struct NextStep {
    private static let justBegun = 20.0 * 60
    private static let morning = 5...11, evening = 16...20, late = 18, noon = 12, friday = 6

    let part: DayPart
    /// The prayer whose time began just now.
    let prayer: PrayerTime?
    private let prayers: [PrayerTime]
    private let now: Date
    private let calendar: Calendar
    private let hour: Int

    init(_ prayers: [PrayerTime], now: Date, zone: TimeZone = .current) {
        var calendar = Calendar(identifier: .gregorian)
        calendar.timeZone = zone
        self.calendar = calendar
        self.prayers = prayers
        self.now = now
        hour = calendar.component(.hour, from: now)
        part = DayPart.of(hour: hour)
        prayer = prayers.last { $0.name.isPrayer && now >= $0.at && now.timeIntervalSince($0.at) < Self.justBegun }
    }

    func of(_ practice: Practice) -> HomeStep {
        let today = practice.on(Day.of(now, zone: calendar.timeZone))
        let fitting = HomeStep.allCases.filter { step in
            switch step {
            case .prayer: return prayer != nil
            case .morning: return !today.hadMorning && isBetween(.fajr, .dhuhr, or: Self.morning)
            case .evening: return !today.hadEvening && isBetween(.asr, .isha, or: Self.evening)
            case .kahf: return !today.openedKahf && calendar.component(.weekday, from: now) == Self.friday && !isAfterSunset
            case .pages: return practice.pageGoal > 0 && today.pages < practice.pageGoal
            case .moment: return true
            }
        }
        return fitting.max { practice.habits.worth(of: $0, part) < practice.habits.worth(of: $1, part) } ?? .moment
    }

    /// Whether the morning adhkar are what comes first.
    var isBeforeMidday: Bool { time(of: .dhuhr).map { now < $0 } ?? (hour <= Self.noon) }

    private func isBetween(_ from: PrayerName, _ until: PrayerName, or hours: ClosedRange<Int>) -> Bool {
        guard let start = time(of: from), let end = time(of: until) else { return hours.contains(hour) }
        return now >= start && now < end
    }

    /// Friday ends as the sun sets.
    private var isAfterSunset: Bool { time(of: .maghrib).map { now > $0 } ?? (hour >= Self.late) }

    private func time(of name: PrayerName) -> Date? {
        prayers.first { $0.name == name && calendar.isDate($0.at, inSameDayAs: now) }?.at
    }
}
