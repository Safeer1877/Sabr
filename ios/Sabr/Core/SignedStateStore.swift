import CryptoKit
import Foundation
import Security

enum StoredState: Equatable {
    case missing
    case tampered
    case valid(ProtectionState)
}

protocol SigningKeyProvider {
    func existingKey() -> SymmetricKey?
    func createKey() -> SymmetricKey
}

struct KeychainSigningKeyProvider: SigningKeyProvider {
    private let service = "app.sabr.protection-state"
    private let account = "hmac"
    private let keyByteCount = 32

    func existingKey() -> SymmetricKey? {
        var query = baseQuery
        query[kSecReturnData as String] = true
        query[kSecMatchLimit as String] = kSecMatchLimitOne
        var result: CFTypeRef?
        guard SecItemCopyMatching(query as CFDictionary, &result) == errSecSuccess, let data = result as? Data else { return nil }
        return SymmetricKey(data: data)
    }

    func createKey() -> SymmetricKey {
        let key = SymmetricKey(size: .bits256)
        var attributes = baseQuery
        attributes[kSecValueData as String] = key.withUnsafeBytes { Data($0) }
        attributes[kSecAttrAccessible as String] = kSecAttrAccessibleAfterFirstUnlockThisDeviceOnly
        SecItemDelete(baseQuery as CFDictionary)
        SecItemAdd(attributes as CFDictionary, nil)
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
            let key = keys.existingKey(),
            HMAC<SHA256>.isValidAuthenticationCode(signature, authenticating: payload, using: key),
            let state = try? JSONDecoder().decode(ProtectionState.self, from: payload)
        else { return .tampered }
        return .valid(state)
    }

    func save(_ state: ProtectionState) throws {
        let payload = try encoder.encode(state)
        let key = keys.existingKey() ?? keys.createKey()
        let signature = Data(HMAC<SHA256>.authenticationCode(for: payload, using: key))
        defaults.set(["payload": payload, "signature": signature], forKey: storageKey)
    }
}
