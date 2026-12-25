package app.sabr.ui.screens

import android.app.Application
import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ApplicationProvider
import app.sabr.R
import app.sabr.core.practice.Hope
import app.sabr.core.protection.Beginning
import app.sabr.core.protection.Care
import app.sabr.core.protection.ProtectionSettings
import app.sabr.prayer.PrayerStore
import app.sabr.system.DeviceHealth
import app.sabr.system.SetupStep
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, qualifiers = "w411dp-h891dp-xhdpi")
class WelcomeTest {

    @get:Rule
    val compose = createComposeRule()

    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val prayers = PrayerStore(context)
    private var hopes: Set<Hope>? = null

    private fun show() = compose.setContent { OnboardingScreen(WelcomeActions(prayers) { hopes = it }) }

    private fun tap(text: Int) = compose.onNodeWithText(context.getString(text)).performScrollTo().performClick()

    private fun next(text: Int = R.string.setup_continue) = compose.onNodeWithText(
        context.getString(text),
    ).performClick()

    @Test
    fun `every hope reaches Sabr, and the city is asked for only by whoever hopes to pray on time`() {
        show()
        next(R.string.welcome_begin)
        tap(R.string.wish_prayer)
        tap(R.string.wish_dhikr)
        next()
        compose.onNodeWithText(context.getString(R.string.welcome_city)).assertIsDisplayed()
        next()
        assertNull(hopes)
        next(R.string.welcome_start)
        assertEquals(setOf(Hope.PRAYER, Hope.DHIKR), hopes)
        assertNull("the city was left for later", prayers.settings.value)
    }

    @Test
    fun `whoever hopes for nothing in particular is in after three taps`() {
        show()
        next(R.string.welcome_begin)
        next()
        next(R.string.welcome_start)
        assertEquals(emptySet<Hope>(), hopes)
    }

    @Test
    fun `protection sets up what was chosen, and nothing before the last step`() {
        var beginning: Beginning? = null
        compose.setContent {
            ProtectScreen(ProtectionSettings.notBegun(), wasDeclined = false, { beginning = it }, onBack = {})
        }
        tap(R.string.wish_scrolling)
        next()
        compose.onNodeWithText(context.getString(R.string.strength_cooldown_minutes, 15)).performClick()
        next()
        assertNull(beginning)
        next(R.string.welcome_turn_on)
        assertEquals(Beginning(setOf(Care.SCROLLING), 15), beginning)
    }

    @Test
    fun `a permission can be left for later, and nobody is asked for it twice`() {
        var isDone = false
        val health = DeviceHealth(pendingSteps = listOf(SetupStep.ALWAYS_ON, SetupStep.NOTIFICATIONS))
        compose.setContent { SetupScreen(health) { isDone = true } }
        compose.onNodeWithText(context.getString(R.string.setup_notifications_title)).assertIsDisplayed()
        next(R.string.setup_not_now)
        compose.onNodeWithText(context.getString(R.string.setup_always_on_title)).assertIsDisplayed()
        next(R.string.setup_not_now)
        compose.onNodeWithText(context.getString(R.string.setup_partly_title)).assertIsDisplayed()
        next(R.string.after_off_done)
        assertTrue(isDone)
    }
}
