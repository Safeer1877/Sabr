import CryptoKit
import Foundation

/// A file only this phone can read: encrypted with a key that never leaves it, and kept out of backups.
struct SealedFile<Value: Codable> {
    enum Content {
        /// Nothing was written yet.
        case nothing
        case value(Value)
        /// The phone is locked and gives neither the file nor its key. What is written is still there.
        case shut
        /// The key is gone, or the file is not what Sabr wrote.
        case broken
    }

    let file: URL
    let keys: SigningKeyProvider

    init(_ name: String, keys: SigningKeyProvider) {
        self.init(file: URL.applicationSupportDirectory.appending(path: name), keys: keys)
    }

    init(file: URL, keys: SigningKeyProvider) {
        self.file = file
        self.keys = keys
    }

    func load() -> Content {
        guard FileManager.default.fileExists(atPath: file.path) else { return .nothing }
        do {
            guard let key = try keys.existingKey() else { return .broken }
            let sealed = try Data(contentsOf: file)
            guard let box = try? AES.GCM.SealedBox(combined: sealed), let plain = try? AES.GCM.open(box, using: key),
                  let value = try? JSONDecoder().decode(Value.self, from: plain) else { return .broken }
            return .value(value)
        } catch {
            return .shut
        }
    }

    func save(_ value: Value) throws {
        let key = try keys.existingKey() ?? keys.createKey()
        let sealed = try AES.GCM.seal(JSONEncoder().encode(value), using: key).combined
        try FileManager.default.createDirectory(at: file.deletingLastPathComponent(), withIntermediateDirectories: true)
        try sealed?.write(to: file, options: [.atomic, .completeFileProtection])
        file.keepOutOfBackups()
    }

    /// What cannot be read is still not thrown away.
    func setAside() {
        try? FileManager.default.removeItem(at: aside)
        try? FileManager.default.moveItem(at: file, to: aside)
    }

    func erase() {
        try? FileManager.default.removeItem(at: file)
        try? FileManager.default.removeItem(at: aside)
    }

    private var aside: URL { file.appendingPathExtension("unread") }
}

/// What is in a sealed file, and what the user does with it. iPhone sometimes starts an app while the phone
/// is still locked. What is written is then not known yet, and must never be taken for nothing: changes
/// wait until the file can be read, and are made to what it holds.
struct Kept<Value: Codable> {
    private(set) var value: Value
    private let empty: Value
    private let file: SealedFile<Value>
    /// The changes that were made before the file could be read. Nil once it was.
    private var waiting: [(inout Value) -> Void]? = []

    init(_ file: SealedFile<Value>, empty: Value) {
        self.file = file
        self.empty = empty
        value = empty
        read()
    }

    var isRead: Bool { waiting == nil }

    mutating func read() {
        guard let changes = waiting else { return }
        switch file.load() {
        case .shut: return
        case .nothing: break
        case .broken: file.setAside()
        case .value(var kept):
            changes.forEach { $0(&kept) }
            value = kept
        }
        waiting = nil
    }

    mutating func change(_ edit: @escaping (inout Value) -> Void) {
        edit(&value)
        waiting?.append(edit)
    }

    mutating func save() {
        read()
        if isRead { try? file.save(value) }
    }

    mutating func erase() {
        file.erase()
        value = empty
        waiting = nil
    }
}

extension URL {
    /// Private words do not belong in a backup, not even an encrypted one, and what can be downloaded again need not be in one.
    func keepOutOfBackups() {
        var values = URLResourceValues(), kept = self
        values.isExcludedFromBackup = true
        try? kept.setResourceValues(values)
    }
}
