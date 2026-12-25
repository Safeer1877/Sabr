/// What moves behind a hadith. No living being is ever drawn.
enum SceneKind: CaseIterable {
    case night, dunes, rain, girih, lanterns, mountains, sea, garden

    /// The scenes that fit a subject, the best first.
    static let fitting: [String: [SceneKind]] = [
        "desire": [.sea, .night], "repentance": [.rain, .sea], "patience": [.dunes, .mountains],
        "sadness": [.rain, .mountains], "worry": [.mountains, .sea], "anger": [.sea, .rain],
        "loneliness": [.night, .lanterns], "gratitude": [.mountains, .garden], "trust": [.sea, .dunes],
        "money": [.dunes, .girih], "parents": [.lanterns, .garden], "marriage": [.garden, .lanterns],
        "prayer": [.night, .girih], "envy": [.girih, .rain], "speech": [.girih, .lanterns],
        "friends": [.lanterns, .dunes], "heart": [.garden, .rain], "death": [.dunes, .night],
        "sickness": [.rain, .garden], "kindness": [.garden, .lanterns], "time": [.dunes, .sea],
        "quran": [.lanterns, .girih], "alcohol": [.sea, .mountains], "fasting": [.night, .dunes],
        "remembrance": [.girih, .night], "supplication": [.night, .rain], "paradise": [.garden, .mountains],
        "charity": [.rain, .garden], "manners": [.girih, .lanterns], "prophet": [.mountains, .night],
        "knowledge": [.lanterns, .girih],
    ]

    /// The scene for each card in turn. The same hadith keeps its scene, unless the card before it has it.
    static func of(_ cards: [FeedCard]) -> [SceneKind] {
        var chosen: [SceneKind] = []
        for card in cards {
            let own = fitting[card.subject] ?? [], every = allCases
            let all = (card.id % 3 == 0 ? own.reversed() : own) + Array(every.dropFirst(card.id % every.count)) + every
            chosen.append(all.first { $0 != chosen.last } ?? .night)
        }
        return chosen
    }
}
