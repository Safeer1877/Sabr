package app.sabr.core.guard

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class DoorTest {

    private val description = "Closes endless short videos, checks addresses and covers explicit pictures in other apps."
    private val door = Door(
        names = setOf("Sabr", "Sabr Guard"),
        descriptions = setOf(description),
        words = Door.parseWords(File("../app/src/main/assets/guard/door.txt").readText()) + "Beenden erzwingen",
    )

    @Test
    fun `the pages on which Sabr can be switched off or removed are known`() {
        assertTrue(door.isAt(listOf("App info", "Sabr", "Open", "Uninstall", "Force stop")))
        assertTrue(door.isAt(listOf("SABR", "FORCE STOP")))
        assertTrue(door.isAt(listOf("App-Info", "Sabr", "Beenden erzwingen")))
        assertTrue(door.isAt(listOf("Sabr", "Do you want to uninstall this app?", "Cancel", "OK")))
        assertTrue(door.isAt(listOf("Sabr", "Session:", "00:12", "Disconnect")))
        assertTrue(door.isAt(listOf("Sabr Guard", "On", "$description\n\nMore about it.")))
    }

    @Test
    fun `everything else in the settings stays open`() {
        assertFalse(door.isAt(listOf("Accessibility", "Installed apps", "Sabr Guard", "On")))
        assertFalse(door.isAt(listOf("Apps", "Sabr", "WhatsApp", "YouTube")))
        assertFalse(door.isAt(listOf("App info", "WhatsApp", "Uninstall", "Force stop")))
        assertFalse(door.isAt(listOf("Sabr", "Notifications", "Allow notifications")))
        assertFalse(door.isAt(emptyList()))
    }

    @Test
    fun `a newer Sabr can always be installed`() {
        assertFalse(door.isAt(listOf("Sabr", "Do you want to update this app?", "Cancel", "Update")))
        assertFalse(door.isAt(listOf("Sabr", "App installed.", "Done", "Open")))
    }

    @Test
    fun `without a description nothing is closed by mistake`() {
        assertFalse(Door(setOf("Sabr"), setOf(""), emptySet()).isAt(listOf("Sabr", "")))
    }
}
