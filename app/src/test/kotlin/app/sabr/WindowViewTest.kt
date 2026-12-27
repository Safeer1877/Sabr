package app.sabr

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import app.sabr.core.window.Light
import app.sabr.core.window.Scene
import app.sabr.ui.window.WindowView
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.concurrent.thread

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class)
class WindowViewTest {

    @Test
    fun aChangeFromAnotherThreadIsShownAndBreaksNothing() {
        val view = WindowView(ApplicationProvider.getApplicationContext(), Scene(Light.FAJR), {}, {})
        var problem: Throwable? = null

        val other = thread(start = false) { view.scene = Scene(Light.ISHA) }
        other.setUncaughtExceptionHandler { _, thrown -> problem = thrown }
        other.start()
        other.join()

        assertNull(problem)
        assertEquals(Light.ISHA, view.scene.light)
    }

    /** Android shows nothing of an app until every surface says it is ready, and the 3D one is the slowest. */
    @Test
    fun theFirstPageDoesNotWaitForTheFirstPictureIn3D() {
        val view = WindowView(ApplicationProvider.getApplicationContext(), Scene(Light.FAJR), {}, {})
        var mayShow = false

        view.surfaceRedrawNeededAsync(view.holder) { mayShow = true }

        assertTrue("Android would keep the page back until the chip has drawn", mayShow)
    }
}
