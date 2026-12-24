package app.sabr

import android.app.Application
import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material3.LocalContentColor
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.core.graphics.createBitmap
import androidx.test.core.app.ApplicationProvider
import app.sabr.content.ReflectionLibrary
import app.sabr.core.filter.Allowlist
import app.sabr.core.guard.GuardSettings
import app.sabr.core.guard.NightWindow
import app.sabr.core.guard.ShieldLevel
import app.sabr.core.journey.Entry
import app.sabr.core.journey.Journey
import app.sabr.core.journey.Moment
import app.sabr.core.journey.MomentKind
import app.sabr.core.journey.Mood
import app.sabr.core.journey.Trigger
import app.sabr.core.practice.BeadPlace
import app.sabr.core.practice.Practice
import app.sabr.core.prayer.City
import app.sabr.core.prayer.PrayerCalculator
import app.sabr.core.prayer.PrayerName
import app.sabr.core.prayer.PrayerSettings
import app.sabr.core.protection.ProtectionSettings
import app.sabr.core.window.Light
import app.sabr.core.window.Scene
import app.sabr.core.window.Subject
import app.sabr.system.DeviceHealth
import app.sabr.system.SetupStep
import app.sabr.ui.CooldownUi
import app.sabr.ui.Destination
import app.sabr.ui.LocalWindowColors
import app.sabr.ui.Look
import app.sabr.ui.PrayerDay
import app.sabr.ui.SabrTheme
import app.sabr.ui.SabrUiState
import app.sabr.ui.screens.AdhkarScreen
import app.sabr.ui.screens.AllowlistScreen
import app.sabr.ui.screens.AllyGateScreen
import app.sabr.ui.screens.AllyScreen
import app.sabr.ui.screens.CalmScreen
import app.sabr.ui.screens.CooldownActions
import app.sabr.ui.screens.CooldownScreen
import app.sabr.ui.screens.DhikrScreen
import app.sabr.ui.screens.DiaryActions
import app.sabr.ui.screens.DiaryScreen
import app.sabr.ui.screens.GuardScreen
import app.sabr.ui.screens.GuardSetupScreen
import app.sabr.ui.screens.HeartScreen
import app.sabr.ui.screens.HomeActions
import app.sabr.ui.screens.HomeScreen
import app.sabr.ui.screens.HorizonActions
import app.sabr.ui.screens.HorizonBar
import app.sabr.ui.screens.LookChoice
import app.sabr.ui.screens.LookSheet
import app.sabr.ui.screens.OnboardingScreen
import app.sabr.ui.screens.PauseScreen
import app.sabr.ui.screens.Places
import app.sabr.ui.screens.PlacesHeader
import app.sabr.ui.screens.PrayerScreen
import app.sabr.ui.screens.PrayerSettingsScreen
import app.sabr.ui.screens.SettingsScreen
import app.sabr.ui.screens.Tab
import app.sabr.ui.screens.TawbahScreen
import app.sabr.ui.window.SabrWindow
import app.sabr.ui.window.WindowStage
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.ParameterizedRobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.io.File
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId

/**
 * Draws every new screen in each language without an emulator, and keeps the pictures in
 * build/screens for a person to look at. A crash, or a missing or badly formatted text, fails here.
 */
@RunWith(ParameterizedRobolectricTestRunner::class)
@Config(application = Application::class, qualifiers = "w411dp-h891dp-xhdpi")
class ScreenRenderingTest(private val language: String, private val light: Light) {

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
    fun home() = drawHome("home", state())

    @Test
    fun homeWithSetupLeft() = drawHome(
        "home-setup",
        state().copy(health = DeviceHealth(pendingSteps = listOf(SetupStep.GUARD, SetupStep.NOTIFICATIONS))),
    )

    @Test
    @Config(qualifiers = SMALL_PHONE)
    fun homeOnASmallPhone() = drawHome("home-small", state())

    @Test
    fun countdown() = draw("countdown") { Countdown() }

    @Test
    @Config(qualifiers = SMALL_PHONE)
    fun countdownOnASmallPhone() = draw("countdown-small") { Countdown() }

    @Test
    @Config(qualifiers = "w411dp-h1800dp-xhdpi")
    fun wholeCountdown() = draw("countdown-whole") { Countdown() }

    @Composable
    private fun Countdown() =
        CooldownScreen(waiting, 12, guard, reflections, CooldownActions({}, {}, {}, { _, _ -> }, {}))

    @Test
    fun guard() = drawPlace("guard", Tab.GUARD) { GuardScreen(state(), {}, {}, it) }

    @Test
    @Config(qualifiers = "w411dp-h1800dp-xhdpi")
    fun settings() = draw("settings") { SettingsScreen(state(), {}, {}, {}) }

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
    fun prayer() = drawPlace("prayer", Tab.PRAYER) { PrayerScreen(prayer, day, {}, {}, it) }

    @Test
    fun prayerSettings() = draw("prayer-settings") { PrayerSettingsScreen(prayer, {}, {}) }

    @Test
    fun heart() = drawPlace("heart", Tab.HEART) { HeartScreen(journey, practice, reflections, {}, {}, it) }

