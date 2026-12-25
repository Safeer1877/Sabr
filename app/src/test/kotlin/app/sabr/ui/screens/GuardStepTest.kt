package app.sabr.ui.screens

import org.junit.Assert.assertEquals
import org.junit.Test

class GuardStepTest {

    /** Android offers to trust Sabr only after it has refused once, so nobody may skip that. */
    @Test
    fun `whoever installed Sabr from a file is led through all three steps`() {
        val first = GuardStep.first(needsTrust = true)
        val second = first.afterReturn(canRestrict = true)
        assertEquals(
            listOf(GuardStep.TRY, GuardStep.ALLOW, GuardStep.SWITCH),
            listOf(first, second, second.afterReturn(true)),
        )
    }

    @Test
    fun `whoever has it from a store only turns the switch on`() {
        assertEquals(GuardStep.SWITCH, GuardStep.first(needsTrust = false))
        assertEquals(GuardStep.SWITCH, GuardStep.SWITCH.afterReturn(canRestrict = false))
    }

    /** This is what happened to the owner: the switch was grey, and "App was denied access" was all it said. */
    @Test
    fun `a switch that was refused leads back to where it can be allowed`() {
        assertEquals(GuardStep.ALLOW, GuardStep.SWITCH.afterReturn(canRestrict = true))
    }
}
