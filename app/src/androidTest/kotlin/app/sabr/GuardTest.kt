package app.sabr

import android.accessibilityservice.AccessibilityServiceInfo
import android.app.UiAutomation
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Color
import android.os.Build
import android.provider.Settings
import android.view.accessibility.AccessibilityNodeInfo
import android.view.accessibility.AccessibilityWindowInfo
import androidx.core.graphics.get
import androidx.core.net.toUri
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import app.sabr.core.guard.GuardSettings
import app.sabr.core.guard.ImageScore
import app.sabr.core.guard.NightWindow
import app.sabr.core.guard.ShieldLevel
import app.sabr.core.guard.ShortVideoRules
import app.sabr.guard.GuardRules
import app.sabr.guard.PictureScorer
import app.sabr.guard.SabrGuardService
import app.sabr.guard.ScreenCapture
import app.sabr.guard.SecondLook
import org.junit.After
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.time.LocalTime
import java.util.concurrent.atomic.AtomicInteger
import kotlin.math.abs

/** The real accessibility service, looking at a real second app. Only the rules and the scorer are stand-ins. */
@RunWith(AndroidJUnit4::class)
class GuardTest {

    private val container = TestEnvironment.container
    private val realRules = container.guardRules
    private val standIn = InstrumentationRegistry.getInstrumentation().context.packageName
    private val automation: UiAutomation = TestEnvironment.automation

    @Before
    fun turnGuardOn() {
        automation.serviceInfo = automation.serviceInfo.apply {
            flags = flags or AccessibilityServiceInfo.FLAG_RETRIEVE_INTERACTIVE_WINDOWS
        }
        container.guardRules = StandInRules()
        container.protection.turnOn()
        TestEnvironment.shell(
            "settings put secure enabled_accessibility_services ${TestEnvironment.context.packageName}/$SERVICE",
        )
        TestEnvironment.shell("settings put secure accessibility_enabled 1")
        waitUntil("the guard to connect") { container.guardStatus.status.value.isConnected }
    }

    @After
    fun turnGuardOff() {
        TestEnvironment.shell("am force-stop $standIn")
        TestEnvironment.shell("settings delete secure enabled_accessibility_services")
        waitUntil("the guard to disconnect") { !container.guardStatus.status.value.isConnected }
        container.guardRules = realRules
    }

    /**
     * One test in this order, because settings can only be strengthened without the countdown, and
     * the lock has no way around it, not even for tests.
     */
    @Test
    fun followsEachSettingAsItIsTurnedOn() {
        closesShortVideosAndLeavesOtherScreensAlone()
        coversABlockedPageAndKeepsTheAddressBarFree()
        coversOnlyTheExplicitPicture()
        holdsTheDoorToSabrAndToNothingElse()
        aChosenAppRestsAtNight()
    }

    @Test
    fun probeLate() {
        letAndroidCatchUp()
        val both = "app.sabr/$SERVICE:$standIn/$standIn.Marker"
        val names = listOf("com.google.android.apps.maps", "com.google.android.youtube", "com.android.camera2", "com.google.android.calendar")
        for (busy in listOf(0, 10, 30, 0, 10, 30)) {
            TestEnvironment.shell("settings put secure enabled_accessibility_services app.sabr/$SERVICE")
            Thread.sleep(3_000)
            val load = List(if (busy > 0) 6 else 0) {
                Thread { while (!Thread.interrupted()) Math.sqrt(System.nanoTime().toDouble()) }.apply { start() }
            }
            repeat(busy) {
                TestEnvironment.shell("pm disable-user --user 0 ${names[it % names.size]}")
                TestEnvironment.shell("pm enable ${names[it % names.size]}")
            }
            TestEnvironment.shell("am force-stop $standIn")
            val stopped = System.currentTimeMillis()
            TestEnvironment.shell("settings put secure enabled_accessibility_services $both")
            val enabled = System.currentTimeMillis() - stopped
            while (System.currentTimeMillis() - stopped < 15_000 && allowed().contains("Marker")) Thread.sleep(20)
            val gone = System.currentTimeMillis() - stopped
            say("late busy=$busy switchedOnAfter=$enabled ms ${if (allowed().contains("Marker")) "STAYED" else "REMOVED after $gone ms"} now=${allowed()}")
            load.forEach(Thread::interrupt)
        }
    }

    private fun watch(what: String, millis: Long) {
        val since = System.currentTimeMillis()
        while (System.currentTimeMillis() - since < millis && allowed().contains("Sabr")) Thread.sleep(50)
        val after = System.currentTimeMillis() - since
        if (allowed().contains("Sabr")) return say("$what KEPT")
        Thread.sleep(500)
        say("$what LOST after $after ms connected=${isConnected()} ${history()}")
        TestEnvironment.shell("dumpsys accessibility").lines().filter { "nabled" in it || "Bound" in it || "Bind" in it || "rash" in it }
            .forEach { say("  state ${it.trim().take(300)}") }
        turnGuardOn()
    }