    @Test
    fun tawbah() = draw("tawbah") { TawbahScreen(reflections, {}, {}) }

    @Test
    fun adhkar() = draw("adhkar") { AdhkarScreen(reflections, {}, {}) {} }

    @Test
    @Config(qualifiers = "w411dp-h1800dp-xhdpi")
    fun diary() = draw("diary") { DiaryScreen(journey, DiaryActions({}, {}, {}, {}, {}, {})) }

    @Test
    fun dhikr() = draw("dhikr") { DhikrScreen(practice, reflections, {}, {}) }

    @Test
    fun pause() = draw("pause") { PauseScreen(PrayerName.ASR, "15:42", reflections, {}, {}) }

    @Test
    fun look() = drawPlace("look", Tab.HOME, isLookOpen = true) { HomeScreen(state(), HomeActions(), it) }

    @Test
    fun calm() = draw("calm") { CalmScreen(reflections, "For my children.", {}, {}, {}) }

    @Test
    fun homeWhenOff() = drawHome("home-off", state().copy(settings = state().settings.copy(isOn = false)))

    /** Home must fit the screen: what is below the fold, such as the way to turn focus off, would not be found. */
    private fun drawHome(name: String, state: SabrUiState) {
        var scroll: ScrollState? = null
        drawPlace(name, Tab.HOME) {
            scroll = it
            HomeScreen(state, HomeActions(), it)
        }
        assertEquals("Home scrolls", 0, scroll?.maxValue)
    }

    private val practice by lazy {
        val key = reflections.remembrances.first().key
        val today = LocalDate.now().toEpochDay()
        (1..80).fold(Practice().copy(beads = BeadPlace(0, 14))) { all, _ -> all.count(today, key, seconds = 3) }
    }

    private val day by lazy {
        val zone = ZoneId.of("Asia/Karachi")
        val now = LocalDateTime.of(2026, 3, 1, 14, 20).atZone(zone).toInstant()
        val calculator = PrayerCalculator(prayer)
        val date = LocalDate.of(2026, 3, 1)
        PrayerDay(now, date, calculator.timesOn(date), calculator.next(now, zone), light)
    }

    /** One of the four places, with its title above it and the horizon below. */
    private fun drawPlace(
        name: String,
        tab: Tab,
        isLookOpen: Boolean = false,
        page: @Composable (ScrollState) -> Unit,
    ) =
        draw(name, tab) {
            Box {
                val header = PlacesHeader(stringResource(tab.label), isLookOpen, {}, {})
                Places(rememberPagerState(tab.ordinal) { Tab.entries.size }, header) { shown, scroll ->
                    if (shown == tab) page(scroll)
                }
                HorizonBar(
                    selected = tab,
                    position = { tab.ordinal.toFloat() },
                    isOn = true,
                    actions = HorizonActions({}),
                    modifier = Modifier.align(Alignment.BottomCenter),
                )
                LookSheet(isLookOpen, LookChoice(Look(light), light) {}, "23", {}, {})
            }
        }

    private fun draw(name: String, tab: Tab? = null, screen: @Composable () -> Unit) {
        RuntimeEnvironment.setQualifiers("+$language")
        compose.activityRule.scenario.recreate()
        compose.mainClock.autoAdvance = false
        compose.activityRule.scenario.onActivity { activity ->
            activity.setContent {
                SabrTheme(light) {
                    val stage = remember { WindowStage() }
                    val subject = if (tab == null) Subject.Nothing else Subject.Places
                    stage.scene = Scene(light, subject = subject, day = "23", stars = 23, sun = day.sun(LocalContext.current))
                    CompositionLocalProvider(LocalContentColor provides LocalWindowColors.current.ink) {
                        SabrWindow(
                            stage,
                            { stage.compose((tab?.ordinal ?: 0).toFloat(), false, null, isAtPlaces = tab != null) },
                        ) { screen() }
                    }
                }
            }
        }
        compose.mainClock.advanceTimeBy(SETTLE_MILLIS)
        val folder = File("build/screens/$language-${light.name.lowercase()}").apply { mkdirs() }
        compose.activityRule.scenario.onActivity { activity ->
            val view = activity.window.decorView
            val picture = createBitmap(view.width, view.height)
            view.draw(Canvas(picture))
            File(folder, "$name.png").outputStream().use { picture.compress(Bitmap.CompressFormat.PNG, 100, it) }
        }
    }

    private fun Journey.withWins(): Journey = (1L..5L).fold(this) { journey, day ->
        val at = Instant.now().minusSeconds(day * 2 * 86_400)
        journey.with(Moment(at, MomentKind.OVERCAME, Trigger.ALONE))
            .write(
                Entry(at, Mood.entries[day.toInt() % Mood.entries.size], "Prayed fajr in the masjid with my father."),
            )
    }

    private fun state() = SabrUiState(
        isOnboarded = true,
        isTampered = false,
        settings = ProtectionSettings.protectedDefaults(0).copy(guard = guard),
        dayNumber = 23,
        stars = 23,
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
            arrayOf("en", Light.FAJR),
            arrayOf("en", Light.ISHA),
            arrayOf("ar", Light.MAGHRIB),
            arrayOf("ur", Light.DUHA),
        )
    }
}
