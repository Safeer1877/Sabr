package app.sabr.core.guard

import org.junit.Assert.assertEquals
import org.junit.Test

class LookAgainTest {
    @Test
    fun `looks soon at first, then less often, and then rests`() {
        val sinceNewPage = listOf(60L, 500L, 1_500L, 4_000L, 9_000L)
        assertEquals(listOf(440L, 1_000L, 2_500L, 5_000L, null), sinceNewPage.map(LookAgain::after))
    }
}
