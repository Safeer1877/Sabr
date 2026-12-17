import CryptoKit
import XCTest
@testable import Sabr

private final class FakeClock: MonotonicClock {
    var instant: MonotonicInstant
    init(_ instant: MonotonicInstant) { self.instant = instant }
    func now() -> MonotonicInstant { instant }
}

private final class MemoryKeys: SigningKeyProvider {
    var key: SymmetricKey?
    func existingKey() -> SymmetricKey? { key }
    func createKey() -> SymmetricKey {
        let created = SymmetricKey(size: .bits256)
        key = created
        return created
    }
}

final class CooldownTests: XCTestCase {
    private let second: UInt64 = 1_000_000_000
    private let start = MonotonicInstant(nanoseconds: 5_000_000_000, bootID: 7)

    func testRunsForTheFullDurationThenCompletes() {
        let session = CooldownSession(startedAt: start, durationSeconds: 420)
        let almost = MonotonicInstant(nanoseconds: start.nanoseconds + 419 * second, bootID: 7)
        guard case .running = Cooldown.progress(of: session, at: almost) else { return XCTFail("should still run") }
        let done = MonotonicInstant(nanoseconds: start.nanoseconds + 420 * second, bootID: 7)
        XCTAssertEqual(Cooldown.progress(of: session, at: done), .complete)
    }

    func testRebootInvalidatesTheCountdown() {
        let session = CooldownSession(startedAt: start, durationSeconds: 420)
        XCTAssertEqual(Cooldown.progress(of: session, at: MonotonicInstant(nanoseconds: 10_000 * second, bootID: 8)), .invalid)
    }

    func testClockGoingBackwardsInvalidatesTheCountdown() {
        let session = CooldownSession(startedAt: start, durationSeconds: 420)
        XCTAssertEqual(Cooldown.progress(of: session, at: MonotonicInstant(nanoseconds: 1, bootID: 7)), .invalid)
    }

    func testForgedShortSessionIsNeverTrusted() {
        let session = CooldownSession(startedAt: start, durationSeconds: 1)
        XCTAssertEqual(Cooldown.progress(of: session, at: MonotonicInstant(nanoseconds: start.nanoseconds + 10 * second, bootID: 7)), .invalid)
    }
}

final class PolicyTests: XCTestCase {
    private let on = ProtectionSettings.protectedDefaults(now: Date(timeIntervalSince1970: 0))

    func testStrengtheningIsInstant() {
        let machine = ProtectionStateMachine(clock: FakeClock(MonotonicInstant(nanoseconds: 1, bootID: 1)))
        var stronger = on
        stronger.lockAppRemoval = true
        stronger.cooldownMinutes = 60
        XCTAssertEqual(machine.request(stronger, from: ProtectionState(settings: on, pending: nil)), .applied(ProtectionState(settings: stronger, pending: nil)))
    }

    func testEveryWeakeningWaits() {
        var strong = on
        strong.useFamilyDNS = true
        strong.lockAppRemoval = true
        strong.cooldownMinutes = 30
        let changes: [(inout ProtectionSettings) -> Void] = [
            { $0.isOn = false }, { $0.useFamilyDNS = false }, { $0.lockAppRemoval = false }, { $0.cooldownMinutes = 15 },
        ]
        for change in changes {
            var target = strong
            change(&target)
            XCTAssertTrue(ProtectionPolicy.weakens(from: strong, to: target))
        }
    }

    func testTurningOffCompletesOnlyAfterTheCountdown() {
        let clock = FakeClock(MonotonicInstant(nanoseconds: 1_000, bootID: 1))
        let machine = ProtectionStateMachine(clock: clock)
        var off = on
        off.isOn = false
        guard case .cooldownStarted(let pending) = machine.request(off, from: ProtectionState(settings: on, pending: nil)) else {
            return XCTFail("turning off must start the countdown")
        }
        clock.instant = MonotonicInstant(nanoseconds: 1_000 + 419 * 1_000_000_000, bootID: 1)
        XCTAssertTrue(machine.completePending(pending).settings.isOn)
        clock.instant = MonotonicInstant(nanoseconds: 1_000 + 420 * 1_000_000_000, bootID: 1)
        XCTAssertFalse(machine.completePending(pending).settings.isOn)
    }
}

final class SignedStoreTests: XCTestCase {
    private func makeStore(keys: MemoryKeys = MemoryKeys()) -> (SignedStateStore, UserDefaults) {
        let defaults = UserDefaults(suiteName: UUID().uuidString)!
        return (SignedStateStore(defaults: defaults, keys: keys), defaults)
    }

    func testRoundTrip() throws {
        let (store, _) = makeStore()
        let state = ProtectionState(settings: .protectedDefaults(now: Date(timeIntervalSince1970: 100)), pending: nil)
        try store.save(state)
        XCTAssertEqual(store.load(), .valid(state))
    }

    func testMissingAndTamperedStates() throws {
        let keys = MemoryKeys()
        let (store, defaults) = makeStore(keys: keys)
        XCTAssertEqual(store.load(), .missing)
        try store.save(ProtectionState(settings: .protectedDefaults(now: Date()), pending: nil))
        var record = try XCTUnwrap(defaults.dictionary(forKey: "signedProtectionState"))
        record["payload"] = Data("{\"settings\":{}}".utf8)
        defaults.set(record, forKey: "signedProtectionState")
        XCTAssertEqual(store.load(), .tampered)
        keys.key = nil
        XCTAssertEqual(store.load(), .tampered)
    }

    func testBundledReflectionsParse() {
        let rows = ReflectionLibrary.parse("# comment\n2:153\tArabic\tMeaning\nbad line\n")
        XCTAssertEqual(rows, [["2:153", "Arabic", "Meaning"]])
    }
}
