import Foundation

/// Carries everything that is the user's own to another phone, in a file only their password opens. It goes
/// where the user puts it. Sabr itself never sends it anywhere (invariant P1).
@MainActor
struct Mover {
    enum Result { case written, joined, wrongPassword, unknown, failed }

    let model: ProtectionModel
    let practices: PracticeStore
    let journeys: JourneyStore
    let tastes: TasteStore
    let prayers: PrayerStore

    /// The closed file with everything in it.
    func pack(_ password: String, now: Date = Date()) async throws -> Data {
        let settings = model.settings
        let text = Luggage(
            practice: practices.practice, journey: journeys.journey, taste: tastes.taste,
            steadfast: Steadfast(since: settings.isOn ? settings.protectedSince : nil, stars: model.starCount, writtenAt: now),
            prayer: prayers.settings, waitMinutes: settings.cooldownMinutes
        ).text
        // Away from the screen, because the lock takes a moment to be made strong.
        return try await Task.detached(priority: .userInitiated) { try MoveFile.seal(text, password: password) }.value
    }

    func open(_ file: Data, _ password: String) async -> Result {
        let opened = await Task.detached(priority: .userInitiated) { MoveFile.open(file, password: password) }.value
        switch opened {
        case .wrongPassword: return .wrongPassword
        case .unknown: return .unknown
        case .content(let text):
            guard let luggage = Luggage(text) else { return .unknown }
            await unpack(luggage)
            return .joined
        }
    }

    private func unpack(_ luggage: Luggage) async {
        practices.change { $0 = $0.joined(luggage.practice) }
        practices.save()
        journeys.change { $0 = $0.joined(luggage.journey) }
        tastes.change { $0 = $0.joined(luggage.taste) }
        tastes.save()
        if prayers.settings == nil, let prayer = luggage.prayer { prayers.save(prayer) }
        await model.adopt(luggage)
    }
}
