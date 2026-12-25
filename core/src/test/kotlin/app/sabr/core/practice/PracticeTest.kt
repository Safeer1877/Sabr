package app.sabr.core.practice

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PracticeTest {

    private fun visited(vararg days: Long) = days.fold(Practice()) { practice, day -> practice.visit(day) }

    @Test
    fun `everything is read back as it was written`() {
        val practice = visited(20_000, 20_001)
            .count(20_001, "subhanallah", 33, 40)
            .count(20_001, "astaghfirullah")
            .change(20_001) { copy(hadMorning = true, hadMoment = true, ayahs = 12) }
            .toggleSaved(SavedKind.AYAH, 4_111, 5)
            .toggleSaved(SavedKind.HADITH, 2_962, 6)
            .readPage(1, 604).readPage(604, 604)
            .copy(lastAyah = 255, rounds = 2, beads = BeadPlace(4, 12, isOwn = true))
        assertEquals(practice, Practice.decode(practice.encode()))
        assertEquals(Practice(), Practice.decode(Practice().encode()))
    }

    @Test
    fun `a damaged line loses only itself, and an unknown file is not read`() {
        val text = visited(1, 2).encode() + "D x\nS AYAH\nS NEWS 1 2\nD 9 000 0 0 bad\n"
        assertEquals(setOf(1L, 2L), Practice.decode(text)?.days?.keys)
        assertNull(Practice.decode("something else"))
    }

    @Test
    fun `what an older Sabr wrote is still read, and the new fields are kept`() {
        val old = "sabr-practice-1\nR 262 1 0\nB 0 0 0\nD 5 100 30 12 subhanallah=33\n"
        val practice = checkNotNull(Practice.decode(old))
        assertEquals(262, practice.lastAyah)
        assertEquals(12, practice.on(5).ayahs)
        val now = practice.copy(lastWord = 7, pageGoal = 4).change(5) { copy(pages = 3) }
        assertEquals(now, Practice.decode(now.encode()))
        assertEquals(3, Practice.decode(now.encode())?.on(5)?.pages)
    }

    @Test
    fun `dhikr adds up over the days, and a long rest is not counted as time`() {
        val practice = Practice().count(1, "subhanallah", 1, 2).count(1, "subhanallah", 1, 900).count(2, "subhanallah")
        assertEquals(3, practice.totalOf("subhanallah"))
        assertEquals(2, practice.on(1).dhikrSeconds)
        assertEquals(0, practice.totalOf("allahuakbar"))
    }

    @Test
    fun `visits in a row forgive one missed day in seven`() {
        assertEquals(0, Practice().visitsInARow(10))
        assertEquals(3, visited(8, 9, 10).visitsInARow(10))
        assertEquals("yesterday still counts before today's visit", 2, visited(8, 9).visitsInARow(10))
        assertEquals("one day missed", 4, visited(6, 7, 9, 10).visitsInARow(10))
        assertEquals("two days missed", 2, visited(5, 6, 9, 10).visitsInARow(10))
        assertEquals("missed twice in one week", 3, visited(5, 7, 9, 10).visitsInARow(10))
    }

    @Test
    fun `the week shows today last`() {
        assertEquals(listOf(false, false, false, false, true, false, true), visited(8, 10).week(10))
    }

    @Test
    fun `saving twice takes it away again`() {
        val saved = Practice().toggleSaved(SavedKind.AYAH, 7, 1)
        assertTrue(saved.isSaved(SavedKind.AYAH, 7))
        assertFalse(saved.isSaved(SavedKind.HADITH, 7))
        assertEquals(Practice(), saved.toggleSaved(SavedKind.AYAH, 7, 2))
    }

    @Test
    fun `reading the last page counts the round and begins a new one`() {
        val almost = (1..603).fold(Practice()) { practice, page -> practice.readPage(page, 604) }
        assertEquals(603, almost.readPage(5, 604).pages.size)
        val done = almost.readPage(604, 604)
        assertEquals(1, done.rounds)
        assertTrue(done.pages.isEmpty())
    }

    @Test
    fun `the beads go through the three after the prayer, or stay with the one that was chosen`() {
        fun after(steps: Int, start: BeadPlace) = (1..steps).fold(start) { place, _ -> place.next() }
        assertEquals(BeadPlace(0, 33), after(33, BeadPlace()))
        assertEquals(BeadPlace(1, 1), after(34, BeadPlace()))
        assertEquals(BeadPlace(0, 1), after(100, BeadPlace()))
        assertEquals(BeadPlace(4, 1, isOwn = true), after(34, BeadPlace(4, 0, isOwn = true)))
    }

    @Test
    fun `a remembrance is counted under a plain key`() {
        assertEquals("lailahaillallah", Practice.key("La ilaha illa-llah"))
    }
}
