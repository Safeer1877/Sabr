package app.sabr.core.practice

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class StoryTest {

    /** Ten years, with one page and 33 remembrances each day. */
    private val decade = (0L until DAYS).fold(Practice()) { practice, day ->
        practice.change(FIRST + day) { copy(pages = 1, dhikr = mapOf("subhanallah" to 33)) }
    }

    @Test
    fun `nothing is lost after years, although old days are no longer kept one by one`() {
        val story = Story(decade, today = FIRST + DAYS - 1)
        assertEquals(Practice.MAX_DAYS, decade.days.size)
        assertEquals(FIRST, story.since)
        assertEquals(DAYS.toInt(), story.daysCame)
        assertEquals(DAYS.toInt(), story.daysSince)
        assertEquals(DAYS.toInt(), story.pages)
        assertEquals(DAYS.toInt() * 33, story.dhikr)
        assertEquals(DAYS.toInt() * 33, decade.totalOf("subhanallah"))
        assertEquals(Story.STATIONS, story.reached)
        assertNull(story.next)
        assertEquals(decade, Practice.decode(decade.encode()))
    }

    @Test
    fun `a day away takes nothing back`() {
        val practice = Practice().visit(10).visit(11).visit(40)
        val story = Story(practice, today = 60)
        assertEquals(3, story.daysCame)
        assertEquals(51, story.daysSince)
        assertEquals(listOf(1), story.reached)
        assertEquals(7, story.next)
    }

    @Test
    fun `someone new begins today`() {
        val story = Story(Practice(), today = 7)
        assertEquals(7L, story.since)
        assertEquals(1, story.daysSince)
        assertEquals(1, story.next)
    }

    private companion object {
        const val FIRST = 20_000L
        const val DAYS = 3_650L
    }
}
