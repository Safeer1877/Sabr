import Foundation

/// How far the light went with one step, so that the finger can feel the difference.
enum Step { case none, word, ayah, page }

/// The light that goes with the reader from word to word. Where it is, is the bookmark; what it went
/// over, was read. It knows nothing of the screen.
struct ReadingLight {
    /// So many ayahs further on is another place, not the same reading.
    private static let far = 12
    private static let almost: Float = 0.96
    /// Nobody who reads the words is faster than this.
    private static let quickWord = 0.14

    let quran: Quran
    /// The words between `begin` and `place` stand in full light.
    private(set) var begin: WordPlace
    private(set) var place: WordPlace
    /// Pages that were read to their end since this was last emptied.
    var newlyRead: [Int] = []
    private var trail: ReadingTrail
    private var shares: [Int: Float] = [:]
    private var watched: [Int: Double] = [:]

    init(_ quran: Quran, start: WordPlace, isResumed: Bool) {
        self.quran = quran
        trail = ReadingTrail(quran)
        place = start
        begin = WordPlace(ayah: isResumed ? quran.ayahs(ofPage: quran.page(of: start.ayah)).lowerBound : start.ayah)
        if isResumed { trail.resume(at: start) }
        look(quran.page(of: start.ayah))
        newlyRead = []
    }

    /// How much of a page was read since the reader opened, from 0 to 1.
    func share(_ page: Int) -> Float { shares[page] ?? 0 }

    mutating func move(to next: WordPlace) -> Step {
        let last = place
        if next == last { return .none }
        let isFar = next.ayah - last.ayah > Self.far || next < begin
        trail.move(from: last, to: next)
        if isFar { begin = WordPlace(ayah: next.ayah) }
        place = next
        let isWhole = next.read == quran.wordCount(next.ayah), page = quran.page(of: next.ayah), before = newlyRead.count
        for page in min(quran.page(of: last.ayah), page)...page { look(page) }
        if next < last { return .word }
        if newlyRead.count > before || (isWhole && next.ayah == quran.ayahs(ofPage: page).upperBound) { return .page }
        return isWhole || next.ayah != last.ayah ? .ayah : .word
    }

    /// The word after this one, or nil at the end of the Qur'an.
    var next: WordPlace? {
        if place.read < quran.wordCount(place.ayah) { return WordPlace(ayah: place.ayah, read: place.read + 1) }
        return place.ayah < Quran.ayahs ? WordPlace(ayah: place.ayah + 1, read: 1) : nil
    }

    /// The word before this one, or nil at the beginning of the Qur'an.
    var previous: WordPlace? {
        if place.read > 1 { return WordPlace(ayah: place.ayah, read: place.read - 1) }
        return place.ayah > 1 ? WordPlace(ayah: place.ayah - 1, read: quran.wordCount(place.ayah - 1)) : nil
    }

    /// The recitation has said `ayah` to its end, and the reader followed it.
    mutating func heard(_ ayah: Int) {
        trail.hear(ayah)
        look(quran.page(of: ayah))
        place = WordPlace(ayah: ayah, read: quran.wordCount(ayah))
        if begin.ayah > ayah || ayah - begin.ayah > Self.far * Self.far { begin = WordPlace(ayah: ayah) }
    }

    /// For those who read without the light: a page counts once its end was in view and there was time
    /// enough to read it.
    mutating func watch(_ page: Int, seconds: Double, isEndInView: Bool) {
        let spent = (watched[page] ?? 0) + seconds
        watched[page] = spent
        let needed = Double(quran.ayahs(ofPage: page).reduce(0) { $0 + quran.wordCount($1) }) * Self.quickWord
        let share = Float(spent / needed)
        set(page, share >= 1 && isEndInView ? 1 : min(share, Self.almost))
    }

    /// The page is given back, to be read anew.
    mutating func forget(_ page: Int) {
        trail.clear(page)
        watched[page] = nil
        shares[page] = nil
    }

    private mutating func look(_ page: Int) { set(page, trail.share(page)) }

    private mutating func set(_ page: Int, _ share: Float) {
        guard share > self.share(page) else { return }
        shares[page] = share
        if share >= 1 { newlyRead.append(page) }
    }
}

/// The ayahs of one stretch of text, and where each of their words stands in it, counted in UTF-16.
struct LitText: Equatable {
    /// After its words every ayah has a space that does not break, its sign, and a space.
    static let signLength = 3

    let ayahs: ClosedRange<Int>
    let length: Int
    private let starts: [Int]
    private let ends: [[Int]]

    init(_ quran: Quran, _ ayahs: ClosedRange<Int>) {
        var starts: [Int] = [], ends: [[Int]] = [], length = 0
        for ayah in ayahs {
            let words = quran.words(ayah)
            starts.append(length)
            ends.append(wordEnds(words))
            length += words.utf16.count + Self.signLength
        }
        self.ayahs = ayahs
        self.starts = starts
        self.ends = ends
        self.length = length
    }

    /// The place just after the word at `offset`, and whether it is the sign that closes the ayah.
    func at(_ offset: Int) -> (place: WordPlace, isSign: Bool) {
        let index = max(0, (starts.firstIndex { $0 > offset } ?? starts.count) - 1)
        let word = ends[index].firstIndex { offset - starts[index] <= $0 }
        return (WordPlace(ayah: ayahs.lowerBound + index, read: word.map { $0 + 1 } ?? ends[index].count), word == nil)
    }

    /// Where the last word before `place` ends. Places before and after this text lie at its edges.
    func end(_ place: WordPlace) -> Int {
        if place.ayah < ayahs.lowerBound { return 0 }
        if place.ayah > ayahs.upperBound { return length }
        let index = place.ayah - ayahs.lowerBound
        return starts[index] + (place.read == 0 ? 0 : ends[index][min(place.read, ends[index].count) - 1])
    }

    /// The word just before `place`, or nil when that is not in this text.
    func word(_ place: WordPlace) -> Range<Int>? {
        guard ayahs.contains(place.ayah), place.read > 0 else { return nil }
        let index = place.ayah - ayahs.lowerBound
        return (place.read == 1 ? starts[index] : end(WordPlace(ayah: place.ayah, read: place.read - 1)) + 1)..<end(place)
    }

    /// One ayah with its sign.
    func whole(_ ayah: Int) -> Range<Int>? {
        guard ayahs.contains(ayah) else { return nil }
        let index = ayah - ayahs.lowerBound
        return starts[index]..<(index + 1 < starts.count ? starts[index + 1] : length) - 1
    }
}
