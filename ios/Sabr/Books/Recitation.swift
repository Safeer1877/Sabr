import AVFoundation
import MediaPlayer

/// Who recites. `folder` is their place at everyayah.com, where every ayah is one file.
enum Reciter: String, CaseIterable, Codable, Identifiable {
    case husary, minshawi, abdulBasit, alafasy, sudais, shuraim, muaiqly, ayyub, hudhaify, ghamdi, shatri, dosari
    /// Slow and clear, with room to repeat after him.
    case husaryTeacher

    var id: Self { self }
    var folder: String { facts.0 }
    var latin: String { facts.1 }
    var arabic: String { facts.2 }

    private var facts: (String, String, String) {
        switch self {
        case .husary: return ("Husary_64kbps", "Mahmoud Khalil Al-Husary", "محمود خليل الحصري")
        case .minshawi: return ("Minshawy_Murattal_128kbps", "Mohamed Siddiq Al-Minshawi", "محمد صديق المنشاوي")
        case .abdulBasit: return ("Abdul_Basit_Murattal_64kbps", "Abdul Basit Abdus-Samad", "عبد الباسط عبد الصمد")
        case .alafasy: return ("Alafasy_64kbps", "Mishary Rashid Alafasy", "مشاري راشد العفاسي")
        case .sudais: return ("Abdurrahmaan_As-Sudais_64kbps", "Abdul Rahman Al-Sudais", "عبد الرحمن السديس")
        case .shuraim: return ("Saood_ash-Shuraym_64kbps", "Saud Al-Shuraim", "سعود الشريم")
        case .muaiqly: return ("Maher_AlMuaiqly_64kbps", "Maher Al-Muaiqly", "ماهر المعيقلي")
        case .ayyub: return ("Muhammad_Ayyoub_64kbps", "Muhammad Ayyub", "محمد أيوب")
        case .hudhaify: return ("Hudhaify_64kbps", "Ali Al-Hudhaify", "علي الحذيفي")
        case .ghamdi: return ("Ghamadi_40kbps", "Saad Al-Ghamdi", "سعد الغامدي")
        case .shatri: return ("Abu_Bakr_Ash-Shaatree_64kbps", "Abu Bakr Al-Shatri", "أبو بكر الشاطري")
        case .dosari: return ("Yasser_Ad-Dussary_128kbps", "Yasser Al-Dosari", "ياسر الدوسري")
        case .husaryTeacher: return ("Husary_Muallim_128kbps", "Al-Husary, to repeat after", "الحصري، المصحف المعلم")
        }
    }
}

/// Recited ayahs. Each is fetched once and then stays on the phone, so it can be heard again without internet.
actor RecitationFiles {
    private static let most: Int64 = 24 * 1_024 * 1_024
    private static let folder = URL.applicationSupportDirectory.appending(path: "recitation")
    private var coming: [URL: Task<Void, Error>] = [:]

    /// The file of one ayah, fetched first if it has never been heard.
    func file(_ reciter: Reciter, _ quran: Quran, _ ayah: Int) async throws -> URL {
        let name = String(format: "%03d%03d.mp3", quran.sura(of: ayah).number, quran.inSura(ayah))
        let file = Self.folder.appending(path: reciter.rawValue).appending(path: name)
        if FileManager.default.fileExists(atPath: file.path) { return file }
        let fetching = coming[file] ?? Task { try await Web.save("https://everyayah.com/data/\(reciter.folder)/\(name)", as: file, most: Self.most) }
        coming[file] = fetching
        defer { coming[file] = nil }
        try await fetching.value
        return file
    }

    func megabytes() -> Int {
        let files = FileManager.default.enumerator(at: Self.folder, includingPropertiesForKeys: [.fileSizeKey])
        let sum = files?.reduce(0) { $0 + ((try? ($1 as? URL)?.resourceValues(forKeys: [.fileSizeKey]).fileSize) ?? 0) } ?? 0
        return sum / 1_048_576
    }

    func clear() { try? FileManager.default.removeItem(at: Self.folder) }
}

