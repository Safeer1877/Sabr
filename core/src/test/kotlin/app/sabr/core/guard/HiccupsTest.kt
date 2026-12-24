package app.sabr.core.guard

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class HiccupsTest {
    @Test
    fun `a few failed looks in a row are a hiccup, more are not`() {
        val hiccups = Hiccups(patience = 3)
        assertEquals(listOf(true, true, true, false, false), List(5) { hiccups.isPassing() })
    }

    @Test
    fun `one good look starts the count again`() {
        val hiccups = Hiccups(patience = 1)
        assertTrue(hiccups.isPassing())
        assertFalse(hiccups.isPassing())
        hiccups.end()
        assertTrue(hiccups.isPassing())
    }
}
