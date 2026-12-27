package app.sabr.core.quran

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ThumbWalkTest {
    private val walk = ThumbWalk(perWord = 30f)

    private fun taken() = generateSequence { walk.take().takeIf { it != 0 } }.sum()

    @Test
    fun `the same way of the thumb is the same number of words, however finely it is told`() {
        repeat(30) { walk.slide(6f) }
        assertEquals(6, taken())
        repeat(6) { walk.slide(30f) }
        assertEquals(6, taken())
    }

    @Test
    fun `turning round goes back at once`() {
        walk.slide(200f)
        walk.slide(-31f)
        assertEquals(-1, taken())
    }

    @Test
    fun `the light never runs far ahead, and stops soon after the thumb is lifted`() {
        walk.slide(3_000f)
        assertEquals(10, walk.ahead)
        walk.lift()
        assertEquals(5, taken())
    }

    @Test
    fun `it walks slowly for one word and quicker for many`() {
        val waits = (1..10).map(ThumbWalk::millisFor)
        assertEquals(waits.sortedDescending(), waits)
        assertTrue(waits.first() > 200 && waits.last() in 80..100)
    }
}
