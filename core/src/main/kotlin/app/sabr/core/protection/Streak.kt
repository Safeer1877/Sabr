package app.sabr.core.protection

object Streak {
    internal const val MILLIS_PER_DAY = 86_400_000L

    fun dayNumber(protectedSinceEpochMillis: Long, nowEpochMillis: Long): Int =
        ((nowEpochMillis - protectedSinceEpochMillis).coerceAtLeast(0) / MILLIS_PER_DAY).toInt() + 1
}
