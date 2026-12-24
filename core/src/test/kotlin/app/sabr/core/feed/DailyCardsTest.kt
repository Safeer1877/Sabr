package app.sabr.core.feed

import app.sabr.core.hadith.Hadiths
import app.sabr.core.journey.Trigger
import app.sabr.core.quran.Quran
import app.sabr.core.search.Topics
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class DailyCardsTest {
    private val assets = File("../app/src/main/assets")
    private val topics = Topics.read(File(assets, "hadith/topics.tsv").readText())
    private val quran = Quran(
        File(assets, "quran/uthmani.txt").readText(),
        File(assets, "quran/divisions.tsv").readText(),
    )
    private val hadiths = Hadiths(File(assets, "hadith/en.tsv").readText(), topics)

    private fun cards(day: Long, hardest: Trigger? = null) = DailyCards.of(day, hardest, topics, quran, hadiths)

    @Test
    fun `every day has its seven different cards, for every kind of day`() {
        for (day in 20_000L..20_400L) {
            for (hardest in Trigger.entries + null) {
                val cards = cards(day, hardest)
                assertEquals("day $day, $hardest", DailyCards.COUNT, cards.distinct().size)
                cards.filterIsInstance<Card.OfHadith>().forEach { assertNotNull(hadiths[it.id]) }
            }
        }
    }

    @Test
    fun `the same day always has the same cards, and the next day has others`() {
        assertEquals(cards(20_000), cards(20_000))
        assertTrue((20_000L..20_100L).count { cards(it) == cards(it + 1) } == 0)
    }

    @Test
    fun `whoever finds it hardest alone gets words about it every day`() {
        val fitting = topics.all.filter { it.key in setOf("loneliness", "desire", "trust") }
        val ayahs = fitting.flatMap { it.ayahs }.mapNotNull(quran::ayah).toSet()
        val sayings = fitting.flatMap { it.hadiths }.toSet()
        for (day in 20_000L..20_060L) {
            val first = when (val card = cards(day, Trigger.ALONE).first()) {
                is Card.Ayah -> card.number in ayahs
                is Card.OfHadith -> card.id in sayings
            }
            assertTrue("day $day", first)
        }
    }
}
