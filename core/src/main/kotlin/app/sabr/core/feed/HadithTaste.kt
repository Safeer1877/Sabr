package app.sabr.core.feed

/** What the user did with a card, and how much it says about what they are looking for. */
enum class Signal(val weight: Float) {
    LIKED(weight = 1f),
    KEPT(weight = 1.2f),
    SHARED(weight = 1.2f),

    /** The reader chose this need themselves. Nothing else says so plainly what they are looking for. */
    CHOSEN(weight = 0.8f),

    /** The explanation was opened. */
    OPENED(weight = 0.5f),

    /** It was on the screen for as long as it takes to read. */
    READ(weight = 0.25f),
    PASSED(weight = -0.12f),
    NOT_NOW(weight = -1.5f),
}

/**
 * What the feed has learned about one reader. It is kept on the phone only, the reader can see it, and it
 * can be forgotten at once. What was learned long ago fades, so that nobody is held to what they were.
 */
data class HadithTaste(
    /** How much each subject is wanted: more than 0 for more of it, less than 0 for less. */
    val weights: Map<String, Float> = emptyMap(),
    /** The hadiths that were on the screen, and on which day last. */
    val seen: Map<Int, Long> = emptyMap(),
    val liked: Set<Int> = emptySet(),
    /** Whether the feed may learn at all. */
    val isLearning: Boolean = true,
    /** The day up to which what was learned has faded. */
    val day: Long = 0,
) {
    /** What the reader likes most, the dearest first. */
    val dearest: List<String>
        get() = weights.filterValues { it >= NOTICED }.entries.sortedByDescending { it.value }.map { it.key }

    fun learn(subjects: Set<String>, signal: Signal, today: Long): HadithTaste {
        if (!isLearning || subjects.isEmpty()) return this
        val each = signal.weight / subjects.size.coerceAtMost(MOST_SHARED)
        val faded = fade(today)
        return faded.copy(
            weights = faded.weights +
                subjects.associateWith { ((faded.weights[it] ?: 0f) + each).coerceIn(-STRONGEST, STRONGEST) },
        )
    }

    fun see(id: Int, today: Long): HadithTaste {
        val next = seen - id + (id to today)
        return copy(
            seen = if (next.size > MOST_SEEN) {
                next.keys.drop(
                    next.size - MOST_SEEN,
                ).associateWith(next::getValue)
            } else {
                next
            },
        )
    }

    /** The heart is the reader's own mark, so it is kept even when the feed does not learn. */
    fun toggleLike(id: Int): HadithTaste = copy(liked = if (id in liked) liked - id else liked + id)

    /** Forgets what was learned and what was seen. The hearts stay, because the user gave them. */
    fun forget(): HadithTaste = HadithTaste(liked = liked, isLearning = isLearning)

    private fun fade(today: Long): HadithTaste {
        val days = today - day
        if (day == 0L || days <= 0) return copy(day = maxOf(day, today))
        var rest = 1f
        repeat(days.coerceAtMost(LONGEST_FADE).toInt()) { rest *= EACH_DAY }
        return copy(weights = weights.mapValues { it.value * rest }.filterValues { it !in -TRACE..TRACE }, day = today)
    }

    /** This and [other] as one, such as after a change of phones. What was learned here counts more. */
    fun joined(other: HadithTaste): HadithTaste = HadithTaste(
        weights = other.weights + weights,
        seen = (other.seen.keys + seen.keys).associateWith { maxOf(other.seen[it] ?: 0, seen[it] ?: 0) }
            .entries.sortedBy { it.value }.takeLast(MOST_SEEN).associate { it.toPair() },
        liked = other.liked + liked,
        isLearning = isLearning && other.isLearning,
        day = maxOf(day, other.day),
    )

    fun encode(): String = buildString {
        append(VERSION).append('\n')
        append("L ${if (isLearning) 1 else 0} $day\n")
        weights.forEach { (subject, weight) -> append("W $subject $weight\n") }
        if (liked.isNotEmpty()) append("H ").append(liked.joinToString(",")).append('\n')
        seen.entries.groupBy(
            { it.value },
            { it.key },
        ).forEach { (day, ids) -> append("S $day ${ids.joinToString(",")}\n") }
    }

    companion object {
        private const val VERSION = "sabr-taste-1"

        /** A single heart is enough to be shown as something the reader likes. */
        const val NOTICED = 0.4f
        const val STRONGEST = 6f

        /** A hadith about many things says less about each of them, but not nothing. */
        private const val MOST_SHARED = 3
        private const val MOST_SEEN = 1_200
        private const val EACH_DAY = 0.97f
        private const val LONGEST_FADE = 365L
        private const val TRACE = 0.02f

        /** Null for a text that Sabr did not write. A damaged line loses only itself. */
        fun decode(text: String): HadithTaste? {
            val lines = text.lines()
            if (lines.first() != VERSION) return null
            return lines.drop(1).filter { it.isNotEmpty() }.fold(HadithTaste()) { taste, line ->
                runCatching { taste.with(line.split(' ')) }.getOrDefault(taste)
            }
        }

        private fun HadithTaste.with(fields: List<String>): HadithTaste = when (fields[0]) {
            "L" -> copy(isLearning = fields[1] == "1", day = fields[2].toLong())
            "W" -> copy(weights = weights + (fields[1] to fields[2].toFloat().coerceIn(-STRONGEST, STRONGEST)))
            "H" -> copy(liked = liked + fields[1].split(',').map(String::toInt))
            "S" -> copy(seen = seen + fields[2].split(',').associate { it.toInt() to fields[1].toLong() })
            else -> this
        }
    }
}
