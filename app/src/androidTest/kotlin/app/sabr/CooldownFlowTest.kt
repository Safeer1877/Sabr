package app.sabr

import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.lifecycle.Lifecycle
import androidx.test.ext.junit.runners.AndroidJUnit4
import app.sabr.ui.MainActivity
import app.sabr.ui.TestTags
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class CooldownFlowTest {

    @get:Rule
    val compose = createAndroidComposeRule<MainActivity>()

    private val protection get() = TestEnvironment.container.protection

    // Home's switch needs a long hold to turn off; TalkBack's double tap (the semantics click used
    // here) starts the same countdown, which is the safeguard these tests check.
    @Before
    fun turnOnAndOpenCountdown() {
        protection.turnOn()
        compose.waitForIdle()
        compose.onNodeWithTag(TestTags.HOME_TURN_OFF).performScrollTo().performSemanticsAction(SemanticsActions.OnClick)
        compose.onNodeWithTag(TestTags.COOLDOWN_TIMER).performScrollTo().assertIsDisplayed()
        assertNotNull(protection.currentProtection().pendingChange)
    }

    @Test
    fun leavingTheScreenResetsTheCountdown() {
        compose.activityRule.scenario.moveToState(Lifecycle.State.CREATED)
        assertNull(protection.currentProtection().pendingChange)
        assertTrue(protection.currentProtection().settings.isOn)
        compose.activityRule.scenario.moveToState(Lifecycle.State.RESUMED)
        compose.onNodeWithTag(TestTags.HOME_STATUS).assertIsDisplayed()
    }

    @Test
    fun stayingProtectedCancelsTheCountdown() {
        compose.onNodeWithTag(TestTags.COOLDOWN_STAY).performScrollTo().performClick()
        assertNull(protection.currentProtection().pendingChange)
        compose.onNodeWithTag(TestTags.HOME_STATUS).assertIsDisplayed()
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
}
