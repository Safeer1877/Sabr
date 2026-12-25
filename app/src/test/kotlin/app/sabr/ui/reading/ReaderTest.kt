package app.sabr.ui.reading

import android.app.Application
import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeDown
import androidx.compose.ui.test.swipeUp
import androidx.test.core.app.ApplicationProvider
import app.sabr.R
import app.sabr.content.Guide
import app.sabr.content.ReaderLook
import app.sabr.core.practice.Practice
import app.sabr.core.quran.Quran
import app.sabr.core.quran.WordPlace
import app.sabr.recitation.Recitation
import app.sabr.ui.TestTags
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(application = Application::class, qualifiers = "w411dp-h891dp-xhdpi")
class ReaderTest {

    @get:Rule
    val compose = createComposeRule()

    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val quran = Quran(asset("uthmani.txt"), asset("divisions.tsv"))
    private val stops = mutableListOf<WordPlace>()
    private val read = mutableListOf<Int>()
    private var look by mutableStateOf(ReaderLook(knowsLight = true))

    private fun show(start: WordPlace): ReadingLight {
        val light = ReadingLight(quran, start, isResumed = true) { read += it }
        compose.setContent {
            ReaderScreen(
                OpenBook(quran),
                ReaderState(light, Practice(), look, Recitation()),
                ReaderActions(onStopAt = { stops += it }, onLook = { look = look.it() }),
            )
        }
        compose.waitForIdle()
        return light
    }

    private fun asset(name: String) = context.assets.open("quran/$name").reader().readText()

    /** Along the line the light is in, from [from] to [to] of the width. */
    private fun draw(from: Float, to: Float) = compose.onNodeWithTag(TestTags.READER).performTouchInput {
        val line = height * READING_HEIGHT
        down(Offset(width * from, line))
        repeat(STEPS) { moveTo(Offset(width * (from + (to - from) * (it + 1) / STEPS), line)) }
        up()
    }

    @Test
    fun `a finger from right to left takes the light with it and keeps the place`() {
        val light = show(WordPlace(60, 2))
        draw(from = 0.85f, to = 0.15f)
        compose.waitForIdle()
        assertTrue("${light.place}", light.place > WordPlace(60, 2))
        assertTrue("${light.place}", light.place < WordPlace(63))
        compose.mainClock.advanceTimeBy(1_000)
        assertEquals(light.place, stops.last())
    }

    @Test
    fun `a finger from left to right, and one that scrolls, leave the light where it is`() {
        val light = show(WordPlace(60, 2))
        draw(from = 0.15f, to = 0.85f)
        assertEquals(WordPlace(60, 2), light.place)
        compose.onNodeWithTag(TestTags.READER).performTouchInput { swipeUp() }
        compose.onNodeWithTag(TestTags.READER).performTouchInput { swipeUp() }
        compose.mainClock.advanceTimeBy(1_500)
        assertEquals(WordPlace(60, 2), light.place)
        assertTrue(read.isEmpty())
        compose.onNodeWithText(context.getString(R.string.light_back)).performClick()
        compose.waitForIdle()
        draw(from = 0.85f, to = 0.15f)
        assertTrue("${light.place}", light.place in WordPlace(60, 3)..WordPlace(63))
    }

    @Test
    fun `the light that goes by itself reads the page to its end`() {
        look = ReaderLook(knowsLight = true, guide = Guide.ITSELF)
        val light = show(WordPlace(quran.ayahsOfPage(3).first))
        compose.onNodeWithText(context.getString(R.string.light_go)).performClick()
        compose.waitForIdle()
        compose.mainClock.advanceTimeBy(20_000)
        val after = light.place
        assertTrue("$after", after > WordPlace(quran.ayahsOfPage(3).first, 5))
        compose.mainClock.advanceTimeBy(240_000)
        assertEquals(3, read.first())
        // A finger on the text takes over.
        draw(from = 0.85f, to = 0.5f)
        assertEquals(false, light.isRunning)
    }

    @Test
    fun `without the light a page counts when there was time to read it and its end was seen`() {
        look = ReaderLook(guide = Guide.NONE)
        show(WordPlace(quran.ayahsOfPage(604).first))
        compose.mainClock.advanceTimeBy(5_000)
        assertTrue(read.isEmpty())
        repeat(6) { compose.onNodeWithTag(TestTags.READER).performTouchInput { swipeUp() } }
        compose.mainClock.advanceTimeBy(30_000)
        assertEquals(listOf(604), read)
        compose.onNodeWithTag(TestTags.READER).performTouchInput { swipeDown() }
    }

    private companion object {
        const val STEPS = 24
    }
}
