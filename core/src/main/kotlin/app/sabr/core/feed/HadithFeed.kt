package app.sabr.core.feed

import app.sabr.core.hadith.Hadith
import app.sabr.core.hadith.Hadiths
import app.sabr.core.search.Topics
import kotlin.math.ln
import kotlin.math.sqrt
import kotlin.random.Random

/** What the hadiths are about: chosen by hand for a need, or by the subject the publisher put them under. */
class Subjects(text: String, topics: Topics) {

    private val byCategory = HashMap<Int, MutableList<String>>()
    private val byHand = HashMap<Int, MutableList<String>>()
    private val apart: Set<Int>

    /** Every need there is, in the order of the list. */
    val all: List<String>

    init {
        val lines = text.lineSequence().filter { it.isNotBlank() && !it.startsWith("#") }
            .map { it.split('\t') }
            .associate { (key, numbers) -> key to numbers.split(',').filter(String::isNotBlank).map(String::toInt) }
        apart = lines.getValue(APART).toSet()
        all = (lines - APART).keys.toList()
        (lines - APART).forEach { (key, numbers) -> numbers.forEach { byCategory.getOrPut(it, ::ArrayList) += key } }
        topics.all.forEach { topic -> topic.hadiths.forEach { byHand.getOrPut(it, ::ArrayList) += topic.key } }
    }

    fun isByHand(hadith: Hadith): Boolean = hadith.id in byHand

    /** What [hadith] is about, the surest first. */
    fun of(hadith: Hadith): Set<String> =
        byHand[hadith.id].orEmpty().toSet() + hadith.categories.flatMap { byCategory[it].orEmpty() }

    /** Whether it can be shown to someone who did not ask for it. */
    fun isForAll(hadith: Hadith): Boolean = isByHand(hadith) || hadith.categories.none { it in apart }

    private companion object {
        const val APART = "apart"
    }
}

/** One card of the feed. [subject] is what it was chosen for. */
data class FeedCard(val id: Int, val subject: String)

/**
 * Puts hadiths together for one reader: those that fit what they asked for, or what they liked before.
 * There is always something else among them, so that the feed never closes in on a single subject.
 */
class HadithFeed(private val hadiths: Hadiths, private val topics: Topics, val subjects: Subjects) {

    private class Entry(val hadith: Hadith, val subjects: Set<String>, val isByHand: Boolean)

    private val entries: Map<Int, Entry> = hadiths.all.filter(subjects::isForAll)
        .map { Entry(it, subjects.of(it), subjects.isByHand(it)) }
        .associateBy { it.hadith.id }

    /** Those that say something to anyone, and can be read on one card. */
    private val open = entries.values.filter { it.subjects.isNotEmpty() && it.hadith.text.length <= LONGEST }

    fun subjectsOf(id: Int): Set<String> = entries[id]?.subjects.orEmpty()

    /** The next cards for those who chose [needs], each need in its turn. [before] are the cards they have had. */
    fun forNeeds(needs: Set<String>, taste: HadithTaste, before: Set<Int>, count: Int): List<FeedCard> {
        val rows = needs.map { need -> need to fitting(need, taste).iterator() }
        val taken = before.toMutableSet()
        val cards = mutableListOf<FeedCard>()
        var isFound = true
        while (cards.size < count && isFound) {
            isFound = false
            rows.forEach { (need, row) ->
                val next = row.nextNotIn(taken) ?: return@forEach
                isFound = true
                taken += next.id
                cards += FeedCard(next.id, need)
            }
        }
        return cards.take(count)
    }

    /**
     * The hadiths for one need: first the new ones, then those the reader has had on other days. What was
     * chosen by hand comes first, then what the publisher put under it, then what has its words. To look for
     * the words every hadith has to be read once, so that waits until the others have run out.
     */
    private fun fitting(need: String, taste: HadithTaste): Sequence<Hadith> = sequence {
        val topic = topics.all.find { it.key == need }
        val byHand = topic?.hadiths.orEmpty().mapNotNull(hadiths::get)
        val bySubject = open.filter { need in it.subjects }.map { it.hadith }.sortedBy { it.text.length }
        val (known, new) = (byHand + bySubject).filter { it.id in entries }.partition { it.id in taste.seen }
        yieldAll(new)
        val byWord = topic?.let { hadiths.find(it.words.first()) }.orEmpty()
        val (knownByWord, newByWord) = byWord.filter { it.text.length <= LONGEST && it.id in entries }
            .partition { it.id in taste.seen }
        yieldAll(newByWord + known + knownByWord)
    }

    private fun Iterator<Hadith>.nextNotIn(taken: Set<Int>): Hadith? {
        while (hasNext()) next().let { if (it.id !in taken) return it }
        return null
    }

    /** The next cards for this reader. [helpful] are subjects that fit what their own notes say is hard. */
    fun forYou(
        taste: HadithTaste,
        helpful: List<String>,
        before: Set<Int>,
        count: Int,
        chance: Random,
    ): List<FeedCard> {
        val fresh = open.filter { it.hadith.id !in before && it.hadith.id !in taste.seen }
        val pool = if (fresh.size >= count * ROOM) fresh else open.filter { it.hadith.id !in before }
        val scored = pool.map { entry -> entry to score(entry, taste, helpful) + luck(chance) }
            .sortedByDescending { it.second }
            .toMutableList()
        val cards = mutableListOf<FeedCard>()
        while (cards.size < count && scored.isNotEmpty()) {
            val last = cards.takeLast(APART_BY).map { it.subject }
            val isOther = cards.size % OTHER_EACH == OTHER_EACH - 1
            val next = scored.asSequence().take(LOOK_AT)
                .maxByOrNull { (entry, score) ->
                    val known = entry.subjects.count { (taste.weights[it] ?: 0f) >= HadithTaste.NOTICED }
                    score - REPEATS * last.count { it in entry.subjects } - if (isOther) KNOWN * known else 0f
                } ?: break
            scored -= next
            cards += FeedCard(next.first.hadith.id, nameOf(next.first, taste, last))
        }
        return cards
    }

    private fun score(entry: Entry, taste: HadithTaste, helpful: List<String>): Float {
        val wanted = entry.subjects.sumOf { (taste.weights[it] ?: 0f).toDouble() } / sqrt(entry.subjects.size.toDouble())
        val helps = if (entry.subjects.any { it in helpful }) HELPS else 0f
        return wanted.toFloat() + helps + if (entry.isByHand) BY_HAND else 0f
    }

    /** What the card says it is about: what this reader likes most of it, but not the same as on the last cards. */
    private fun nameOf(entry: Entry, taste: HadithTaste, last: List<String>): String =
        entry.subjects.maxBy { (taste.weights[it] ?: 0f) - if (it in last) REPEATS else 0f }

    /** Large luck is rare, so that what fits stays in front and still never comes in the same order. */
    private fun luck(chance: Random): Float =
        (-ln(-ln(chance.nextDouble(SMALLEST, 1 - SMALLEST)))).toFloat() * LUCK

    companion object {
        /** How many cards come before the feed rests and asks whether to go on. */
        const val PART = 12
        const val LONGEST = 700
        private const val ROOM = 4
        private const val APART_BY = 3
        private const val OTHER_EACH = 4
        private const val LOOK_AT = 240
        private const val REPEATS = 1.6f
        private const val KNOWN = 4f
        private const val HELPS = 0.8f
        private const val BY_HAND = 0.7f
        private const val LUCK = 0.75f
        private const val SMALLEST = 1e-6
    }
}
