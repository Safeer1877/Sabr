package app.sabr.core.protection

import app.sabr.core.cooldown.Cooldown
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FullyProtectedTest {

    private val unverified = ProtectionSettings.fullyProtected(sinceEpochMillis = 5, isDeviceOwner = false)

    @Test
    fun `unverified settings are on with the longest countdown`() {
        assertTrue(unverified.isOn)
        assertEquals(Cooldown.USUAL_MINUTES.max(), unverified.cooldownMinutes)
        assertEquals(5, unverified.protectedSinceEpochMillis)
    }

    @Test
    fun `no allowed countdown is longer, and every shorter one must wait`() {
        (Cooldown.MINIMUM_MINUTES..Cooldown.MAXIMUM_MINUTES).forEach { minutes ->
            val chosen = unverified.copy(cooldownMinutes = minutes)
            assertFalse("$chosen", minutes > unverified.cooldownMinutes)
            assertEquals(minutes < unverified.cooldownMinutes, ProtectionPolicy.weakens(unverified, chosen))
        }
    }

    @Test
    fun `hardened mode is kept while sabr is device owner so its release stays reachable`() {
        val owner = ProtectionSettings.fullyProtected(0, isDeviceOwner = true)
        assertTrue(owner.hardenedMode)
        assertTrue(ProtectionPolicy.weakens(owner, owner.copy(hardenedMode = false)))
    }

    @Test
    fun `unverified settings never send lookups to a resolver the user did not choose`() {
        assertFalse(unverified.useFamilyResolver)
    }
}
