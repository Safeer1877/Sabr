package app.sabr

import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.lifecycle.Lifecycle
import androidx.test.ext.junit.runners.AndroidJUnit4
import app.sabr.ui.MainActivity
import app.sabr.ui.TestTags
import kotlinx.coroutines.test.StandardTestDispatcher
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@OptIn(ExperimentalTestApi::class)
@RunWith(AndroidJUnit4::class)
class CooldownFlowTest {

    /** Work comes back to the thread of the screen, as on a phone, and not to whichever thread had news. */
    @get:Rule
    val compose = createAndroidComposeRule<MainActivity>(StandardTestDispatcher())

    private val protection get() = TestEnvironment.container.protection

    // The button at the end of the protection page needs a long hold; TalkBack's double tap (the semantics click used
    // here) starts the same countdown, which is the safeguard these tests check.
    @Before
    fun turnOnAndOpenCountdown() {
        protection.turnOn()
        compose.waitForIdle()
        // One touch each. On a slow phone the page may take a moment, but a touch that is lost still fails here.
        val walker = Walker(compose)
        walker.tapTag(TestTags.SETTINGS_OPEN)
        walker.tapTag(TestTags.PROTECTION_OPEN)
        compose.onNodeWithTag(
            TestTags.PROTECTION_TURN_OFF,
        ).performScrollTo().performSemanticsAction(SemanticsActions.OnClick)
        compose.onNodeWithTag(TestTags.COOLDOWN_TIMER).performScrollTo().assertIsDisplayed()
        assertNotNull(protection.currentProtection().pendingChange)
    }

    @Test
    fun leavingTheScreenResetsTheCountdown() {
        compose.activityRule.scenario.moveToState(Lifecycle.State.CREATED)
        assertNull(protection.currentProtection().pendingChange)
        assertTrue(protection.currentProtection().settings.isOn)
        compose.activityRule.scenario.moveToState(Lifecycle.State.RESUMED)
        // Whoever opens the phone next finds Home, not the page about protection.
        compose.waitUntil(HOME_ARRIVES_MILLIS) {
            compose.onAllNodesWithTag(TestTags.HOME_DAYS).fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithTag(TestTags.PROTECTION_STATUS).assertDoesNotExist()
        compose.onNodeWithTag(TestTags.HOME_DAYS).assertIsDisplayed()
    }

    @Test
    fun stayingProtectedCancelsTheCountdown() {
        compose.onNodeWithTag(TestTags.COOLDOWN_STAY).performScrollTo().performClick()
        assertNull(protection.currentProtection().pendingChange)
        compose.onNodeWithTag(TestTags.PROTECTION_STATUS).performScrollTo().assertIsDisplayed()
    }

    @Test
    fun theChangeCannotBeConfirmedBeforeTheCountdownEnds() {
        compose.onNodeWithTag(TestTags.COOLDOWN_CONFIRM).assertDoesNotExist()
        assertTrue(protection.completePending().settings.isOn)
        assertNotNull(protection.currentProtection().pendingChange)
    }

    @Test
    fun rotatingThePhoneKeepsTheCountdown() {
        compose.activityRule.scenario.recreate()
        compose.onNodeWithTag(TestTags.COOLDOWN_TIMER).performScrollTo().assertIsDisplayed()
        assertNotNull(protection.currentProtection().pendingChange)
    }

    private companion object {
        const val HOME_ARRIVES_MILLIS = 10_000L
    }
}
