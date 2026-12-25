import SwiftUI

/// One step of several: where the user is, what it is about, and the one button that leads on, always in reach.
struct StepPage<Content: View>: View {
    static var headerHeight: CGFloat { 56 }

    let place: Int
    let count: Int
    let button: String
    var onBack: (() -> Void)?
    let onNext: () -> Void
    @ViewBuilder let content: () -> Content
    @EnvironmentObject private var stage: WindowStage

    var body: some View {
        VStack(spacing: 0) {
            ZStack {
                StepLights(place: place, count: count)
                if let onBack {
                    RoundButton(icon: "chevron.backward", label: Say.text("back"), action: onBack)
                        .frame(maxWidth: .infinity, alignment: .leading)
                        .padding(.leading, Spacing.xs)
                }
            }
            .frame(height: Self.headerHeight)
            ScrollView(showsIndicators: false) {
                VStack(alignment: .leading, spacing: 0, content: content)
                    .padding(.bottom, Spacing.md)
                    .frame(maxWidth: Spacing.widest)
                    .frame(maxWidth: .infinity)
                    .onScroll { [stage] in stage.pageScroll = $0 }
            }
            .coordinateSpace(name: "page")
            .stillIfItFits()
            .mask(EdgeFade(top: 8, bottom: 24))
            PrimaryButton(text: Say.text(button), action: onNext)
                .padding(.horizontal, Spacing.lg)
                .padding(.bottom, Spacing.lg)
                .frame(maxWidth: Spacing.widest)
        }
    }
}

struct StepHeading: View {
    let title: String
    let detail: String
    @EnvironmentObject private var stage: WindowStage

    init(_ title: String, _ detail: String) {
        self.title = title
        self.detail = detail
    }

    var body: some View {
        UnderStage(title: Say.text(title), detail: Say.text(detail)).underWater(stage).padding(.bottom, Spacing.md)
    }
}

/// What the window shows next to a step, and where.
struct Greeting: Equatable {
    var subject = Subject.nothing
    var height: Float
    var top: Float = 0

    @MainActor func show(in stage: WindowStage) {
        stage.greetingHeight = height
        stage.greetingTop = top
        stage.greeting = subject
    }
}

/// A light for every step. The ones that are done stay lit.
private struct StepLights: View {
    let place: Int
    let count: Int
    @Environment(\.windowColors) private var colors

    var body: some View {
        HStack(spacing: Spacing.sm) {
            ForEach(0..<count, id: \.self) { index in
                ZStack {
                    Circle().fill(colors.ink.opacity(0.3)).frame(width: 6, height: 6)
                    Canvas { context, size in
                        let radius = index == place ? 5 : 3.5
                        Ball.draw(in: context, at: CGPoint(x: size.width / 2, y: size.height / 2), radius: radius, lit: 1, colors: colors)
                    }
                    .opacity(index <= place ? 1 : 0)
                }
                .frame(width: 20, height: 20)
            }
        }
        .accessibilityElement()
        .accessibilityLabel(Say.text("welcome_step", [place + 1, count]))
    }
}
