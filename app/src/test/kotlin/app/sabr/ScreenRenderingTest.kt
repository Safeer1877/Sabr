package app.sabr

import android.app.Application
import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Box
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.core.graphics.createBitmap
import androidx.test.core.app.ApplicationProvider
import app.sabr.content.ReflectionLibrary
import app.sabr.core.filter.Allowlist
import app.sabr.core.guard.GuardSettings
import app.sabr.core.guard.NightWindow
import app.sabr.core.guard.ShieldLevel
import app.sabr.core.journey.Journey
import app.sabr.core.journey.Moment
import app.sabr.core.journey.MomentKind
import app.sabr.core.journey.Trigger
import app.sabr.core.prayer.City
import app.sabr.core.prayer.PrayerName
import app.sabr.core.prayer.PrayerSettings
import app.sabr.core.protection.ProtectionSettings
import app.sabr.system.DeviceHealth
import app.sabr.ui.CooldownUi
import app.sabr.ui.Destination
import app.sabr.ui.SabrTheme
import app.sabr.ui.SabrUiState
import app.sabr.ui.ThemeMode
import app.sabr.ui.design.StudioBackground
import app.sabr.ui.screens.AdhkarScreen
import app.sabr.ui.screens.AllowlistScreen
import app.sabr.ui.screens.AllyGateScreen
import app.sabr.ui.screens.AllyScreen
import app.sabr.ui.screens.BottomTabs
import app.sabr.ui.screens.CooldownScreen
import app.sabr.ui.screens.GuardScreen
import app.sabr.ui.screens.GuardSetupScreen
import app.sabr.ui.screens.HeartScreen
import app.sabr.ui.screens.HomeScreen
import app.sabr.ui.screens.JourneyScreen
import app.sabr.ui.screens.OnboardingScreen
import app.sabr.ui.screens.PauseScreen
import app.sabr.ui.screens.PrayerScreen
import app.sabr.ui.screens.PrayerSettingsScreen
import app.sabr.ui.screens.SettingsScreen
import app.sabr.ui.screens.Tab
import app.sabr.ui.screens.TawbahScreen
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.ParameterizedRobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.io.File
import java.time.Instant

/**
 * Draws every new screen in each language without an emulator, and keeps the pictures in
 * build/screens for a person to look at. A crash, or a missing or badly formatted text, fails here.
 */
@RunWith(ParameterizedRobolectricTestRunner::class)
@Config(application = Application::class, qualifiers = "w411dp-h891dp-xhdpi")
class ScreenRenderingTest(private val language: String, private val mode: ThemeMode) {

    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val reflections by lazy {
        ReflectionLibrary(
            ApplicationProvider.getApplicationContext<Application>().assets,
        )
    }
    private val prayer = PrayerSettings(City("Lahore", "PK", 31.558, 74.3507, "Asia/Karachi"), remind = true)
    private val guard = GuardSettings(
        hideShortVideos = true,
        checkBrowsers = true,
        shieldLevel = ShieldLevel.STANDARD,
        pausedApps = setOf("com.instagram.android"),
        pauseAtPrayer = true,
        night = NightWindow(1_350, 270),
        uncheckedApps = setOf("com.example.bank"),
    )
    private val waiting = CooldownUi(250_000, 0.4f, isComplete = false, turnsOff = true, isLongWait = false)
    private val journey = Journey("For my children, and to stand before Allah with a clean heart.").withWins()

    @Test
    fun home() = draw("home", Tab.HOME) { HomeScreen(state(), {}, {}, {}, {}, {}) }

    @Test
    @Config(qualifiers = SMALL_PHONE)
    fun homeOnASmallPhone() = draw("home-small", Tab.HOME) { HomeScreen(state(), {}, {}, {}, {}, {}) }

    @Test
    fun countdown() = draw("countdown") { CooldownScreen(waiting, 12, reflections, {}, {}, {}) }

    @Test
    @Config(qualifiers = SMALL_PHONE)
    fun countdownOnASmallPhone() = draw("countdown-small") { CooldownScreen(waiting, 12, reflections, {}, {}, {}) }

    @Test
    fun guard() = draw("guard", Tab.GUARD) { GuardScreen(state(), {}, {}) }

