import SwiftUI

@main
struct SabrApp: App {
    @StateObject private var model = ProtectionModel()

    var body: some Scene {
        WindowGroup {
            RootView()
                .environmentObject(model)
        }
    }
}

struct RootView: View {
    @EnvironmentObject private var model: ProtectionModel
    @Environment(\.scenePhase) private var scenePhase

    var body: some View {
        Group {
            if !model.isOnboarded {
                OnboardingView()
            } else {
                switch model.screen {
                case .cooldown: CooldownView()
                case .calm: CalmView()
                case .home: HomeView()
                }
            }
        }
        .task { await model.refresh() }
        .onChange(of: scenePhase) { phase in
            if phase == .active { Task { await model.refresh() } }
        }
    }
}
