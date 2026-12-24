import Foundation

enum Trigger: String, CaseIterable, Codable {
    case alone, tired, bored, stressed, sad, scrolling

    var textKey: String { "trigger_\(rawValue)" }
}

struct Moment: Codable, Equatable {
    enum Kind: String, Codable {
        /// An urge the user sat through and let pass.
        case overcame
        /// A slip the user chose to note, to learn from it.
        case slipped
    }

    let at: Date
    let kind: Kind
    var trigger: Trigger?
}

enum DayPart: String {
    case lateNight = "late_night", morning, afternoon, evening

    var textKey: String { "part_\(rawValue)" }

    static func of(hour: Int) -> DayPart {
        switch hour {
        case 5...11: return .morning
        case 12...16: return .afternoon
        case 17...21: return .evening
        default: return .lateNight
        }
    }
}

/// The user's private record: why they started, and the moments along the way. Sabr keeps it
/// encrypted on the phone and never shares it. The number of slips is never shown back as a score.
struct Journey: Codable, Equatable {
    static let maxMoments = 500
    static let maxIntention = 280
    private static let minForPattern = 4

    var intention = ""
    var moments: [Moment] = []

    var overcame: Int { moments.filter { $0.kind == .overcame }.count }

    func with(_ moment: Moment) -> Journey {
        Journey(intention: intention, moments: Array((moments + [moment]).suffix(Self.maxMoments)))
    }

    func withIntention(_ text: String) -> Journey {
        let trimmed = text.trimmingCharacters(in: .whitespacesAndNewlines)
        return Journey(intention: String(trimmed.prefix(Self.maxIntention)), moments: moments)
    }

    /// What the user's own notes show about when it gets hard. Nil until there is enough to say so honestly.
    func hardestTime(in calendar: Calendar) -> DayPart? {
        Self.mostCommon(moments.map { DayPart.of(hour: calendar.component(.hour, from: $0.at)) })
    }

    var usualTrigger: Trigger? { Self.mostCommon(moments.compactMap(\.trigger)) }

    private static func mostCommon<Value: Hashable>(_ values: [Value]) -> Value? {
        guard values.count >= minForPattern else { return nil }
        let counts = Dictionary(grouping: values) { $0 }.mapValues(\.count)
        return counts.first { $0.value * 2 > values.count }?.key
    }
}
