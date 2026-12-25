import Foundation

/// Makes words that mean the same look the same, in English, Arabic and Urdu: without vowel signs, with
/// one form for letters that people type in several ways, and without the commonest endings. It is only
/// used to find a text. What the reader sees is always the text as it was published.
enum Words {
    /// The words of `text` in the order they stand in.
    static func of(_ text: String) -> [String] {
        var stems: [String: String] = [:]
        return of(text, &stems)
    }

    /// `stems` remembers the words of one text for the next, because most of them come again and again.
    static func of(_ text: String, _ stems: inout [String: String]) -> [String] {
        var words: [String] = []
        var word = String.UnicodeScalarView()
        func end(_ stems: inout [String: String]) {
            guard !word.isEmpty else { return }
            let whole = String(word)
            let short = stems[whole] ?? stem(whole)
            stems[whole] = short
            words.append(short)
            word = String.UnicodeScalarView()
        }
        for sign in text.decomposedStringWithCanonicalMapping.unicodeScalars {
            switch fold(sign) {
            case .letter(let letter): word.append(letter)
            case .silent: break
            case .gap: end(&stems)
            }
        }
        end(&stems)
        return words
    }

    /// The words of a question without those that say nothing about what is meant.
    static func ofQuestion(_ text: String) -> [String] {
        let all = of(text)
        let telling = all.filter { !silent.contains($0) }
        return telling.isEmpty ? all : telling
    }

    private enum Folded { case letter(Unicode.Scalar), silent, gap }

    private static func fold(_ sign: Unicode.Scalar) -> Folded {
        switch sign.value {
        case 0x61...0x7A, 0x30...0x39: return .letter(sign)
        case 0x41...0x5A: return .letter(Unicode.Scalar(UInt8(sign.value + 32)))
        case 0x27, 0x60: return .silent
        case 0x00..<0x80: return .gap
        default: break
        }
        if apostrophes.contains(sign) || sign == "ء" { return .silent }
        if let form = arabicForms[sign] { return .letter(form) }
        switch sign.properties.generalCategory {
        case .nonspacingMark: return .silent
        case .uppercaseLetter, .titlecaseLetter:
            return .letter(sign.properties.lowercaseMapping.unicodeScalars.first ?? sign)
        case .lowercaseLetter, .modifierLetter, .otherLetter, .decimalNumber: return .letter(sign)
        default: return .gap
        }
    }

    private static func stem(_ word: String) -> String {
        let isArabic = word.unicodeScalars.first.map { ("\u{0600}"..."\u{06FF}").contains($0) } ?? false
        return isArabic ? stemArabic(word) : stemLatin(word)
    }

    private static func stemLatin(_ word: String) -> String {
        let length = word.count
        for (ending, instead) in endings where length - ending.count >= shortest && word.hasSuffix(ending) {
            let rest = word.dropLast(ending.count) + instead
            let isDoubled = instead.isEmpty && rest.last == rest.dropLast().last && !"lsz".contains(rest.last ?? " ")
            return String(isDoubled ? rest.dropLast() : rest)
        }
        return length > shortest && word.hasSuffix("e") ? String(word.dropLast()) : word
    }

    private static func stemArabic(_ word: String) -> String {
        if parents.contains(word) { return "والد" }
        let length = word.count
        let start = articles.first { word.hasPrefix($0) && length - $0.count >= 2 }
        let rest = word.dropFirst(start?.count ?? 0)
        let end = arabicEndings.first { rest.hasSuffix($0) && rest.count - $0.count >= shortest }
        return String(rest.dropLast(end?.count ?? 0))
    }

