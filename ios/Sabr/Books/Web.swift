import Foundation

enum WebError: Error { case notAsked, answer(Int), tooLarge, brokeOff }

/// Fetches a file the user asked for: a translation or a recitation. Sabr uses this for nothing else. The
/// request says nothing about the user or the phone beyond what every download does, only `hosts` are
/// ever asked, and only over an encrypted connection.
enum Web {
    static let hosts: Set<String> = ["quranenc.com", "everyayah.com"]

    /// Saves `address` as `target`, which appears only once it has arrived in full. `onPart` gets 0 to 100.
    static func save(_ address: String, as target: URL, most: Int64, onPart: @escaping @Sendable (Int) -> Void = { _ in }) async throws {
        guard let url = URL(string: address), url.scheme == "https", let host = url.host, hosts.contains(host) else {
            throw WebError.notAsked
        }
        let fetch = Fetch(target, most, onPart)
        let session = URLSession(configuration: configuration, delegate: fetch, delegateQueue: nil)
        defer { session.invalidateAndCancel() }
        let task = session.downloadTask(with: url)
        try await withTaskCancellationHandler {
            try await withCheckedThrowingContinuation { waiting in
                fetch.waiting = waiting
                task.resume()
            }
        } onCancel: {
            task.cancel()
        }
    }

    /// Keeps nothing: no cookies, no cache and no list of what was asked for.
    private static var configuration: URLSessionConfiguration {
        let configuration = URLSessionConfiguration.ephemeral
        configuration.httpCookieStorage = nil
        configuration.urlCache = nil
        configuration.urlCredentialStorage = nil
        configuration.timeoutIntervalForRequest = 20
        configuration.httpAdditionalHeaders = ["User-Agent": "Sabr", "Accept-Language": "*"]
        return configuration
    }
}

/// One download. URLSession calls it on one queue, so nothing in it happens at the same time.
private final class Fetch: NSObject, URLSessionDownloadDelegate, @unchecked Sendable {
    var waiting: CheckedContinuation<Void, Error>?
    private let target: URL
    private let most: Int64
    private let onPart: @Sendable (Int) -> Void
    private var part = -1
    private var failure: Error?

    init(_ target: URL, _ most: Int64, _ onPart: @escaping @Sendable (Int) -> Void) {
        self.target = target
        self.most = most
        self.onPart = onPart
    }

    /// Nobody may send Sabr on to another place.
    func urlSession(
        _ session: URLSession, task: URLSessionTask, willPerformHTTPRedirection response: HTTPURLResponse, newRequest request: URLRequest,
        completionHandler: @escaping (URLRequest?) -> Void
    ) { completionHandler(nil) }

    func urlSession(
        _ session: URLSession, downloadTask: URLSessionDownloadTask, didWriteData: Int64, totalBytesWritten sum: Int64,
        totalBytesExpectedToWrite expected: Int64
    ) {
        if max(sum, expected) > most {
            failure = WebError.tooLarge
            return downloadTask.cancel()
        }
        guard expected > 0 else { return }
        let now = Int(sum * 100 / expected)
        if now != part {
            part = now
            onPart(now)
        }
    }

    func urlSession(_ session: URLSession, downloadTask: URLSessionDownloadTask, didFinishDownloadingTo location: URL) {
        let answer = downloadTask.response as? HTTPURLResponse
        guard answer?.statusCode == 200 else { return failure = WebError.answer(answer?.statusCode ?? 0) }
        do {
            let size = try FileManager.default.attributesOfItem(atPath: location.path)[.size] as? Int64 ?? 0
            let expected = answer?.value(forHTTPHeaderField: "Content-Encoding") == nil ? answer?.expectedContentLength ?? -1 : -1
            guard size > 0, expected <= 0 || expected == size else { throw WebError.brokeOff }
            try FileManager.default.createDirectory(at: target.deletingLastPathComponent(), withIntermediateDirectories: true)
            try? FileManager.default.removeItem(at: target)
            try FileManager.default.moveItem(at: location, to: target)
            target.keepOutOfBackups()
        } catch {
            failure = error
        }
    }

    func urlSession(_ session: URLSession, task: URLSessionTask, didCompleteWithError error: Error?) {
        if let problem = failure ?? error { waiting?.resume(throwing: problem) } else { waiting?.resume() }
        waiting = nil
    }
}
