package app.sabr

import android.graphics.Bitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.services.storage.TestStorage
import app.sabr.ui.MainActivity
import app.sabr.ui.TestTags
import app.sabr.ui.ThemeMode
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
        val struggling = TestEnvironment.context.getString(R.string.home_struggling)
        compose.onNodeWithText(struggling).performScrollTo().performClick()
        capture("03-calm")
        compose.onNodeWithText(TestEnvironment.context.getString(R.string.calm_back)).performScrollTo().performClick()
        compose.onNodeWithText(
            TestEnvironment.context.getString(R.string.strength_hardened),
        ).performScrollTo().performClick()
        capture("04-hardened")
        compose.activityRule.scenario.onActivity { it.onBackPressedDispatcher.onBackPressed() }
        compose.onNodeWithTag(TestTags.HOME_TURN_OFF).performScrollTo().performClick()
        capture("05-countdown")
        compose.onNodeWithTag(TestTags.COOLDOWN_STAY).performScrollTo().performClick()
        compose.activityRule.scenario.onActivity { it.setThemeMode(ThemeMode.DARK) }
        capture("06-home-dark")
        compose.onNodeWithText(struggling).performScrollTo().performClick()
        capture("07-calm-dark")
        compose.onNodeWithText(TestEnvironment.context.getString(R.string.calm_back)).performScrollTo().performClick()
        compose.onNodeWithTag(TestTags.HOME_TURN_OFF).performScrollTo().performClick()
        capture("08-countdown-dark")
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
