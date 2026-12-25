package app.sabr.core.practice

/** What days that are too old to be kept one by one added up to. Nothing the user did is ever lost. */
data class Past(
    val since: Long? = null,
    val days: Int = 0,
    val pages: Int = 0,
    val ayahs: Int = 0,
    val dhikrSeconds: Int = 0,
    val dhikr: Map<String, Int> = emptyMap(),
) {
    fun with(day: PracticeDay): Past = Past(
        since = minOf(since ?: day.day, day.day),
        days = days + 1,
        pages = pages + day.pages,
        ayahs = ayahs + day.ayahs,
        dhikrSeconds = dhikrSeconds + day.dhikrSeconds,
        dhikr = (dhikr.keys + day.dhikr.keys).associateWith { (dhikr[it] ?: 0) + (day.dhikr[it] ?: 0) },
    )
}

/**
 * The time with Sabr from the first day on. It only ever grows. It is the user's own ladder, and there is
 * nobody else on it.
 */
class Story(practice: Practice, private val today: Long) {

    private val whole: Past = practice.days.values.fold(practice.past) { past, day -> past.with(day) }

    /** The first day, and [today] for someone who is new. */
    val since: Long = whole.since ?: today
    val daysCame: Int = whole.days
    val pages: Int = whole.pages
    val dhikr: Int = whole.dhikr.values.sum()

    /** How many whole years, months or days it has been. */
    val daysSince: Int get() = (today - since).toInt().coerceAtLeast(0) + 1

    /** The stations that were reached, the last one first in line to be shown. */
    val reached: List<Int> get() = STATIONS.filter { it <= daysCame }

    /** The next station, or null after the last. */
    val next: Int? get() = STATIONS.firstOrNull { it > daysCame }

    companion object {
        /** Days on which one came by: a week, a month, a year, and up to ten years. */
        val STATIONS = listOf(1, 7, 30, 100, 200, 365, 730, 1_095, 1_825, 3_650)
    }
}
