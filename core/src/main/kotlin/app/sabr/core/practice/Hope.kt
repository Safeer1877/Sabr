package app.sabr.core.practice

/** What someone hopes for from Sabr. Each answer sets something up, so that nobody has to look for it. */
enum class Hope { PRAYER, QURAN, DHIKR }

/** Sets up what was hoped for. The prayer times need only a city. */
fun Practice.hopingFor(hopes: Set<Hope>): Practice {
    val withPages = if (Hope.QURAN in hopes) {
        copy(pageGoal = maxOf(pageGoal, 1), habits = habits.hope(Step.PAGES))
    } else {
        this
    }
    if (Hope.DHIKR !in hopes) return withPages
    return withPages.copy(habits = withPages.habits.hope(Step.MORNING).hope(Step.EVENING))
}
