package app.sabr.ui.reading

import android.app.Application
import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeDown
import androidx.compose.ui.test.swipeLeft
import androidx.compose.ui.test.swipeUp
import androidx.compose.ui.unit.dp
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
    private var look by mutableStateOf(ReaderLook())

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

    /** A thumb on the bar below the page, from [from] to [to] of its width. */
    private fun sweep(from: Float, to: Float) = compose.onNodeWithTag(TestTags.THUMB_RAIL).performTouchInput {
        down(Offset(width * from, height / 2f))
        repeat(STEPS) { moveTo(Offset(width * (from + (to - from) * (it + 1) / STEPS), height / 2f)) }
        up()
    }

    /** In small steps, so that what changes is seen by the page as it is on a phone. */
    private fun pass(millis: Long) = repeat((millis / PIECE).toInt()) {
        compose.waitForIdle()
        compose.mainClock.advanceTimeBy(PIECE)
    }

    @Test
    fun `a thumb that slides to the left takes the light along word by word and keeps the place`() {
        val light = show(WordPlace(60, 2))
        sweep(from = 0.85f, to = 0.15f)
        pass(3_000)
        assertTrue("${light.place}", light.place in WordPlace(60, 4)..WordPlace(63))
        assertEquals(light.place, stops.last())
        assertTrue(look.knowsLight)
    }

    @Test
    fun `a thumb that slides to the right takes the light back`() {
        val light = show(WordPlace(61, 4))
        sweep(from = 0.15f, to = 0.6f)
        pass(3_000)
        assertTrue("${light.place}", light.place in WordPlace(60, 1)..WordPlace(61, 2))
    }

    @Test
    fun `a slow thumb loses none of its way between two words`() {
        val long = checkNotNull(quran.ayah("2:282"))
        val light = show(WordPlace(long))
        val rail = compose.onNodeWithTag(TestTags.THUMB_RAIL)
        // Time only goes on where the thumb says so.
        compose.mainClock.autoAdvance = false
        rail.performTouchInput { down(Offset(width * 0.9f, height / 2f)) }
        repeat(48) {
            rail.performTouchInput { moveBy(Offset(-5.dp.toPx(), 0f)) }
            compose.mainClock.advanceTimeBy(40)
        }
        rail.performTouchInput { up() }
        compose.mainClock.advanceTimeBy(1_000)
        // 240 dp are seven words, less what it takes to tell a thumb that slides from one that rests.
        assertEquals(WordPlace(long, 6), light.place)
    }

    @Test
    fun `a tap on the bar is one word`() {
        val light = show(WordPlace(60, 2))
        repeat(3) {
            compose.onNodeWithTag(TestTags.THUMB_RAIL).performClick()
            pass(600)
        }
        assertEquals(WordPlace(60, 5), light.place)
    }

    @Test
    fun `a thumb that rests lets the light go on until it is lifted`() {
        val light = show(WordPlace(60, 2))
        val rail = compose.onNodeWithTag(TestTags.THUMB_RAIL)
        rail.performTouchInput { down(center) }
        pass(6_000)
        assertTrue(light.isRunning)
        assertTrue("${light.place}", light.place > WordPlace(60, 4))
        rail.performTouchInput { up() }
        val at = light.place
        pass(4_000)
        assertEquals(at, light.place)
        assertEquals(false, light.isRunning)
    }

    @Test
    fun `the lines rise by themselves while the light goes on`() {
        val light = show(WordPlace(quran.ayahsOfPage(50).first))
        val before = topOfPage()
        repeat(12) {
            sweep(from = 0.9f, to = 0.1f)
            pass(1_500)
        }
        assertTrue("${light.place}", light.place > WordPlace(quran.ayahsOfPage(50).first + 1))
        // Many lines later the page is far higher, and the light has never left the screen.
        assertTrue("$before to ${topOfPage()}", topOfPage() < before - 300f)
        compose.onNodeWithText(context.getString(R.string.light_back)).assertDoesNotExist()
    }

    private fun topOfPage(): Float = compose.onAllNodesWithText(
        quran.words(quran.ayahsOfPage(50).first),
        substring = true,
    )
        .onFirst().fetchSemanticsNode().positionInRoot.y

    @Test
    fun `a finger that scrolls the page leaves the light where it is, and one tap leads back`() {
        val light = show(WordPlace(60, 2))
        compose.onNodeWithTag(TestTags.READER).performTouchInput { swipeUp() }
        compose.onNodeWithTag(TestTags.READER).performTouchInput { swipeUp() }
        pass(1_500)
        assertEquals(WordPlace(60, 2), light.place)
        assertTrue(read.isEmpty())
        compose.onNodeWithText(context.getString(R.string.light_back)).performClick()
        pass(1_500)
        compose.onNodeWithText(context.getString(R.string.light_back)).assertDoesNotExist()
        compose.onNodeWithTag(TestTags.READER).performTouchInput { swipeLeft() }
        assertEquals("the words are never dragged", WordPlace(60, 2), light.place)
    }

    @Test
    fun `the light that goes by itself reads the page to its end`() {
        look = ReaderLook(knowsLight = true, guide = Guide.ITSELF)
        val light = show(WordPlace(quran.ayahsOfPage(3).first))
        compose.onNodeWithTag(TestTags.THUMB_RAIL).performClick()
        pass(20_000)
        val after = light.place
        assertTrue("$after", after > WordPlace(quran.ayahsOfPage(3).first, 5))
        pass(240_000)
        assertEquals(3, read.first())
        compose.onNodeWithTag(TestTags.THUMB_RAIL).performClick()
        compose.waitForIdle()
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
        const val PIECE = 100L
    }
}
