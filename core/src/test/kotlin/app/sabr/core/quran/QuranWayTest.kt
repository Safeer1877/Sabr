package app.sabr.core.quran

import app.sabr.core.practice.Practice
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class QuranWayTest {

    private val quran = Quran(asset("uthmani.txt"), asset("divisions.tsv"))
    private val firstPart = quran.pagesOfJuz(1)

    private fun Practice.read(pages: Int, on: Long) = change(on) { copy(pages = this.pages + pages) }

    @Test
    fun `the parts fill with the pages that were read`() {
        val way = QuranWay(quran, Practice(pages = firstPart.toSet() + quran.pagesOfJuz(2).first), today = 9)
        assertEquals(30, way.parts.size)
        assertEquals(Quran.PAGES, way.parts.sumOf { it.size })
        assertTrue(way.parts[0].isDone)
        assertEquals(1, way.parts[1].read)
        assertEquals(1, way.partsDone)
        assertEquals(2, way.current.juz)
    }

    @Test
    fun `the way goes on where the reader stopped, and past a part that is finished`() {
        val inPart30 = quran.number(78, 1)
        assertEquals(30, QuranWay(quran, Practice(lastAyah = inPart30), 9).current.juz)
        val done = Practice(lastAyah = inPart30, pages = quran.pagesOfJuz(30).toSet())
        assertEquals(1, QuranWay(quran, done, 9).current.juz)
    }

    @Test
    fun `the end is reckoned from what was really read, and from the goal before that`() {
        assertNull(QuranWay(quran, Practice(), 9).daysLeft)
        assertEquals(302, QuranWay(quran, Practice(pageGoal = 2), 9).daysLeft)
        val reader = Practice(pageGoal = 20).read(4, on = 9).read(4, on = 8).read(6, on = 7)
        assertEquals(302, QuranWay(quran, reader, 9).daysLeft)
        assertEquals(listOf(0, 0, 0, 0, 6, 4, 4), QuranWay(quran, reader, 9).week)
    }

    @Test
    fun `the goal of the day is told once, when it is reached`() {
        val before = Practice(pageGoal = 2).read(1, on = 9)
        val after = before.read(1, on = 9)
        assertFalse(QuranWay(quran, before, 9).isGoalReached)
        assertEquals(ReadingNews.GoalReached, ReadingNews.between(quran, before, after, 9))
        assertNull(ReadingNews.between(quran, after, after.read(1, on = 9), 9))
        assertNull(ReadingNews.between(quran, Practice(), Practice().read(1, on = 9), 9))
    }

    @Test
    fun `a finished part is greater news than the goal, and the whole Qur'an greater than both`() {
        val before = Practice(pages = firstPart.toSet() - firstPart.last, pageGoal = 1)
        val after = before.readPage(firstPart.last, Quran.PAGES).read(1, on = 9)
        assertEquals(ReadingNews.PartDone(1), ReadingNews.between(quran, before, after, 9))
        val last = Practice(pages = (1 until Quran.PAGES).toSet())
        assertEquals(ReadingNews.RoundDone(1), ReadingNews.between(quran, last, last.readPage(604, Quran.PAGES), 9))
    }

    private fun asset(name: String) = File("../app/src/main/assets/quran/$name").readText()
}
