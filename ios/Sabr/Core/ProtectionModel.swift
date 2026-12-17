import Combine
import Foundation

enum Screen: Equatable {
    case home
    case cooldown
    case calm
}

@MainActor
final class ProtectionModel: ObservableObject {
    @Published private(set) var stored: StoredState
    @Published private(set) var progress: CooldownProgress?
    @Published private(set) var isAuthorized = false
    @Published private(set) var isFamilyDNSEnabled = false
    @Published private(set) var authorizationFailed = false
    @Published var screen: Screen = .home
    @Published var showDNSInstructions = false

    let reflections = ReflectionLibrary.bundled
    private let store: SignedStateStore
    private let machine: ProtectionStateMachine
    private let shields: ShieldController
    private var ticker: AnyCancellable?

    init(store: SignedStateStore = SignedStateStore(), clock: MonotonicClock = SystemMonotonicClock(), shields: ShieldController = ShieldController()) {
        self.store = store
        self.machine = ProtectionStateMachine(clock: clock)
        self.shields = shields
        self.stored = store.load()
        ticker = Timer.publish(every: 1, on: .main, in: .common).autoconnect().sink { [weak self] _ in self?.tick() }
    }

    var isOnboarded: Bool { stored != .missing }

    var current: ProtectionState {
        if case .valid(let state) = stored { return state }
        return ProtectionState(settings: .protectedDefaults(now: Date()), pending: nil)
    }

    func refresh() async {
        isAuthorized = shields.isAuthorized
        isFamilyDNSEnabled = await shields.isFamilyDNSEnabled()
        if isOnboarded, current.settings.isOn { await shields.apply(current.settings) }
        tick()
    }

    func activate() async {
        authorizationFailed = !(await shields.requestAuthorization())
        isAuthorized = shields.isAuthorized
        guard isAuthorized else { return }
        var settings = (isOnboarded ? current.settings : .protectedDefaults(now: Date()))
        settings.isOn = true
        settings.protectedSince = Date()
        await commit(ProtectionState(settings: settings, pending: nil))
    }

    func request(_ target: ProtectionSettings) async {
        switch machine.request(target, from: current) {
        case .applied(let state):
            await commit(state)
            if target.useFamilyDNS && !isFamilyDNSEnabled { showDNSInstructions = true }
        case .cooldownStarted(let state):
            persist(state)
            screen = .cooldown
        }
    }

    func requestTurnOff() async {
        var target = current.settings
        target.isOn = false
        await request(target)
    }

    func confirmCooldown() async {
        await commit(machine.completePending(current))
        screen = .home
    }

    func cancelCooldown() {
        if current.pending != nil { persist(ProtectionState(settings: current.settings, pending: nil)) }
        screen = .home
    }

    private func commit(_ state: ProtectionState) async {
        persist(state)
        await shields.apply(state.settings)
        isFamilyDNSEnabled = await shields.isFamilyDNSEnabled()
    }

    private func persist(_ state: ProtectionState) {
        try? store.save(state)
        stored = store.load()
        tick()
    }

    private func tick() {
        let next = machine.progress(of: current)
        if next != progress { progress = next }
        if screen == .cooldown, next == nil || next == .invalid { screen = .home }
    }
}
