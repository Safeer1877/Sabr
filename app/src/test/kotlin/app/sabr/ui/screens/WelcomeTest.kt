package app.sabr.ui.screens

import android.app.Application
import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ApplicationProvider
import app.sabr.R
import app.sabr.core.protection.Beginning
import app.sabr.core.protection.Hope
import app.sabr.core.reminder.DailyReminder
import app.sabr.prayer.PrayerStore
import app.sabr.reminder.ReminderStore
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
    private val reminders = ReminderStore(context)
    private var beginning: Beginning? = null

    private fun show() = compose.setContent {
        OnboardingScreen(wasDeclined = false, WelcomeActions(PrayerStore(context), reminders) { beginning = it })
    }

    private fun tap(text: Int) = compose.onNodeWithText(context.getString(text)).performScrollTo().performClick()

    private fun next(text: Int = R.string.setup_continue) = compose.onNodeWithText(
        context.getString(text),
    ).performClick()

    @Test
    fun `every answer reaches Sabr, and nothing is on before it was chosen`() {
        show()
        next(R.string.welcome_begin)
        tap(R.string.wish_pictures)
        tap(R.string.wish_quran)
        next()
        tap(R.string.welcome_wait)
        compose.onNodeWithText(context.getString(R.string.strength_cooldown_minutes, 15)).performClick()
        next()
        assertTrue(reminders.settings.value.daily.isEmpty())
        tap(R.string.moment_title)
        compose.onNodeWithText(context.getString(R.string.moment_title)).assertIsOn()
        next()
        assertNull(beginning)
        next(R.string.welcome_turn_on)
        assertEquals(Beginning(setOf(Hope.PICTURES, Hope.QURAN), 15), beginning)
        assertEquals(setOf(DailyReminder.MOMENT), reminders.settings.value.daily.keys)
    }

    @Test
    fun `whoever hopes for nothing in particular is not asked about reminders`() {
        show()
        next(R.string.welcome_begin)
        next()
        next()
        next(R.string.welcome_turn_on)
        assertEquals(Beginning(), beginning)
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
        next(R.string.setup_go_home)
        assertTrue(isDone)
    }
}
