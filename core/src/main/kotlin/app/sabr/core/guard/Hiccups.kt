package app.sabr.core.guard

/**
 * Android sometimes fails to show Sabr the screen for a moment. What is covered then stays covered and
 * Sabr looks again soon, so that a hiccup never shows a picture. Only when it keeps failing is there
 * nothing left to go by, and a cover that may no longer fit is taken away.
 */
class Hiccups(private val patience: Int = PATIENCE) {
    private var inARow = 0

    /** Counts one more failed look. True while it is still taken for a hiccup. */
    fun isPassing(): Boolean {
        inARow = (inARow + 1).coerceAtMost(patience + 1)
        return inARow <= patience
    }

    fun end() {
        inARow = 0
    }

    private companion object {
        const val PATIENCE = 5
    }
}
