import Combine
import Foundation

/// The signed settings, the countdown that guards them, and what iPhone has been told to do about them.
@MainActor
final class ProtectionModel: ObservableObject {
    /// How long iPhone gets to say whether Screen Time access is there before Sabr calls it missing.
    private static let grace: UInt64 = 3_000_000_000

    @Published private(set) var stored: StoredState
    @Published private(set) var progress: CooldownProgress?
    @Published private(set) var isAuthorized: Bool
    @Published private(set) var isFamilyDNSEnabled = false
    @Published private(set) var wasDeclined = false
    /// Protection is on, but iPhone does not let Sabr filter. The user must see this.
    @Published private(set) var isAccessMissing = false

    private let store: SignedStateStore
    private let machine: ProtectionStateMachine
    private let shields: Shields
    private let stars: StarStore
    private var watching: Set<AnyCancellable> = []

    init(
        store: SignedStateStore = SignedStateStore(), clock: MonotonicClock = SystemMonotonicClock(),
        shields: Shields = ShieldController(), stars: StarStore = StarStore()
    ) {
        self.store = store
        machine = ProtectionStateMachine(clock: clock)
        self.shields = shields
        self.stars = stars
        stored = store.load()
        isAuthorized = shields.isAuthorized
        // Leaving the countdown ends it, also when iPhone closed Sabr in the middle of one.
        cancelCooldown()
        shields.authorization.receive(on: DispatchQueue.main).sink { [weak self] isAllowed in
            guard let self, self.isAuthorized != isAllowed else { return }
            self.isAuthorized = isAllowed
            Task { await self.refresh() }
        }.store(in: &watching)
        Timer.publish(every: 0.25, on: .main, in: .common).autoconnect().sink { [weak self] _ in self?.tick() }
            .store(in: &watching)
    }

    var isOnboarded: Bool { stored != .missing }
    var isTampered: Bool { stored == .tampered }
    var settings: ProtectionSettings { current.settings }
    var isOn: Bool { settings.isOn }
    var isCoolingDown: Bool { current.pending != nil }
    var pendingTurnsOff: Bool { current.pending.map { !$0.target.isOn } ?? false }
    /// Whether something in the settings has to be seen by the user. Home says only that, never what it is.
    var needsUser: Bool { isAccessMissing || isTampered }
    var dayNumber: Int { settings.dayNumber(now: Date()) }
    var starCount: Int { stars.total(settings) }

    /// The last second is shown until it is over.
    var secondsLeft: Int {
        guard case .running(let remaining, _) = progress else { return 0 }
        return Int(remaining.rounded(.up))
    }

    var current: ProtectionState {
        switch stored {
        case .valid(let state): return state
        case .tampered: return ProtectionState(settings: .strongest(now: Date()), pending: nil)
        case .missing: return ProtectionState(settings: .protectedDefaults(now: Date()), pending: nil)
        }
    }

    func refresh() async {
        // Sabr may have been started before the phone was unlocked, when nothing could be read yet.
        if stored == .missing || stored == .tampered { stored = store.load() }
        isAuthorized = shields.isAuthorized
        if isOnboarded { await shields.apply(settings) }
        isFamilyDNSEnabled = await shields.isFamilyDNSEnabled()
        let isMissing = { [self] in isOnboarded && isOn && !shields.isAuthorized }
        if isMissing(), !isAccessMissing { try? await Task.sleep(nanoseconds: Self.grace) }
        isAccessMissing = isMissing()
    }

    /// The welcome asks for no protection. If iPhone already lets Sabr filter, then only the settings were
    /// lost, and it goes on guarding.
    func welcome() async {
        guard !isOnboarded else { return }
        let settings = shields.isAuthorized ? ProtectionSettings.protectedDefaults(now: Date()) : .notBegun()
        await commit(ProtectionState(settings: settings, pending: nil))
    }

    /// Asks iPhone for Screen Time access where that is missing, then turns protection on. The first time it
    /// also says how long the wait shall be; later that only changes through `change`.
    func turnOn(waiting minutes: Int? = nil) async {
        let isAllowed = await shields.requestAuthorization()
        wasDeclined = !isAllowed
        isAuthorized = shields.isAuthorized
        guard isAllowed else { return }
        var settings = settings
        if let minutes, !isOnboarded || !settings.hasBegun { settings.cooldownMinutes = max(settings.cooldownMinutes, minutes) }
        if !settings.isOn || !isOnboarded {
            settings.isOn = true
            settings.protectedSince = Date()
        }
        await commit(ProtectionState(settings: settings, pending: nil))
    }

    /// Stronger at once, weaker only through the countdown.
    func change(_ edit: (inout ProtectionSettings) -> Void) async {
        var target = settings
        edit(&target)
        switch machine.request(target, from: current) {
        case .applied(let state): await commit(state)
        case .cooldownStarted(let state): persist(state)
        }
    }

    /// Whatever was stronger on the other phone counts here too, and its stars go on counting.
    func adopt(_ luggage: Luggage, now: Date = Date()) async {
        let theirs = luggage.stars(mine: starCount, now: now)
        await change { $0 = luggage.strengthen($0, now: now) }
        // After the change of settings, which counts the days of this phone up to now.
        guard let theirs else { return }
        objectWillChange.send()
        stars.adopt(theirs)
    }

    func confirmCooldown() async { await commit(machine.completePending(current)) }

    func cancelCooldown() {
        if isCoolingDown { persist(ProtectionState(settings: settings, pending: nil)) }
    }

    private func commit(_ state: ProtectionState) async {
        if isOnboarded { stars.onReplaced(settings, by: state.settings) }
        persist(state)
        await refresh()
    }

    private func persist(_ state: ProtectionState) {
        try? store.save(state)
        stored = store.load()
        tick()
    }

    private func tick() {
        let next = machine.progress(of: current)
        if next == .invalid { return cancelCooldown() }
        if next != progress { progress = next }
    }
}
