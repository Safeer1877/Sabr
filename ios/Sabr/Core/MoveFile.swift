import CommonCrypto
import CryptoKit
import Foundation

/// The file in which Sabr moves to another phone. It is closed with a password that only the user knows,
/// so it may lie anywhere. Sabr for Android and Sabr for iPhone open each other's files.
///
/// It holds the mark, a version, how often the password was stretched (PBKDF2 with HMAC-SHA-256), the salt,
/// the nonce, and then the content under AES-256-GCM, which also covers everything before it.
enum MoveFile {
    enum Opened: Equatable {
        case content(String)
        case wrongPassword
        /// Not a file that Sabr wrote, or one from a newer Sabr.
        case unknown
    }

    struct Refusal: Error {}

    static let shortestPassword = 8
    static let mostBytes = 40_000_000
    private static let mark = Data("SABRMOVE".utf8), version: UInt8 = 1
    private static let iterations: UInt32 = 600_000, mostIterations: UInt32 = 5_000_000
    private static let saltBytes = 16, nonceBytes = 12, tagBytes = 16, keyBytes = 32
    private static let saltAt = mark.count + 1 + 4, nonceAt = saltAt + saltBytes, headBytes = nonceAt + nonceBytes

    static func seal(_ text: String, password: String) throws -> Data {
        var head = mark + [version]
        withUnsafeBytes(of: iterations.bigEndian) { head.append(contentsOf: $0) }
        head.append(try random(saltBytes + nonceBytes))
        let box = try AES.GCM.seal(
            Data(text.utf8), using: key(password, head), nonce: AES.GCM.Nonce(data: head[nonceAt...]), authenticating: head
        )
        return head + box.ciphertext + box.tag
    }

    static func open(_ data: Data, password: String) -> Opened {
        // Whatever part of something larger it is, it begins at 0 from here on.
        let file = Data(data)
        guard file.count >= headBytes + tagBytes, file.prefix(mark.count) == mark, file[mark.count] == version,
              (1...mostIterations).contains(stretched(file)) else { return .unknown }
        let head = Data(file.prefix(headBytes)), closed = file[headBytes...]
        guard let box = try? AES.GCM.SealedBox(
            nonce: AES.GCM.Nonce(data: head[nonceAt...]), ciphertext: closed.dropLast(tagBytes), tag: closed.suffix(tagBytes)
        ), let key = try? key(password, head), let plain = try? AES.GCM.open(box, using: key, authenticating: head) else { return .wrongPassword }
        return .content(String(decoding: plain, as: UTF8.self))
    }

    static func isLongEnough(_ password: String) -> Bool { trimmed(password).count >= shortestPassword }

    private static func trimmed(_ password: String) -> String { password.trimmingCharacters(in: .whitespacesAndNewlines) }

    private static func stretched(_ head: Data) -> UInt32 {
        head[(mark.count + 1)..<saltAt].reduce(0) { $0 << 8 | UInt32($1) }
    }

    private static func random(_ count: Int) throws -> Data {
        var bytes = [UInt8](repeating: 0, count: count)
        guard SecRandomCopyBytes(kSecRandomDefault, count, &bytes) == errSecSuccess else { throw Refusal() }
        return Data(bytes)
    }

    private static func key(_ password: String, _ head: Data) throws -> SymmetricKey {
        // Letters of any language become the same plain characters on every phone before they are stretched.
        let same = trimmed(password).precomposedStringWithCanonicalMapping
        let plain = SHA256.hash(data: Data(same.utf8)).map { String(format: "%02x", $0) }.joined()
        let salt = [UInt8](head[saltAt..<nonceAt])
        var key = [UInt8](repeating: 0, count: keyBytes)
        let status = CCKeyDerivationPBKDF(
            CCPBKDFAlgorithm(kCCPBKDF2), plain, plain.utf8.count, salt, salt.count,
            CCPseudoRandomAlgorithm(kCCPRFHmacAlgSHA256), stretched(head), &key, key.count
        )
        guard status == kCCSuccess else { throw Refusal() }
        return SymmetricKey(data: key)
    }
}
