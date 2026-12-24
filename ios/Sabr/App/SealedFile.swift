import CryptoKit
import Foundation

/// A file only this phone can read: encrypted with a key that never leaves it, and kept out of backups.
struct SealedFile<Value: Codable> {
    let file: URL
    let keys: SigningKeyProvider

    init(_ name: String, keys: SigningKeyProvider) {
        self.init(file: URL.applicationSupportDirectory.appending(path: name), keys: keys)
    }

    init(file: URL, keys: SigningKeyProvider) {
        self.file = file
        self.keys = keys
    }

    func load() -> Value? {
        guard let key = keys.existingKey(), let sealed = try? Data(contentsOf: file),
              let box = try? AES.GCM.SealedBox(combined: sealed), let plain = try? AES.GCM.open(box, using: key) else { return nil }
        return try? JSONDecoder().decode(Value.self, from: plain)
    }

    func save(_ value: Value) {
        let key = keys.existingKey() ?? keys.createKey()
        guard let plain = try? JSONEncoder().encode(value), let sealed = try? AES.GCM.seal(plain, using: key).combined else { return }
        try? FileManager.default.createDirectory(at: file.deletingLastPathComponent(), withIntermediateDirectories: true)
        try? sealed.write(to: file, options: [.atomic, .completeFileProtection])
        file.keepOutOfBackups()
    }

    func erase() { try? FileManager.default.removeItem(at: file) }
}

extension URL {
    /// Private words do not belong in a backup, not even an encrypted one, and what can be downloaded again need not be in one.
    func keepOutOfBackups() {
        var values = URLResourceValues(), kept = self
        values.isExcludedFromBackup = true
        try? kept.setResourceValues(values)
    }
}
