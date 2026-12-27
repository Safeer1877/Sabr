package app.sabr.ui.feed

import android.app.Application
import android.content.Context
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.test.core.app.ApplicationProvider
import app.sabr.content.BookLibrary
import app.sabr.core.window.Light
import app.sabr.ui.SabrTheme
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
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
            val all = runBlocking(Dispatchers.Default) {
                shapes.map { async { painter.paint(words, look, it) } }.awaitAll()
            }
            assertEquals(shapes.map { it.high }, all.map { it.single().height })
        }
    }
}