/// Recites ayah after ayah to the end of the sura.
@MainActor
final class RecitationPlayer: NSObject, ObservableObject {
    /// The ayah in the whole Qur'an, or 0 when nothing is open.
    @Published private(set) var ayah = 0
    @Published private(set) var isPlaying = false
    @Published private(set) var isLoading = false
    /// The last try to fetch an ayah failed, most likely because there is no internet.
    @Published private(set) var hasFailed = false
    /// Says every ayah this many times, to learn it by heart.
    @Published var times = 1

    let files = RecitationFiles()
    private let books: BookLibrary
    private let reciter: () -> Reciter
    private var player: AVAudioPlayer?
    private var fetching: Task<Void, Never>?
    private var ahead: Task<Void, Never>?
    private var said = 0

    init(_ books: BookLibrary, reciter: @escaping () -> Reciter) {
        self.books = books
        self.reciter = reciter
        super.init()
        NotificationCenter.default.addObserver(
            self, selector: #selector(interrupted), name: AVAudioSession.interruptionNotification, object: nil
        )
        NotificationCenter.default.addObserver(
            self, selector: #selector(rerouted), name: AVAudioSession.routeChangeNotification, object: nil
        )
    }

    var isOpen: Bool { ayah > 0 }

    func play(_ ayah: Int) {
        said = 0
        begin(ayah)
    }

    func toggle() {
        guard isOpen else { return }
        if isPlaying || isLoading { return pause() }
        if let player, !hasFailed { start(player) } else { begin(ayah) }
    }

    func pause() {
        fetching?.cancel()
        player?.pause()
        isPlaying = false
        isLoading = false
        tellThePhone()
    }

    /// Goes `steps` ayahs on or back, but stays inside the Qur'an.
    func skip(_ steps: Int) { if isOpen { play(min(Quran.ayahs, max(1, ayah + steps))) } }

    func close() {
        fetching?.cancel()
        ahead?.cancel()
        player?.stop()
        player = nil
        ayah = 0
        isPlaying = false
        isLoading = false
        hasFailed = false
        MPNowPlayingInfoCenter.default().nowPlayingInfo = nil
        // Whatever was playing before may go on.
        try? AVAudioSession.sharedInstance().setActive(false, options: .notifyOthersOnDeactivation)
    }

    private func begin(_ ayah: Int) {
        fetching?.cancel()
        player?.stop()
        player = nil
        self.ayah = ayah
        isPlaying = false
        isLoading = true
        hasFailed = false
        let voice = reciter()
        fetching = Task {
            guard let quran = await books.quran() else { return }
            do {
                let file = try await files.file(voice, quran, ayah)
                if Task.isCancelled { return }
                let next: AVAudioPlayer
                do { next = try AVAudioPlayer(contentsOf: file) } catch {
                    // A damaged file is fetched again the next time.
                    try? FileManager.default.removeItem(at: file)
                    throw error
                }
                next.delegate = self
                player = next
                start(next)
                fetchNext(quran, voice, ayah)
            } catch {
                if !Task.isCancelled { fail() }
            }
        }
    }

    private func start(_ ready: AVAudioPlayer) {
        let session = AVAudioSession.sharedInstance()
        try? session.setCategory(.playback, mode: .spokenAudio)
        guard (try? session.setActive(true)) != nil, ready.play() else { return pause() }
        isPlaying = true
        isLoading = false
        listenToThePhone()
        tellThePhone()
    }

    private func onSaid() {
        said += 1
        if said < times, let player { return start(player) }
        let ended = ayah
        Task {
            guard let quran = await books.quran(), ended == ayah else { return }
            if ended < quran.sura(of: ended).last { play(ended + 1) } else { close() }
        }
    }

