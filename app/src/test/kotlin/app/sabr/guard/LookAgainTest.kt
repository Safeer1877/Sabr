package app.sabr.guard

import android.accessibilityservice.AccessibilityService
import android.os.Looper
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import androidx.test.core.app.ApplicationProvider
import app.sabr.SabrApplication
import app.sabr.appContainer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowLooper
import java.time.Duration

/**
 * A busy phone says that a page has opened and still shows the page before it. If the new one then stands
 * still, nothing else is said, and what should be closed would stay open.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class LookAgainTest {

    private val container = ApplicationProvider.getApplicationContext<SabrApplication>().appContainer
    private val service = Robolectric.buildService(Eyes::class.java).get()
    private lateinit var engine: GuardEngine
    private lateinit var worker: Looper

    @Before
    fun hideShortVideos() {
        container.protection.turnOn()
        val settings = container.protection.currentProtection().settings
        container.protection.request(settings.copy(guard = settings.guard.copy(hideShortVideos = true)))
        val before = ShadowLooper.getAllLoopers().toSet()
        engine = GuardEngine(service, container)
        worker = (ShadowLooper.getAllLoopers() - before).single { it.thread.name == "sabr-guard" }
    }

    @After
    fun stop() = engine.stop()

    @Test
    fun aPageThatShowsLateAndStandsStillIsFoundAllTheSame() {
        service.screen = "com.example.before"
        engine.onEvent(AccessibilityEvent(AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED))
        pass(Duration.ofMillis(300))
        assertEquals(emptyList<Int>(), closings())

        service.screen = ONLY_SHORT_VIDEOS
        pass(Duration.ofSeconds(2))
        assertEquals(listOf(AccessibilityService.GLOBAL_ACTION_HOME), closings())
    }

    @Test
    fun aScreenThatStandsStillIsLeftInPeace() {
        service.screen = "com.example.before"
        engine.onEvent(AccessibilityEvent(AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED))
        pass(Duration.ofSeconds(10))
        val looks = service.looks
        pass(Duration.ofMinutes(10))
        assertEquals("It costs battery to look for nothing", looks, service.looks)
    }

    private fun closings(): List<Int> = shadowOf(service).globalActionsPerformed

    /** In small steps, because the guard looks on a thread of its own and acts on the main one. */
    private fun pass(time: Duration) {
        repeat((time.toMillis() / STEP).toInt()) {
            shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(STEP))
            shadowOf(worker).idle()
        }
        shadowOf(Looper.getMainLooper()).idle()
    }

    /** Shows whatever app the test names. */
    class Eyes : AccessibilityService() {
        @Volatile
        var screen = ""

        @Volatile
        var looks = 0

        override fun getRootInActiveWindow(): AccessibilityNodeInfo {
            looks++
            return AccessibilityNodeInfo().apply {
                packageName = screen
                isVisibleToUser = true
            }
        }

        override fun onAccessibilityEvent(event: AccessibilityEvent) = Unit
        override fun onInterrupt() = Unit
    }

    private companion object {
        const val ONLY_SHORT_VIDEOS = "com.zhiliaoapp.musically"
        const val STEP = 50L
    }
}
