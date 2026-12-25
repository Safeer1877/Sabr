import LocalAuthentication
import SwiftUI

/// The user's private diary. It can stay behind the phone's own lock, and does not show in the list of open apps.
struct DiaryPage: View {
    @EnvironmentObject private var journeys: JourneyStore
    @EnvironmentObject private var router: Router
    @Environment(\.scenePhase) private var phase
    @State private var isOpen = false
    /// Once open it stays behind the lock when Sabr is left for a while, so nothing half written is lost.
    @State private var wasOpen = false
    @State private var wasAway = false
    @State private var isCovered = false

    var body: some View {
        let isShut = journeys.journey.isLocked && !isOpen
        ZStack {
            if wasOpen || !isShut { OpenDiary().opacity(isShut ? 0 : 1).allowsHitTesting(!isShut).accessibilityHidden(isShut) }
            if isShut { door }
        }
        // iPhone keeps a picture of the app for the list of open apps, taken right after this.
        .opacity(isCovered ? 0 : 1)
        .onAppear { if journeys.journey.isLocked { Task { await unlock() } } else { open() } }
        .onChange(of: phase) { phase in
            isCovered = phase != .active
            if phase == .background, journeys.journey.isLocked {
                isOpen = false
                wasAway = true
            }
            // Only after a real absence: the phone's own question also puts Sabr aside for a moment.
            if phase == .active, wasAway {
                wasAway = false
                Task { await unlock() }
            }
        }
    }

    private var door: some View {
        ScreenColumn {
            ScreenHeader(title: Say.text("diary_title")) { router.back() }
            Paragraph(Say.text("diary_locked"))
            PrimaryButton(text: Say.text("diary_unlock")) { Task { await unlock() } }.padding(Spacing.lg)
        }
    }

    private func open() {
        isOpen = true
        wasOpen = true
    }

    private func unlock() async {
        let phone = LAContext()
        // A phone whose lock was taken away has nothing to ask for, and must not shut the user out for good.
        guard phone.canEvaluatePolicy(.deviceOwnerAuthentication, error: nil) else { return open() }
        if (try? await phone.evaluatePolicy(.deviceOwnerAuthentication, localizedReason: Say.text("diary_unlock"))) == true { open() }
    }
}

private struct OpenDiary: View {
    private static let onePage = 20

    @EnvironmentObject private var journeys: JourneyStore
    @EnvironmentObject private var router: Router
    @Environment(\.windowColors) private var colors
    @State private var editing: DiaryEntry?
    @State private var shownCount = OpenDiary.onePage
    @State private var isErasing = false

    var body: some View {
        let journey = journeys.journey
        ScrollViewReader { scroller in
            ScreenColumn {
                ScreenHeader(title: Say.text("diary_title")) { router.back() }.id("top")
                WritingPage(entry: editing) { editing = nil }.id(editing?.at)
                if let memory = journey.memory(now: Date(), in: .current) {
                    SectionTitle(Say.text("diary_memory"))
                    DiaryLeaf(entry: memory)
                }
                if !journey.entries.isEmpty {
                    SectionTitle(Say.text("diary_sky"))
                    MonthOfLight(entries: journey.entries)
                    SectionTitle(Say.text("diary_earlier"))
                    ForEach(journey.entries.reversed().prefix(shownCount), id: \.at) { entry in
                        Button {
                            Touch.tap()
                            editing = entry
                            withAnimation { scroller.scrollTo("top", anchor: .top) }
                        } label: { DiaryLeaf(entry: entry) }
                            .buttonStyle(RowPress())
                    }
                    if journey.entries.count > shownCount {
                        QuietButton(text: Say.text("diary_more")) { shownCount += Self.onePage }.padding(.horizontal, Spacing.md)
                    }
                }
                Intention(saved: journey.intention).id(journey.intention)
                if journey.overcame > 0 {
                    SectionTitle(Say.text("journey_wins_title"))
                    Paragraph(Say.count("journey_overcame", journey.overcame))
                }
                pattern(journey)
                privacy(journey)
            }
        }
        .sure(
            $isErasing, title: Say.text("diary_erase_title"), detail: Say.text("diary_erase_detail"), confirm: Say.text("diary_erase_yes")
        ) {
            journeys.erase()
            editing = nil
        }
    }

