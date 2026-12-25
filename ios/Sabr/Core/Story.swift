import Foundation

/// What days that are too old to be kept one by one added up to. Nothing the user did is ever lost.
struct Past: Codable, Equatable {
    var since: Int?
    var days = 0
    var pages = 0
    var ayahs = 0
    var dhikrSeconds = 0
    var dhikr: [String: Int] = [:]

    func with(_ day: Int, _ good: PracticeDay) -> Past {
        Past(
            since: min(since ?? day, day), days: days + 1, pages: pages + good.pages, ayahs: ayahs + good.ayahs,
            dhikrSeconds: dhikrSeconds + good.dhikrSeconds, dhikr: dhikr.merging(good.dhikr, uniquingKeysWith: +)
        )
    }
}

/// The time with Sabr from the first day on. It only ever grows. It is the user's own ladder, and there is
/// nobody else on it.
struct Story {
    /// Days on which one came by: a week, a month, a year, and up to ten years.
    static let stations = [1, 7, 30, 100, 200, 365, 730, 1_095, 1_825, 3_650]

    /// The first day, and today for someone who is new.
    let since: Int
    let daysCame: Int
    let pages: Int
    let dhikr: Int

    init(_ practice: Practice, today: Int) {
        let whole = practice.days.reduce(practice.past) { $0.with($1.key, $1.value) }
        since = whole.since ?? today
        daysCame = whole.days
        pages = whole.pages
        dhikr = whole.dhikr.values.reduce(0, +)
    }

    /// The stations that were reached, in their order.
    var reached: [Int] { Self.stations.filter { $0 <= daysCame } }

    /// The next station, or nil after the last.
    var next: Int? { Self.stations.first { $0 > daysCame } }
}
