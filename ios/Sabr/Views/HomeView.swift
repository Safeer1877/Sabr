import SwiftUI

struct HomeView: View {
    @EnvironmentObject private var model: ProtectionModel
    @Environment(\.openURL) private var openURL

    private var settings: ProtectionSettings { model.current.settings }

    var body: some View {
        NavigationStack {
            Form {
                statusSection
                Section {
                    Button {
                        model.screen = .calm
                    } label: {
                        Label("I'm struggling right now", systemImage: "heart.fill")
                    }
                }
                checksSection
                strengthSection
                aboutSection
                if settings.isOn {
                    Section {
                        Button("Turn off focus", role: .destructive) { Task { await model.requestTurnOff() } }
                    }
                }
            }
            .navigationTitle("Sabr")
            .alert("Finish setting up the second shield", isPresented: $model.showDNSInstructions) {
                Button("Open Settings") { openSettings() }
                Button("Later", role: .cancel) {}
            } message: {
                Text("In Settings, go to General, then VPN & Device Management, then DNS, and choose Sabr.")
            }
        }
    }

    private var statusSection: some View {
        Section {
            VStack(alignment: .leading, spacing: 8) {
                Text(settings.isOn ? "Focus is on" : "Focus is off").font(.largeTitle.bold())
                if settings.isOn {
                    Text("\(settings.dayNumber(now: Date())) days of steadfastness").foregroundStyle(.tint)
                } else {
                    Button("Turn focus on") { Task { await model.activate() } }.buttonStyle(.borderedProminent)
                }
                if model.stored == .tampered {
                    Text("Settings could not be verified, so full protection is on.").foregroundStyle(.red)
                }
            }
            .padding(.vertical, 8)
        }
    }

    private var checksSection: some View {
        Section("Protection checks") {
            CheckRow(
                title: "Screen Time access",
                isHealthy: model.isAuthorized,
                ok: "Apple's adult website filter is on.",
                fix: "Allow Screen Time access so the filter can work."
            )
            if settings.useFamilyDNS {
                CheckRow(
                    title: "Second shield DNS",
                    isHealthy: model.isFamilyDNSEnabled,
                    ok: "Family-safe DNS and SafeSearch are on.",
                    fix: "Choose Sabr in Settings, General, VPN & Device Management, DNS."
                )
            }
        }
    }

    private var strengthSection: some View {
        Section {
            Toggle(isOn: binding(\.useFamilyDNS)) {
                VStack(alignment: .leading) {
                    Text("Second shield")
                    Text("Use CleanBrowsing's family DNS, which blocks more adult sites and enforces SafeSearch. Your lookups then go to CleanBrowsing.")
                        .font(.footnote).foregroundStyle(.secondary)
                }
            }
            Toggle(isOn: binding(\.lockAppRemoval)) {
                VStack(alignment: .leading) {
                    Text("Prevent deleting apps")
                    Text("No app, including Sabr, can be deleted until you turn this off through the countdown.")
                        .font(.footnote).foregroundStyle(.secondary)
                }
            }
            Picker("Countdown length", selection: binding(\.cooldownMinutes)) {
                ForEach(Cooldown.allowedMinutes, id: \.self) { Text("\($0) min").tag($0) }
            }
            .pickerStyle(.segmented)
        } header: {
            Text("Strength")
        } footer: {
            Text("Changes that make Sabr stronger happen at once. Changes that weaken it go through the countdown.")
        }
    }

    private var aboutSection: some View {
        Section("About") {
            VStack(alignment: .leading, spacing: 4) {
                Text("Private by design")
                Text("No accounts, analytics or ads. Nothing you browse leaves your phone through Sabr.")
                    .font(.footnote).foregroundStyle(.secondary)
            }
            if let source = URL(string: "https://github.com/Safeer1877/sabr") {
                Link("Open source: read the code", destination: source)
            }
        }
    }

    private func binding<Value>(_ keyPath: WritableKeyPath<ProtectionSettings, Value>) -> Binding<Value> {
        Binding(
            get: { model.current.settings[keyPath: keyPath] },
            set: { value in
                var target = model.current.settings
                target[keyPath: keyPath] = value
                Task { await model.request(target) }
            }
        )
    }

    private func openSettings() {
        if let url = URL(string: UIApplication.openSettingsURLString) { openURL(url) }
    }
}

private struct CheckRow: View {
    let title: String
    let isHealthy: Bool
    let ok: String
    let fix: String

    var body: some View {
        Label {
            VStack(alignment: .leading) {
                Text(title)
                Text(isHealthy ? ok : fix).font(.footnote).foregroundStyle(.secondary)
            }
        } icon: {
            Image(systemName: isHealthy ? "checkmark.circle.fill" : "exclamationmark.triangle.fill")
                .foregroundStyle(isHealthy ? Color.accentColor : Color.red)
        }
    }
}
