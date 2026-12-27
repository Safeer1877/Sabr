package app.sabr.guard

import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.android.controller.ActivityController
import org.robolectric.annotation.Config
import java.time.Duration

/** The door's own step back may arrive when its reason is already on the screen. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class ReasonStaysTest {

    @Test
    fun aLateStepBackOfTheDoorDoesNotCloseTheReasonHoweverLate() {
        val page = open(mayStepBackLate = true)
        pressBackAfter(Duration.ofSeconds(4), page)
        assertFalse("Closed by the door itself", page.get().isFinishing)
        pressBackAfter(Duration.ofSeconds(1), page)
        assertTrue("Nobody may be held here", page.get().isFinishing)
    }

    @Test
    fun aPersonLeavesWithOneStep() {
        val page = open(mayStepBackLate = false)
        pressBackAfter(Duration.ofSeconds(4), page)
        assertTrue(page.get().isFinishing)
    }

    private fun open(mayStepBackLate: Boolean): ActivityController<PauseActivity> = Robolectric.buildActivity(
        PauseActivity::class.java,
        PauseActivity.doorIntent(ApplicationProvider.getApplicationContext(), mayStepBackLate),
    ).setup()

    private fun pressBackAfter(time: Duration, page: ActivityController<PauseActivity>) {
        shadowOf(page.get().mainLooper).idleFor(time)
        page.get().onBackPressedDispatcher.onBackPressed()
    }
}
