import Foundation

/// One hadith as HadeethEnc publishes it. `id` is its number there.
struct Hadith: Hashable, Identifiable {
    let id: Int
    let categories: [Int]
    let title: String, text: String
    /// The books it stands in.
    let source: String
    /// What the scholars say of its chain, such as authentic.
    let grade: String
}

/// What a hadith explains and teaches, in the words of the publisher.
struct HadithLesson: Equatable {
    let explanation: String
    let points: [String]
}

/// The hadiths in one language. Only authentic and good ones are in the file.
final class Hadiths {
    private static let most = 60

    let all: [Hadith]
    private let byID: [Int: Hadith]
    private let topics: Topics
    private let building = NSLock()
    private var builtIndex: SearchIndex?
    /// The title says what a hadith is about, so its words count twice. The feed and the search may both be
    /// the first to ask for it, each on its own thread.
    private var index: SearchIndex {
        building.lock()
        defer { building.unlock() }
        if let builtIndex { return builtIndex }
        let index = SearchIndex(all.map { "\($0.title)\n\($0.title)\n\($0.text)" })
        builtIndex = index
        return index
    }

    init(_ text: String, topics: Topics) {
        self.topics = topics
        all = text.cut("\n").filter { !$0.isEmpty && !$0.hasPrefix("#") }.compactMap { line in
            let fields = line.cut("\t").map(Self.unfold)
            guard fields.count >= 6, let id = Int(fields[0]) else { return nil }
            let categories = fields[1].split(separator: ",").compactMap { Int($0) }
            return Hadith(id: id, categories: categories, title: fields[2], text: fields[3], source: fields[4], grade: fields[5])
        }
        byID = Dictionary(uniqueKeysWithValues: all.map { ($0.id, $0) })
    }

    subscript(id: Int) -> Hadith? { byID[id] }

    /// Hadiths that fit `question`: the ones chosen for its topic first, then those with its words.
    func find(_ question: String) -> [Hadith] {
        let chosen = topics.about(question).first?.hadiths.compactMap { byID[$0] } ?? []
        return Array((chosen + index.find(topics.wishes(question)).map { all[$0] }).unique.prefix(Self.most))
    }

    /// The lesson of one hadith from the second, larger file, which is only looked into when one is opened.
    static func lesson(in file: Data, id: Int) -> HadithLesson? {
        let mark = Data("\(id)\t".utf8), end = Data("\n".utf8)
        var from = file.startIndex
        while let found = file.range(of: mark, in: from..<file.endIndex) {
            if found.lowerBound == file.startIndex || file[found.lowerBound - 1] == end[0] {
                let last = file.range(of: end, in: found.upperBound..<file.endIndex)?.lowerBound ?? file.endIndex
                let fields = String(decoding: file[found.upperBound..<last], as: UTF8.self).cut("\t")
                guard fields.count >= 2 else { return nil }
                let points = unfold(fields[1]).cut("\n").map { $0.trimmingCharacters(in: .whitespaces) }.filter { !$0.isEmpty }
                return HadithLesson(explanation: unfold(fields[0]), points: points)
            }
            from = found.upperBound
        }
        return nil
    }

    private static func unfold(_ field: Substring) -> String { field.replacingOccurrences(of: "\\n", with: "\n") }
}
