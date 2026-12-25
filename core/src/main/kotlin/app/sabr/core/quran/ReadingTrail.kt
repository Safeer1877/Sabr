package app.sabr.core.quran

import java.util.BitSet

/** A place between two words: [read] words of [ayah] are behind the reader. */
data class WordPlace(val ayah: Int, val read: Int = 0) : Comparable<WordPlace> {
    override fun compareTo(other: WordPlace): Int = compareValuesBy(this, other, { it.ayah }, { it.read })
}

/**
 * Where each word of an ayah ends. A sign that stands alone, such as one that asks for a pause, belongs
 * to the word before it, or to the first word when nothing is before it.
 */
fun wordEnds(ayah: String): List<Int> {
    val ends = mutableListOf<Int>()
    var start = 0
    while (start < ayah.length) {
        val end = ayah.indexOfAny(SPACES, start).let { if (it < 0) ayah.length else it }
        val isWord = (start until end).any { ayah[it].isLetter() }
        when {
            isWord -> ends += end
            ends.isNotEmpty() -> ends[ends.lastIndex] = end
        }
        start = end + 1
    }
    return ends
}

private val SPACES = charArrayOf(' ', '\u00A0')

/**
 * Remembers which words the light really went over, so that a page counts when it was read and not when
 * its last line was tapped. The light may skip a line's worth of words, because a finger is not exact.
 * Whatever lies in a longer jump was not read.
 */
class ReadingTrail(private val quran: Quran) {

    private val seen = HashMap<Int, BitSet>()

    /** The reader comes back to a place they had reached before, so what stands before it on the page was read. */
    fun resume(at: WordPlace) = mark(WordPlace(quran.ayahsOfPage(quran.page(at.ayah)).first), at)

    fun move(from: WordPlace, to: WordPlace) {
        if (to > from && wordsBetween(from, to, LONGEST_STEP + 1) <= LONGEST_STEP) mark(from, to)
    }

    /** The whole [ayah] was heard while the reader followed it. */
    fun hear(ayah: Int) = mark(WordPlace(ayah), WordPlace(ayah, quran.wordsIn(ayah)))

    /** How much of a page was read, from 0 to 1. It is full once nearly all of it and its last word were. */
    fun share(page: Int): Float {
        val words = seen[page] ?: return 0f
        val all = wordsOf(page)
        val isAtEnd = words[all - 1]
        val share = words.cardinality().toFloat() / all
        return if (isAtEnd && share >= ENOUGH) 1f else share.coerceAtMost(ALMOST)
    }

    /** The page is given back, to be read anew. */
    fun clear(page: Int) {
        seen -= page
    }

    private fun mark(from: WordPlace, to: WordPlace) {
        for (ayah in from.ayah..to.ayah) {
            val first = if (ayah == from.ayah) from.read else 0
            val last = if (ayah == to.ayah) to.read else quran.wordsIn(ayah)
            if (last <= first) continue
            val page = quran.page(ayah)
            val before = (quran.ayahsOfPage(page).first until ayah).sumOf(quran::wordsIn)
            seen.getOrPut(page, ::BitSet).set(before + first, before + last)
        }
    }

    private fun wordsOf(page: Int): Int = quran.ayahsOfPage(page).sumOf(quran::wordsIn)

    /** Stops counting at [most]. */
    private fun wordsBetween(from: WordPlace, to: WordPlace, most: Int): Int {
        if (from.ayah == to.ayah) return to.read - from.read
        var words = quran.wordsIn(from.ayah) - from.read
        var ayah = from.ayah + 1
        while (ayah < to.ayah && words < most) words += quran.wordsIn(ayah++)
        return words + to.read
    }

    companion object {
        /** About two lines of the mushaf. */
        const val LONGEST_STEP = 24
        const val ENOUGH = 0.8f
        private const val ALMOST = 0.96f
    }
}

/** How fast the light goes on by itself, in words a minute: from someone learning to a fluent reader. */
enum class ReadingPace(val wordsPerMinute: Int) {
    SLOWEST(wordsPerMinute = 30),
    SLOW(wordsPerMinute = 50),
    MIDDLE(wordsPerMinute = 75),
    FAST(wordsPerMinute = 105),
    FASTEST(wordsPerMinute = 150),
    ;

    /** How long the light rests on a word. Long words take longer, and an ayah ends with a breath. */
    fun millisFor(letters: Int, isLast: Boolean): Long {
        val usual = MINUTE / wordsPerMinute
        val weight = (SHORT_WORD + letters / USUAL_LETTERS * (1 - SHORT_WORD)).coerceAtMost(LONGEST_WORD)
        return (usual * (weight + if (isLast) 1f else 0f)).toLong()
    }

    private companion object {
        const val MINUTE = 60_000f
        const val USUAL_LETTERS = 4.2f
        const val SHORT_WORD = 0.35f
        const val LONGEST_WORD = 2.2f
    }
}