    @Test
    @Config(qualifiers = "w411dp-h1800dp-xhdpi")
    fun settings() = draw("settings") { SettingsScreen(state(), mode, {}, {}, {}) }

    @Test
    fun onboarding() = draw("onboarding") { OnboardingScreen(consentDeclined = false) {} }

    @Test
    fun unlock() = draw("unlock") {
        AllowlistScreen(emptySet(), "library.example.com", { Allowlist.Check.InvalidName }, {}, {})
    }

    @Test
    fun guardSetup() = draw("guard-setup") { GuardSetupScreen(isAllowed = false) {} }

    @Test
    fun ally() = draw("ally") { AllyScreen(hasAlly = false, {}, {}, {}) }

    @Test
    fun allyGate() = draw("ally-gate") { AllyGateScreen(isWrong = true, {}, {}, {}) }

    @Test
    fun prayer() = draw("prayer", Tab.PRAYER) { PrayerScreen(prayer, {}, {}) }

    @Test
    fun prayerSettings() = draw("prayer-settings") { PrayerSettingsScreen(prayer, {}, {}) }

    @Test
    fun heart() = draw("heart", Tab.HEART) { HeartScreen(journey) {} }

    @Test
    fun tawbah() = draw("tawbah") { TawbahScreen(reflections, {}, {}) }

    @Test
    fun adhkar() = draw("adhkar") { AdhkarScreen(reflections) {} }

    @Test
    fun journey() = draw("journey") { JourneyScreen(journey, {}, {}, {}) }

    @Test
    fun pause() = draw("pause") { PauseScreen(PrayerName.ASR, "15:42", reflections, {}, {}) }

    private fun draw(name: String, tab: Tab? = null, screen: @Composable () -> Unit) {
        RuntimeEnvironment.setQualifiers("+$language")
        compose.activityRule.scenario.recreate()
        compose.mainClock.autoAdvance = false
        compose.activityRule.scenario.onActivity { activity ->
            activity.setContent {
                SabrTheme(mode) {
                    CompositionLocalProvider(LocalContentColor provides MaterialTheme.colorScheme.onBackground) {
                        StudioBackground {
                            Box {
                                screen()
                                tab?.let { BottomTabs(it, {}, Modifier.align(Alignment.BottomCenter)) }
                            }
                        }
                    }
                }
            }
        }
        compose.mainClock.advanceTimeBy(SETTLE_MILLIS)
        val folder = File("build/screens/$language-${mode.name.lowercase()}").apply { mkdirs() }
        compose.activityRule.scenario.onActivity { activity ->
            val view = activity.window.decorView
            val picture = createBitmap(view.width, view.height)
            view.draw(Canvas(picture))
            File(folder, "$name.png").outputStream().use { picture.compress(Bitmap.CompressFormat.PNG, 100, it) }
        }
    }

    private fun Journey.withWins(): Journey = (1L..5L).fold(this) { journey, day ->
        journey.with(Moment(Instant.ofEpochSecond(day * 86_400), MomentKind.OVERCAME, Trigger.ALONE))
    }

    private fun state() = SabrUiState(
        isOnboarded = true,
        isTampered = false,
        settings = ProtectionSettings.protectedDefaults(0).copy(guard = guard),
        dayNumber = 23,
        blockedToday = 4,
        isFilterReady = true,
        isProtectionRunning = true,
        health = DeviceHealth(),
        oemGuide = null,
        isDeviceOwner = false,
        destination = Destination.HOME,
        cooldown = null,
        showAlwaysOnReminder = false,
        reminderMentionsLockdown = false,
        activationRequested = false,
        hasCity = true,
    )

    companion object {
        const val SMALL_PHONE = "w360dp-h640dp-xhdpi"

        private const val SETTLE_MILLIS = 2_000L

        @JvmStatic
        @ParameterizedRobolectricTestRunner.Parameters(name = "{0} {1}")
        fun parameters(): List<Array<Any>> = listOf(
            arrayOf("en", ThemeMode.DARK),
            arrayOf("en", ThemeMode.LIGHT),
            arrayOf("ar", ThemeMode.DARK),
            arrayOf("ur", ThemeMode.LIGHT),
        )
    }
}
