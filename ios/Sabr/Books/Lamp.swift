import Foundation
import UIKit

/// The light of one visit to the reader: it moves with the thumb, by itself or with the voice, keeps the
/// reader's place and counts what they read.
@MainActor
final class Lamp: ObservableObject {
    static let rest: UInt64 = 700_000_000

    @Published private(set) var light: ReadingLight
    /// What the last page that was read has brought.
    @Published var news: ReadingNews?
    /// Whether the light goes on by itself just now.
    @Published private(set) var isRunning = false
    /// The light has moved, and the page may have to follow.
    var onMove: () -> Void = {}
    private let practices: PracticeStore
    private var saving: Task<Void, Never>?
    private var running: Task<Void, Never>?

    init(_ quran: Quran, start: WordPlace, isResumed: Bool, practices: PracticeStore) {
        light = ReadingLight(quran, start: start, isResumed: isResumed)
        self.practices = practices
    }

    var place: WordPlace { light.place }

    /// How much of a page was read in this round.
    func share(_ page: Int) -> Float { practices.practice.pages.contains(page) ? 1 : light.share(page) }

    /// The reader takes the light along.
    func lead(to place: WordPlace) {
        rest()
        let step = move(to: place)
        if step != .none { Touch.play(step.feeling) }
    }

    /// One word on, or one back when the `way` is less than nothing. False at the ends of the Qur'an.
    func step(_ way: Int) -> Bool {
        guard let next = way > 0 ? light.next : light.previous else { return false }
        lead(to: next)
        return true
    }

    func hear(_ ayah: Int) {
        light.heard(ayah)
        moved()
    }

    // MARK: - By itself

    /// The light lies on a word for as long as that word takes, then on the next.
    func run(_ pace: @escaping () -> ReadingPace) {
        guard !isRunning else { return }
        isRunning = true
        running = Task { [weak self] in
            while !Task.isCancelled, let seconds = self?.goOn(pace()) {
                try? await Task.sleep(nanoseconds: UInt64(seconds * 1_000_000_000))
            }
            if !Task.isCancelled { self?.isRunning = false }
        }
    }

    func rest() {
        running?.cancel()
        running = nil
        if isRunning { isRunning = false }
    }

    private func goOn(_ pace: ReadingPace) -> Double? {
        guard let next = light.next else { return nil }
        let words = Array(light.quran.words(next.ayah).utf16), ends = wordEnds(light.quran.words(next.ayah))
        let word = words[(next.read > 1 ? ends[next.read - 2] : 0)..<ends[next.read - 1]]
        if move(to: next) == .page { Touch.play(Feelings.page) }
        let letters = word.filter { Unicode.Scalar($0)?.properties.generalCategory.isLetter == true }.count
        return pace.seconds(letters: letters, isLast: next.read == ends.count)
    }

    // MARK: - What is kept

    /// Without the light, time and sight count.
    func watch(_ page: Int, seconds: Double, isEndInView: Bool) {
        light.watch(page, seconds: seconds, isEndInView: isEndInView)
        count()
    }

    /// The place to come back to.
    func stop(at place: WordPlace) {
        practices.change {
            $0.lastAyah = place.ayah
            $0.lastWord = place.read
        }
    }

    /// A page was read to its end. It counts once in each round through the Qur'an.
    func read(_ page: Int) {
        let before = practices.practice, quran = light.quran, today = Day.today
        guard !before.pages.contains(page) else { return }
        let ayahs = quran.ayahs(ofPage: page).count
        practices.change {
            $0.readPage(page, of: Quran.pages)
            $0.change(today) {
                $0.ayahs += ayahs
                $0.pages += 1
            }
        }
        guard let news = ReadingNews.between(quran, before, practices.practice, today: today) else { return }
        self.news = news
        Touch.play(Feelings.milestone)
    }

    func forget(_ page: Int) {
        light.forget(page)
        practices.change { $0.unreadPage(page) }
    }

    /// Before the reader is left. Whoever only looked something up keeps their old place.
    func leave() {
        rest()
        guard saving != nil else { return }
        saving?.cancel()
        saving = nil
        stop(at: light.place)
    }

    private func move(to place: WordPlace) -> Step {
        let step = light.move(to: place)
        if step != .none {
            moved()
            onMove()
        }
        return step
    }

    private func moved() {
        count()
        saving?.cancel()
        saving = Task { [weak self] in
            try? await Task.sleep(nanoseconds: Self.rest)
            guard !Task.isCancelled, let self else { return }
            self.saving = nil
            self.stop(at: self.light.place)
        }
    }

    private func count() {
        guard !light.newlyRead.isEmpty else { return }
        let pages = light.newlyRead
        light.newlyRead = []
        pages.forEach(read)
    }
}

private extension Step {
    var feeling: [Pulse] {
        switch self {
        case .none: return []
        case .word: return Feelings.word
        case .ayah: return Feelings.ayah
        case .page: return Feelings.page
        }
    }
}
