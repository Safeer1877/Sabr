import AVFoundation

/// What can be heard while hadiths are read. All of it was calculated: no instrument, no recording, no singer.
enum Bed: String, CaseIterable {
    case none, rain, sea, night, hum

    var textKey: String { "bed_\(self)" }
}

/// Plays one of the `Bed`s without a seam: each round falls quiet at its end while the next already rises.
/// It makes way at once for a call or any other sound, and does not begin again by itself.
@MainActor
final class BedPlayer: ObservableObject {
    /// As long as each sound rises and falls, see scripts/sounds/beds.py.
    private static let rise = 4.0
    /// Quiet, so that it stays under the words.
    private static let loud: Float = 0.7

    /// What the user has chosen. It is heard between `start` and `stop`.
    @Published private(set) var bed: Bed
    private let defaults: UserDefaults
    private var players: [AVAudioPlayer] = []
    private var rounds: Task<Void, Never>?
    private var interruption: NSObjectProtocol?

    init(defaults: UserDefaults = .standard) {
        self.defaults = defaults
        bed = Bed(rawValue: defaults.string(forKey: "bed") ?? "") ?? Bed.none
        interruption = NotificationCenter.default.addObserver(
            forName: AVAudioSession.interruptionNotification, object: nil, queue: .main
        ) { [weak self] note in
            let kind = note.userInfo?[AVAudioSessionInterruptionTypeKey] as? UInt
            if kind == AVAudioSession.InterruptionType.began.rawValue { Task { @MainActor in self?.stop() } }
        }
    }

    func choose(_ bed: Bed) {
        self.bed = bed
        defaults.set(bed.rawValue, forKey: "bed")
        stop()
        start()
    }

    func start() {
        guard bed != .none, rounds == nil, let sound = Bundle.main.url(forResource: bed.textKey, withExtension: "m4a") else { return }
        let session = AVAudioSession.sharedInstance()
        try? session.setCategory(.playback)
        guard (try? session.setActive(true)) != nil else { return }
        rounds = Task {
            while !Task.isCancelled {
                guard let player = try? AVAudioPlayer(contentsOf: sound) else { return }
                player.volume = Self.loud
                players = players.filter(\.isPlaying) + [player]
                player.play()
                try? await Task.sleep(nanoseconds: UInt64(max(Self.rise, player.duration - Self.rise) * 1_000_000_000))
            }
        }
    }

    /// The Qur'an is never recited over another sound. It keeps the phone's speaker, so nothing is given back then.
    func stop(isForRecitation: Bool = false) {
        guard rounds != nil else { return }
        rounds?.cancel()
        rounds = nil
        players.forEach { $0.stop() }
        players = []
        if !isForRecitation { try? AVAudioSession.sharedInstance().setActive(false, options: .notifyOthersOnDeactivation) }
    }
}
