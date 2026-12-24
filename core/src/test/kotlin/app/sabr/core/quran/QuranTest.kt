package app.sabr.core.quran

import app.sabr.core.search.Topics
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class QuranTest {

    private val quran = Quran(asset("uthmani.txt"), asset("divisions.tsv"))

    @Test
    fun `every sura follows the one before it and none has a gap`() {
        assertEquals(114, quran.suras.size)
        assertEquals(Quran.AYAHS, quran.suras.last().last)
        quran.suras.zipWithNext { sura, next -> assertEquals(sura.last + 1, next.first) }
    }

    @Test
    fun `the pages and the thirty parts hold every ayah exactly once`() {
        assertEquals((1..Quran.AYAHS).toList(), (1..Quran.PAGES).flatMap(quran::ayahsOfPage))
        assertEquals((1..Quran.PAGES).toList(), (1..Quran.PARTS).flatMap(quran::pagesOfJuz))
        (1..Quran.PAGES).forEach { page -> assertTrue(quran.ayahsOfPage(page).all { quran.page(it) == page }) }
    }

    @Test
    fun `well known places are where they should be`() {
        assertEquals(262, quran.ayah("2:255"))
        assertEquals("2:255", quran.reference(262))
        assertEquals(42, quran.page(262))
        assertEquals(3, quran.juz(262))
        assertEquals(293, quran.page(quran.number(18, 1)))
        assertEquals(604, quran.page(Quran.AYAHS))
        assertEquals(30, quran.juz(quran.number(78, 1)))
        assertTrue(quran.isProstration(quran.number(96, 19)))
        assertNull(quran.ayah("2:287"))
        assertNull(quran.ayah("115:1"))
    }

    @Test
    fun `an ayah and its opening together are the published text, sign for sign`() {
        val published = asset("uthmani.txt").lines().filter { it.firstOrNull()?.isDigit() == true }
        published.forEachIndexed { index, line ->
            val ayah = index + 1
            val shown = listOfNotNull(quran.opening(ayah), quran.words(ayah)).joinToString(" ")
            assertEquals(line, quran.reference(ayah).replace(':', '|') + "|" + shown)
        }
    }

    @Test
    fun `a list ends an ayah only where the reader may pause`() {
        for (ayah in 1..Quran.AYAHS) {
            val whole = quran.words(ayah)
            val shown = quran.beginning(ayah)
            if (shown == whole) continue
            val kept = shown.removeSuffix(" …")
            assertTrue("$ayah was changed", whole.startsWith("$kept "))
            assertTrue("$ayah is broken off", kept.last() in "\u06D8\u06D6\u06DA\u06D7")
        }
        assertTrue(quran.beginning(262).endsWith(quran.words(262).split(' ')[13] + " …"))
    }

    @Test
    fun `every sura but two begins with the name of Allah on its own line`() {
        val openings = quran.suras.filter { quran.opening(it.first) != null }
        assertEquals((1..114).toList() - listOf(1, 9), openings.map { it.number })
        val letters = openings.map { sura -> quran.opening(sura.first)!!.filter { it.isLetter() } }.toSet()
        assertEquals(1, letters.size)
        assertEquals(quran.words(1).filter { it.isLetter() }, letters.single())
    }

    @Test
    fun `the translations in the app are whole`() {
        listOf("english_saheeh", "urdu_junagarhi", "arabic_moyassar").forEach { key ->
            val translation = Translation.read(asset("$key.csv"))
            assertNotNull(key, translation)
            assertEquals(Quran.AYAHS, translation!!.texts.size)
        }
    }

    @Test
    fun `a translation that was cut off on the way is not used`() {
        val whole = asset("english_saheeh.csv")
        assertNull(Translation.read(whole.take(whole.length / 2)))
        assertNull(Translation.read(whole.lines().filterNot { it.startsWith("300,") }.joinToString("\n")))
        assertNull(Translation.read("<html>Service unavailable</html>"))
    }

    @Test
    fun `the notes of the translator stay with their ayah`() {
        val rows = Csv.rows("1,1,1,\"He said, \"\"Be\"\"\",\"[1] one\ntwo\"\r\n2,1,2,plain,\n").toList()
        assertEquals(listOf("1", "1", "1", "He said, \"Be\"", "[1] one\ntwo"), rows[0])
        assertEquals(listOf("2", "1", "2", "plain", ""), rows[1])
    }

    @Test
    fun `the list of translations has the three in the app and many more`() {
        val list = TranslationInfo.list(asset("translations.tsv"))
        assertTrue(list.size > 70)
        assertTrue(list.map { it.key }.containsAll(listOf("english_saheeh", "urdu_junagarhi", "arabic_moyassar")))
        assertTrue(list.single { it.key == "urdu_junagarhi" }.isRightToLeft)
        assertFalse(list.single { it.key == "english_saheeh" }.isRightToLeft)
    }

    @Test
    fun `a sura is found however its name is spelled`() {
        val spellings = mapOf(
            "yasin" to 36, "Yaseen" to 36, "surah kahf" to 18, "al kahf" to 18, "mulk" to 67, "baqara" to 2,
            "Baqarah" to 2, "rehman" to 55, "ar-rahman" to 55, "waqia" to 56, "ikhlas" to 112, "الكهف" to 18,
            "سورة يس" to 36, "كهف" to 18, "کہف" to 18, "36" to 36, "yusuf" to 12, "noor" to 24, "nur" to 24, "duha" to 93,
        )
        val missing = spellings.filter { (name, number) -> quran.surasNamed(name).none { it.number == number } }
        assertEquals(emptyMap<String, Int>(), missing)
        assertEquals(114, quran.surasNamed(" ").size)
        assertEquals(emptyList<Sura>(), quran.surasNamed("zzzzz"))
    }

    @Test
    fun `an ayah is found by its place, its words and its meaning`() {
        val meanings = Translation.read(asset("english_saheeh.csv"))!!.texts
        val search = QuranSearch(quran, asset("clean.txt"), meanings, Topics(emptyList()))
        fun first(question: String) = search.ayahs(question).take(5).map(quran::reference)
        assertEquals(listOf("2:255"), first("2:255"))
        assertTrue("94:6" in first("with hardship comes ease"))
        assertTrue("94:6" in first("ان مع العسر يسرا"))
        assertTrue("13:28" in first("hearts are assured by the remembrance"))
        assertTrue("2:255" in first("كرسيه السماوات"))
        assertEquals(emptyList<String>(), first("xylophone"))
    }

    private fun asset(name: String) = File("../app/src/main/assets/quran/$name").readText()
}
