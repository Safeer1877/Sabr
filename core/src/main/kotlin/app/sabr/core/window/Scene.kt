package app.sabr.core.window

/** What hangs in the window. */
sealed interface Subject {
    /** One object for each of the five places, side by side. */
    data object Places : Subject

    /** Only the air, for pages that are read. */
    data object Nothing : Subject

    /** The light itself breathes. [sinceNanos] is on the same clock the frames use. */
    data class Breath(val sinceNanos: Long) : Subject

    /** A number or a time, such as the wait that is left. */
    data class Number(val text: String) : Subject

    /** The word sabr. */
    data object Word : Subject

    /** An arrow lying in the window. [turn] is in degrees, clockwise from straight ahead. */
    data class Needle(val turn: Float, val isFacing: Boolean) : Subject

    /** One arch for each layer of protection, on the page of the guard. */
    data object Arches : Subject

    data object Doorway : Subject

    data object Moon : Subject
}

/** The next prayer's time, and where each of the day's times stands between the first and the last. */
data class SunPath(val time: String, val places: List<Float>, val next: Int)

/** How many places there are to go to. */
const val PLACES = 5

/** Everything the window shows. The app replaces it whenever something changes; the window moves there by itself. */
data class Scene(
    val light: Light = Light.FAJR,
    val material: Material? = null,
    val subject: Subject = Subject.Places,
    /** False when animations are switched off: every change is then made at once and nothing drifts. */
    val moves: Boolean = true,
    /** False to save power: changes still move, but the air stands still between them. */
    val drifts: Boolean = true,
    val isOn: Boolean = true,
    /** How far the finger has held the way to turning focus off, from 0 to 1. */
    val held: Float = 0f,
    val day: String = "",
    val stars: Int = 0,
    val layers: List<Boolean> = emptyList(),
    val sun: SunPath? = null,
    val beads: String = "0",
    /** How many beads of this round have been counted. They stay lit until the round is over. */
    val beadsLit: Int = 0,
    /** How much of the Qur'an has been read in this round, from 0 to 1. The leaves of the book lie accordingly. */
    val read: Float = 0f,
    /** How many beads have moved along the string since the app opened. */
    val beadSteps: Int = 0,
    /** Counts up each time the number should spin, or the object should jump a little. */
    val spins: Int = 0,
    val nudges: Int = 0,
    /** What has fallen on the glass. Its rings bend everything that is seen. */
    val drops: List<Drop> = emptyList(),
    val place: ScenePlace = ScenePlace(),
    val tiltX: Float = 0f,
    val tiltY: Float = 0f,
    /** The number moves up and makes room for the sheet where the light is chosen. */
    val isLookOpen: Boolean = false,
    /** Radius of the phone's own corners, in dp. */
    val corner: Float = 34f,
)

/** Where the user is, in dp and in pages. */
data class ScenePlace(
    /** 0 is Home, 4 is Heart; between them while a finger swipes. */
    val page: Float = 0f,
    val isRightToLeft: Boolean = false,
    /** How far the page has been scrolled up. */
    val scroll: Float = 0f,
    /** Height of the part of the page that is left free for the object. */
    val stage: Float = 460f,
    /** What the object must stay below, for a page that has something of its own at the top. */
    val top: Float = 0f,
    /** Where the top of the horizon is, or null when it is not shown. */
    val horizon: Float? = null,
) {
    /** Where the middle of the object is before the page is scrolled. */
    val middle: Float get() = mix(top, stage, 0.545f)
}
