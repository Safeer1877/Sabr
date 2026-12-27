package app.sabr.guard

import android.accessibilityservice.AccessibilityService
import android.app.Application
import android.content.Intent
import android.os.Handler
import android.os.Looper
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import app.sabr.core.guard.GuardSettings
import app.sabr.core.guard.Pause
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.time.Duration
import java.time.Instant

/**
 * A key press travels another way through Android than a screen that Sabr opens, and on a busy phone it
 * arrives later. It would then cover or close the reason, and nobody would know why their page is gone.
 */
@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [34])
class LeavingTest {

    private val service = Robolectric.buildService(Recorder::class.java).get()
    private val main = Handler(Looper.getMainLooper())
    private val door = DoorGuard(service, main)

    @Test
    fun theDoorGivesItsReasonOnlyWhenThePageIsGone() {
        assertTrue(door.closeIfAtDoor(page("Disconnect"), VPN_QUESTION))
        settle(SOON)
        assertTrue(door.closeIfAtDoor(page("Disconnect"), VPN_QUESTION))
        settle(SOON)
        assertEquals(listOf(AccessibilityService.GLOBAL_ACTION_BACK), keysPressed())
        assertEquals("Back is still on its way", emptyList<String>(), screensOpened())

        assertFalse(door.closeIfAtDoor(page("Connected"), VPN_QUESTION))
        settle(SOON)
        assertEquals(listOf(REASON), screensOpened())

        door.onLeft()
        settle(SOON)
        assertEquals("Once is enough", emptyList<String>(), screensOpened())
    }

    @Test
    fun theReasonIsGivenOnTheHomeScreenToo() {
        door.closeIfAtDoor(page("Disconnect"), VPN_QUESTION)
        settle(SOON)
        door.onLeft()
        settle(SOON)
        assertEquals(listOf(REASON), screensOpened())
    }

    @Test
    fun aReasonThatComesTooLateIsNotGiven() {
        door.closeIfAtDoor(page("Disconnect"), VPN_QUESTION)
        settle(Duration.ofMinutes(1))
        door.onLeft()
        settle(SOON)
        assertEquals(emptyList<String>(), screensOpened())
    }

    @Test
    fun aPageThatStaysIsLeftForHomeBeforeTheReason() {
        door.closeIfAtDoor(page("Disconnect"), VPN_QUESTION)
        settle(BETWEEN_TRIES)
        assertTrue(door.closeIfAtDoor(page("Disconnect"), VPN_QUESTION))
        settle(BETWEEN_TRIES)
        assertEquals(listOf(AccessibilityService.GLOBAL_ACTION_BACK), keysPressed())
        assertEquals(listOf(HOME, REASON), screensOpened())
    }

    @Test
    fun aRestingAppThatStaysOpenIsLeftForHomeBeforeTheReason() {
        val rest = RestGuard(service, main, DayUseStore(service)) { Pause.Night(Instant.now()) }
        val guard = GuardSettings(pausedApps = setOf(RESTING))

        assertTrue(rest.restIfDue(RESTING, guard))
        settle(BETWEEN_TRIES)
        assertEquals(listOf(REASON), screensOpened())

        assertTrue(rest.restIfDue(RESTING, guard))
        settle(BETWEEN_TRIES)
        assertEquals(emptyList<Int>(), keysPressed())
        assertEquals(listOf(HOME, REASON), screensOpened())
    }

    private fun page(button: String) = AccessibilityNodeInfo().apply {
        text = "Sabr"
        contentDescription = button
        isVisibleToUser = true
    }

    private fun settle(time: Duration) = shadowOf(Looper.getMainLooper()).idleFor(time)

    private fun keysPressed(): List<Int> = shadowOf(service).globalActionsPerformed

    /** Since the last time, in the order in which they were opened. */
    private fun screensOpened(): List<String> = service.opened
        .map { if (it.hasCategory(Intent.CATEGORY_HOME)) HOME else it.component?.className.orEmpty() }
        .also { service.opened.clear() }

    /** Writes down what is opened, first things first. */
    class Recorder : AccessibilityService() {
        val opened = mutableListOf<Intent>()

        override fun startActivity(intent: Intent) {
            opened += intent
        }

        override fun onAccessibilityEvent(event: AccessibilityEvent) = Unit
        override fun onInterrupt() = Unit
    }

    private companion object {
        const val VPN_QUESTION = "com.android.vpndialogs"
        const val RESTING = "com.example.resting"
        const val HOME = "home"
        val REASON: String = PauseActivity::class.java.name
        val SOON: Duration = Duration.ofMillis(400)
        val BETWEEN_TRIES: Duration = Duration.ofSeconds(5)
    }
}
