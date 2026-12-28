package app.sabr

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import app.sabr.ui.MainActivity
import app.sabr.ui.TestTags
import app.sabr.ui.screens.Tab
import kotlinx.coroutines.test.StandardTestDispatcher
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

/** The everyday parts, used the way a person uses them: finding a city, coming back after a slip, the journal. */
@OptIn(ExperimentalTestApi::class)
@RunWith(AndroidJUnit4::class)
class CompanionFlowTest {

    /** Work comes back to the thread of the screen, as on a phone, and not to whichever thread had news. */
    @get:Rule
    val compose = createAndroidComposeRule<MainActivity>(StandardTestDispatcher())

    @Before
    fun turnOn() {
        TestEnvironment.container.protection.turnOn()
        compose.waitForIdle()
    }

    @Test
    fun aCityIsFoundByNameAndGivesPrayerTimes() {
        open(Tab.PRAYER)
        if (TestEnvironment.container.prayers.settings.value == null) {
            compose.onAllNodesWithText(string(R.string.prayer_choose_city)).onFirst().performClick()
            compose.onNodeWithTag(TestTags.CITY_FIELD).performTextInput("lahor")
            compose.waitUntil(WAIT_MILLIS) {
                compose.onAllNodes(hasText("Lahore", substring = true)).fetchSemanticsNodes().isNotEmpty()
            }
            compose.onAllNodesWithText("Lahore", substring = true).onFirst().performClick()
        }
        compose.onAllNodesWithText(string(R.string.prayer_maghrib)).onFirst().performScrollTo().assertIsDisplayed()
        assertEquals("PK", TestEnvironment.container.prayers.settings.value?.city?.countryCode)
    }

    @Test
    fun comingBackAfterASlipIsKeptOnlyInThePrivateJournal() {
        val before = TestEnvironment.container.journeys.value.value.moments.size
        open(Tab.HEART)
        compose.onNodeWithText(string(R.string.tawbah_row)).performScrollTo().performClick()
        compose.onNodeWithText(string(R.string.trigger_tired)).performScrollTo().performClick()
        compose.onNodeWithText(string(R.string.tawbah_done)).performScrollTo().performClick()
        compose.onNodeWithText(string(R.string.diary_title)).performScrollTo().assertIsDisplayed()
        assertEquals(before + 1, TestEnvironment.container.journeys.value.value.moments.size)

        TestEnvironment.waitUntil("the journal to be saved") { storedJournal().isNotEmpty() }
        assertFalse("The journal must not be readable on disk", storedJournal().contains("TIRED", ignoreCase = true))
    }

    @Test
    fun hadithsForAChosenNeedCanBeLikedAndWhatIsLearnedCannotBeRead() {
        val taste = TestEnvironment.container.taste
        open(Tab.HADITH)
        compose.onNodeWithText(string(R.string.topic_patience)).performScrollTo().performClick()
        compose.onNodeWithTag(TestTags.HADITH_SHOW).performClick()
        compose.waitUntil(WAIT_MILLIS) {
            compose.onAllNodesWithTag(TestTags.FEED_LIKE).fetchSemanticsNodes().isNotEmpty()
        }
        val before = taste.value.value.liked
        compose.onAllNodesWithTag(TestTags.FEED_LIKE).onFirst().performScrollTo().performClick()
        TestEnvironment.waitUntil("the like to be kept") { taste.value.value.liked != before }
        TestEnvironment.waitUntil("what was learned to be saved") { stored("taste").isNotEmpty() }
        assertFalse("What the feed learned must not be readable on disk", stored("taste").contains("patience"))
    }

    private fun storedJournal(): String = stored("journey")

    private fun stored(name: String): String =
        File(TestEnvironment.context.noBackupFilesDir, name).takeIf {
            it.exists()
        }?.readBytes()?.toString(Charsets.ISO_8859_1).orEmpty()

    private fun open(tab: Tab) = compose.onNodeWithTag(TestTags.tab(tab.name)).performClick()

    private fun string(id: Int) = TestEnvironment.context.getString(id)

    private companion object {
        const val WAIT_MILLIS = 20_000L
    }
}
