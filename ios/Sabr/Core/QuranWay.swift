import Foundation

/// How far someone is on their way through the Qur'an. Everything here is worked out from what they read.
struct QuranWay {
    /// One of the thirty parts, and how much of it has been read in this round.
    struct Part: Equatable, Identifiable {
        let juz: Int
        let pages: ClosedRange<Int>
        let read: Int

        var id: Int { juz }
        var share: Float { Float(read) / Float(pages.count) }
        var isDone: Bool { read == pages.count }
    }

    /// Pages a day: from one page to the whole Qur'an in a month.
    static let goals = [0, 1, 2, 4, 10, 20]
    private static let lastDays = 7, enoughDays = 3

    let parts: [Part]
    /// The part the reader is in: where they stopped, unless that one is finished.
    let current: Part
    let goal: Int
    let pagesRead: Int
    let pagesToday: Int
    /// The pages of the last seven days, today last.
    let week: [Int]

    init(_ quran: Quran, _ practice: Practice, today: Int) {
        let parts = (1...Quran.parts).map { juz -> Part in
            let pages = quran.pages(ofJuz: juz)
            return Part(juz: juz, pages: pages, read: pages.filter(practice.pages.contains).count)
        }
        let stopped = parts[practice.lastAyah > 0 ? quran.juz(of: practice.lastAyah) - 1 : 0]
        self.parts = parts
        current = stopped.isDone ? parts.first { !$0.isDone } ?? parts[parts.count - 1] : stopped
        goal = practice.pageGoal
        pagesRead = practice.pages.count
        pagesToday = practice.on(today).pages
        week = (today - Self.lastDays + 1...today).map { practice.on($0).pages }
    }

    var partsDone: Int { parts.filter(\.isDone).count }
    var isGoalReached: Bool { goal > 0 && pagesToday >= goal }

    /// In how many days this round would be finished. It goes by what was really read in the last seven
    /// days, and by the goal while there is not enough to go by.
    var daysLeft: Int? {
        let isKnown = week.filter { $0 > 0 }.count >= Self.enoughDays
        let perDay = isKnown ? Double(week.reduce(0, +)) / Double(Self.lastDays) : Double(goal)
        return perDay > 0 ? Int((Double(Quran.pages - pagesRead) / perDay).rounded(.up)) : nil
    }
}

/// Something worth a quiet word when a page is finished.
enum ReadingNews: Equatable {
    case goalReached
    case partDone(Int)
    case roundDone(Int)

    /// The greatest of what `after` has that `before` had not.
    static func between(_ quran: Quran, _ before: Practice, _ after: Practice, today: Int) -> ReadingNews? {
        if after.rounds > before.rounds { return .roundDone(after.rounds) }
        let was = QuranWay(quran, before, today: today), now = QuranWay(quran, after, today: today)
        if let part = now.parts.first(where: { $0.isDone && !was.parts[$0.juz - 1].isDone }) { return .partDone(part.juz) }
        return now.isGoalReached && !was.isGoalReached ? .goalReached : nil
    }
}
