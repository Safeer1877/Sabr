package app.sabr.guard

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** A force-stop ends Sabr before it can say anything, and Android switches Guard off with it. */
@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [34])
class GuardWatchTest {

    private var isAllowed = true
    private var isNeeded = true
    private var told = 0

    @Test
    fun theNextStartSaysThatGuardIsGone() {
        start().onConnected()
        isAllowed = false
        start().tellIfSwitchedOff()
        assertEquals(1, told)
    }

    @Test
    fun onceIsEnough() {
        start().onConnected()
        isAllowed = false
        start().tellIfSwitchedOff()
        start().tellIfSwitchedOff()
        assertEquals(1, told)
    }

    @Test
    fun nothingIsSaidToSomebodyWhoNeverSwitchedItOn() {
        isAllowed = false
        start().tellIfSwitchedOff()
        assertEquals(0, told)
    }

    @Test
    fun nothingIsSaidWhileItIsOnOrHasNothingToDo() {
        start().onConnected()
        start().tellIfSwitchedOff()
        isAllowed = false
        isNeeded = false
        start().tellIfSwitchedOff()
        assertEquals(0, told)
    }

    @Test
    fun itSpeaksAgainAfterGuardWasBack() {
        start().onConnected()
        isAllowed = false
        start().tellIfSwitchedOff()
        isAllowed = true
        start().onConnected()
        isAllowed = false
        start().tellIfSwitchedOff()
        assertEquals(2, told)
    }

    /** Sabr as it starts, with nothing left but what it wrote down. */
    private fun start() = GuardWatch(
        ApplicationProvider.getApplicationContext(),
        { isNeeded },
        { isAllowed },
    ) { told++ }
}
