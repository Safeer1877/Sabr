package app.sabr

import android.app.Application
import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.Looper
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material3.LocalContentColor
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.dp
import androidx.core.graphics.createBitmap
import androidx.test.core.app.ApplicationProvider
import app.sabr.content.BookLibrary
import app.sabr.content.Guide
import app.sabr.content.ReaderLook
import app.sabr.content.ReflectionLibrary
import app.sabr.core.feed.DailyCards
import app.sabr.core.feed.FeedCard
import app.sabr.core.feed.HadithTaste
import app.sabr.core.filter.Allowlist
import app.sabr.core.guard.GuardSettings
import app.sabr.core.guard.NightWindow
import app.sabr.core.guard.Pause
import app.sabr.core.guard.ShieldLevel
import app.sabr.core.journey.Entry
import app.sabr.core.journey.Journey
import app.sabr.core.journey.Moment
import app.sabr.core.journey.MomentKind
import app.sabr.core.journey.Mood
import app.sabr.core.journey.Trigger
import app.sabr.core.practice.BeadPlace
import app.sabr.core.practice.Practice
import app.sabr.core.practice.PracticeDay
import app.sabr.core.practice.Saved
import app.sabr.core.practice.SavedKind
import app.sabr.core.practice.Step
import app.sabr.core.prayer.City
import app.sabr.core.prayer.MosqueTimes
import app.sabr.core.prayer.PrayerCalculator
import app.sabr.core.prayer.PrayerName
import app.sabr.core.prayer.PrayerSettings
import app.sabr.core.protection.ProtectionSettings
import app.sabr.core.quran.Quran
import app.sabr.core.quran.ReadingNews
import app.sabr.core.quran.WordPlace
import app.sabr.core.reminder.DailyReminder
import app.sabr.core.reminder.ReminderSettings
import app.sabr.core.window.Light
import app.sabr.core.window.Scene
import app.sabr.core.window.Subject
import app.sabr.move.MoveResult
import app.sabr.prayer.PrayerStore
import app.sabr.recitation.Recitation
import app.sabr.recitation.RecitationStore
import app.sabr.recitation.Reciter
import app.sabr.sound.Bed
import app.sabr.system.DeviceHealth
import app.sabr.system.SetupStep
import app.sabr.ui.CooldownUi
import app.sabr.ui.Destination
import app.sabr.ui.LocalWindowColors
import app.sabr.ui.Look
import app.sabr.ui.PrayerDay
import app.sabr.ui.SabrTheme
import app.sabr.ui.SabrUiState
import app.sabr.ui.TestTags
import app.sabr.ui.feed.BedSheet
import app.sabr.ui.feed.Feed
import app.sabr.ui.feed.FeedActions
import app.sabr.ui.feed.FeedScreen
import app.sabr.ui.feed.FeedState
import app.sabr.ui.feed.LearnedSheet
import app.sabr.ui.feed.LivingScene
import app.sabr.ui.feed.PictureLook
import app.sabr.ui.feed.SceneKind
import app.sabr.ui.feed.ShareBox
import app.sabr.ui.feed.ShareSheet
import app.sabr.ui.feed.Shareable
import app.sabr.ui.feed.shareable
import app.sabr.ui.reading.AskScreen
import app.sabr.ui.reading.AyahSheet
import app.sabr.ui.reading.FindActions
import app.sabr.ui.reading.FindPlace
import app.sabr.ui.reading.FindScreen
import app.sabr.ui.reading.HadithActions
import app.sabr.ui.reading.HadithScreen
import app.sabr.ui.reading.HadithSheet
import app.sabr.ui.reading.KeptScreen
import app.sabr.ui.reading.MomentActions
import app.sabr.ui.reading.MomentScreen
import app.sabr.ui.reading.OpenBook
import app.sabr.ui.reading.QuranActions
import app.sabr.ui.reading.QuranScreen
import app.sabr.ui.reading.ReaderActions
import app.sabr.ui.reading.ReaderLookSheet
import app.sabr.ui.reading.ReaderScreen
import app.sabr.ui.reading.ReaderState
import app.sabr.ui.reading.ReadingLight
import app.sabr.ui.reading.RecitersScreen
import app.sabr.ui.reading.TranslationsScreen
import app.sabr.ui.reading.WayActions
import app.sabr.ui.reading.WayScreen
import app.sabr.ui.reading.placeOf
import app.sabr.ui.screens.AdhkarScreen
import app.sabr.ui.screens.AllowlistScreen
import app.sabr.ui.screens.AllyGateScreen
import app.sabr.ui.screens.AllyScreen
import app.sabr.ui.screens.BeadsScreen
import app.sabr.ui.screens.CalmScreen
import app.sabr.ui.screens.CooldownActions
import app.sabr.ui.screens.CooldownScreen
import app.sabr.ui.screens.DhikrScreen
import app.sabr.ui.screens.DiaryActions
import app.sabr.ui.screens.DiaryScreen
import app.sabr.ui.screens.GuardSetupScreen
import app.sabr.ui.screens.GuardStep
import app.sabr.ui.screens.GuardWay
import app.sabr.ui.screens.GuardWaySteps
import app.sabr.ui.screens.HeartScreen
import app.sabr.ui.screens.HomeActions
import app.sabr.ui.screens.HomeScreen
import app.sabr.ui.screens.HorizonActions
import app.sabr.ui.screens.HorizonBar
import app.sabr.ui.screens.LookChoice
import app.sabr.ui.screens.LookSheet
import app.sabr.ui.screens.MosqueScreen
import app.sabr.ui.screens.MoveActions
import app.sabr.ui.screens.MovePage
import app.sabr.ui.screens.MoveState
import app.sabr.ui.screens.OnboardingScreen
import app.sabr.ui.screens.PauseScreen
import app.sabr.ui.screens.Places
import app.sabr.ui.screens.PlacesHeader
import app.sabr.ui.screens.PrayerScreen
import app.sabr.ui.screens.PrayerSettingsScreen
import app.sabr.ui.screens.ProtectScreen
import app.sabr.ui.screens.ProtectionActions
import app.sabr.ui.screens.ProtectionScreen
import app.sabr.ui.screens.RemindersActions
import app.sabr.ui.screens.RemindersScreen
import app.sabr.ui.screens.RemindersState
import app.sabr.ui.screens.ScreenColumn
import app.sabr.ui.screens.SettingsScreen
import app.sabr.ui.screens.SetupScreen
import app.sabr.ui.screens.StepOfNow
import app.sabr.ui.screens.StrengthScreen
import app.sabr.ui.screens.Tab
import app.sabr.ui.screens.TawbahScreen
import app.sabr.ui.screens.WelcomeActions
import app.sabr.ui.screens.WordsOfToday
import app.sabr.ui.screens.YearsActions
import app.sabr.ui.screens.YearsScreen
import app.sabr.ui.screens.guardLayers
import app.sabr.ui.today
import app.sabr.ui.window.LocalWindowStage
import app.sabr.ui.window.SabrWindow
import app.sabr.ui.window.WindowStage
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.ParameterizedRobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.io.File
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.util.TimeZone
import androidx.compose.foundation.Canvas as ComposeCanvas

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

    /** How large the phone is set to write. */
    private var letters = System.getenv("TEXT_SCALE")?.toFloat() ?: 1f

    private val phoneZone = TimeZone.getDefault()

    @Before
    fun liveInLahore() = TimeZone.setDefault(TimeZone.getTimeZone("Asia/Karachi"))

    @After
    fun goHome() = TimeZone.setDefault(phoneZone)

    @Test
    fun home() = drawHome("home")

    @Test
    fun homeThatNeedsTheUser() = drawHome("home-needs-you", needsUser = true)

    @Test
    fun homeOnTheFirstDay() = drawHome("home-first-day", practice = Practice().visit(today()))

    @Test
    @Config(qualifiers = SMALL_PHONE)
    fun homeOnTheFirstDayOnASmallPhone() =
        drawHome("home-needs-you-small", practice = Practice().visit(today()), needsUser = true)

    @Test
    @Config(qualifiers = SMALL_PHONE)
    fun homeOnASmallPhone() = drawHome("home-small")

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
        CooldownScreen(waiting, 12, guard, reflections, CooldownActions({}, {}, {}, {}, { _, _ -> }, {}))

    @Test
    fun protection() = drawProtection("protection", state().copy(isGuardAllowed = true))

    @Test
    @Config(qualifiers = "w411dp-h4200dp-xhdpi")
    fun wholeProtection() = drawProtection("protection-whole", state().copy(isGuardAllowed = true))

    @Test
    fun protectionWithoutPermission() = drawProtection(
        "protection-waiting",
        state().copy(health = DeviceHealth(pendingSteps = listOf(SetupStep.GUARD))),
    )

    @Test
    fun protectionWithStepsLeft() = drawProtection(
        "protection-steps",
        state().copy(health = DeviceHealth(pendingSteps = listOf(SetupStep.BATTERY, SetupStep.NOTIFICATIONS))),
    )

    @Test
    fun protectionWhenOff() =
        drawProtection("protection-off", state().copy(settings = state().settings.copy(isOn = false)))

    private fun drawProtection(name: String, state: SabrUiState) = draw(name) {
        ProtectionScreen(state, ProtectionActions())
    }

    @Test
    @Config(qualifiers = "w411dp-h1800dp-xhdpi")
    fun settings() = draw("settings") { SettingsScreen(state(), {}, {}, {}) }

    @Test
    fun settingsOfSomeoneNew() = draw("settings-new") {
        SettingsScreen(state().copy(settings = ProtectionSettings.notBegun()), {}, {}, {})
    }

    @Test
    @Config(qualifiers = "w411dp-h1800dp-xhdpi")
    fun strength() = draw("strength") { StrengthScreen(state(), {}, {}, {}) }

    @Test
    fun welcome() = drawWelcome("welcome", 0)

    @Test
    fun welcomeHopes() = drawWelcome("welcome-hopes", 1)

    @Test
    fun welcomeCity() = drawWelcome("welcome-city", 2, needsCities = true)

    @Test
    fun welcomeFirstDay() = drawWelcome("welcome-first-day", 3)

    @Test
    @Config(qualifiers = SMALL_PHONE)
    fun welcomeOnASmallPhone() = drawWelcome("welcome-small", 0)

    @Test
    @Config(qualifiers = SMALL_PHONE)
    fun welcomeCityOnASmallPhone() = drawWelcome("welcome-city-small", 2, needsCities = true)

    @Test
    fun welcomeInLargeLetters() {
        letters = LARGE_LETTERS
        drawWelcome("welcome-hopes-large", 1)
    }

    private fun drawWelcome(name: String, step: Int, needsCities: Boolean = false) =
        draw(name, needsBooks = needsCities) {
            val context = LocalContext.current
            OnboardingScreen(remember { WelcomeActions(PrayerStore(context)) {} }, startAt = step)
        }

    @Test
    fun protectWhat() = drawProtect("protect-what", 0)

    @Test
    fun protectWait() = drawProtect("protect-wait", 1)

    @Test
    fun protectTurnOn() = drawProtect("protect-turn-on", 2)

    @Test
    @Config(qualifiers = SMALL_PHONE)
    fun protectTurnOnOnASmallPhone() = drawProtect("protect-turn-on-small", 2)

    private fun drawProtect(name: String, step: Int) = draw(name) {
        ProtectScreen(ProtectionSettings.notBegun(), wasDeclined = false, {}, {}, startAt = step)
    }

    @Test
    fun setupNotifications() = drawSetup("setup-notifications", SetupStep.NOTIFICATIONS)

    @Test
    fun setupGuard() = drawSetup("setup-guard", SetupStep.GUARD)

    @Test
    fun setupAlwaysOn() = drawSetup("setup-always-on", SetupStep.ALWAYS_ON)

    @Test
    fun setupEnd() = drawSetup("setup-end")

    private fun drawSetup(name: String, vararg steps: SetupStep) =
        draw(name) { SetupScreen(DeviceHealth(pendingSteps = steps.toList())) {} }

    @Test
    @Config(qualifiers = "w411dp-h1800dp-xhdpi")
    fun reminders() = draw("reminders") {
        val settings = ReminderSettings(minutesBefore = 10, daily = mapOf(DailyReminder.MOMENT to 1_230))
        RemindersScreen(
            RemindersState(callsToPrayer = true, hasCity = true, isResting = false, settings),
            RemindersActions({}, {}, {}),
        )
    }

    @Test
    fun unlock() = draw("unlock") {
        AllowlistScreen(emptySet(), "library.example.com", { Allowlist.Check.InvalidName }, {}, {})
    }

    @Test
    fun guardSetup() = draw("guard-setup") { GuardSetupScreen(isAllowed = false) {} }

    @Test
    fun guardWayTry() = drawWay("guard-way-1", GuardStep.TRY)

    @Test
    fun guardWayAllow() = drawWay("guard-way-2", GuardStep.ALLOW)

    @Test
    fun guardWaySwitch() = drawWay("guard-way-3", GuardStep.SWITCH)

    private fun drawWay(name: String, step: GuardStep) = draw(name) {
        val context = LocalContext.current
        val way = remember { GuardWay(context, canRestrict = true, step, isLong = true) }
        ScreenColumn { GuardWaySteps(way) }
    }

    @Test
    fun ally() = draw("ally") { AllyScreen(hasAlly = false, {}, {}, {}) }

    @Test
    fun allyGate() = draw("ally-gate") { AllyGateScreen(isWrong = true, {}, {}, {}) }

    @Test
    fun prayer() = drawPlace("prayer", Tab.PRAYER) { PrayerScreen(prayer, day, {}, {}, it) }

    @Test
    fun prayerFriday() = drawPlace("prayer-friday", Tab.PRAYER) {
        PrayerScreen(prayer, dayOf(prayer, LocalDate.of(2026, 1, 9), hour = 11), {}, {}, it)
    }

    @Test
    fun prayerFridayMosque() = drawPlace("prayer-friday-mosque", Tab.PRAYER) {
        PrayerScreen(mosque, dayOf(mosque, LocalDate.of(2026, 1, 9), hour = 11), {}, {}, it)
    }

    @Test
    fun prayerMosque() = draw("prayer-mosque") { MosqueScreen(mosque, day, {}, {}) }

    @Test
    fun prayerSettings() = draw("prayer-settings") { PrayerSettingsScreen(prayer, {}, {}) }

    @Test
    fun heart() = drawPlace(
        "heart",
        Tab.HEART,
    ) { HeartScreen(journey, practice, reflections, {}, {}, it) }

    @Test
    fun beads() = draw("beads") {
        LocalWindowStage.current.beads.show(BeadPlace(1, 12))
        BeadsScreen(practice.copy(beads = BeadPlace(1, 12)), reflections, {}, {}) {}
    }

    @Test
    fun beadsRoundDone() = draw("beads-round-done") {
        LocalWindowStage.current.beads.show(BeadPlace(0, 33))
        BeadsScreen(practice.copy(beads = BeadPlace(0, 33)), reflections, {}, {}) {}
    }

    private val books by lazy {
        BookLibrary(ApplicationProvider.getApplicationContext(), CoroutineScope(Dispatchers.Default))
    }
    private val quran: Quran by lazy { runBlocking { books.quran() } }
    private val meaningKey by lazy { BookLibrary.usual(language) }
    private val meaning by lazy { meaningKey?.let { key -> runBlocking { books.translation(key) } } }
    private val credit by lazy { books.translations.find { it.key == meaningKey }?.title }
    private val place by lazy { FindPlace(books, quran, meaningKey ?: BookLibrary.EXPLANATION, meaning, language) }
    private val reader by lazy {
        practice.copy(
            pages = ((1..31) + (582..604)).toSet(),
            lastAyah = 262,
            saved = listOf(Saved(SavedKind.AYAH, 262, 0), Saved(SavedKind.HADITH, 3298, 1)),
        )
    }

    @Test
    fun quran() = drawPlace("quran", Tab.QURAN) { QuranScreen(quran, reader, QuranActions(), it) }

    @Test
    @Config(qualifiers = "w411dp-h1800dp-xhdpi")
    fun wholeQuran() = drawPlace("quran-whole", Tab.QURAN) { QuranScreen(quran, reader, QuranActions(), it) }

    @Test
    fun reader() = draw(
        "reader",
    ) { Reader(OpenBook(quran, meaning, credit = credit), Recitation(262, isPlaying = true), WordPlace(262, 20)) }

    @Test
    fun readerFlowing() = draw("reader-flowing") { Reader(OpenBook(quran), Recitation(), WordPlace(6225, 3)) }

    @Test
    fun readerScrolling() = draw("reader-scrolling") {
        Reader(OpenBook(quran), Recitation(), WordPlace(60, 6), ReaderLook(knowsLight = true, guide = Guide.ITSELF))
    }

    @Test
    fun readerTurned() = draw("reader-turned") {
        Reader(OpenBook(quran), Recitation(), WordPlace(262, 30), ReaderLook(turnsPages = true))
    }

    @Test
    fun readerPlain() = draw("reader-plain") {
        Reader(OpenBook(quran), Recitation(), WordPlace(262), ReaderLook(guide = Guide.NONE), ReadingNews.PartDone(2))
    }

    @Test
    fun readerLook() = draw("reader-look") {
        Box { ReaderLookSheet(true, ReaderLook(guide = Guide.ITSELF), OpenBook(quran), ReaderActions()) {} }
    }

    @Test
    fun way() = draw("way") { WayScreen(quran, walked, WayActions()) }

    @Test
    @Config(qualifiers = "w411dp-h4200dp-xhdpi")
    fun wholeWay() = draw("way-whole") { WayScreen(quran, walked, WayActions()) }

    private val walked by lazy {
        val today = LocalDate.now().toEpochDay()
        listOf(2, 0, 4, 3, 2, 5, 3).foldIndexed(
            reader.copy(pages = ((1..52) + (582..604)).toSet(), pageGoal = 4),
        ) { index, practice, pages -> practice.change(today - 6 + index) { copy(pages = pages) } }
    }

    @Test
    fun readerFull() = draw(
        "reader-full",
    ) { Reader(OpenBook(quran), Recitation(ayah = 57, hasFailed = true), WordPlace(50, 3)) }

    @Composable
    private fun Reader(
        book: OpenBook,
        recitation: Recitation,
        start: WordPlace,
        look: ReaderLook = ReaderLook(),
        news: ReadingNews? = null,
    ) {
        val light = remember { ReadingLight(quran, start, isResumed = true) {} }
        ReaderScreen(book, ReaderState(light, reader, look, recitation, news), ReaderActions())
    }

    @Test
    @Config(qualifiers = "w1200dp-h800dp-mdpi")
    fun scenes() = draw("scenes") {
        Column {
            SceneKind.entries.chunked(4).forEach { row ->
                Row(Modifier.weight(1f)) {
                    row.forEach { kind ->
                        val scene = LivingScene(kind, 7)
                        ComposeCanvas(
                            Modifier.weight(1f).fillMaxSize().padding(4.dp).clipToBounds(),
                        ) { with(scene) { draw(6f) } }
                    }
                }
            }
        }
    }

    @Test
    fun ayah() = draw("ayah") {
        val explanation = runBlocking { books.translation(BookLibrary.EXPLANATION) }.takeIf { language == "ar" }
        Box { AyahSheet(OpenBook(quran, meaning, credit = credit, explanation = explanation), 262, true, {}, {}, {}) }
    }

    @Test
    fun findSura() = draw("find", needsBooks = true) { FindScreen(place, "", FindActions()) }

    @Test
    fun askHadith() = draw("find-hadith", needsBooks = true) { AskScreen(place, "", FindActions()) }

    @Test
    fun hadiths() = drawPlace("hadith-place", Tab.HADITH) { HadithScreen(emptySet(), 0, HadithActions(), it) }

    @Test
    @Config(qualifiers = "w411dp-h1500dp-xhdpi")
    fun hadithsChosen() = drawPlace("hadith-place-chosen", Tab.HADITH) {
        HadithScreen(setOf("patience", "worry", "paradise"), 3, HadithActions(), it)
    }

    @Test
    fun feed() = drawFeed("feed", 4309 to "heart", 3298 to "patience")

    @Test
    @Config(qualifiers = "w411dp-h1900dp-xhdpi")
    fun feedLong() = drawFeed("feed-long", 3298 to "gratitude", 5845 to "quran", 3702 to "desire")

    @Test
    fun feedRest() = drawFeed("feed-rest", hasMore = true)

    @Test
    fun feedShare() = draw("feed-share", needsBooks = true) {
        val hadith = runBlocking { books.hadiths(language) }[5845]!!
        Share(LocalContext.current.shareable(hadith, books, "speech", PictureLook(SceneKind.GARDEN, 3)))
    }

    @Test
    fun ayahShare() = draw("ayah-share", needsBooks = true) {
        Share(Shareable.OfAyah(quran.words(262), meaning?.get(262)?.text, placeOf(quran, 262), credit))
    }

    @Test
    @Config(qualifiers = SMALL_PHONE)
    fun ayahShareOnASmallPhone() {
        draw("ayah-share-small", needsBooks = true) {
            Share(Shareable.OfAyah(quran.words(262), meaning?.get(262)?.text, placeOf(quran, 262), credit))
        }
        if (letters == 1f) {
            compose.onNodeWithText(
                compose.activity.getString(R.string.feed_share_text),
            ).assertIsDisplayed()
        }
    }

    @Composable
    private fun Share(what: Shareable) = Box { ShareSheet(remember { ShareBox() }.apply { open(what) }) }

    @Test
    fun feedSound() = draw("feed-sound") { Box { BedSheet(isOpen = true, Bed.SEA, {}) {} } }

    @Test
    fun feedLearned() = draw("feed-learned") {
        val taste = HadithTaste(mapOf("patience" to 4.2f, "heart" to 2.6f, "parents" to 1.3f))
        Box { LearnedSheet(isOpen = true, taste, FeedActions()) {} }
    }

    private fun feedOf(vararg shown: Pair<Int, String>, hasMore: Boolean = false): Feed {
        val cards = shown.map { (id, subject) -> FeedCard(id, subject) }
        return Feed(runBlocking { books.hadiths(language) }, cards, language, hasMore)
    }

    private fun drawFeed(name: String, vararg shown: Pair<Int, String>, hasMore: Boolean = false) = draw(name) {
        val taste = HadithTaste(liked = shown.take(1).map { it.first }.toSet())
        val feed = remember { feedOf(*shown, hasMore = hasMore) }
        FeedScreen(place, FeedState(feed, emptySet(), taste, Practice(), Bed.NONE), FeedActions())
    }

    @Test
    fun hadithFound() = draw("find-found", needsBooks = true) {
        AskScreen(
            place,
            mapOf("ar" to "الحزن", "ur" to "غم")[language] ?: "I feel sad",
            FindActions(),
        )
    }

    @Test
    fun hadith() = draw("hadith", needsBooks = true) { Box { HadithSheet(place, 3298, FindActions()) {} } }

    @Test
    fun kept() = draw(
        "kept",
        needsBooks = true,
    ) { KeptScreen(place, reader, SavedKind.HADITH, { _, _ -> }, FindActions()) }

    @Test
    fun translations() = draw("translations") { TranslationsScreen(books, meaningKey, {}, {}) }

    @Test
    fun reciters() = draw("reciters") {
        RecitersScreen(Reciter.HUSARY, RecitationStore(LocalContext.current), {}, {})
    }

    @Test
    fun moment() = drawMoment("moment", 0)

    @Test
    fun momentHadith() = drawMoment("moment-hadith", 3)

    @Test
    fun momentEnd() = drawMoment("moment-end", DailyCards.COUNT)

    private fun drawMoment(name: String, card: Int) = draw(name) {
        val hadiths = remember { runBlocking { books.hadiths(language) } }
        val cards = remember { DailyCards.of(20_000, Trigger.ALONE, runBlocking { books.topics() }, quran, hadiths) }
        MomentScreen(place, hadiths, cards, reader, credit, MomentActions(), card)
    }

    private val lived by lazy {
        val days = (0L..411L).associate { back -> (today() - back).let { it to PracticeDay(it, pages = 1) } }
        practice.copy(days = days, rounds = 2)
    }

    @Test
    @Config(qualifiers = "w411dp-h1800dp-xhdpi")
    fun years() = draw("years") { YearsScreen(lived, journey, 396, YearsActions()) }

    @Test
    fun yearsNew() = draw("years-new") { YearsScreen(Practice().visit(today()), Journey(), 1, YearsActions()) }

    @Test
    fun move() = draw("move") { MovePage(MoveState(), "", MoveActions()) }

    @Test
    fun moveWrong() = draw("move-wrong") {
        MovePage(MoveState(result = MoveResult.WRONG_PASSWORD), "sabr jamil", MoveActions())
    }

    @Test
    fun homeInLargeLetters() {
        letters = LARGE_LETTERS
        drawHome("home-large")
    }

    @Test
    fun heartInLargeLetters() {
        letters = LARGE_LETTERS
        drawPlace("heart-large", Tab.HEART) {
            HeartScreen(journey, practice, reflections, {}, {}, it)
        }
        val help = compose.activity.getString(R.string.home_struggling)
        val horizon = compose.onNodeWithTag(TestTags.tab(Tab.HEART.name)).getUnclippedBoundsInRoot().top
        assertTrue(
            "Help is behind the horizon",
            compose.onNodeWithText(help).getUnclippedBoundsInRoot().bottom < horizon,
        )
    }

    @Test
    fun choicesInLargeLetters() {
        letters = LARGE_LETTERS
        draw("move-large") { MovePage(MoveState(), "", MoveActions()) }
        val old = compose.activity.getString(R.string.move_from)
        val new = compose.activity.getString(R.string.move_to)
        val screen = compose.onRoot().getUnclippedBoundsInRoot()
        listOf(old, new).forEach { choice ->
            val place = compose.onNodeWithText(choice).getUnclippedBoundsInRoot()
            assertTrue("$choice is beyond the edge", place.left >= screen.left && place.right <= screen.right)
        }
    }

    @Test
    fun hadithInLargeLetters() {
        letters = LARGE_LETTERS
        drawPlace("hadith-place-large", Tab.HADITH) { HadithScreen(emptySet(), 2, HadithActions(), it) }
    }

    @Test
    fun homeAtPrayer() = drawHome("home-step-prayer", StepOfNow(Step.PRAYER, prayer = PrayerName.ASR))

    @Test
    fun homeWithPages() = drawHome("home-step-pages", StepOfNow(Step.PAGES, pagesLeft = 3))

    @Test
    fun tawbah() = draw("tawbah") { TawbahScreen(reflections, {}, {}) }

    @Test
    fun adhkar() = draw("adhkar") { AdhkarScreen(reflections, isMorningNow = true, {}, {}) {} }

    @Test
    @Config(qualifiers = "w411dp-h1800dp-xhdpi")
    fun diary() = draw("diary") { DiaryScreen(journey, DiaryActions({}, {}, {}, {}, {}, {})) }

    @Test
    fun dhikr() = draw("dhikr") { DhikrScreen(practice, reflections, {}, {}) }

    @Test
    fun pause() = drawPause("pause", Pause.Prayer(PrayerName.ASR, Instant.EPOCH, Instant.EPOCH))

    @Test
    fun pauseDayDone() = drawPause("pause-day", Pause.DayDone(Instant.EPOCH))

    @Test
    fun door() = drawPause("pause-door", null)

    private fun drawPause(name: String, pause: Pause?) =
        draw(name) { PauseScreen(pause, "15:42", reflections, {}, {}, {}) }

    @Test
    fun look() = drawPlace(
        "look",
        Tab.HOME,
        isLookOpen = true,
    ) { HomeScreen(visited, HomeActions(), words = words, scroll = it) }

    @Test
    fun calm() = draw("calm") { CalmScreen(reflections, "For my children.", {}, {}, {}) }

    /** Home must fit the screen: what is below the fold would not be found. */
    private fun drawHome(
        name: String,
        step: StepOfNow = StepOfNow(),
        practice: Practice = visited,
        needsUser: Boolean = false,
    ) {
        var scroll: ScrollState? = null
        drawPlace(name, Tab.HOME, needsUser = needsUser) {
            scroll = it
            HomeScreen(practice, HomeActions(), needsUser, words, step, it)
        }
        assertEquals("Home scrolls", 0, scroll?.maxValue)
    }

    private val words
        @Composable get() = WordsOfToday(
            if (language == "ar") quran.beginning(262) else meaning!!.get(5985)!!.text,
            placeOf(quran, if (language == "ar") 262 else 5985),
            isQuran = language == "ar",
        )

    private val practice by lazy {
        val key = reflections.remembrances.first().key
        val today = LocalDate.now().toEpochDay()
        (1..80).fold(Practice().copy(beads = BeadPlace(0, 14))) { all, _ -> all.count(today, key, seconds = 3) }
    }

    private val visited by lazy {
        val today = LocalDate.now().toEpochDay()
        (0L..23L).filter { it != 4L }.fold(Practice()) { all, ago -> all.visit(today - ago) }
    }

    private val day by lazy { dayOf(prayer, LocalDate.of(2026, 3, 1), hour = 14) }

    private val mosque by lazy {
        val board = mapOf(PrayerName.FAJR to 6 * 60 + 15, PrayerName.ASR to 16 * 60 + 15, PrayerName.MAGHRIB to 5)
        prayer.copy(mosque = MosqueTimes(board, jumuah = MosqueTimes.JUMUAH_USUAL))
    }

    private fun dayOf(settings: PrayerSettings, date: LocalDate, hour: Int): PrayerDay {
        val zone = ZoneId.of("Asia/Karachi")
        val now = date.atTime(hour, 20).atZone(zone).toInstant()
        val calculator = PrayerCalculator(settings)
        return PrayerDay(now, date, calculator.timesOn(date), calculator.next(now, zone), light)
    }

    /** One of the four places, with its title above it and the horizon below. */
    private fun drawPlace(
        name: String,
        tab: Tab,
        isLookOpen: Boolean = false,
        needsUser: Boolean = false,
        page: @Composable (ScrollState) -> Unit,
    ) =
        draw(name, tab) {
            Box {
                val header = PlacesHeader(
                    stringResource(if (tab == Tab.HOME) R.string.home_greeting else tab.label),
                    isLookOpen,
                    needsUser,
                ) {}
                Places(rememberPagerState(tab.ordinal) { Tab.entries.size }, header) { shown, scroll ->
                    if (shown == tab) page(scroll)
                }
                HorizonBar(
                    selected = tab,
                    position = { tab.ordinal.toFloat() },
                    actions = HorizonActions({}),
                    modifier = Modifier.align(Alignment.BottomCenter),
                )
                LookSheet(isLookOpen, LookChoice(Look(light), light) {}, "23", {}, {})
            }
        }

    private fun draw(name: String, tab: Tab? = null, needsBooks: Boolean = false, screen: @Composable () -> Unit) {
        RuntimeEnvironment.setQualifiers("+$language")
        RuntimeEnvironment.setFontScale(letters)
        compose.activityRule.scenario.recreate()
        compose.mainClock.autoAdvance = false
        compose.activityRule.scenario.onActivity { activity ->
            // A picture shows things as they are once they have come to rest.
            Settings.Global.putFloat(activity.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 0f)
            activity.setContent {
                SabrTheme(light) {
                    val stage = remember { WindowStage() }
                    stage.isWelcome = name.startsWith("welcome") || name.startsWith("protect-")
                    val subject = when {
                        tab != null -> Subject.Places
                        name.startsWith("beads") -> Subject.Places
                        stage.isWelcome || name.startsWith("setup") -> stage.greeting
                        name.startsWith("protection") -> Subject.Arches
                        else -> stage.count?.let { Subject.Number("$it") } ?: Subject.Nothing
                    }
                    val layers = state().copy(isGuardAllowed = true).guardLayers()
                    val isOn = name != "protection-off"
                    val sun = day.sun(LocalContext.current)
                    stage.scene =
                        Scene(light, subject = subject, layers = layers, isOn = isOn, day = "23", stars = 23, sun = sun)
                    CompositionLocalProvider(LocalContentColor provides LocalWindowColors.current.ink) {
                        SabrWindow(
                            stage,
                            { stage.compose((tab?.ordinal ?: 0).toFloat(), false, null, isAtPlaces = tab != null) },
                        ) { screen() }
                    }
                }
            }
        }
        // Texts are read in the background, on the real clock.
        repeat(if (needsBooks) BOOK_ROUNDS else 0) {
            Thread.sleep(BOOK_MILLIS)
            compose.runOnUiThread { shadowOf(Looper.getMainLooper()).idle() }
            compose.mainClock.advanceTimeBy(BOOK_MILLIS)
        }
        // What a page only does once it has been laid out needs a second look.
        repeat(2) {
            compose.mainClock.advanceTimeBy(SETTLE_MILLIS)
            compose.runOnUiThread { shadowOf(Looper.getMainLooper()).idle() }
        }
        val folder = File(
            "build/screens/$language-${light.name.lowercase()}${System.getenv("TEXT_SCALE").orEmpty()}",
        ).apply { mkdirs() }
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

        private const val LARGE_LETTERS = 1.6f
        private const val BOOK_ROUNDS = 25
        private const val BOOK_MILLIS = 60L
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
