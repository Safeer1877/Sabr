package app.sabr

import android.app.Application
import android.opengl.GLSurfaceView
import androidx.test.core.app.ApplicationProvider
import app.sabr.core.window.Light
import app.sabr.core.window.Scene
import app.sabr.ui.window.WindowView
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.Implements
import org.robolectric.shadows.ShadowSurfaceView
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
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

    /** Android closes an app that keeps it waiting, and a slow phone can need seconds for one picture in 3D. */
    @Test
    @Config(shadows = [RealDrawingThread::class])
    fun whoeverLeavesOrComesBackNeverWaitsForAPicture() {
        val view = WindowView(ApplicationProvider.getApplicationContext(), Scene(Light.FAJR), {}, {})
        val isDrawing = CountDownLatch(1)
        val hasLeft = CountDownLatch(1)
        var waited = false
        view.queueEvent {
            isDrawing.countDown()
            waited = !hasLeft.await(PATIENCE_SECONDS, TimeUnit.SECONDS)
        }
        assertTrue(isDrawing.await(PATIENCE_SECONDS, TimeUnit.SECONDS))

        view.onPause()
        view.onResume()
        hasLeft.countDown()

        assertFalse("Leaving waited until the picture was done", waited)
    }

    private companion object {
        const val PATIENCE_SECONDS = 3L
    }
}

/** Robolectric's own stand-in leaves out how this view pauses and wakes. This one leaves Android's as it is. */
@Implements(GLSurfaceView::class)
class RealDrawingThread : ShadowSurfaceView()
