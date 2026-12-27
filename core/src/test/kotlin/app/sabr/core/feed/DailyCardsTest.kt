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
import kotlin.random.Random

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
    fun `nothing on Home tells what someone fights with, and there is always something`() {
        val own = topics.all.filter { it.key in setOf("desire", "marriage", "alcohol") }
        val ayahs = (own.flatMap { it.ayahs } + "2:187" + "3:135").mapNotNull(quran::ayah).toSet()
        assertTrue(quran.ayah("17:32") in ayahs)
        val sayings = own.flatMap { it.hadiths }.toSet()
        val visits = List(40) { DailyCards.forHome(topics, quran, hadiths, Random(it)) }
        visits.forEach { home ->
            assertTrue(home.size > 100)
            assertTrue(home.none { it is Card.Ayah && it.number in ayahs || it is Card.OfHadith && it.id in sayings })
        }
        assertTrue("every visit has other words", visits.map { it.first() }.distinct().size > 30)
    }

    @Test
    fun `an ayah that only finishes the sentence of others never stands alone`() {
        val parts = listOf("25:70", "103:1", "114:4").mapNotNull(quran::ayah).map(Card::Ayah)
        assertEquals(3, parts.size)
        assertTrue((20_000L..20_400L).none { day -> cards(day).any { it in parts } })
        assertTrue(DailyCards.forHome(topics, quran, hadiths, Random(1)).none { it in parts })
    }

    @Test
    fun `the words that were on Home open first, and never twice`() {
        val today = cards(20_000)
        val onHome = DailyCards.forHome(topics, quran, hadiths, Random(3)).first()
        assertEquals(onHome, DailyCards.after(onHome, today).first())
        assertEquals(DailyCards.COUNT, DailyCards.after(onHome, today).size)
        assertEquals(today.toSet(), DailyCards.after(today[4], today).toSet())
        assertEquals(today, DailyCards.after(null, today))
    }

    @Test
    fun `without notes that ask for it, nobody's day is about desire`() {
        val gaze = quran.ayah("24:30")
        assertTrue((20_000L..20_400L).none { Card.Ayah(gaze ?: 0) in cards(it) })
        assertTrue((20_000L..20_400L).any { Card.Ayah(gaze ?: 0) in cards(it, Trigger.ALONE) })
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
