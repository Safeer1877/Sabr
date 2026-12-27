package app.sabr.ui.screens

import androidx.activity.ComponentActivity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import app.sabr.R
import app.sabr.content.ReflectionLibrary
import app.sabr.core.practice.BeadPlace
import app.sabr.core.practice.Practice
import app.sabr.core.window.Light
import app.sabr.ui.SabrTheme
import app.sabr.ui.TestTags
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(application = android.app.Application::class, sdk = [35], qualifiers = "w411dp-h891dp-xhdpi")
class BeadsTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private var practice by mutableStateOf(Practice())
    private var left by mutableIntStateOf(0)
    private val library by lazy { ReflectionLibrary(compose.activity.assets) }

    private fun show() = compose.setContent {
        SabrTheme(Light.FAJR) {
            BeadsScreen(practice, library, { practice = practice.copy(beads = practice.beads.next()) }, {}) { left++ }
        }
    }

    private fun room() = compose.onNodeWithTag(TestTags.BEADS_ROOM)

    @Test
    fun `a thumb counts wherever it lies in the lower part of the screen`() {
        show()
        listOf(0.95f to 0.95f, 0.05f to 0.9f, 0.5f to 0.7f, 0.8f to 0.5f).forEach { (x, y) ->
            room().performTouchInput {
                down(Offset(width * x, height * y))
                up()
            }
        }
        assertEquals(4, practice.beads.count)
    }

    @Test
    fun `two thumbs that take turns lose nothing`() {
        show()
        room().performTouchInput {
            val a = Offset(width * 0.2f, height * 0.9f)
            val b = Offset(width * 0.8f, height * 0.9f)
            down(1, a)
            repeat(10) {
                down(2, b)
                up(1)
                down(1, a)
                up(2)
            }
            up(1)
        }
        assertEquals(21, practice.beads.count)
    }

    @Test
    fun `a swipe from the edge and the way back count nothing`() {
        show()
        room().performTouchInput {
            down(Offset(2f, height * 0.6f))
            moveTo(Offset(width * 0.5f, height * 0.6f))
            up()
        }
        compose.onNodeWithTag(TestTags.DHIKR_OPEN).performClick()
        assertEquals(0, practice.beads.count)
    }

    @Test
    fun `after thirty-three the next words are shown before they are counted`() {
        practice = Practice(beads = BeadPlace(0, 33))
        show()
        compose.onNodeWithText(library.remembrances[1].arabic).assertIsDisplayed()
        room().performTouchInput {
            down(center)
            up()
        }
        assertEquals(BeadPlace(1, 1), practice.beads)
        compose.onNodeWithText(compose.activity.getString(R.string.beads_next)).assertDoesNotExist()
    }
}