    @ViewBuilder private func pattern(_ journey: Journey) -> some View {
        let time = journey.hardestTime(in: .current), trigger = journey.usualTrigger()
        if time != nil || trigger != nil { SectionTitle(Say.text("journey_pattern_title")) }
        if let time { Paragraph(Say.text("journey_pattern_time", [Say.text(time.textKey)])) }
        if let trigger { Paragraph(Say.text("journey_pattern_trigger", [Say.text(trigger.textKey)])) }
    }

    @ViewBuilder private func privacy(_ journey: Journey) -> some View {
        let hasLock = LAContext().canEvaluatePolicy(.deviceOwnerAuthentication, error: nil)
        SectionTitle(Say.text("about_privacy"))
        Paragraph(Say.text("journey_privacy"))
        SwitchRow(
            title: Say.text("diary_lock"), detail: Say.text(hasLock ? "diary_lock_detail" : "diary_lock_none"), isOn: journey.isLocked
        ) { isLocked in journeys.change { $0.isLocked = isLocked } }
            .disabled(!hasLock)
        QuietButton(text: Say.text("journey_erase"), color: colors.alarm) { isErasing = true }.padding(.horizontal, Spacing.md)
    }
}

private extension View {
    /// Asks before something is gone for good. Keeping it is the easier choice.
    func sure(
        _ isAsking: Binding<Bool>, title: String, detail: String, confirm: String, action: @escaping () -> Void
    ) -> some View {
        alert(title, isPresented: isAsking) {
            Button(Say.text("diary_erase_no"), role: .cancel) {}
            Button(confirm, role: .destructive, action: action)
        } message: { Text(detail) }
    }
}

/// One question, five lights and a few lines. That is a whole day.
private struct WritingPage: View {
    private static let prompts = [
        "diary_prompt_1", "diary_prompt_2", "diary_prompt_3", "diary_prompt_4", "diary_prompt_5", "diary_prompt_6", "diary_prompt_7",
    ]

    /// A page that is already written, to change it.
    let entry: DiaryEntry?
    let onDone: () -> Void
    @EnvironmentObject private var journeys: JourneyStore
    @EnvironmentObject private var stage: WindowStage
    @Environment(\.windowColors) private var colors
    @FocusState private var isWriting: Bool
    @State private var mood: Mood?
    @State private var text: String
    @State private var isRemoving = false

    init(entry: DiaryEntry?, onDone: @escaping () -> Void) {
        self.entry = entry
        self.onDone = onDone
        _mood = State(initialValue: entry?.mood)
        _text = State(initialValue: entry?.text ?? "")
    }

    var body: some View {
        VStack(spacing: Spacing.sm) {
            Text(Say.text("diary_mood")).type(.titleLarge).multilineTextAlignment(.center).padding(.horizontal, Spacing.lg)
            HStack(alignment: .top, spacing: 0) { ForEach(Mood.allCases, id: \.self) { light($0) } }.padding(.horizontal, Spacing.md)
            WritingField(label: Say.text(Self.prompts[Day.today % Self.prompts.count]), text: $text, lines: 3, mostLines: 14)
                .focused($isWriting)
                .onChange(of: text) { if $0.count > Journey.maxEntry { text = String($0.prefix(Journey.maxEntry)) } }
            PrimaryButton(text: Say.text("diary_keep"), isEnabled: mood != nil || !isBlank, action: keep).padding(.horizontal, Spacing.lg)
            if entry != nil {
                HStack(spacing: Spacing.sm) {
                    QuietButton(text: Say.text("cancel"), action: onDone)
                    QuietButton(text: Say.text("diary_remove"), color: colors.alarm) { isRemoving = true }
                }
            }
        }
        .frame(maxWidth: .infinity)
        .sure(
            $isRemoving, title: Say.text("diary_remove_title"), detail: Say.text("diary_remove_detail"), confirm: Say.text("diary_remove")
        ) {
            if let entry { journeys.change { $0.remove(entry) } }
            onDone()
        }
    }

    private var isBlank: Bool { text.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty }

    private func keep() {
        let page = DiaryEntry(at: entry?.at ?? Date(), mood: mood ?? .calm, text: text)
        journeys.change { $0.write(page) }
        stage.nudges += 1
        isWriting = false
        mood = nil
        text = ""
        onDone()
    }

