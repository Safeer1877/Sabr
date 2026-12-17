import SwiftUI

struct OnboardingView: View {
    @EnvironmentObject private var model: ProtectionModel
    @State private var consented = false
    @State private var isWorking = false

    var body: some View {
        NavigationStack {
            Form {
                Section {
                    Text("Sabr filters adult and explicit websites in Safari and in apps, so you can protect your gaze, your time and your heart.")
                }
                Section("How it works") {
                    Text("Sabr uses Apple's Screen Time to turn on the built-in adult website filter. iPhone will ask you to allow Screen Time access. Nothing you browse is sent to us.")
                    Text("Turning it on is instant. Turning it off needs a calm countdown of at least 7 minutes. Most urges pass within minutes, and Sabr gives you those minutes.")
                }
                Section("What it cannot do") {
                    Text("No filter is perfect. Sabr cannot see inside apps that show content without a web page, and you can remove Screen Time access in Settings. It is a strong wall, not a guarantee.")
                }
                Section("You stay in control") {
                    Text("You can always finish the countdown and switch Sabr off, or delete it. No account, no ads, no tracking, and it is open source.")
                }
                Section {
                    Toggle("I understand what Sabr does and I choose to turn it on.", isOn: $consented)
                    if model.authorizationFailed {
                        Text("Screen Time access is needed to filter on this iPhone.").foregroundStyle(.red)
                    }
                    Button {
                        isWorking = true
                        Task {
                            await model.activate()
                            isWorking = false
                        }
                    } label: {
                        Text("Turn on").frame(maxWidth: .infinity)
                    }
                    .buttonStyle(.borderedProminent)
                    .disabled(!consented || isWorking)
                }
            }
            .navigationTitle("Stay steadfast")
        }
    }
}
