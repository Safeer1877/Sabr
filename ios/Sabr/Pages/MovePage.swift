import SwiftUI
import UniformTypeIdentifiers

/// One question first, which phone this is, and then one field and one button. The password is kept only
/// while the page is open, and never written anywhere.
struct MovePage: View {
    @EnvironmentObject private var journeys: JourneyStore
    @EnvironmentObject private var model: ProtectionModel
    @EnvironmentObject private var practices: PracticeStore
    @EnvironmentObject private var prayers: PrayerStore
    @EnvironmentObject private var router: Router
    @EnvironmentObject private var tastes: TasteStore
    @Environment(\.scenePhase) private var phase
    @State private var isNew = false
    @State private var password = ""
    @State private var isBusy = false
    @State private var result: Mover.Result?
    @State private var file: ClosedFile?
    @State private var isWriting = false
    @State private var isChoosing = false

    var body: some View {
        ScreenColumn {
            ScreenHeader(title: Say.text("move_title")) { router.back() }
            Paragraph(Say.text("move_intro"))
            ChoicePills(options: [false, true], selected: isNew, label: { Say.text($0 ? "move_to" : "move_from") }) {
                isNew = $0
                result = nil
            }
            PasswordField(password: $password)
                .onChange(of: password) { if !$0.isEmpty { result = nil } }
            if !isNew { Paragraph(Say.text("move_password_detail", [MoveFile.shortestPassword])) }
            PrimaryButton(
                text: Say.text(isNew ? "move_open" : "move_write"), isEnabled: !isBusy && MoveFile.isLongEnough(password)
            ) { if isNew { isChoosing = true } else { Task { await write() } } }
                .padding(.horizontal, Spacing.lg)
                .padding(.vertical, Spacing.sm)
            if let words { Notice(words) }
            SectionTitle(Say.text("move_what"))
            Paragraph(Say.text("move_what_detail"))
            Paragraph(Say.text("move_what_stays"))
        }
        // iPhone keeps a picture of the app for the list of open apps.
        .opacity(phase == .background ? 0 : 1)
        .fileExporter(isPresented: $isWriting, document: file, contentType: .data, defaultFilename: name) { written in
            file = nil
            if case .success = written { finish(.written) } else { finish(.failed) }
        }
        .fileImporter(isPresented: $isChoosing, allowedContentTypes: [.data]) { chosen in
            if case .success(let place) = chosen { Task { await open(place) } }
        }
        .onChange(of: result) { _ in
            if let words { UIAccessibility.post(notification: .announcement, argument: words) }
        }
    }

    private var mover: Mover { Mover(model: model, practices: practices, journeys: journeys, tastes: tastes, prayers: prayers) }

    private var name: String { "sabr-\(Date().formatted(.iso8601.year().month().day())).sabr" }

    private var words: String? {
        if isBusy { return Say.text("move_busy") }
        switch result {
        case nil: return nil
        case .written: return Say.text("move_written")
        case .joined: return Say.text("move_joined")
        case .wrongPassword: return Say.text("move_wrong")
        case .unknown: return Say.text("move_unknown")
        case .failed: return Say.text("move_failed")
        }
    }

    private func write() async {
        isBusy = true
        file = (try? await mover.pack(password)).map(ClosedFile.init)
        isBusy = false
        if file == nil { result = .failed } else { isWriting = true }
    }

    private func open(_ place: URL) async {
        isBusy = true
        guard let file = ClosedFile.read(place) else { return finish(.unknown) }
        finish(await mover.open(file, password))
    }

    private func finish(_ next: Mover.Result) {
        isBusy = false
        if next == .written || next == .joined { password = "" }
        result = next
    }
}

private struct PasswordField: View {
    @Binding var password: String
    @Environment(\.windowColors) private var colors
    @State private var isShown = false

    var body: some View {
        VStack(alignment: .leading, spacing: Spacing.xs) {
            Text(Say.text("move_password")).type(.labelSmall).foregroundColor(colors.inkSoft).accessibilityHidden(true)
            Group {
                if isShown { TextField("", text: $password) } else { SecureField("", text: $password) }
            }
            .textInputAutocapitalization(.never)
            .autocorrectionDisabled()
            .type(.bodyLarge)
            .foregroundColor(colors.ink)
            .tint(colors.ink)
            .accessibilityLabel(Say.text("move_password"))
        }
        .padding(18)
        .background(colors.groove, in: RoundedRectangle(cornerRadius: 21, style: .continuous))
        .padding(.horizontal, Spacing.lg)
        .padding(.vertical, Spacing.sm)
        SwitchRow(title: Say.text("move_password_show"), detail: "", isOn: isShown) { isShown = $0 }
    }
}

/// What the phone's own chooser puts where the user wants it.
private struct ClosedFile: FileDocument {
    static let readableContentTypes = [UTType.data]
    let data: Data

    init(_ data: Data) { self.data = data }

    init(configuration: ReadConfiguration) throws {
        guard let data = configuration.file.regularFileContents else { throw CocoaError(.fileReadCorruptFile) }
        self.data = data
    }

    func fileWrapper(configuration: WriteConfiguration) throws -> FileWrapper { FileWrapper(regularFileWithContents: data) }

    /// Nil for a file that is larger than any Sabr writes.
    static func read(_ place: URL) -> Data? {
        let isOutside = place.startAccessingSecurityScopedResource()
        defer { if isOutside { place.stopAccessingSecurityScopedResource() } }
        guard let size = try? place.resourceValues(forKeys: [.fileSizeKey]).fileSize, size <= MoveFile.mostBytes else { return nil }
        return try? Data(contentsOf: place)
    }
}