    /// Five lights from hardly a glow to full. They say more than faces, and nobody has to smile.
    private func light(_ one: Mood) -> some View {
        let isChosen = one == mood
        return Button {
            Touch.tap()
            mood = one
        } label: {
            VStack(spacing: 0) {
                MoodBall(mood: one, radius: isChosen ? 20 : 14).frame(width: 56, height: 56)
                Text(Say.text(one.textKey)).type(.labelSmall).foregroundColor(isChosen ? colors.ink : colors.inkSoft)
                    .multilineTextAlignment(.center)
            }
            .frame(maxWidth: .infinity)
            .padding(.vertical, Spacing.sm)
            .contentShape(Rectangle())
        }
        .buttonStyle(PressDepth())
        .animation(.spring(response: 0.3, dampingFraction: 0.6), value: isChosen)
        .accessibilityAddTraits(isChosen ? .isSelected : [])
    }
}

private struct MoodBall: View, Animatable {
    let mood: Mood
    var radius: Double
    @Environment(\.windowColors) private var colors

    var animatableData: Double {
        get { radius }
        set { radius = newValue }
    }

    var body: some View {
        Canvas { context, size in
            Ball.draw(in: context, at: CGPoint(x: size.width / 2, y: size.height / 2), radius: radius, lit: mood.glow, colors: colors)
        }
        .accessibilityHidden(true)
    }
}

private extension Mood {
    var glow: Double { Double(rawValue) / Double(Mood.allCases.count - 1) }
}

/// The last five weeks as a small sky: every day with a page is a light, as bright as the day was.
private struct MonthOfLight: View {
    private static let weeks = 5, week = 7

    let entries: [DiaryEntry]
    @Environment(\.windowColors) private var colors

    var body: some View {
        let moods = Dictionary(entries.map { (Day.of($0.at), $0.mood) }, uniquingKeysWith: { $1 })
        let first = Day.today - Self.weeks * Self.week + 1
        let written = (first...Day.today).filter { moods[$0] != nil }.count
        Canvas { context, size in
            for index in 0..<(Self.weeks * Self.week) {
                let place = CGPoint(
                    x: size.width * (CGFloat(index % Self.week) + 0.5) / CGFloat(Self.week),
                    y: size.height * (CGFloat(index / Self.week) + 0.5) / CGFloat(Self.weeks)
                )
                if let mood = moods[first + index] {
                    Ball.draw(in: context, at: place, radius: 6, lit: mood.glow, colors: colors)
                } else {
                    context.fill(Path(centre: place, radius: 2), with: .color(colors.inkSoft.opacity(0.3)))
                }
            }
        }
        .frame(height: 148)
        .flipsForRightToLeftLayoutDirection(true)
        .padding(.horizontal, Spacing.lg)
        .accessibilityElement()
        .accessibilityLabel(Say.count("diary_sky_days", written))
    }
}

/// A page that was written.
private struct DiaryLeaf: View {
    let entry: DiaryEntry
    @Environment(\.windowColors) private var colors

    var body: some View {
        HStack(alignment: .top, spacing: Spacing.md) {
            MoodBall(mood: entry.mood, radius: 8).frame(width: 28, height: 28)
            VStack(alignment: .leading, spacing: Spacing.xs) {
                Text(entry.at.formatted(date: .complete, time: .omitted) + ", " + Say.text(entry.mood.textKey))
                    .type(.label)
                    .foregroundColor(colors.inkSoft)
                    .frame(maxWidth: .infinity, alignment: .leading)
                if !entry.text.isEmpty { Written(entry.text).type(.bodyLarge) }
            }
            .multilineTextAlignment(.leading)
        }
        .padding(.horizontal, Spacing.lg)
        .padding(.vertical, 13)
        .accessibilityElement(children: .combine)
    }
}

/// The reason to begin at all. A hard moment shows it again.
private struct Intention: View {
    let saved: String
    @EnvironmentObject private var journeys: JourneyStore
    @FocusState private var isWriting: Bool
    @State private var intention: String

    init(saved: String) {
        self.saved = saved
        _intention = State(initialValue: saved)
    }

    var body: some View {
        SectionTitle(Say.text("journey_intention"))
        Paragraph(Say.text("journey_intro"))
        WritingField(label: Say.text("journey_intention"), text: $intention, lines: 2)
            .focused($isWriting)
            .onChange(of: intention) { if $0.count > Journey.maxIntention { intention = String($0.prefix(Journey.maxIntention)) } }
        if intention.trimmingCharacters(in: .whitespacesAndNewlines) != saved {
            PrimaryButton(text: Say.text("save")) {
                isWriting = false
                journeys.change { $0.begin(with: intention) }
            }
            .padding(.horizontal, Spacing.lg)
        }
    }
}
