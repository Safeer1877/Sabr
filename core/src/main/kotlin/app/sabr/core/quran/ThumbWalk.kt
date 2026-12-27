package app.sabr.core.quran

import kotlin.math.abs
import kotlin.math.sign

/**
 * Turns the way of a thumb into words. The light does not jump to where the thumb is: it walks there word by
 * word, so that the eye can go with it, and it never has more than about a line before it.
 */
class ThumbWalk(
    /** So far the thumb slides for one word, in the unit the way is given in. */
    private val perWord: Float,
) {
    private var rest = 0f

    /** The words the light still has to go: forward, or back when it is less than nothing. */
    var ahead: Int = 0
        private set

    /** The thumb went [forward], which in Arabic is to the left, or back when it is less than nothing. */
    fun slide(forward: Float) {
        // Whoever turns round wants to go back at once, not first undo the way they came.
        if (forward * rest < 0f) rest = 0f
        if (forward * ahead < 0f) ahead = 0
        rest += forward
        val words = (rest / perWord).toInt()
        rest -= words * perWord
        ahead = (ahead + words).coerceIn(-MOST, MOST)
    }

    /** One word more, for a tap. */
    fun step() {
        ahead = (ahead + 1).coerceIn(-MOST, MOST)
    }

    /** Takes the next word: 1 forward, -1 back, 0 when the light has arrived. */
    fun take(): Int = ahead.sign.also { ahead -= it }

    /** The thumb was lifted. The light finishes what a quick sweep asked for, but it does not run away. */
    fun lift() {
        rest = 0f
        ahead = ahead.coerceIn(-LAST, LAST)
    }

    fun stop() {
        rest = 0f
        ahead = 0
    }

    companion object {
        private const val MOST = 10
        private const val LAST = 5
        private const val SLOWEST = 210L
        private const val FASTEST = 85L

        /** How long the light stays on a word with so many still [ahead]: quicker when the thumb is far on. */
        fun millisFor(ahead: Int): Long =
            (SLOWEST - (abs(ahead) - 1).coerceAtLeast(0) * (SLOWEST - FASTEST) / (MOST / 2)).coerceAtLeast(FASTEST)
    }
}