    private static let shortest = 3
    private static let apostrophes: Set<Unicode.Scalar> = ["’", "‘", "ʿ", "ʾ", "ـ"]
    private static let arabicForms: [Unicode.Scalar: Unicode.Scalar] = [
        "أ": "ا", "إ": "ا", "آ": "ا", "ٱ": "ا", "ى": "ی", "ي": "ی", "ئ": "ی", "ے": "ی", "ؤ": "و",
        "ك": "ک", "ة": "ه", "ہ": "ه", "ھ": "ه", "ۃ": "ه", "ۂ": "ه", "ں": "ن",
    ]
    private static let articles = ["وال", "بال", "کال", "فال", "ال", "لل"]
    /// These begin with letters that look like "and the", but the letters are their own.
    private static let parents: Set<String> = ["والد", "والده", "والدین", "والدان", "والدتی", "والدی"]
    private static let arabicEndings = ["هما", "کما", "هم", "هن", "کم", "ها", "نا", "ون", "ین", "ات", "ه"]
    private static let endings = [
        ("iness", "y"), ("ness", ""), ("ings", ""), ("ing", ""), ("ies", "y"), ("ied", "y"), ("edly", ""),
        ("ed", ""), ("ers", ""), ("ly", ""), ("es", ""), ("s", ""),
    ]

    private static let silent = Set(of("""
        a an and are am as at be been but by can cannot could do does did dont for from get give had has have he her
        him his how i if in into is isnt it its just me my myself of on or our she should so some than that the their
        them then there these they this those to too us was we were what when where which who why will with would you
        your about after all also always any because being every feel feeling go going help keep like make making more
        much need not now please really stop still tell thing things very want way ways hadith hadiths hadeeth ayah
        verse verses quran islam islamic muslim say says said
        من في على عن الى ما ماذا كيف هل ان انا هو هي هذا هذه ذلك كل مع او لا لم لن قد حديث احاديث اية ايات اريد اشعر
        کا کی کے کو میں ہے ہیں سے پر اور یا نہ نہیں کیا کیسے کیوں مجھے میرا میری میرے ہوں تھا یہ وہ جو تو بھی ہی کر
        کرنا کریں کروں حدیث آیت محسوس چاہتا چاہتی
        """))
}

/// One word the reader typed, with others that may stand for it and how much each of those counts.
struct Wish: Equatable {
    let words: [String: Double]
}

/// Finds texts by their words, and puts those that say the most about the question first.
struct SearchIndex {
    private static let saturation = 1.4, lengthCounts = 0.6
    private static let shortestStart = 3, mostEndings = 24, halfTyped = 0.7

    /// For each word, the texts it stands in and how often.
    private let places: [String: [(text: Int, times: Int)]]
    private let sortedWords: [String]
    private let lengths: [Int]
    private let usualLength: Double

    init(_ texts: [String]) {
        var places: [String: [(text: Int, times: Int)]] = [:]
        var lengths: [Int] = [], stems: [String: String] = [:]
        for (index, text) in texts.enumerated() {
            let words = Words.of(text, &stems)
            lengths.append(words.count)
            var times: [String: Int] = [:]
            for word in words { times[word, default: 0] += 1 }
            for (word, count) in times { places[word, default: []].append((index, count)) }
        }
        self.places = places
        self.lengths = lengths
        sortedWords = places.keys.sorted()
        usualLength = max(1, Double(lengths.reduce(0, +)) / Double(max(1, lengths.count)))
    }

    /// The numbers of the texts that fit, best first. A text that answers more of the `wishes` always
    /// comes before one that repeats a single word. The last word may still be half typed.
    func find(_ wishes: [Wish], isTyping: Bool = true) -> [Int] {
        var scores = [Double](repeating: 0, count: lengths.count)
        var answered = [Int](repeating: 0, count: lengths.count)
        for (index, wish) in wishes.enumerated() {
            var best: [Int: Double] = [:]
            var words = wish.words
            if isTyping, index == wishes.count - 1 { words.merge(endings(of: wish)) { typed, _ in typed } }
            for (word, weight) in words { score(word, weight, &best) }
            for (text, score) in best {
                scores[text] += score
                answered[text] += 1
            }
        }
        let most = answered.max() ?? 0
        guard most > 0 else { return [] }
        // Of a long question half is enough, or nothing would ever be found.
        let enough = max(1, (most + 1) / 2)
        return lengths.indices.filter { answered[$0] >= enough }.sorted {
            (answered[$0], scores[$0], -$0) > (answered[$1], scores[$1], -$1)
        }
    }

