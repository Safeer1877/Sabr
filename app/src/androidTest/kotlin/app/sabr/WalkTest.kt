package app.sabr

import android.os.SystemClock
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher.Companion.keyIsDefined
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.performTextInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import app.sabr.core.practice.BeadPlace
import app.sabr.system.Language
import app.sabr.ui.MainActivity
import app.sabr.ui.TestTags
import app.sabr.ui.screens.Tab
import kotlinx.coroutines.test.StandardTestDispatcher
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import kotlin.random.Random

/** Every place of Sabr, used from beginning to end as a person would, with a picture of each step. */
@OptIn(ExperimentalTestApi::class)
@RunWith(AndroidJUnit4::class)
class WalkTest {
    /** Work comes back to the thread of the screen, as on a phone. The usual clock goes on wherever it ended. */
    @get:org.junit.Rule
    val compose = createAndroidComposeRule<MainActivity>(StandardTestDispatcher())

    private val walker by lazy { Walker(compose) }
    private val practice get() = TestEnvironment.container.practice.value.value

    /** The words and what opens them are one thing, as they are for TalkBack: without words it has no text. */
    private val wordsOfHome = hasTestTag(TestTags.MOMENT_OPEN) and keyIsDefined(SemanticsProperties.Text)

    @Before
    fun begin() {
        TestEnvironment.container.protection.turnOn()
        compose.waitForIdle()
        walker.home()
    }

    @Test
    fun theWordsOfHomeAreOpenedAndSharedAsAPicture() = walker.run {
        open(Tab.HOME)
        capture("home")
        tapTag(TestTags.MOMENT_OPEN)
        await(hasTestTag(TestTags.MOMENT))
        capture("home-moment")
        shareInAHurry("home-share")
        repeat(SEVEN) { tap(R.string.moment_next) }
        await(hasText(words(R.string.moment_enough)))
        capture("home-moment-end")
        tap(R.string.moment_done)
        tapTag(TestTags.HOME_DAYS)
        capture("home-years")
        home()
    }

    /** Story, post, another look, in any order and faster than the pictures are painted. */
    private fun Walker.shareInAHurry(name: String) {
        tapTag(TestTags.SHARE)
        await(hasTestTag(TestTags.SHARE_PREVIEW))
        capture(name)
        val chance = Random(1)
        repeat(HURRY) {
            when (chance.nextInt(HURRY) % 3) {
                0 -> tap(R.string.share_story)
                1 -> tap(R.string.share_post)
                else -> tapTag(TestTags.SHARE_LOOK)
            }
        }
        capture("$name-post")
        tap(hasText(words(R.string.share)))
        closeChooser("$name-chooser")
        // What was shared is done with: one is back where one was reading.
        await(hasTestTag(TestTags.SHARE))
        assertFalse("the page for sharing is still there", isThere(hasTestTag(TestTags.SHARE_PREVIEW)))
    }

    @Test
    fun theQuranIsReadWithAThumb() = walker.run {
        open(Tab.QURAN)
        capture("quran")
        tapTag(TestTags.QURAN_READ)
        await(hasTestTag(TestTags.THUMB_RAIL))
        capture("quran-reader")
        val before = practice.lastAyah
        repeat(SWEEPS) { sweep(TestTags.THUMB_RAIL, from = 0.9f, to = 0.1f) }
        capture("quran-reader-thumb")
        back()
        TestEnvironment.waitUntil("the bookmark to move") { practice.lastAyah > before }
        tapTag(TestTags.QURAN_READ)
        await(hasTestTag(TestTags.READER_LOOK))
        capture("quran-reader-again")
        tapTag(TestTags.READER_LOOK)
        capture("quran-look")
        tap(R.string.guide_itself)
        tap(R.string.after_off_done)
        tapTag(TestTags.THUMB_RAIL)
        SystemClock.sleep(LIGHT_GOES_MILLIS)
        tapTag(TestTags.THUMB_RAIL)
        capture("quran-reader-itself")
        tapTag(TestTags.READER_LOOK)
        tap(R.string.guide_finger)
        tap(R.string.pages_turn)
        tap(R.string.after_off_done)
        sweep(TestTags.THUMB_RAIL, from = 0.9f, to = 0.1f)
        capture("quran-reader-pages")
        tapTag(TestTags.READER_LOOK)
        tap(R.string.pages_scroll)
        tap(R.string.after_off_done)
        home()
    }

    @Test
    fun anAyahIsFoundOpenedAndShared() = walker.run {
        open(Tab.QURAN)
        tap(R.string.quran_find)
        compose.onAllNodes(hasSetTextAction()).onFirst().performTextInput("2:255")
        await(hasText("2:255", substring = true) and !hasSetTextAction())
        capture("quran-found")
        home()
        open(Tab.QURAN)
        tapTag(TestTags.QURAN_WAY)
        capture("quran-way")
        home()
    }

