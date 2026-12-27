import Combine
import CryptoKit
import Foundation
import Security
@testable import Sabr

final class FakeClock: MonotonicClock {
    var instant: MonotonicInstant
    init(_ instant: MonotonicInstant = MonotonicInstant(nanoseconds: 1_000, bootID: 1)) { self.instant = instant }
    func now() -> MonotonicInstant { instant }
    func pass(minutes: Double) {
        instant = MonotonicInstant(nanoseconds: instant.nanoseconds + UInt64(minutes * 60 * 1_000_000_000), bootID: instant.bootID)
    }
}

final class MemoryKeys: SigningKeyProvider {
    var key: SymmetricKey?
    /// The phone has not been unlocked yet.
    var isLocked = false
    func existingKey() throws -> SymmetricKey? {
        if isLocked { throw KeychainRefusal(status: errSecInteractionNotAllowed) }
        return key
    }
    func createKey() -> SymmetricKey {
        let created = SymmetricKey(size: .bits256)
        key = created
        return created
    }
}

/// Stands in for Screen Time, which a simulator does not have.
final class FakeShields: Shields {
    var isAuthorized: Bool { subject.value }
    var willAllow = true
    private(set) var applied: [ProtectionSettings] = []
    private let subject: CurrentValueSubject<Bool, Never>

    init(isAuthorized: Bool = false) { subject = CurrentValueSubject(isAuthorized) }

    var authorization: AnyPublisher<Bool, Never> { subject.eraseToAnyPublisher() }
    @MainActor
    func requestAuthorization() async -> Bool {
        subject.send(willAllow)
        return willAllow
    }
    @MainActor
    func apply(_ settings: ProtectionSettings) async { applied.append(settings) }
    @MainActor
    func isFamilyDNSEnabled() async -> Bool { applied.last.map { $0.isOn && $0.useFamilyDNS } ?? false }
}

/// Everything one phone would remember, and nothing of the phone the tests run on.
@MainActor
final class Memory {
    let defaults: UserDefaults
    let keys = MemoryKeys()
    let clock = FakeClock()
    let shields: FakeShields

    init(isAuthorized: Bool = false) {
        let suite = "sabr-tests-\(UUID().uuidString)"
        guard let defaults = UserDefaults(suiteName: suite) else { fatalError("No room for \(suite)") }
        self.defaults = defaults
        shields = FakeShields(isAuthorized: isAuthorized)
    }

    var store: SignedStateStore { SignedStateStore(defaults: defaults, keys: keys) }

    /// Sabr as it is after it was opened anew.
    func open() -> ProtectionModel {
        ProtectionModel(store: store, clock: clock, shields: shields, stars: StarStore(defaults: defaults))
    }

    func saveFocus(days: Double) throws {
        let since = Date().addingTimeInterval(-days * 86_400)
        try store.save(ProtectionState(settings: .protectedDefaults(now: since), pending: nil))
    }
}
