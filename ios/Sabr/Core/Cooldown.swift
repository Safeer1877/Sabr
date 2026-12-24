import Darwin
import Foundation

struct MonotonicInstant: Codable, Equatable {
    let nanoseconds: UInt64
    let bootID: Int
}

protocol MonotonicClock {
    func now() -> MonotonicInstant
}

struct SystemMonotonicClock: MonotonicClock {
    func now() -> MonotonicInstant {
        MonotonicInstant(nanoseconds: clock_gettime_nsec_np(CLOCK_MONOTONIC), bootID: Self.bootID)
    }

    /// iPhone moves the time of the last start whenever it corrects its clock. A countdown never outlives
    /// Sabr itself, so it is read once and stays the same for as long as Sabr runs.
    private static let bootID: Int = {
        var mib: [Int32] = [CTL_KERN, KERN_BOOTTIME]
        var bootTime = timeval()
        var size = MemoryLayout<timeval>.stride
        guard sysctl(&mib, 2, &bootTime, &size, nil, 0) == 0 else { return -1 }
        return Int(bootTime.tv_sec)
    }()
}

struct CooldownSession: Codable, Equatable {
    let startedAt: MonotonicInstant
    let durationSeconds: Double
}

enum CooldownProgress: Equatable {
    case running(remainingSeconds: Double, completedFraction: Double)
    case complete
    case invalid
}

enum Cooldown {
    static let minimumMinutes = 7
    static let maximumMinutes = 60
    /// Offered as they are. The user may also choose any other minute between the shortest and the longest.
    static let usualMinutes = [minimumMinutes, 15, 30, maximumMinutes]
    private static let secondsPerMinute = 60.0
    private static let nanosecondsPerSecond = 1_000_000_000.0

    static func seconds(forMinutes minutes: Int) -> Double {
        Double(max(minutes, minimumMinutes)) * secondsPerMinute
    }

    static func start(clock: MonotonicClock, minutes: Int) -> CooldownSession {
        CooldownSession(startedAt: clock.now(), durationSeconds: seconds(forMinutes: minutes))
    }

    static func progress(of session: CooldownSession, at now: MonotonicInstant) -> CooldownProgress {
        let isSameBoot = now.bootID == session.startedAt.bootID
        let isAfterStart = now.nanoseconds >= session.startedAt.nanoseconds
        let isLongEnough = session.durationSeconds >= seconds(forMinutes: minimumMinutes)
        guard isSameBoot, isAfterStart, isLongEnough else { return .invalid }
        let elapsed = Double(now.nanoseconds - session.startedAt.nanoseconds) / nanosecondsPerSecond
        guard elapsed < session.durationSeconds else { return .complete }
        return .running(remainingSeconds: session.durationSeconds - elapsed, completedFraction: elapsed / session.durationSeconds)
    }
}
