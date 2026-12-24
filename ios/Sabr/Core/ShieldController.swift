import Combine
import FamilyControls
import ManagedSettings
import NetworkExtension

final class ShieldController: Shields {
    private let store = ManagedSettingsStore()

    private static let alwaysBlockedDomains: Set<WebDomain> = Set([
        "translate.goog", "webcache.googleusercontent.com", "web.archive.org", "archive.ph", "archive.today",
        "archive.is", "archive.li", "archive.vn", "archive.md", "torproject.org", "croxyproxy.com", "croxyproxy.rocks",
        "proxysite.com", "hide.me", "hidester.com", "kproxy.com", "4everproxy.com", "proxyium.com", "blockaway.net",
        "cachedview.nl",
    ].map { WebDomain(domain: $0) })

    private static let familyDNSServers = ["185.228.168.168", "185.228.169.168", "2a0d:2a00:1::", "2a0d:2a00:2::"]
    private static let familyDNSURL = URL(string: "https://doh.cleanbrowsing.org/doh/family-filter/")

    var isAuthorized: Bool { AuthorizationCenter.shared.authorizationStatus == .approved }

    var authorization: AnyPublisher<Bool, Never> {
        AuthorizationCenter.shared.$authorizationStatus.map { $0 == .approved }.eraseToAnyPublisher()
    }

    func requestAuthorization() async -> Bool {
        do {
            try await AuthorizationCenter.shared.requestAuthorization(for: .individual)
        } catch {
            return false
        }
        return isAuthorized
    }

    func apply(_ settings: ProtectionSettings) async {
        if settings.isOn {
            store.webContent.blockedByFilter = .auto(Self.alwaysBlockedDomains)
            store.application.denyAppRemoval = settings.lockAppRemoval ? true : nil
        } else {
            store.clearAllSettings()
        }
        await configureFamilyDNS(enabled: settings.isOn && settings.useFamilyDNS)
    }

    func isFamilyDNSEnabled() async -> Bool {
        let manager = NEDNSSettingsManager.shared()
        try? await manager.loadFromPreferences()
        return manager.isEnabled
    }

    private func configureFamilyDNS(enabled: Bool) async {
        let manager = NEDNSSettingsManager.shared()
        try? await manager.loadFromPreferences()
        if enabled {
            let dns = NEDNSOverHTTPSSettings(servers: Self.familyDNSServers)
            dns.serverURL = Self.familyDNSURL
            manager.dnsSettings = dns
            manager.localizedDescription = "Sabr"
            try? await manager.saveToPreferences()
        } else if manager.dnsSettings != nil {
            try? await manager.removeFromPreferences()
        }
    }
}
