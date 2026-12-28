package app.sabr

import android.graphics.Bitmap
import android.os.SystemClock
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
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
        compose.onNodeWithText(string(R.string.calm_passed)).performScrollTo().performClick()
        openSettings()
        capture("04-settings")
        Walker(compose).tapTag(TestTags.PROTECTION_OPEN)
        capture("16-protection")
        compose.onNodeWithTag(TestTags.STRENGTH_OPEN).performScrollTo().performClick()
        compose.onNodeWithText(string(R.string.strength_hardened)).performScrollTo().performClick()
        capture("05-hardened")
        goHome()
        openCountdown()
        capture("06-countdown")
        compose.onNodeWithTag(TestTags.COOLDOWN_STAY).performScrollTo().performClick()
        goHome()
        compose.activityRule.scenario.onActivity { it.changeLook(Look(Light.DUHA)) }
        capture("07-home-light")
        openCalm()
        capture("08-calm-light")
        compose.onNodeWithText(string(R.string.calm_passed)).performScrollTo().performClick()
        openSettings()
        capture("09-settings-light")
        goHome()
        openCountdown()
        capture("10-countdown-light")
        compose.onNodeWithTag(TestTags.COOLDOWN_STAY).performScrollTo().performClick()
        goHome()
        Tab.entries.drop(1).forEachIndexed { index, tab ->
            open(tab)
            capture("${index + 11}-${tab.name.lowercase()}-light")
        }
        openSettings()
        Walker(compose).tapTag(TestTags.PROTECTION_OPEN)
        capture("15-guard-light")
    }

    private fun string(id: Int) = TestEnvironment.context.getString(id)

    private fun open(tab: Tab) = compose.onNodeWithTag(TestTags.tab(tab.name)).performClick()

    private fun openSettings() = Walker(compose).tapTag(TestTags.SETTINGS_OPEN)

    private fun openCalm() {
        open(Tab.HEART)
        compose.onNodeWithText(string(R.string.home_struggling)).performClick()
    }

    private fun openCountdown() {
        openSettings()
        Walker(compose).tapTag(TestTags.PROTECTION_OPEN)
        compose.onNodeWithTag(
            TestTags.PROTECTION_TURN_OFF,
        ).performScrollTo().performSemanticsAction(SemanticsActions.OnClick)
    }

    /** Steps back until Home is there. */
    private fun goHome() {
        settle()
        var steps = 0
        while (compose.onAllNodesWithTag(TestTags.SETTINGS_OPEN).fetchSemanticsNodes().isEmpty()) {
            check(steps++ < PAGES_DEEP) { "Back does not lead home" }
            compose.activityRule.scenario.onActivity { it.onBackPressedDispatcher.onBackPressed() }
            settle()
        }
    }

    /** What the app itself changes reaches the screen a moment later, and only then is there anything to wait for. */
    private fun settle() {
        compose.waitForIdle()
        SystemClock.sleep(STATE_ARRIVES_MILLIS)
        compose.waitForIdle()
    }

    private fun capture(name: String) {
        settle()
        val bitmap = screenshot()
        storage.openOutputFile("screenshots/$name.png").use { output ->
            bitmap.compress(Bitmap.CompressFormat.PNG, PNG_QUALITY, output)
        }
    }

    /** The window is drawn on a surface of its own, which only a picture of the whole screen can see. */
    private fun screenshot(): Bitmap {
        SystemClock.sleep(WINDOW_SETTLES_MILLIS)
        return InstrumentationRegistry.getInstrumentation().uiAutomation.takeScreenshot()
    }

    private companion object {
        const val FIRST_LIGHT_MILLIS = 6_000L
        const val HOME_ARRIVES_MILLIS = 10_000L
        const val STATE_ARRIVES_MILLIS = 300L
        const val WINDOW_SETTLES_MILLIS = 700L
        const val PAGES_DEEP = 4
        const val PNG_QUALITY = 100
    }
}
