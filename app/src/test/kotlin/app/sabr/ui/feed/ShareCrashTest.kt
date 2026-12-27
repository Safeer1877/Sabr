package app.sabr.ui.feed

import android.app.Application
import android.content.Context
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.toSize
import androidx.core.graphics.createBitmap
import androidx.test.core.app.ApplicationProvider
import app.sabr.content.BookLibrary
import app.sabr.core.quran.Quran
import app.sabr.core.window.Light
import app.sabr.ui.SabrTheme
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.yield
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
class ShareCrashTest {
    @get:Rule
    val compose = createComposeRule()
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val books = BookLibrary(context, CoroutineScope(Dispatchers.Default))

    /** Two paintings at once drew with the same paths, and Android's own graphics ended the whole app. */
    @Test
    fun `quick taps on story and post never end the app`() {
        val hadith = runBlocking { books.hadiths("en") }[4309]!!
        lateinit var painter: PicturePainter
        compose.setContent {
            SabrTheme(Light.FAJR) { painter = rememberPicturePainter() }
        }
        compose.waitForIdle()
        val words = PictureWords(null, hadith.text, hadith.source, sign = "heart")
        SceneKind.entries.forEach { kind ->
            val look = PictureLook(kind, hadith.id)
            val shapes = List(6) { PictureShape.entries[it % 2] }
            val all = runBlocking {
                shapes.map { async { painter.paint(words, look, it) } }.awaitAll()
            }
            assertEquals(shapes.map { it.high }, all.map { it.single().height })
        }
    }

    /**
     * Compose writes all text of the app with one and the same pen. A picture that was written away from the
     * screen lost its lines to the screen, or took the app down with it.
     */
    @Test
    fun `no word is missing from a picture while the screen writes too`() {
        lateinit var painter: PicturePainter
        lateinit var measurer: TextMeasurer
        compose.setContent {
            SabrTheme(Light.FAJR) {
                painter = rememberPicturePainter()
                measurer = rememberTextMeasurer()
            }
        }
        compose.waitForIdle()
        val ayah = Quran(asset("uthmani.txt"), asset("divisions.tsv")).run { words(checkNotNull(ayah("41:36"))) }
        val words = PictureWords(
            ayah,
            "And if there comes to you from Satan an evil suggestion.",
            "Fussilat 41:36",
            isQuran = true,
        )
        val look = PictureLook(SceneKind.GARDEN, 5)
        val alone = runBlocking { painter.paint(words, look, PictureShape.STORY) }.single()
        val onScreen = measurer.measure("Words on the screen ".repeat(40))
        val screen = createBitmap(onScreen.size.width, onScreen.size.height)
        repeat(12) { turn ->
            val beside = runBlocking {
                val picture = async { painter.paint(words, look, PictureShape.STORY) }
                while (picture.isActive) {
                    CanvasDrawScope().draw(
                        Density(1f),
                        LayoutDirection.Ltr,
                        Canvas(screen.asImageBitmap()),
                        onScreen.size.toSize(),
                    ) {
                        drawText(onScreen)
                    }
                    yield()
                }
                picture.await().single()
            }
            assertTrue("picture $turn is not whole", beside.sameAs(alone))
        }
    }

    private fun asset(name: String) = context.assets.open("quran/$name").reader().readText()
}
