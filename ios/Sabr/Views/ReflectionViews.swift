import SwiftUI

struct VerseCard: View {
    let library: ReflectionLibrary
    @State private var index = 0

    var body: some View {
        if let verse = library.verses.isEmpty ? nil : library.verses[index % library.verses.count] {
            VStack(alignment: .leading, spacing: 12) {
                Text(verse.arabic)
                    .font(.title2)
                    .frame(maxWidth: .infinity, alignment: .trailing)
                    .multilineTextAlignment(.trailing)
                    .environment(\.layoutDirection, .rightToLeft)
                Text(verse.meaning).font(.body)
                Text("Qur'an \(verse.reference) · Translation: Marmaduke Pickthall")
                    .font(.caption).foregroundStyle(.secondary)
                Button("Another verse") { index += 1 }
                    .frame(maxWidth: .infinity, alignment: .trailing)
            }
            .padding()
            .background(.thinMaterial, in: RoundedRectangle(cornerRadius: 16))
        }
    }
}

struct TasbihView: View {
    let library: ReflectionLibrary
    @State private var index = 0
    @State private var count = 0

    var body: some View {
        if let remembrance = library.remembrances.isEmpty ? nil : library.remembrances[index % library.remembrances.count] {
            VStack(spacing: 8) {
                Text(remembrance.arabic).font(.title)
                Text(remembrance.transliteration).font(.headline)
                Text(remembrance.meaning).font(.subheadline).foregroundStyle(.secondary).multilineTextAlignment(.center)
                Button {
                    count += 1
                } label: {
                    VStack {
                        Text("\(count)").font(.largeTitle.monospacedDigit())
                        Text("Tap to count").font(.caption)
                    }
                    .frame(width: 128, height: 128)
                    .background(Circle().fill(Color.accentColor.opacity(0.15)))
                }
                .buttonStyle(.plain)
                Button("Next remembrance") {
                    index += 1
                    count = 0
                }
            }
        }
    }
}

struct CalmView: View {
    @EnvironmentObject private var model: ProtectionModel

    var body: some View {
        ScrollView {
            VStack(spacing: 24) {
                Text("You are not alone in this").font(.title.bold()).multilineTextAlignment(.center)
                Text("The feeling will pass. Stay with these words for a moment.")
                    .foregroundStyle(.secondary).multilineTextAlignment(.center)
                VerseCard(library: model.reflections)
                TasbihView(library: model.reflections)
                Button("I'm okay now") { model.screen = .home }
                    .buttonStyle(.borderedProminent)
            }
            .padding()
        }
    }
}
