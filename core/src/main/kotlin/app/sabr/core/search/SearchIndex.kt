package app.sabr.core.search

import kotlin.math.ln

/** One word the reader typed, with others that may stand for it and how much each of those counts. */
data class Wish(val words: Map<String, Double>)

/** Finds texts by their words, and puts those that say the most about the question first. */
class SearchIndex(texts: List<String>) {

    /** For each word, the texts it stands in and how often: number, times, number, times. */
    private val places: Map<String, IntArray>
    private val sortedWords: Array<String>
    private val lengths = IntArray(texts.size)
    private val usualLength: Double

    init {
        val found = HashMap<String, MutableList<Int>>()
        texts.forEachIndexed { index, text ->
            val words = Words.of(text)
            lengths[index] = words.size
            words.groupingBy { it }.eachCount().forEach { (word, times) ->
                found.getOrPut(word) { ArrayList(2) }.run {
                    add(index)
                    add(times)
                }
            }
        }
        places = found.mapValues { it.value.toIntArray() }
        sortedWords = places.keys.toTypedArray().apply { sort() }
        usualLength = lengths.average().coerceAtLeast(1.0)
    }

    /**
     * The numbers of the texts that fit, best first. A text that answers more of the [wishes] always comes
     * before one that repeats a single word. The last word may still be half typed.
     */
    fun find(wishes: List<Wish>, isTyping: Boolean = true): List<Int> {
        val scores = DoubleArray(lengths.size)
        val answered = IntArray(lengths.size)
        wishes.forEachIndexed { index, wish ->
            val best = DoubleArray(lengths.size)
            val words = if (isTyping && index == wishes.lastIndex) wish.words + endingsOf(wish) else wish.words
            words.forEach { (word, weight) -> score(word, weight, best) }
            best.forEachIndexed { text, score ->
                if (score > 0) {
                    scores[text] += score
                    answered[text]++
                }
            }
        }
        val most = answered.maxOrNull() ?: 0
        if (most == 0) return emptyList()
        // Of a long question half is enough, or nothing would ever be found.
        val enough = maxOf(1, (most + 1) / 2)
        return scores.indices.filter { answered[it] >= enough }
            .sortedWith(compareByDescending<Int> { answered[it] }.thenByDescending { scores[it] })
    }

    private fun score(word: String, weight: Double, best: DoubleArray) {
        val found = places[word] ?: return
        val rarity = ln(1 + lengths.size / (found.size / 2.0))
        for (at in found.indices step 2) {
            val text = found[at]
            val times = found[at + 1].toDouble()
            val fill = SATURATION * (1 - LENGTH_COUNTS + LENGTH_COUNTS * lengths[text] / usualLength)
            best[text] = maxOf(best[text], weight * rarity * times * (SATURATION + 1) / (times + fill))
        }
    }

    /** What the last word may become once it is written out. */
    private fun endingsOf(wish: Wish): Map<String, Double> {
        val start = wish.words.entries.firstOrNull { it.value == 1.0 }?.key ?: return emptyMap()
        if (start.length < SHORTEST_START) return emptyMap()
        val from = sortedWords.binarySearch(start).let { if (it < 0) -it - 1 else it }
        return sortedWords.drop(from).takeWhile { it.startsWith(start) }.take(MOST_ENDINGS)
            .filter { it != start }.associateWith { HALF_TYPED }
    }

    private companion object {
        const val SATURATION = 1.4
        const val LENGTH_COUNTS = 0.6
        const val SHORTEST_START = 3
        const val MOST_ENDINGS = 24
        const val HALF_TYPED = 0.7
    }
}
