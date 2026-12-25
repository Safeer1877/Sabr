package app.sabr.core.protection

import app.sabr.core.guard.GuardSettings
import app.sabr.core.guard.ShieldLevel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BeginningTest {

    private val usual = ProtectionSettings.protectedDefaults(0L)

    @Test
    fun `no choice changes nothing`() {
        assertEquals(usual, Beginning().strengthen(usual))
    }

    @Test
    fun `a choice turns on what it is about and nothing else`() {
        val guard = Beginning(setOf(Care.SCROLLING)).strengthen(usual).guard
        assertEquals(GuardSettings(hideShortVideos = true), guard)
        val pictures = Beginning(setOf(Care.PICTURES), 15).strengthen(usual)
        assertEquals(ShieldLevel.STANDARD, pictures.guard.shieldLevel)
        assertTrue(pictures.guard.checkBrowsers)
        assertEquals(15, pictures.cooldownMinutes)
    }

    @Test
    fun `it never makes anything weaker`() {
        val strong = usual.copy(cooldownMinutes = 30, guard = GuardSettings(shieldLevel = ShieldLevel.STRICT))
        val after = Beginning(Care.entries.toSet(), 7).strengthen(strong)
        assertEquals(30, after.cooldownMinutes)
        assertEquals(ShieldLevel.STRICT, after.guard.shieldLevel)
        assertFalse(strong.guard.weakens(after.guard))
    }

    @Test
    fun `whoever never turned protection on has not begun, and turning it off is no such thing`() {
        val new = ProtectionSettings.notBegun()
        assertFalse(new.isOn)
        assertFalse(new.hasBegun)
        assertTrue(ProtectionSettings.protectedDefaults(5).copy(isOn = false).hasBegun)
        assertTrue(usual.hasBegun)
        // Changes that a file from another phone brings along must not begin it either.
        assertFalse(Beginning(Care.entries.toSet(), 15).strengthen(new).hasBegun)
        assertFalse(ProtectionPolicy.weakens(new, Beginning(Care.entries.toSet(), 15).strengthen(new)))
    }
}
