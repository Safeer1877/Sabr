import SwiftUI

struct CooldownView: View {
    @EnvironmentObject private var model: ProtectionModel
    @Environment(\.scenePhase) private var scenePhase

    var body: some View {
        ScrollView {
            VStack(spacing: 24) {
                Text("Take a breath").font(.title.bold())
                Text("Stay on this screen. Leaving it starts the countdown again.")
                    .foregroundStyle(.secondary).multilineTextAlignment(.center)
                CountdownRing(progress: model.progress)
                Text("You have kept going for \(model.current.settings.dayNumber(now: Date())) days. That is worth protecting.")
                    .font(.headline).foregroundStyle(.tint).multilineTextAlignment(.center)
                Button {
                    model.cancelCooldown()
                } label: {
                    Text("Stay protected").frame(maxWidth: .infinity)
                }
                .buttonStyle(.borderedProminent)
                VerseCard(library: model.reflections)
                TasbihView(library: model.reflections)
                if model.progress == .complete {
                    Text("The countdown is complete.")
                    Button("Apply change", role: .destructive) { Task { await model.confirmCooldown() } }
                        .buttonStyle(.bordered)
                }
            }
            .padding()
        }
        .onAppear { UIApplication.shared.isIdleTimerDisabled = true }
        .onDisappear { UIApplication.shared.isIdleTimerDisabled = false }
        .onChange(of: scenePhase) { phase in
            if phase == .background { model.cancelCooldown() }
        }
    }
}

private struct CountdownRing: View {
    let progress: CooldownProgress?

    private var fraction: Double {
        switch progress {
        case .running(_, let completed): return completed
        case .complete: return 1
        default: return 0
        }
    }

    private var label: String {
        guard case .running(let remaining, _) = progress else { return "0:00" }
        let total = Int(remaining.rounded(.up))
        return String(format: "%d:%02d", total / 60, total % 60)
    }

    var body: some View {
        ZStack {
            Circle().stroke(Color.secondary.opacity(0.2), lineWidth: 10)
            Circle()
                .trim(from: 0, to: fraction)
                .stroke(Color.accentColor, style: StrokeStyle(lineWidth: 10, lineCap: .round))
                .rotationEffect(.degrees(-90))
            Text(label).font(.system(size: 48, weight: .light, design: .rounded).monospacedDigit())
        }
        .frame(width: 220, height: 220)
        .accessibilityLabel(Text("Time left \(label)"))
    }
}
