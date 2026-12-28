package app.sabr

import android.graphics.Bitmap
import android.os.SystemClock
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.services.storage.TestStorage
import app.sabr.core.window.Light
import app.sabr.ui.Look
import app.sabr.ui.MainActivity
import app.sabr.ui.TestTags
import app.sabr.ui.screens.Tab
import kotlinx.coroutines.test.StandardTestDispatcher
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@OptIn(ExperimentalTestApi::class)
@RunWith(AndroidJUnit4::class)
class ScreenshotTest {

    /** Work comes back to the thread of the screen, as on a phone, and not to whichever thread had news. */
    @get:Rule
    val compose = createAndroidComposeRule<MainActivity>(StandardTestDispatcher())

    private val storage = TestStorage()
    private val walker by lazy { Walker(compose) }

    @Test
    fun captureKeyScreens() {
        // The first light takes its time to rise, and an emulator draws slowly.
        SystemClock.sleep(FIRST_LIGHT_MILLIS)
        capture("01-onboarding")
        TestEnvironment.container.protection.turnOn()
        compose.waitUntil(HOME_ARRIVES_MILLIS) {
            compose.onAllNodesWithTag(TestTags.MOMENT_OPEN).fetchSemanticsNodes().isNotEmpty()
        }
        capture("02-home")
        openCalm()
        capture("03-calm")
        walker.tap(R.string.calm_passed)
        openSettings()
        capture("04-settings")
        walker.tapTag(TestTags.PROTECTION_OPEN)
        capture("16-protection")
        walker.tapTag(TestTags.STRENGTH_OPEN)
        walker.tap(R.string.strength_hardened)
        capture("05-hardened")
        walker.home()
        openCountdown()
        capture("06-countdown")
        walker.tapTag(TestTags.COOLDOWN_STAY)
        walker.home()
        compose.activityRule.scenario.onActivity { it.changeLook(Look(Light.DUHA)) }
        capture("07-home-light")
        openCalm()
        capture("08-calm-light")
        walker.tap(R.string.calm_passed)
        openSettings()
        capture("09-settings-light")
        walker.home()
        openCountdown()
        capture("10-countdown-light")
        walker.tapTag(TestTags.COOLDOWN_STAY)
        walker.home()
        Tab.entries.drop(1).forEachIndexed { index, tab ->
            open(tab)
            capture("${index + 11}-${tab.name.lowercase()}-light")
        }
        openSettings()
        walker.tapTag(TestTags.PROTECTION_OPEN)
        capture("15-guard-light")
    }

    private fun open(tab: Tab) = walker.tapTag(TestTags.tab(tab.name))

    private fun openSettings() = walker.tapTag(TestTags.SETTINGS_OPEN)

    private fun openCalm() {
        open(Tab.HEART)
        walker.tap(R.string.home_struggling)
    }

    private fun openCountdown() {
        openSettings()
        walker.tapTag(TestTags.PROTECTION_OPEN)
        compose.onNodeWithTag(
            TestTags.PROTECTION_TURN_OFF,
        ).performScrollTo().performSemanticsAction(SemanticsActions.OnClick)
    }

    private fun capture(name: String) {
        walker.settle()
        val bitmap = screenshot()
        storage.openOutputFile("screenshots/$name.png").use { output ->
            bitmap.compress(Bitmap.CompressFormat.PNG, PNG_QUALITY, output)
        }
    }

    /** The window is drawn on a surface of its own, which only a picture of the whole screen can see. */
    private fun screenshot(): Bitmap {
        SystemClock.sleep(WINDOW_SETTLES_MILLIS)
        return TestEnvironment.screenshot(InstrumentationRegistry.getInstrumentation().uiAutomation)
    }

    private companion object {
        const val FIRST_LIGHT_MILLIS = 6_000L
        const val HOME_ARRIVES_MILLIS = 10_000L
        const val WINDOW_SETTLES_MILLIS = 700L
        const val PNG_QUALITY = 100
    }
}
