package app.sabr

import android.Manifest
import android.os.Build
import android.os.SystemClock
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.performTextInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import app.sabr.core.practice.SavedKind
import app.sabr.prayer.clock
import app.sabr.ui.MainActivity
import app.sabr.ui.TestTags
import app.sabr.ui.screens.Tab
import kotlinx.coroutines.test.StandardTestDispatcher
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** What people do inside the places: read what a hadith means, keep it, listen, set times, turn back, share. */
@OptIn(ExperimentalTestApi::class)
@RunWith(AndroidJUnit4::class)
class UseTest {
    @get:Rule
    val compose = createAndroidComposeRule<MainActivity>(StandardTestDispatcher())

    private val walker by lazy { Walker(compose) }
    private val practice get() = TestEnvironment.container.practice.value.value
    private val prayers get() = TestEnvironment.container.prayers.settings

    @Before
    fun begin() {
        TestEnvironment.container.protection.turnOn()
        compose.waitForIdle()
        walker.home()
    }

    @Test
    fun aHadithIsLikedKeptAndExplained() = walker.run {
        open(Tab.HADITH)
        tap(R.string.topic_sadness)
        tapTag(TestTags.HADITH_SHOW)
        await(hasTestTag(TestTags.FEED_LIKE))
        val kept = practice.saved.count { it.kind == SavedKind.HADITH }
        tapTag(TestTags.FEED_LIKE)
        await(hasContentDescription(words(R.string.feed_unlike)))
        tapSign(R.string.keep)
        TestEnvironment.waitUntil("the hadith to be kept") {
            practice.saved.count { it.kind == SavedKind.HADITH } == kept + 1
        }
        tap(R.string.feed_explain)
        await(hasText(words(R.string.talk_title)))
        capture("use-hadith-explained")
        home()
        open(Tab.HADITH)
        tap(R.string.hadith_kept_title)
        capture("use-hadith-kept")
        home()
    }

    @Test
    fun anAyahIsOpenedKeptSharedAndHeard() = walker.run {
        open(Tab.QURAN)
        tap(R.string.quran_find)
        compose.onAllNodes(hasSetTextAction()).onFirst().performTextInput("94:5")
        tap(hasText("94:5", substring = true) and !hasSetTextAction())
        await(hasTestTag(TestTags.THUMB_RAIL))
        tap(hasText("For indeed, with hardship", substring = true), height = MEANING)
        await(hasText(words(R.string.listen_from_here)))
        capture("use-ayah")
        val ayahs = practice.saved.count { it.kind == SavedKind.AYAH }
        tapSign(R.string.keep)
        TestEnvironment.waitUntil("the ayah to be kept") {
            practice.saved.count { it.kind == SavedKind.AYAH } == ayahs + 1
        }
        tapTag(TestTags.SHARE)
        await(hasTestTag(TestTags.SHARE_PREVIEW))
        SystemClock.sleep(SOUND_MILLIS)
        capture("use-ayah-share")
        back()
        tap(R.string.listen_from_here)
        await(hasContentDescription(words(R.string.listen_stop)))
        SystemClock.sleep(SOUND_MILLIS)
        capture("use-ayah-heard")
        tapSign(R.string.listen_stop)
        await(hasTestTag(TestTags.THUMB_RAIL))
        home()
    }

    @Test
    fun theTimesOfTheMosqueAndAReminderAreSet() = walker.run {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            TestEnvironment.shell(
                "pm grant ${TestEnvironment.context.packageName} ${Manifest.permission.POST_NOTIFICATIONS}",
            )
        }
        open(Tab.PRAYER)
        if (prayers.value == null) {
            tap(R.string.prayer_choose_city)
            compose.onNode(hasTestTag(TestTags.CITY_FIELD)).performTextInput("lahor")
            tap(hasText("Lahore", substring = true) and !hasSetTextAction())
            open(Tab.PRAYER)
        }
        tap(R.string.mosque_title)
        tap(hasText(compose.activity.clock(JUMUAH)))
        TestEnvironment.waitUntil("Jumu'ah to be set") { prayers.value?.mosque?.jumuah == JUMUAH }
        capture("use-mosque")
        open(Tab.PRAYER)
        tap(R.string.reminders_title)
        val before = prayers.value?.remind == true
        tap(R.string.reminders_prayers)
        TestEnvironment.waitUntil("the reminder to change") { prayers.value?.remind == !before }
        capture("use-reminders")
        tap(R.string.reminders_prayers)
        TestEnvironment.waitUntil("the reminder to change back") { prayers.value?.remind == before }
        home()
    }

    @Test
    fun whoeverSlippedFindsTheWayBack() = walker.run {
        open(Tab.HEART)
        tap(R.string.tawbah_row)
        capture("use-tawbah")
        tap(R.string.trigger_tired)
        tap(R.string.tawbah_done)
        capture("use-tawbah-done")
        home()
    }

    @Test
    fun theDaysAreSharedAndTheLightIsChanged() = walker.run {
        tapTag(TestTags.HOME_DAYS)
        tap(R.string.years_share)
        await(hasTestTag(TestTags.SHARE_PREVIEW))
        SystemClock.sleep(SOUND_MILLIS)
        capture("use-days-share")
        back()
        listOf("DUHA", "FAJR").forEach { light ->
            home()
            tapTag(TestTags.SETTINGS_OPEN)
            tap(R.string.look_title)
            tapTag(TestTags.light(light))
            tap(R.string.after_off_done)
            home()
            capture("use-light-${light.lowercase()}")
        }
        assertEquals("Settings", words(R.string.settings_title))
    }

    private companion object {
        /** How far down in an ayah its meaning stands. */
        const val MEANING = 0.9f
        const val JUMUAH = 13 * 60 + 30
        const val SOUND_MILLIS = 4_000L
    }
}