    @Test
    fun hadithsAreChosenReadAndShared() = walker.run {
        open(Tab.HADITH)
        capture("hadith")
        tap(R.string.topic_patience)
        tapTag(TestTags.HADITH_SHOW)
        await(hasTestTag(TestTags.FEED_LIKE))
        capture("hadith-feed")
        shareInAHurry("hadith-share")
        home()
        open(Tab.HADITH)
        tapTag(TestTags.HADITH_ASK)
        compose.onAllNodes(hasSetTextAction()).onFirst().performTextInput("sad")
        SystemClock.sleep(CHOOSER_MILLIS)
        capture("hadith-found")
        home()
    }

    @Test
    fun everyPageOfPrayerOpens() = walker.run {
        open(Tab.PRAYER)
        if (TestEnvironment.container.prayers.settings.value == null) {
            tap(R.string.prayer_choose_city)
            compose.onNode(hasTestTag(TestTags.CITY_FIELD)).performTextInput("lahor")
            tap(hasText("Lahore", substring = true) and !hasSetTextAction())
        }
        capture("prayer")
        listOf(
            R.string.prayer_settings,
            R.string.mosque_title,
            R.string.reminders_title,
            R.string.qibla_title,
        ).forEachIndexed { index, page ->
            open(Tab.PRAYER)
            tap(page)
            capture("prayer-page-$index")
        }
        home()
    }

    @Test
    fun beadsAreCountedWithAThumbAndTheAdhkarToTheirEnd() = walker.run {
        open(Tab.HEART)
        capture("heart")
        tapTag(TestTags.BEADS_OPEN)
        await(hasTestTag(TestTags.BEADS_ROOM))
        val before = practice.beads
        repeat(TAPS) { touch(TestTags.BEADS_ROOM, x = 0.8f, y = 0.85f) }
        val after = (1..TAPS).fold(before) { place, _ -> place.next() }
        TestEnvironment.waitUntil("all $TAPS beads") { practice.beads == after }
        capture("heart-beads")
        tapTag(TestTags.DHIKR_OPEN)
        capture("heart-dhikr")
        tap(hasText(TestEnvironment.container.reflections.remembrances[2].arabic))
        await(hasTestTag(TestTags.BEADS_ROOM))
        assertEquals(BeadPlace(2, isOwn = true), practice.beads)
        back()
        tap(R.string.adhkar_title)
        capture("heart-adhkar")
        var taps = 0
        while (isThere(hasTestTag(TestTags.ADHKAR_COUNT)) && taps++ < MOST_ADHKAR) {
            touch(TestTags.ADHKAR_COUNT, x = 0.5f, y = 0.5f)
        }
        await(hasText(words(R.string.adhkar_complete)))
        capture("heart-adhkar-done")
        tap(R.string.after_off_done)
        home()
    }

    @Test
    fun theLanguageChangesInsideSabrAndBack() = walker.run {
        listOf(Language.ARABIC, Language.URDU, Language.ENGLISH).forEach { language ->
            home()
            tapTag(TestTags.SETTINGS_OPEN)
            tap(hasText(language.ownName))
            SystemClock.sleep(CHOOSER_MILLIS)
            home()
            val greeting = words(R.string.tab_quran)
            await(hasText(greeting))
            // A lower screen keeps them behind the button, and what needs the user comes before them.
            if (hasRoomForWords()) await(wordsOfHome or hasText(words(R.string.home_needs_you)))
            capture("language-${language.tag}")
            tapTag(TestTags.SETTINGS_OPEN)
            await(hasText(words(R.string.settings_title)))
            capture("language-${language.tag}-settings")
        }
        assertTrue(words(R.string.settings_title) == "Settings")
        home()
    }

    @Test
    fun everyPageOfTheSettingsOpens() = walker.run {
        listOf(
            R.string.reminders_title,
            R.string.look_title,
            R.string.move_title,
            R.string.diagnostics_title,
            R.string.credits_title,
        ).forEachIndexed { index, page ->
            home()
            tapTag(TestTags.SETTINGS_OPEN)
            tap(page)
            capture("settings-page-$index")
            if (page == R.string.look_title) tap(R.string.after_off_done)
        }
        home()
        tapTag(TestTags.SETTINGS_OPEN)
        tapTag(TestTags.PROTECTION_OPEN)
        capture("protection")
        tapTag(TestTags.STRENGTH_OPEN)
        capture("protection-strength")
        back()
        tap(hasText(words(R.string.ally_title)))
        capture("protection-ally")
        home()
    }

    @Test
    fun aHardMomentAndADayInTheDiary() = walker.run {
        open(Tab.HEART)
        tap(R.string.home_struggling)
        capture("heart-calm")
        tap(R.string.calm_passed)
        open(Tab.HEART)
        tap(R.string.diary_title)
        compose.onNode(hasTestTag(TestTags.DIARY_TEXT)).performTextInput("Prayed fajr in the masjid.")
        tapTag(TestTags.DIARY_SAVE)
        await(hasText("Prayed fajr in the masjid.", substring = true))
        capture("heart-diary")
        home()
    }

    private companion object {
        const val SEVEN = 7
        const val HURRY = 10
        const val SWEEPS = 4
        const val TAPS = 40
        const val MOST_ADHKAR = 700
        const val CHOOSER_MILLIS = 2_500L
        const val LIGHT_GOES_MILLIS = 6_000L
    }
}
