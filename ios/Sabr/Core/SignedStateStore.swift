import CryptoKit
import Foundation
import Security

enum StoredState: Equatable {
    case missing
    case tampered
    case valid(ProtectionState)
}

protocol SigningKeyProvider {
    /// Nil if there never was one. Throws while the phone does not give it, such as before the first unlock.
    func existingKey() throws -> SymmetricKey?
    func createKey() throws -> SymmetricKey
}

struct KeychainRefusal: Error { let status: OSStatus }

struct KeychainSigningKeyProvider: SigningKeyProvider {
    var service = "app.sabr.protection-state"
    var account = "hmac"

    func existingKey() throws -> SymmetricKey? {
        var query = baseQuery
        query[kSecReturnData as String] = true
        query[kSecMatchLimit as String] = kSecMatchLimitOne
        var result: CFTypeRef?
        let status = SecItemCopyMatching(query as CFDictionary, &result)
        if status == errSecItemNotFound { return nil }
        guard status == errSecSuccess, let data = result as? Data else { throw KeychainRefusal(status: status) }
        return SymmetricKey(data: data)
    }

    /// Never takes the place of a key that is there, because everything written with that one would be lost.
    func createKey() throws -> SymmetricKey {
        let key = SymmetricKey(size: .bits256)
        var attributes = baseQuery
        attributes[kSecValueData as String] = key.withUnsafeBytes { Data($0) }
        attributes[kSecAttrAccessible as String] = kSecAttrAccessibleAfterFirstUnlockThisDeviceOnly
        let status = SecItemAdd(attributes as CFDictionary, nil)
        guard status == errSecSuccess else { throw KeychainRefusal(status: status) }
        return key
    }

    private var baseQuery: [String: Any] {
        [kSecClass as String: kSecClassGenericPassword, kSecAttrService as String: service, kSecAttrAccount as String: account]
    }
}

final class SignedStateStore {
    private let defaults: UserDefaults
    private let keys: SigningKeyProvider
    private let storageKey = "signedProtectionState"
    private let encoder: JSONEncoder = {
        let encoder = JSONEncoder()
        encoder.outputFormatting = .sortedKeys
        return encoder
    }()

    init(defaults: UserDefaults = .standard, keys: SigningKeyProvider = KeychainSigningKeyProvider()) {
        self.defaults = defaults
        self.keys = keys
    }

    func load() -> StoredState {
        guard let record = defaults.dictionary(forKey: storageKey) else { return .missing }
        guard
            let payload = record["payload"] as? Data,
            let signature = record["signature"] as? Data,
            let key = try? keys.existingKey(),
            HMAC<SHA256>.isValidAuthenticationCode(signature, authenticating: payload, using: key),
            let state = try? JSONDecoder().decode(ProtectionState.self, from: payload)
        else { return .tampered }
        return .valid(state)
    }

    func save(_ state: ProtectionState) throws {
        let payload = try encoder.encode(state)
        let key = try keys.existingKey() ?? keys.createKey()
        let signature = Data(HMAC<SHA256>.authenticationCode(for: payload, using: key))
        defaults.set(["payload": payload, "signature": signature], forKey: storageKey)
    }
}
