import SwiftUI

/// Tells the screens that Sabr speaks another language from now on.
@MainActor
final class Speech: ObservableObject {
    static let shared = Speech()

    @Published private(set) var language = Languages.spoken

    func choose(_ language: Language?) {
        Languages.choose(language)
        // Also when only the choice has changed and not the words, the choice has to be seen.
        objectWillChange.send()
        self.language = Languages.spoken
    }
}

/// Builds everything anew when the language changes. What is open stays open, because the stores know it.
struct Speaking<Content: View>: View {
    @ObservedObject private var speech = Speech.shared
    @ViewBuilder let content: () -> Content

    var body: some View {
        content()
            .id(speech.language)
            .environment(\.locale, Languages.locale)
            .environment(\.layoutDirection, speech.language.isRightToLeft ? .rightToLeft : .leftToRight)
    }
}
