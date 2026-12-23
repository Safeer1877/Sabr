package app.sabr

import android.graphics.Color
import androidx.test.ext.junit.runners.AndroidJUnit4
import app.sabr.core.guard.ImageScore
import app.sabr.guard.ImageClassifier
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith

/** The model must give the same answers on a phone as in the conversion check on a computer. */
@RunWith(AndroidJUnit4::class)
class ImageClassifierTest {

    @Test
    fun scoresMatchTheReference() {
        ImageClassifier(TestEnvironment.context.assets).use { classifier ->
            assertScore(ImageScore(0.0331f, 0.0312f, 0.9357f), classifier.score(pixels(::gradient)))
            assertScore(ImageScore(0.0253f, 0.0451f, 0.9296f), classifier.score(pixels(::checkers)))
        }
    }

    private fun assertScore(expected: ImageScore, actual: ImageScore) {
        assertEquals("gore of $actual", expected.gore, actual.gore, TOLERANCE)
        assertEquals("explicit of $actual", expected.explicit, actual.explicit, TOLERANCE)
        assertEquals("safe of $actual", expected.safe, actual.safe, TOLERANCE)
    }

    private fun pixels(color: (Int, Int) -> Int) = IntArray(SIDE * SIDE) { color(it % SIDE, it / SIDE) }

    private fun gradient(x: Int, y: Int) = Color.rgb(x * 255 / 223, y * 255 / 223, (x + y) * 255 / 446)

    private fun checkers(x: Int, y: Int): Int {
        val isLight = (x / 28 + y / 28) % 2 == 0
        return if (isLight) Color.rgb(230, 190, 160) else Color.rgb(60, 90, 140)
    }

    private companion object {
        const val SIDE = 224
        const val TOLERANCE = 0.03f
    }
}
