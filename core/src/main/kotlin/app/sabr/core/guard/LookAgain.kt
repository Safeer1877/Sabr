package app.sabr.core.guard

/**
 * A busy phone says that a page has opened and still shows the page before it. If the new one then stands
 * still, nothing else is said. So Sabr looks a few more times after every new page, and then rests.
 */
object LookAgain {
    private val times = listOf(500L, 1_500L, 4_000L, 9_000L)

    /** How long until the next look, or null if enough time has passed since the page opened. */
    fun after(sinceNewPage: Long): Long? = times.firstOrNull { it > sinceNewPage }?.minus(sinceNewPage)
}