    private func score(_ word: String, _ weight: Double, _ best: inout [Int: Double]) {
        guard let found = places[word] else { return }
        let rarity = log(1 + Double(lengths.count) / Double(found.count))
        for place in found {
            let times = Double(place.times)
            let length = Double(lengths[place.text]) / usualLength
            let fill = Self.saturation * (1 - Self.lengthCounts + Self.lengthCounts * length)
            best[place.text] = max(best[place.text] ?? 0, weight * rarity * times * (Self.saturation + 1) / (times + fill))
        }
    }

    /// What the last word may become once it is written out.
    private func endings(of wish: Wish) -> [String: Double] {
        guard let start = wish.words.first(where: { $0.value == 1 })?.key, start.count >= Self.shortestStart else { return [:] }
        var low = 0, high = sortedWords.count
        while low < high {
            let middle = (low + high) / 2
            if sortedWords[middle] < start { low = middle + 1 } else { high = middle }
        }
        let fitting = sortedWords[low...].prefix { $0.hasPrefix(start) }.prefix(Self.mostEndings).filter { $0 != start }
        return Dictionary(uniqueKeysWithValues: fitting.map { ($0, Self.halfTyped) })
    }
}

/// Something people look for help with. `words` are what they may type for it in any language, and
/// `ayahs` and `hadiths` were chosen by hand for it, as sura:ayah and as the number at the source.
struct Topic: Hashable {
    let key: String
    let words: [String]
    let ayahs: [String]
    let hadiths: [Int]

    var textKey: String { "topic_\(key)" }
}

/// Turns a question in everyday words into what to look for.
struct Topics {
    private static let alike = 0.4

    let all: [Topic]
    private let byWord: [String: [Topic]]

    /// One topic in each line: key, words, ayahs, hadiths, with commas inside a field.
    init(_ text: String) {
        all = ReflectionLibrary.rows(text, fields: 4).map { row in
            let items = row.dropFirst().map { field in
                field.split(separator: ",").map { $0.trimmingCharacters(in: .whitespaces) }.filter { !$0.isEmpty }
            }
            return Topic(key: row[0], words: items[0], ayahs: items[1], hadiths: items[2].compactMap { Int($0) })
        }
        var byWord: [String: [Topic]] = [:]
        for topic in all {
            for word in Set(topic.words.flatMap(Words.of)) { byWord[word, default: []].append(topic) }
        }
        self.byWord = byWord
    }

    /// The topics that a question is about, the likeliest first.
    func about(_ question: String) -> [Topic] {
        var order: [Topic] = [], times: [Topic: Int] = [:]
        for topic in Words.ofQuestion(question).flatMap({ byWord[$0] ?? [] }) {
            if times[topic] == nil { order.append(topic) }
            times[topic, default: 0] += 1
        }
        return order.enumerated().sorted { (times[$0.element] ?? 0, -$0.offset) > (times[$1.element] ?? 0, -$1.offset) }.map(\.element)
    }

    /// The words of a question, each with those of its topic, which count for less.
    func wishes(_ question: String) -> [Wish] {
        Words.ofQuestion(question).unique.map { word in
            var words = [String: Double]()
            for topic in byWord[word] ?? [] {
                for other in topic.words.flatMap(Words.of) { words[other] = Self.alike }
            }
            words[word] = 1
            return Wish(words: words)
        }
    }
}

extension Sequence where Element: Hashable {
    /// Each only once, where it stands first.
    var unique: [Element] {
        var seen = Set<Element>()
        return filter { seen.insert($0).inserted }
    }
}