    private fun say(text: String) {
        android.util.Log.i("SabrProbe", text)
    }

    private fun isConnected() = container.guardStatus.status.value.isConnected
    private fun allowed() = TestEnvironment.shell("settings get secure enabled_accessibility_services").trim()
    private fun history() = TestEnvironment.shell("dumpsys settings").lines()
        .filter { "enabled_accessibility_services" in it }.joinToString(" ## ") { it.trim() }.take(3_000)

    private fun letAndroidCatchUp() {
        val since = System.currentTimeMillis()
        val marker = "$standIn/$standIn.Marker"
        repeat(30) { attempt ->
            TestEnvironment.shell("settings put secure enabled_accessibility_services $marker")
            Thread.sleep(300)
            TestEnvironment.shell("am force-stop $standIn")
            repeat(20) {
                if (!allowed().contains("Marker")) {
                    say("caught up attempt=$attempt after ${System.currentTimeMillis() - since} ms ${history()}")
                    return
                }
                Thread.sleep(100)
            }
        }
        say("never caught up ${history()}")
    }

    private fun closesShortVideosAndLeavesOtherScreensAlone() {
        strengthen { copy(hideShortVideos = true) }
        open(StandInActivity.BROWSER, "example.com")
        waitUntil("the stand-in app to open") { isShowing(STAND_IN_TITLE) }
        Thread.sleep(SETTLE_MILLIS)
        assertTrue("An ordinary screen was closed", isShowing(STAND_IN_TITLE))

        for (scene in listOf(StandInActivity.SHORT_VIDEO, StandInActivity.SHORT_VIDEO_TAB)) {
            open(scene)
            Thread.sleep(SETTLE_MILLIS)
            waitUntil("the $scene to close") { !isShowing("Endless video") }
        }
    }

    private fun coversABlockedPageAndKeepsTheAddressBarFree() {
        strengthen { copy(checkBrowsers = true) }
        val message = TestEnvironment.context.getString(R.string.page_cover_blocked)
        open(StandInActivity.BROWSER, "https://www.pornhub.com/")
        waitUntil("the page to be covered") { isShowing(message) }
        assertTrue("The address bar must stay visible", isShowing("pornhub"))

        tap(TestEnvironment.context.getString(R.string.page_cover_mistake))
        waitUntil("the unlock page with the site filled in") {
            isShowing(TestEnvironment.context.getString(R.string.allowlist_title)) && isShowing("www.pornhub.com")
        }
        assertTrue(
            "Only the countdown may unlock a site",
            container.protection.currentProtection().settings.allowedHosts.isEmpty(),
        )

        open(StandInActivity.BROWSER, "https://en.wikipedia.org/wiki/Patience")
        waitUntil("the cover to go away") { !isShowing(message) }
    }

    private fun coversOnlyTheExplicitPicture() {
        strengthen { copy(shieldLevel = ShieldLevel.STANDARD, uncheckedApps = setOf(standIn)) }
        open(StandInActivity.PICTURES)
        waitUntil("the pictures to appear") { automation.takeScreenshot().sharpEdges(Color::red) > MANY_EDGES }
        Thread.sleep(SETTLE_MILLIS)
        assertTrue("An app left alone was checked", automation.takeScreenshot().sharpEdges(Color::red) > MANY_EDGES)

        strengthen { copy(uncheckedApps = emptySet()) }
        open(StandInActivity.PICTURES)
        if (!ScreenCapture.isSupported) return
        waitUntil("the explicit picture to be covered") {
            val screen = automation.takeScreenshot()
            screen.sharpEdges(Color::red) == 0 && screen.sharpEdges(Color::green) > MANY_EDGES
        }
        Thread.sleep(SETTLE_MILLIS)
        val screen = automation.takeScreenshot()
        val uncovered = screen.sharpEdges(Color::red)
        assertTrue("The cover did not stay: $uncovered edges. ${describeScreen()}", uncovered == 0)
        assertTrue("A harmless picture was covered", screen.sharpEdges(Color::green) > MANY_EDGES)

        val before = RedIsExplicit.runs.get()
        Thread.sleep(STILL_MILLIS)
        val runs = RedIsExplicit.runs.get() - before
        assertTrue("The model ran $runs times on a screen that did not change", runs <= FEW_RUNS)
    }