    /// The next ayah is fetched while this one is heard, so there is no silence between them.
    private func fetchNext(_ quran: Quran, _ voice: Reciter, _ ayah: Int) {
        ahead?.cancel()
        guard ayah < quran.sura(of: ayah).last else { return }
        ahead = Task { _ = try? await files.file(voice, quran, ayah + 1) }
    }

    private func fail() {
        player = nil
        isPlaying = false
        isLoading = false
        hasFailed = true
        tellThePhone()
    }

    // MARK: - Headphones, calls and the lock screen

    @objc private nonisolated func interrupted(_ note: Notification) {
        let kind = note.userInfo?[AVAudioSessionInterruptionTypeKey] as? UInt
        if kind == AVAudioSession.InterruptionType.began.rawValue { Task { @MainActor in if self.isPlaying { self.pause() } } }
    }

    /// Nobody wants the recitation to go on aloud when the headphones are pulled out.
    @objc private nonisolated func rerouted(_ note: Notification) {
        let reason = note.userInfo?[AVAudioSessionRouteChangeReasonKey] as? UInt
        guard reason == AVAudioSession.RouteChangeReason.oldDeviceUnavailable.rawValue else { return }
        Task { @MainActor in if self.isPlaying { self.pause() } }
    }

    private var isListening = false

    private func listenToThePhone() {
        guard !isListening else { return }
        isListening = true
        let remote = MPRemoteCommandCenter.shared()
        func on(_ command: MPRemoteCommand, _ act: @escaping @MainActor (RecitationPlayer) -> Void) {
            command.addTarget { [weak self] _ in
                guard let self else { return .commandFailed }
                Task { @MainActor in act(self) }
                return .success
            }
        }
        on(remote.playCommand) { if !$0.isPlaying { $0.toggle() } }
        on(remote.pauseCommand) { $0.pause() }
        on(remote.togglePlayPauseCommand) { $0.toggle() }
        on(remote.nextTrackCommand) { $0.skip(1) }
        on(remote.previousTrackCommand) { $0.skip(-1) }
        on(remote.stopCommand) { $0.close() }
    }

    private func tellThePhone() {
        let now = ayah, player = player, isPlaying = isPlaying, voice = reciter().latin
        Task {
            guard let quran = await books.quran(), now == ayah, now > 0 else { return }
            MPNowPlayingInfoCenter.default().nowPlayingInfo = [
                MPMediaItemPropertyTitle: "\(quran.sura(of: now).latin) \(quran.reference(now))",
                MPMediaItemPropertyArtist: voice,
                MPMediaItemPropertyPlaybackDuration: player?.duration ?? 0,
                MPNowPlayingInfoPropertyElapsedPlaybackTime: player?.currentTime ?? 0,
                MPNowPlayingInfoPropertyPlaybackRate: isPlaying ? 1.0 : 0.0,
            ]
        }
    }
}

extension RecitationPlayer: AVAudioPlayerDelegate {
    nonisolated func audioPlayerDidFinishPlaying(_ player: AVAudioPlayer, successfully flag: Bool) {
        Task { @MainActor in if player === self.player { self.onSaid() } }
    }
}

/// Lets the user hear how a reminder will sound.
@MainActor
final class Sample: NSObject, ObservableObject, AVAudioPlayerDelegate {
    @Published private(set) var playing: ReminderSound?
    private var player: AVAudioPlayer?

    func toggle(_ sound: ReminderSound) {
        let wasPlaying = playing
        stop()
        guard wasPlaying != sound, let url = Bundle.main.url(forResource: sound.rawValue, withExtension: "caf") else { return }
        try? AVAudioSession.sharedInstance().setCategory(.playback)
        player = try? AVAudioPlayer(contentsOf: url)
        player?.delegate = self
        if player?.play() == true { playing = sound }
    }

    func stop() {
        player?.stop()
        player = nil
        playing = nil
    }

    nonisolated func audioPlayerDidFinishPlaying(_ player: AVAudioPlayer, successfully flag: Bool) {
        Task { @MainActor in self.stop() }
    }
}
