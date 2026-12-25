import Foundation

struct ProtectionSettings: Codable, Equatable {
    var isOn: Bool
    var protectedSince: Date
    var cooldownMinutes: Int
    var useFamilyDNS: Bool
    var lockAppRemoval: Bool

    static func protectedDefaults(now: Date) -> ProtectionSettings {
        ProtectionSettings(
            isOn: true,
            protectedSince: now,
            cooldownMinutes: Cooldown.minimumMinutes,
            useFamilyDNS: false,
            lockAppRemoval: false
        )
    }

    /// Someone new, who has not asked to be guarded yet. Protection waits in the settings until they do.
    static func notBegun() -> ProtectionSettings {
        var settings = protectedDefaults(now: Date(timeIntervalSince1970: 0))
        settings.isOn = false
        return settings
    }

    /// Whether protection was ever turned on. Until then the user is led through it.
    var hasBegun: Bool { isOn || protectedSince.timeIntervalSince1970 > 0 }

    /// What Sabr falls back to when its saved settings cannot be trusted.
    static func strongest(now: Date) -> ProtectionSettings {
        var settings = protectedDefaults(now: now)
        settings.cooldownMinutes = Cooldown.maximumMinutes
        return settings
    }

    func dayNumber(now: Date) -> Int { Streak.dayNumber(since: protectedSince, now: now) }
}

struct PendingChange: Codable, Equatable {
    let target: ProtectionSettings
    let session: CooldownSession
}

struct ProtectionState: Codable, Equatable {
    var settings: ProtectionSettings
    var pending: PendingChange?
}

enum ProtectionPolicy {
    static func weakens(from current: ProtectionSettings, to target: ProtectionSettings) -> Bool {
        (current.isOn && !target.isOn) ||
            (current.useFamilyDNS && !target.useFamilyDNS) ||
            (current.lockAppRemoval && !target.lockAppRemoval) ||
            target.cooldownMinutes < current.cooldownMinutes
    }

    static func sanitized(_ settings: ProtectionSettings) -> ProtectionSettings {
        var copy = settings
        copy.cooldownMinutes = min(max(settings.cooldownMinutes, Cooldown.minimumMinutes), Cooldown.maximumMinutes)
        return copy
    }
}

enum ChangeOutcome: Equatable {
    case applied(ProtectionState)
    case cooldownStarted(ProtectionState)
}

struct ProtectionStateMachine {
    let clock: MonotonicClock

    func request(_ target: ProtectionSettings, from current: ProtectionState) -> ChangeOutcome {
        let clean = ProtectionPolicy.sanitized(target)
        guard ProtectionPolicy.weakens(from: current.settings, to: clean) else {
            return .applied(ProtectionState(settings: clean, pending: nil))
        }
        let session = Cooldown.start(clock: clock, minutes: current.settings.cooldownMinutes)
        return .cooldownStarted(ProtectionState(settings: current.settings, pending: PendingChange(target: clean, session: session)))
    }

    func progress(of state: ProtectionState) -> CooldownProgress? {
        state.pending.map { Cooldown.progress(of: $0.session, at: clock.now()) }
    }

    func completePending(_ state: ProtectionState) -> ProtectionState {
        guard let pending = state.pending else { return state }
        switch Cooldown.progress(of: pending.session, at: clock.now()) {
        case .complete: return ProtectionState(settings: pending.target, pending: nil)
        case .invalid: return ProtectionState(settings: state.settings, pending: nil)
        case .running: return state
        }
    }
}
