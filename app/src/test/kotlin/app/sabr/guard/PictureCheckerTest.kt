package app.sabr.guard

import android.app.Application
import android.graphics.Bitmap
import android.graphics.Color
import app.sabr.core.guard.ImageScore
import app.sabr.core.guard.ScreenRegion
import app.sabr.core.guard.ShieldLevel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** The models are stand-ins here that dislike red, so that no explicit picture is ever needed. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(application = Application::class, sdk = [34])
class PictureCheckerTest {

    private val red = ScreenRegion(40, 200, 440, 600)
    private val blue = ScreenRegion(40, 700, 440, 1_100)
    private var firstRuns = 0
    private var secondRuns = 0
    private var isSecondThere = true

    private val first = object : PictureScorer {
        override fun score(pixels: IntArray): ImageScore {
            firstRuns++
            return if (isRed(pixels)) ImageScore(0f, DOUBT, 1 - DOUBT) else ImageScore(0f, 0f, 1f)
        }

        override fun close() = Unit
    }
    private val second = object : SecondLook {
        override fun explicit(pixels: IntArray): Float {
            assertEquals(SecondClassifier.SIDE * SecondClassifier.SIDE, pixels.size)
            secondRuns++
            return if (isRed(pixels)) 1f else 0f
        }

        override fun close() = Unit
    }
    private val checker = PictureChecker(first) { second.takeIf { isSecondThere } }

    private fun isRed(pixels: IntArray) = pixels.count { Color.red(it) > Color.blue(it) } > pixels.size / 2

    /** Two noisy pictures on white, in a window that starts [TOP] below the top of the screen. */
    private val capture = Capture(
        Bitmap.createBitmap(
            IntArray(WIDTH * HEIGHT) {
                val x = it % WIDTH
                val y = it / WIDTH + TOP
                val noise = (x * 31 + y * 17) % 97
                when {
                    red.contains(ScreenRegion(x, y, x + 1, y + 1)) -> Color.rgb(150 + noise, noise, noise / 2)
                    blue.contains(ScreenRegion(x, y, x + 1, y + 1)) -> Color.rgb(noise / 2, noise, 150 + noise)
                    else -> Color.WHITE
                }
            },
            WIDTH,
            HEIGHT,
            Bitmap.Config.ARGB_8888,
        ),
        0,
        TOP,
    )

    private fun covered(): List<ScreenRegion> {
        val regions = checker.find(capture, 100)
        return buildList { checker.judge(capture, regions, ShieldLevel.STANDARD) { add(it.region) } }
    }

    @Test
    fun `finds the pictures where they are on the screen and covers the one both models dislike`() {
        assertEquals(listOf(red, blue), checker.find(capture, 100))
        assertEquals(listOf(red), covered())
        assertEquals("The second model is only for doubts", 1, secondRuns)
    }

    @Test
    fun `a picture that was seen before is not looked at again`() {
        covered()
        val before = firstRuns + secondRuns
        assertEquals(listOf(red), covered())
        assertEquals(before, firstRuns + secondRuns)
        assertEquals(0, checker.newPictures)
    }

    @Test
    fun `without the second model a doubt alone covers nothing`() {
        isSecondThere = false
        assertTrue(covered().isEmpty())
    }

    private companion object {
        const val WIDTH = 480
        const val HEIGHT = 1_200
        const val TOP = 60
        const val DOUBT = 0.3f
    }
}
