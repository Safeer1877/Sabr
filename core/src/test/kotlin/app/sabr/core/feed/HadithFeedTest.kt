package app.sabr.core.feed

import app.sabr.core.hadith.Hadiths
import app.sabr.core.search.Topics
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import kotlin.random.Random

class HadithFeedTest {

    private val topics = Topics.read(asset("topics.tsv"))
    private val subjects = Subjects(asset("subjects.tsv"), topics)
    private val feeds = listOf("en", "ar", "ur").associateWith {
        HadithFeed(Hadiths(asset("$it.tsv"), topics), topics, subjects)
    }
    private val feed = feeds.getValue("en")

    private fun forYou(taste: HadithTaste, luck: Int = 1, before: Set<Int> = emptySet(), count: Int = HadithFeed.PART) =
        feed.forYou(taste, emptyList(), before, count, Random(luck))

    @Test
    fun `every need has enough to read in every language`() {
        assertTrue(topics.all.all { it.key in subjects.all })
        feeds.forEach { (language, feed) ->
            subjects.all.forEach { need ->
                val cards = feed.forNeeds(setOf(need), HadithTaste(), emptySet(), HadithFeed.PART)
                assertTrue("$language $need ${cards.size}", cards.size >= 3)
                assertEquals(cards.size, cards.distinctBy { it.id }.size)
            }
        }
    }

    @Test
    fun `several needs take turns, and what was chosen by hand comes first`() {
        val cards = feed.forNeeds(setOf("patience", "money"), HadithTaste(), emptySet(), 6)
        assertEquals(listOf("patience", "money", "patience", "money", "patience", "money"), cards.map { it.subject })
        assertTrue(cards.all { card -> topics.all.any { card.id in it.hadiths } })
        val next = feed.forNeeds(setOf("patience", "money"), HadithTaste(), cards.map { it.id }.toSet(), 6)
        assertTrue(next.none { it in cards })
    }

    @Test
    fun `what only has the words of a need comes once the others have run out`() {
        val hadiths = Hadiths(asset("en.tsv"), topics)
        val topic = topics.all.first { it.key == "patience" }
        val came = mutableListOf<Int>()
        do {
            val next = feed.forNeeds(setOf(topic.key), HadithTaste(), came.toSet(), HadithFeed.PART)
            came += next.map { it.id }
        } while (next.isNotEmpty())
        assertEquals(came.distinct(), came)
        val isSure = came.map { it in topic.hadiths || topic.key in feed.subjectsOf(it) }
        assertEquals(isSure.sortedDescending(), isSure)
        assertTrue(false in isSure)
        val byWord = hadiths.find(
            topic.words.first(),
        ).filter { it.text.length <= HadithFeed.LONGEST && subjects.isForAll(it) }
        assertTrue(came.containsAll(byWord.map { it.id }))
    }

    @Test
    fun `nobody is shown punishments or warfare without having asked`() {
        val hadiths = Hadiths(asset("en.tsv"), topics)
        val shown = (1..60).flatMap { forYou(HadithTaste(), it) }.map { checkNotNull(hadiths[it.id]) }.distinct()
        assertTrue(shown.size > 200)
        val harsh = setOf(224, 226, 227, 230, 556, 558, 403, 581)
        shown.forEach { hadith ->
            assertTrue(
                "$hadith",
                subjects.isByHand(hadith) || hadith.categories.none { it in harsh },
            )
        }
        assertTrue(shown.all { it.text.length <= HadithFeed.LONGEST })
    }

    @Test
    fun `the feed brings more of what is liked, and still other things`() {
        val liked = (1..4).fold(HadithTaste()) { taste, _ -> taste.learn(setOf("parents"), Signal.LIKED, 9) }
        val usual = (1..20).sumOf { luck -> forYou(HadithTaste(), luck).count { "parents" in feed.subjectsOf(it.id) } }
        val now = (1..20).sumOf { luck -> forYou(liked, luck).count { "parents" in feed.subjectsOf(it.id) } }
        assertTrue("$usual $now", now > usual * 3)
        val other = (1..20).map { luck -> forYou(liked, luck).count { "parents" !in feed.subjectsOf(it.id) } }
        assertTrue("$other", other.all { it >= 3 })
    }

    @Test
    fun `less of something means less of it`() {
        val tired = HadithTaste().learn(setOf("paradise"), Signal.NOT_NOW, 9)
        val usual = (1..30).sumOf { luck -> forYou(HadithTaste(), luck).count { "paradise" in feed.subjectsOf(it.id) } }
        val now = (1..30).sumOf { luck -> forYou(tired, luck).count { "paradise" in feed.subjectsOf(it.id) } }
        assertTrue("$usual $now", now < usual / 3)
    }

    @Test
    fun `nothing comes twice, not in one sitting and not on the days after`() {
        var taste = HadithTaste()
        val shown = mutableSetOf<Int>()
        repeat(20) { part ->
            val cards = forYou(taste, part, shown)
            assertEquals(HadithFeed.PART, cards.size)
            assertTrue(cards.none { it.id in shown })
            shown += cards.map { it.id }
            taste = cards.fold(taste) { known, card -> known.see(card.id, 9) }
        }
        assertTrue(forYou(taste, luck = 99).none { it.id in shown })
    }

    @Test
    fun `when everything was seen the feed goes on with what there is`() {
        val all = Hadiths(asset("en.tsv"), topics).all.associate { it.id to 1L }
        assertEquals(HadithFeed.PART, forYou(HadithTaste(seen = all)).size)
    }

    @Test
    fun `what was learned fades, and is never without end`() {
        val much = (1..50).fold(HadithTaste()) { taste, _ -> taste.learn(setOf("dhikr"), Signal.KEPT, 9) }
        assertEquals(HadithTaste.STRONGEST, much.weights.getValue("dhikr"), 0f)
        val later = much.learn(setOf("prayer"), Signal.LIKED, 9 + 60)
        assertTrue(later.weights.getValue("dhikr") < 1.2f)
        assertEquals(listOf("prayer", "dhikr"), HadithTaste().learn(setOf("prayer"), Signal.LIKED, 1).dearest + "dhikr")
    }

    @Test
    fun `without leave the feed learns nothing, and it can forget everything but the hearts`() {
        val still = HadithTaste(isLearning = false).learn(setOf("prayer"), Signal.LIKED, 9).toggleLike(4)
        assertTrue(still.weights.isEmpty())
        assertEquals(setOf(4), still.liked)
        val known = HadithTaste().learn(setOf("prayer"), Signal.LIKED, 9).see(5, 9).toggleLike(4)
        assertEquals(HadithTaste(liked = setOf(4)), known.forget())
        assertFalse(4 in known.toggleLike(4).liked)
    }

    @Test
    fun `everything is read back as it was written`() {
        val taste = HadithTaste().learn(
            setOf("prayer", "heart"),
            Signal.LIKED,
            9,
        ).learn(setOf("time"), Signal.PASSED, 12)
            .see(5, 9).see(6, 9).see(7, 12).toggleLike(5).toggleLike(6).copy(isLearning = false)
        assertEquals(taste, HadithTaste.decode(taste.encode()))
        assertEquals(HadithTaste(), HadithTaste.decode(HadithTaste().encode()))
        assertEquals(taste, HadithTaste.decode(taste.encode() + "W prayer\nS x 1\n"))
        assertNull(HadithTaste.decode("something else"))
    }

    private fun asset(name: String) = File("../app/src/main/assets/hadith/$name").readText()
}