    /** On Android's own pages, with the words they have on this version of Android. */
    private fun holdsTheDoorToSabrAndToNothingElse() {
        val title = TestEnvironment.context.getString(R.string.pause_door_title)
        openAppInfo(TestEnvironment.context.packageName)
        Thread.sleep(SETTLE_MILLIS)
        assertFalse("The door was held without being asked for", isShowing(title))

        strengthen { copy(holdsDoor = true) }
        openAppInfo(TestEnvironment.context.packageName)
        waitUntil("the door to be held") { isShowing(title) }

        openAppInfo(standIn)
        waitUntil("the page about another app") { !isShowing(title) }
        Thread.sleep(SETTLE_MILLIS)
        assertFalse("The page about another app was closed", isShowing(title))

        TestEnvironment.context.startActivity(
            Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK),
        )
        Thread.sleep(SETTLE_MILLIS)
        assertFalse("The list of helpers was closed", isShowing(title))
    }

    private fun openAppInfo(packageName: String) = TestEnvironment.context.startActivity(
        Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, "package:$packageName".toUri())
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK),
    )

    private fun aChosenAppRestsAtNight() {
        val now = LocalTime.now().toSecondOfDay() / SECONDS_PER_MINUTE
        val night = NightWindow((now + DAY - HOUR) % DAY, (now + HOUR) % DAY)
        strengthen { copy(pausedApps = setOf(standIn), night = night) }
        val title = TestEnvironment.context.getString(R.string.pause_night_title)
        open(StandInActivity.BROWSER, "example.com")
        waitUntil("the rest screen") { isShowing(title) }
        assertFalse(isShowing(STAND_IN_TITLE))
    }

    private fun strengthen(change: GuardSettings.() -> GuardSettings) {
        val settings = container.protection.currentProtection().settings
        container.protection.request(settings.copy(guard = settings.guard.change()))
    }

    private fun open(scene: String, address: String = "") {
        TestEnvironment.context.startActivity(
            Intent().setClassName(standIn, StandInActivity::class.java.name)
                .putExtra(StandInActivity.SCENE, scene)
                .putExtra(StandInActivity.ADDRESS, address)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK),
        )
    }

    private fun tap(text: String) {
        val button = liveWindows().mapNotNull { it.root }.firstNotNullOf { it.find(text) }
        assertTrue("Could not tap $text", button.performAction(AccessibilityNodeInfo.ACTION_CLICK))
    }

    private fun waitUntil(what: String, condition: () -> Boolean) =
        TestEnvironment.waitUntil(what, found = ::describeScreen, condition = condition)

    private fun describeScreen(): String = liveWindows().joinToString(prefix = "On screen: ") {
        "${it.title} (${it.root?.packageName}, active ${it.isActive})"
    }

    /** Read from Android each time instead of from a cached list. */
    private fun liveWindows(): List<AccessibilityWindowInfo> {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) automation.clearCache()
        return automation.windows
    }

    private fun isShowing(text: String): Boolean = liveWindows().mapNotNull { it.root }.any { it.shows(text) }

    /** Android's own search by text finds nothing in Compose screens, such as Sabr's. */
    private fun AccessibilityNodeInfo.shows(text: String): Boolean = find(text) != null

    private fun AccessibilityNodeInfo.find(text: String): AccessibilityNodeInfo? = when {
        !isVisibleToUser -> null
        this.text?.contains(text, ignoreCase = true) == true -> this
        else -> (0 until childCount).firstNotNullOfOrNull { getChild(it)?.find(text) }
    }

    /** Places where [channel] jumps between two neighbouring pixels, as in the stand-in's striped pictures. */
    private fun Bitmap.sharpEdges(channel: (Int) -> Int): Int {
        val readable = copy(Bitmap.Config.ARGB_8888, false)
        val others = listOf<(Int) -> Int>(Color::red, Color::green, Color::blue).filter { it != channel }
        return (0 until readable.height step ROW_STEP).sumOf { y ->
            (1 until readable.width).count { x ->
                val pixel = readable[x, y]
                val before = readable[x - 1, y]
                val isPure = others.all { it(pixel) < DARK && it(before) < DARK }
                isPure && abs(channel(pixel) - channel(before)) > JUMP
            }
        }
    }

    private inner class StandInRules : GuardRules(TestEnvironment.context.assets) {
        override val shortVideos = ShortVideoRules.parse(
            "$standIn id stand_in_short_video\n$standIn selected-label Clips",
        )
        override val addressBars = mapOf(standIn to listOf("stand_in_address"))
        override fun loadScorer(): PictureScorer = RedIsExplicit
        override fun loadSecondLook() = object : SecondLook {
            override fun explicit(pixels: IntArray) = 0f
            override fun close() = Unit
        }
    }

    /** Stands in for the model, so that no explicit picture is ever needed to test the covers. */
    private object RedIsExplicit : PictureScorer {
        val runs = AtomicInteger()

        override fun score(pixels: IntArray): ImageScore {
            runs.incrementAndGet()
            val isRed = pixels.count { Color.red(it) > JUMP && Color.green(it) < DARK } > pixels.size / 4
            return if (isRed) ImageScore(0f, 1f, 0f) else ImageScore(0f, 0f, 1f)
        }

        override fun close() = Unit
    }

    private companion object {
        val SERVICE: String = SabrGuardService::class.java.name
        const val STAND_IN_TITLE = "Stand-in app"
        const val SETTLE_MILLIS = 3_000L
        const val STILL_MILLIS = 10_000L
        const val FEW_RUNS = 3
        const val SECONDS_PER_MINUTE = 60
        const val HOUR = 60
        const val DAY = 1_440
        const val MANY_EDGES = 200
        const val ROW_STEP = 16
        const val JUMP = 100
        const val DARK = 70
    }
}
