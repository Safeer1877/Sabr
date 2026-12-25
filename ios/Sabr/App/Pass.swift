import UIKit

/// Hands something to the app the user chooses.
@MainActor
enum Pass {
    /// As files, because some apps take nothing else. The last ones are thrown away, so nothing piles up.
    static func on(_ pictures: [UIImage], named name: String, done: @escaping () -> Void = {}) {
        let folder = FileManager.default.temporaryDirectory.appending(path: "shared-pictures")
        try? FileManager.default.removeItem(at: folder)
        try? FileManager.default.createDirectory(at: folder, withIntermediateDirectories: true)
        let files = pictures.enumerated().compactMap { index, picture -> URL? in
            let file = folder.appending(path: "\(name)-\(index + 1).jpg")
            guard let data = picture.jpegData(compressionQuality: 0.95), (try? data.write(to: file)) != nil else { return nil }
            return file
        }
        if !files.isEmpty { on(files, done: done) }
    }

    /// `done` hears that it was really handed on.
    static func on(_ things: [Any], done: @escaping () -> Void = {}) {
        let scenes = UIApplication.shared.connectedScenes.compactMap { $0 as? UIWindowScene }
        guard var top = scenes.first(where: { $0.activationState == .foregroundActive })?.keyWindow?.rootViewController else { return }
        while let next = top.presentedViewController { top = next }
        let choice = UIActivityViewController(activityItems: things, applicationActivities: nil)
        choice.completionWithItemsHandler = { _, isDone, _, _ in if isDone { done() } }
        // An iPad shows the choice next to a place on the screen.
        choice.popoverPresentationController?.sourceView = top.view
        choice.popoverPresentationController?.sourceRect = CGRect(x: top.view.bounds.midX, y: top.view.bounds.maxY - 80, width: 1, height: 1)
        top.present(choice, animated: true)
    }
}
