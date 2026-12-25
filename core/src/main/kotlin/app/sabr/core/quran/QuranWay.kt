package app.sabr.core.quran

import app.sabr.core.practice.Practice

/** One of the thirty parts, and how much of it has been read in this round. */
data class WayPart(val juz: Int, val pages: IntRange, val read: Int) {
    val size: Int get() = pages.count()
    val share: Float get() = read.toFloat() / size
    val isDone: Boolean get() = read == size
}

/** How far someone is on their way through the Qur'an. Everything here is worked out from what they read. */
class QuranWay(quran: Quran, private val practice: Practice, private val today: Long) {

    val parts: List<WayPart> = (1..Quran.PARTS).map { juz ->
        val pages = quran.pagesOfJuz(juz)
        WayPart(juz, pages, pages.count { it in practice.pages })
    }

    val pagesRead: Int = practice.pages.size
    val partsDone: Int = parts.count { it.isDone }

    /** The part the reader is in: where they stopped, unless that one is finished. */
    val current: WayPart = parts[if (practice.lastAyah > 0) quran.juz(practice.lastAyah) - 1 else 0]
        .takeUnless { it.isDone } ?: parts.firstOrNull { !it.isDone } ?: parts.last()

    val goal: Int get() = practice.pageGoal
    val pagesToday: Int = practice.on(today).pages
    val isGoalReached: Boolean get() = goal in 1..pagesToday

    /** The pages of the last seven days, today last. */
    val week: List<Int> = (today - LAST_DAYS + 1..today).map { practice.on(it).pages }

    /**
     * In how many days this round would be finished. It goes by what was really read in the last seven
     * days, and by the goal while there is not enough to go by.
     */
    val daysLeft: Int?
        get() {
            val read = week.sum()
            val perDay = if (week.count { it > 0 } >= ENOUGH_DAYS) read.toFloat() / LAST_DAYS else goal.toFloat()
            if (perDay <= 0f) return null
            return kotlin.math.ceil((Quran.PAGES - pagesRead) / perDay).toInt()
        }

    companion object {
        private const val LAST_DAYS = 7
        private const val ENOUGH_DAYS = 3

        /** Pages a day: from one page to the whole Qur'an in a month. */
        val GOALS = listOf(0, 1, 2, 4, 10, 20)
    }
}

/** Something worth a quiet word when a page is finished. */
sealed interface ReadingNews {
    data object GoalReached : ReadingNews

    data class PartDone(val juz: Int) : ReadingNews

    data class RoundDone(val rounds: Int) : ReadingNews

    companion object {
        /** The greatest of what [after] has that [before] had not. */
        fun between(quran: Quran, before: Practice, after: Practice, today: Long): ReadingNews? {
            if (after.rounds > before.rounds) return RoundDone(after.rounds)
            val was = QuranWay(quran, before, today)
            val now = QuranWay(quran, after, today)
            val part = now.parts.firstOrNull { it.isDone && !was.parts[it.juz - 1].isDone }
            return part?.let { PartDone(it.juz) } ?: GoalReached.takeIf { now.isGoalReached && !was.isGoalReached }
        }
    }
}
