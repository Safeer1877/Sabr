package app.sabr

import android.graphics.Bitmap
import android.os.SystemClock
import android.util.Log
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.click
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.AndroidComposeTestRule
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.percentOffset
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTouchInput
import androidx.test.ext.junit.rules.ActivityScenarioRule
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.services.storage.TestStorage
import app.sabr.ui.MainActivity
import app.sabr.ui.TestTags
import app.sabr.ui.screens.Tab

typealias Rule = AndroidComposeTestRule<ActivityScenarioRule<MainActivity>, MainActivity>

/** Goes through Sabr the way a person does: looks for a word, touches it, and looks at what comes. */
class Walker(private val compose: Rule) {
    private val storage = TestStorage()
    private val scroller = Scroller(compose, ::settle)

    /** The words as Sabr shows them just now, in the language that was chosen in it. */
    fun words(id: Int): String = compose.activity.getString(id)

    fun tap(id: Int) = tap(hasText(words(id)))

    fun tapSign(id: Int) = tap(hasContentDescription(words(id)))

    fun tapTag(tag: String) = tap(hasTestTag(tag))

    /** Touches it in its middle, or lower: the middle of a whole ayah is one of its words, and its foot the meaning. */
    fun tap(what: SemanticsMatcher, height: Float = 0.5f) {
        press(what, height)
        settle()
    }

    /** The double tap of TalkBack, which starts what a finger has to hold for a while. */
    fun tapWithTalkBack(tag: String) {
        say("TalkBack taps $tag")
        await(hasTestTag(tag))
        scroller.bring(hasTestTag(tag))
        compose.onNode(hasTestTag(tag)).performSemanticsAction(SemanticsActions.OnClick)
        settle()
    }

    /**
     * Touches what makes the phone build the page anew, as another language does. The library waits for the next
     * picture of the page it knows, without an end. If that page closes meanwhile the picture never comes, so it
     * is asked again only once the new page is there.
     */
    fun tapForNewPage(what: SemanticsMatcher) {
        val before = compose.activity
        press(what)
        TestEnvironment.waitUntil("the page to be built anew") {
            compose.activity.let { it !== before && it.hasWindowFocus() }
        }
        settle()
    }

    private fun press(what: SemanticsMatcher, height: Float = 0.5f) {
        say("tap ${what.description}")
        await(what)
        scroller.bring(what)
        compose.onAllNodes(what).onFirst().performTouchInput { click(percentOffset(0.5f, height)) }
    }

    fun scrollTo(what: SemanticsMatcher) {
        await(hasScrollToNodeAction())
        scroller.find(what)
    }

    fun isThere(what: SemanticsMatcher): Boolean = compose.onAllNodes(what).fetchSemanticsNodes().isNotEmpty()

    fun await(what: SemanticsMatcher) {
        runCatching { compose.waitUntil(WAIT_MILLIS) { isThere(what) } }.onFailure {
            capture("lost-${SystemClock.uptimeMillis()}")
            throw AssertionError("A person would not find ${what.description} here", it)
        }
    }

    /** A thumb that slides over the bar below the page, from one part of its width to another. */
    fun sweep(tag: String, from: Float, to: Float) {
        compose.onNode(hasTestTag(tag)).performTouchInput {
            down(Offset(width * from, height / 2f))
            repeat(STEPS) { moveTo(Offset(width * (from + (to - from) * (it + 1) / STEPS), height / 2f)) }
            up()
        }
        SystemClock.sleep(LIGHT_ARRIVES_MILLIS)
        settle()
    }

    fun touch(tag: String, x: Float, y: Float) = compose.onNode(hasTestTag(tag)).performTouchInput {
        down(Offset(width * x, height * y))
        up()
    }

    fun open(tab: Tab) {
        home()
        tapTag(TestTags.tab(tab.name))
    }

    fun back() {
        say("back")
        compose.activityRule.scenario.onActivity { it.onBackPressedDispatcher.onBackPressed() }
        settle()
    }

    /** Lets the phone's own page for sharing come up, looks at it, and closes it. */
    fun closeChooser(name: String) {
        TestEnvironment.waitUntil("the phone to show with whom one can share") {
            // The picture is written away from the screen, and Sabr takes it up with its next frame.
            compose.mainClock.advanceTimeByFrame()
            !compose.activity.hasWindowFocus()
        }
        capture(name)
        // Once, and then patience: a second step back would arrive in Sabr and leave the page.
        SystemClock.sleep(WINDOW_SETTLES_MILLIS)
        TestEnvironment.shell("input keyevent KEYCODE_BACK")
        TestEnvironment.waitUntil("the way back from sharing") { compose.activity.hasWindowFocus() }
        settle()
    }

    /** Steps back until the places are there. Whoever is anywhere in Sabr finds home this way. */
    fun home() {
        settle()
        var steps = 0
        while (!isThere(hasTestTag(TestTags.SETTINGS_OPEN))) {
            check(steps++ < PAGES_DEEP) { "Back does not lead home" }
            back()
        }
    }

    /** What the app itself changes reaches the screen a moment later. */
    fun settle() {
        compose.waitForIdle()
        SystemClock.sleep(STATE_ARRIVES_MILLIS)
        // What was finished away from the screen is taken up with the next picture of it.
        compose.mainClock.advanceTimeByFrame()
        compose.waitForIdle()
    }

    fun hasRoomForWords(): Boolean = compose.activity.window.decorView.height >=
        ROOMY_DP * compose.activity.resources.displayMetrics.density

    fun capture(name: String) {
        say("picture $name")
        SystemClock.sleep(WINDOW_SETTLES_MILLIS)
        val picture = InstrumentationRegistry.getInstrumentation().uiAutomation.takeScreenshot() ?: return
        storage.openOutputFile("walk/$name.png").use { picture.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    /** Each step stands in the phone's log, so that a phone that stops tells where. */
    private fun say(step: String) {
        Log.i("Walk", step)
    }

    private companion object {
        const val WAIT_MILLIS = 20_000L
        const val STATE_ARRIVES_MILLIS = 250L
        const val WINDOW_SETTLES_MILLIS = 700L
        const val LIGHT_ARRIVES_MILLIS = 1_500L
        const val PAGES_DEEP = 6
        const val STEPS = 20
        const val ROOMY_DP = 780
    }
}
