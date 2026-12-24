package app.sabr.core.guard

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CheckPaceTest {

    @Test
    fun `checking takes at most a fifth of the time, and a tenth when saving`() {
        for (cost in 1L..400L step 7) {
            assertTrue(cost * 5 <= cost + CheckPace.restAfter(cost, isSaving = false))
            assertTrue(cost * 10 <= cost + CheckPace.restAfter(cost, isSaving = true))
        }
    }

    @Test
    fun `even the slowest phone looks again within seconds`() {
        assertEquals(2_000, CheckPace.restAfter(60_000, isSaving = false))
        assertEquals(4_000, CheckPace.restAfter(60_000, isSaving = true))
        assertEquals(5_000, CheckPace.nextLook(Int.MAX_VALUE, isSaving = false))
        assertEquals(8_000, CheckPace.nextLook(Int.MAX_VALUE, isSaving = true))
    }

    @Test
    fun `the longer the screen is still, the less often it is checked`() {
        for (isSaving in listOf(false, true)) {
            val looks = (0..40).map { CheckPace.nextLook(it, isSaving) }
            assertEquals(looks.sorted(), looks)
        }
        (0..40).forEach { assertTrue(CheckPace.nextLook(it, true) > CheckPace.nextLook(it, false)) }
    }

    @Test
    fun `after a find it looks more often, unless the phone needs its strength`() {
        assertEquals(500, CheckPace.nextLook(0, isSaving = false, isCareful = true))
        assertEquals(CheckPace.nextLook(0, isSaving = true), CheckPace.nextLook(0, isSaving = true, isCareful = true))
        assertEquals(CheckPace.nextLook(9, isSaving = false), CheckPace.nextLook(9, isSaving = false, isCareful = true))
    }
}
