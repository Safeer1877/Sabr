package app.sabr.ui.screens

import org.junit.Assert.assertEquals
import org.junit.Test

class SteadyNeedleTest {
    @Test
    fun `a phone that lies still moves nothing`() {
        assertEquals(90f, steady(null, 90f))
        assertEquals(90f, steady(90f, 90.3f))
        assertEquals(90f, steady(90f, 89.6f))
        assertEquals(179.9f, steady(179.9f, -179.9f))
    }

    @Test
    fun `whoever turns slowly is followed all the way`() {
        var shown = steady(null, 170f)
        repeat(200) { shown = steady(shown, 170f + it * 0.1f) }
        assertEquals(189.9f, shown, 0.5f)
        assertEquals(-179f, steady(179.9f, -179f))
    }
}
