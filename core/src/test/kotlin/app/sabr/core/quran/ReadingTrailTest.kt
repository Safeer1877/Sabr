package app.sabr.core.quran

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class ReadingTrailTest {

    private val quran = Quran(asset("uthmani.txt"), asset("divisions.tsv"))

    private fun ReadingTrail.read(from: WordPlace, to: WordPlace) {
        var at = from
        while (at < to) {
            val next = if (at.read < quran.wordsIn(at.ayah)) at.copy(read = at.read + 1) else WordPlace(at.ayah + 1, 1)
            move(at, next)
            at = next
        }
    }

    private fun end(ayah: Int) = WordPlace(ayah, quran.wordsIn(ayah))

    @Test
    fun `every word of the Qur'an ends where its letters end, and no sign stands alone`() {
        (1..Quran.AYAHS).forEach { ayah ->
            val words = quran.words(ayah)
            val ends = wordEnds(words)
            assertEquals("ayah $ayah", words.length, ends.last())
            ends.fold(0) { start, end ->
                assertTrue("ayah $ayah", words.substring(start, end).any { it.isLetter() })
                end
            }
        }
    }

    @Test
    fun `a sign belongs to the word it follows, and one at the start to the first word`() {
        assertEquals(listOf(3, 9), wordEnds("ابت ثجح ۖ"))
        assertEquals(listOf(5, 9), wordEnds("۞ ابت ثجح"))
        assertEquals(listOf(3, 7), wordEnds("ابت\u00A0ثجح"))
    }

    @Test
    fun `a page counts once its words were gone over to the end`() {
        val trail = ReadingTrail(quran)
        val ayahs = quran.ayahsOfPage(3)
        trail.read(WordPlace(ayahs.first), end(ayahs.last - 1))
        assertTrue(trail.share(3) in 0.5f..0.97f)
        trail.read(end(ayahs.last - 1), end(ayahs.last))
        assertEquals(1f, trail.share(3), 0f)
        assertEquals(0f, trail.share(4), 0f)
    }

    @Test
    fun `a jump to the last word is not reading, but a finger that skips a word is`() {
        val ayahs = quran.ayahsOfPage(3)
        val jumped = ReadingTrail(quran)
        jumped.move(WordPlace(ayahs.first), end(ayahs.last))
        assertEquals(0f, jumped.share(3), 0f)

        val quick = ReadingTrail(quran)
        ayahs.forEach { ayah ->
            var at = WordPlace(ayah)
            while (at < end(ayah)) {
                val next = at.copy(read = (at.read + 3).coerceAtMost(quran.wordsIn(ayah)))
                quick.move(at, next)
                at = next
            }
        }
        assertEquals(1f, quick.share(3), 0f)
    }

    @Test
    fun `going back does not take anything away, and a page can be given back`() {
        val trail = ReadingTrail(quran)
        val ayahs = quran.ayahsOfPage(3)
        trail.read(WordPlace(ayahs.first), end(ayahs.last))
        trail.move(end(ayahs.last), WordPlace(ayahs.first))
        assertEquals(1f, trail.share(3), 0f)
        trail.clear(3)
        assertEquals(0f, trail.share(3), 0f)
    }

    @Test
    fun `who comes back to the middle of a page has read what stands before it`() {
        val trail = ReadingTrail(quran)
        val ayahs = quran.ayahsOfPage(3)
        val middle = WordPlace(ayahs.first + ayahs.count() / 2)
        trail.resume(middle)
        assertTrue(trail.share(3) > 0.2f)
        trail.read(middle, end(ayahs.last))
        assertEquals(1f, trail.share(3), 0f)
    }

    @Test
    fun `what was heard to its end counts like what was read`() {
        val trail = ReadingTrail(quran)
        quran.ayahsOfPage(604).forEach(trail::hear)
        assertEquals(1f, trail.share(604), 0f)
    }

    @Test
    fun `the light goes about as fast as it says, and rests at the end of an ayah`() {
        val ayahs = 1..500
        ReadingPace.entries.forEach { pace ->
            var millis = 0L
            var words = 0
            ayahs.forEach { ayah ->
                val text = quran.words(ayah)
                val ends = wordEnds(text)
                ends.forEachIndexed { index, end ->
                    val letters = text.substring(if (index == 0) 0 else ends[index - 1], end).count { it.isLetter() }
                    millis += pace.millisFor(letters, index == ends.lastIndex)
                    words++
                }
            }
            val real = words * 60_000f / millis
            assertTrue("$pace: $real", real in pace.wordsPerMinute * 0.8f..pace.wordsPerMinute * 1.1f)
        }
        assertTrue(ReadingPace.MIDDLE.millisFor(4, isLast = true) > ReadingPace.MIDDLE.millisFor(4, isLast = false))
    }

    private fun asset(name: String) = File("../app/src/main/assets/quran/$name").readText()
}
