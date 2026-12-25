import Foundation

/// What hangs in the window.
enum Subject: Equatable {
    /// One object for each of the five places, side by side.
    case places
    /// Only the air, for pages that are read.
    case nothing
    /// The light itself breathes. The number is a moment on the same clock the frames use, in seconds.
    case breath(since: Double)
    /// A number or a time, such as the wait that is left.
    case number(String)
    /// The word sabr.
    case word
    /// One arch for each layer of protection, on the page of the guard.
    case arches
    /// An arrow lying in the window, turned by this many degrees clockwise from straight ahead.
    case needle(turn: Float, isFacing: Bool)

    /// Two subjects of one kind are the same object, even if it now says something else.
    var kind: Int {
        switch self {
        case .places: return 0
        case .nothing: return 1
        case .breath: return 2
        case .number: return 3
        case .word: return 4
        case .needle: return 5
        case .arches: return 6
        }
    }

    var hasObject: Bool {
        switch self {
        case .nothing, .breath: return false
        default: return true
        }
    }
}

/// The next prayer's time, and where each of the day's times stands between the first and the last.
struct SunPath: Equatable {
    let time: String
    let places: [Float]
    let next: Int
}

/// How many places there are to go to.
let placeCount = 5

/// Everything the window shows. The app replaces it whenever something changes; the window moves there by itself.
struct Scene: Equatable {
    var light: Light = .fajr
    var material: Material?
    var subject: Subject = .places
    /// False when the user asked for less motion: every change is then made at once and nothing drifts.
    var moves = true
    /// False to save power: changes still move, but the air stands still between them.
    var drifts = true
    var isOn = true
    /// How far the finger has held the way to turning focus off, from 0 to 1.
    var held: Float = 0
    var day = ""
    var stars = 0
    var layers: [Bool] = []
    var sun: SunPath?
    var beads = "0"
    /// How many beads of this round have been counted. They stay lit until the round is over.
    var beadsLit = 0
    /// How much of the Qur'an has been read in this round, from 0 to 1. The leaves of the book lie accordingly.
    var read: Float = 0
    /// How many beads have moved along the string since the app opened.
    var beadSteps = 0
    /// Counts up each time the number should spin, or the object should jump a little.
    var spins = 0
    var nudges = 0
    /// What has fallen on the glass. Its rings bend everything that is seen.
    var drops: [Drop] = []
    var place = ScenePlace()
    var tiltX: Float = 0
    var tiltY: Float = 0
    /// The number moves up and makes room for the sheet where the light is chosen.
    var isLookOpen = false
    /// Radius of the phone's own corners, in points.
    var corner: Float = 34
}

/// Where the user is, in points and in pages.
struct ScenePlace: Equatable {
    /// 0 is Home, 4 is Heart; between them while a finger swipes.
    var page: Float = 0
    var isRightToLeft = false
    /// How far the page has been scrolled up.
    var scroll: Float = 0
    /// Height of the part of the page that is left free for the object.
    var stage: Float = 460
    /// What the object must stay below, for a page that has something of its own at the top.
    var top: Float = 0
    /// Where the top of the horizon is, or nil when it is not shown.
    var horizon: Float?
}

/// Breathe in for four seconds, hold for one, and out for six: a longer breath out calms the heart.
enum Breathing {
    enum Step { case breatheIn, hold, breatheOut }

    private static func seconds(_ since: Double) -> Double { max(0, since).truncatingRemainder(dividingBy: 11) }

    static func step(_ since: Double) -> Step {
        switch seconds(since) {
        case ...4: return .breatheIn
        case ...5: return .hold
        default: return .breatheOut
        }
    }

    static func fullness(_ since: Double) -> Float {
        let at = Float(seconds(since))
        switch step(since) {
        case .breatheIn: return smooth(at / 4)
        case .hold: return 1
        case .breatheOut: return 1 - smooth((at - 5) / 6)
        }
    }
}

/// The curve the places stand on: a wide hill whose middle is the highest point.
enum Horizon {
    static let top: Float = 32
    static let sag: Float = 15

    static func line(at x: Float, width: Float) -> Float {
        let side = (x - width / 2) / (width / 2)
        return top + sag * side * side
    }
}
