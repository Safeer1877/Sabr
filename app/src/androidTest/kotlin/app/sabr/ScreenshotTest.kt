package app.sabr

import android.graphics.Bitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.services.storage.TestStorage
import app.sabr.ui.MainActivity
import app.sabr.ui.TestTags
import app.sabr.ui.ThemeMode
import app.sabr.ui.screens.Tab
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ScreenshotTest {

    @get:Rule
    val compose = createAndroidComposeRule<MainActivity>()

    private val storage = TestStorage()

    @Test
    fun captureKeyScreens() {
        capture("01-onboarding")
        TestEnvironment.container.protection.turnOn()
        capture("02-home")
        openCalm()
        capture("03-calm")
        compose.onNodeWithText(string(R.string.calm_passed)).performScrollTo().performClick()
        compose.onNodeWithTag(TestTags.SETTINGS_OPEN).performClick()
        capture("04-settings")
        compose.onNodeWithText(string(R.string.strength_hardened)).performScrollTo().performClick()
        capture("05-hardened")
        goBack()
        goBack()
        openCountdown()
        capture("06-countdown")
        compose.onNodeWithTag(TestTags.COOLDOWN_STAY).performScrollTo().performClick()
        compose.activityRule.scenario.onActivity { it.setThemeMode(ThemeMode.LIGHT) }
        capture("07-home-light")
        openCalm()
        capture("08-calm-light")
        compose.onNodeWithText(string(R.string.calm_passed)).performScrollTo().performClick()
        compose.onNodeWithTag(TestTags.SETTINGS_OPEN).performClick()
        capture("09-settings-light")
        goBack()
        openCountdown()
        capture("10-countdown-light")
        compose.onNodeWithTag(TestTags.COOLDOWN_STAY).performScrollTo().performClick()
        Tab.entries.drop(1).forEachIndexed { index, tab ->
            compose.onNodeWithTag(TestTags.tab(tab.name)).performClick()
            capture("${index + 11}-${tab.name.lowercase()}-light")
        }
    }

    private fun string(id: Int) = TestEnvironment.context.getString(id)

    private fun openCalm() {
        compose.onNodeWithText(string(R.string.home_struggling)).performScrollTo().performClick()
    }

    private fun openCountdown() {
        compose.onNodeWithTag(TestTags.HOME_TURN_OFF).performScrollTo().performSemanticsAction(SemanticsActions.OnClick)
    }

    // Wait for each screen change to finish, so the next back press reaches the new screen.
    private fun goBack() {
        compose.activityRule.scenario.onActivity { it.onBackPressedDispatcher.onBackPressed() }
        compose.waitForIdle()
    }

    private fun capture(name: String) {
        compose.waitForIdle()
        val bitmap = compose.onRoot().captureToImage().asAndroidBitmap()
        storage.openOutputFile("screenshots/$name.png").use { output ->
            bitmap.compress(Bitmap.CompressFormat.PNG, PNG_QUALITY, output)
        }
    }

    private companion object {
        const val PNG_QUALITY = 100
    }
}
