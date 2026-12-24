package app.sabr.core.protection

import org.junit.Assert.assertEquals
import org.junit.Test

class StarsTest {
    private val day = 86_400_000L
    private val on = ProtectionSettings.protectedDefaults(0)
    private val off = on.copy(isOn = false)

    @Test
    fun `every day with focus on is a star, from the first`() {
        assertEquals(1, Stars().total(on, 0))
        assertEquals(23, Stars().total(on, 22 * day + 5))
    }

    @Test
    fun `turning focus off keeps every star`() {
        val kept = Stars().afterChange(on, off, 22 * day)
        assertEquals(23, kept.total(off, 40 * day))
    }

    @Test
    fun `a new count adds to the stars that are there`() {
        val kept = Stars().afterChange(on, off, 22 * day)
        val again = on.copy(protectedSinceEpochMillis = 30 * day)
        assertEquals(24, kept.total(again, 30 * day))
        assertEquals(29, kept.total(again, 35 * day))
    }

    @Test
    fun `switching off and on many times in one day makes no stars`() {
        var stars = Stars()
        repeat(
            10,
        ) { stars = stars.afterChange(on.copy(protectedSinceEpochMillis = it * 1_000L), off, it * 1_000L + 500) }
        assertEquals(1, stars.total(off, day))
    }

    @Test
    fun `starting the count anew while focus is on keeps the stars too`() {
        val kept = Stars().afterChange(on, on.copy(protectedSinceEpochMillis = 10 * day), 10 * day)
        assertEquals(11, kept.total(on.copy(protectedSinceEpochMillis = 10 * day), 10 * day))
    }

    @Test
    fun `other changes leave the stars alone`() {
        assertEquals(Stars(), Stars().afterChange(on, on.copy(useFamilyResolver = true), 5 * day))
    }

    @Test
    fun `a clock that was set back never takes a star`() {
        assertEquals(5, Stars(5, 100 * day).total(on, 50 * day))
    }

    @Test
    fun `milestones go on for as long as the days do`() {
        assertEquals(
            listOf(7, 7, 21, 40, 365, 400, 1_300),
            listOf(1, 7, 8, 23, 365, 366, 1_284).map(Milestones::nextFrom),
        )
    }
}
