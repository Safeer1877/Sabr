import Combine

/// What stands between the user and what they do not want to see. iPhone's own parts are in `ShieldController`.
/// They are asked and told from the main thread alone: two threads at once would write over each other.
protocol Shields {
    var isAuthorized: Bool { get }
    /// iPhone may only find out a moment after Sabr has opened, and the user can take it back at any time.
    var authorization: AnyPublisher<Bool, Never> { get }
    @MainActor func requestAuthorization() async -> Bool
    @MainActor func apply(_ settings: ProtectionSettings) async
    @MainActor func isFamilyDNSEnabled() async -> Bool
}
