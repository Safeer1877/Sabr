package app.sabr.guard

import android.accessibilityservice.AccessibilityService
import android.graphics.Rect
import android.os.Handler
import android.os.SystemClock
import android.view.accessibility.AccessibilityNodeInfo
import app.sabr.AppContainer
import app.sabr.core.guard.Alertness
import app.sabr.core.guard.CheckPace
import app.sabr.core.guard.Hiccups
import app.sabr.core.guard.Lingering
import app.sabr.core.guard.RegionPlanner
import app.sabr.core.guard.ScreenRegion
import app.sabr.core.guard.ShieldLevel
import app.sabr.system.ServiceEvent
import app.sabr.system.summary

/**
 * Finds the pictures on the screen, asks the model about them and covers the explicit ones.
 *
 * Before Android 14 a screenshot also contains Sabr's own covers, so a covered place looks harmless.
 * There a cover stays until the content moves away or the screen changes, instead of being asked about again.
 */
class ImageShield(
    private val service: AccessibilityService,
    private val container: AppContainer,
    private val worker: Handler,
    private val main: Handler,
    private val requestCheck: (Long) -> Unit,
) : AutoCloseable {

    private val capture = ScreenCapture(service) { worker.post(it) }
    private val overlay = ShieldOverlay(service)
    private val minimumSide = (MINIMUM_SIDE_DP * service.resources.displayMetrics.density).toInt()
    private var checker: PictureChecker? = null
    private var isBroken = false
    private var checked: Set<ScreenRegion> = emptySet()
    private val strain = PhoneStrain(service)
    private var stillChecks = 0
    private val hiccups = Hiccups()
    private val alertness = Alertness()
    private val lingering = Lingering()
    private var asked = 0
    private var answered = 0

    /** The picture check rests until then, so that it never keeps a slow phone busy. A new screen ends the rest. */
    @Volatile
    private var restsUntil = 0L

    /** Distance scrolled and screens opened so far. Compared across a check to spot what moved meanwhile. */
    @Volatile
    private var scrolled = 0

    @Volatile
    private var screens = 0

    fun onScrolled(deltaY: Int) {
        stillChecks = 0
        if (deltaY == 0 && !ScreenCapture.seesUnderCovers) return overlay.clear()
        scrolled += deltaY
        overlay.scrollBy(deltaY)
    }

    fun onNewScreen() {
        screens++
        stillChecks = 0
        restsUntil = 0
        overlay.clear()
    }

    fun clear() {
        checked = emptySet()
        main.post(overlay::clear)
    }

    /** Checks less often while nothing on the screen changes, to spare the battery. */
    fun nextLook(): Long =
        CheckPace.nextLook(stillChecks, strain.isHigh, isCareful = alertness.isHigh(SystemClock.uptimeMillis()))

    fun check(root: AccessibilityNodeInfo, chosen: ShieldLevel) {
        if (isBroken) return
        val startedAt = SystemClock.uptimeMillis()
        val level = alertness.level(chosen, startedAt)
        val hidesFirst = level == ShieldLevel.STRICT && ScreenCapture.seesUnderCovers
        val rest = restsUntil - startedAt
        if (rest > 0 && !hidesFirst) return requestCheck(rest)
        val window = Rect().also { bounds -> root.window?.getBoundsInScreen(bounds) ?: root.getBoundsInScreen(bounds) }.toRegion()
        val pictures = ScreenReader(root, root.packageName.toString()).pictures()
        if (hidesFirst) hideUnchecked(RegionPlanner.plan(window, pictures, minimumSide).filter { it in pictures })
        if (rest > 0) return requestCheck(rest)
        val readingCost = SystemClock.uptimeMillis() - startedAt
        val scrolledBefore = scrolled
        val screenBefore = screens
        val hidden = hiddenPlaces()
        val question = ++asked
        worker.postDelayed({ if (answered < question) onFailed() }, LONGEST_ANSWER)
        capture.take(root.windowId, window) { result ->
            answered = question
            if (result is CaptureResult.Taken) hiccups.end()
            when (result) {
                is CaptureResult.Taken -> if (screens == screenBefore) {
                    val judgedAt = SystemClock.uptimeMillis()
                    judge(result.capture, Look(window, pictures, hidden, level, scrolledBefore, screenBefore))
                    val now = SystemClock.uptimeMillis()
                    val rests = now + CheckPace.restAfter(readingCost + now - judgedAt, strain.isHigh)
                    // A screen that opened meanwhile is looked at without waiting.
                    if (screens == screenBefore) restsUntil = rests
                }
                CaptureResult.TooSoon -> requestCheck(RETRY_DELAY)
                CaptureResult.Failed -> onFailed()
                CaptureResult.NotAllowed -> clear()
            }
        }
    }

    /** The places where a screenshot would only show Sabr's own covers. */
    private fun hiddenPlaces() = if (ScreenCapture.seesUnderCovers) emptyList() else overlay.covers.map { it.region }

    /** Android gave no picture, or no answer at all, which it now and then forgets to give. */
    private fun onFailed() {
        if (hiccups.isPassing()) requestCheck(RETRY_DELAY) else clear()
    }

    override fun close() {
        checker?.close()
        checker = null
    }

    private fun hideUnchecked(pictures: List<ScreenRegion>) {
        val unchecked = pictures.filter { picture -> checked.none { it.overlapWith(picture) >= SAME } }
        if (unchecked.isEmpty()) return
        main.post { overlay.show(overlay.covers + unchecked.map { Cover(it, null) }) }
    }

    private fun judge(capture: Capture, look: Look) {
        val checker = loadChecker() ?: return
        val named = RegionPlanner.combine(look.named, checker.find(capture, minimumSide), minimumSide)
        val regions = RegionPlanner.open(RegionPlanner.plan(look.window, named, minimumSide), look.hidden)
        val covers = mutableListOf<Cover>()
        checker.judge(capture, regions, look.level) { cover ->
            covers += cover
            // It is covered at once, while the other pictures are still being looked at.
            onScreenOf(look) { moved -> overlay.add(cover.movedBy(-moved)) }
        }
        capture.bitmap.recycle()
        checked = regions.toSet()
        stillChecks = if (checker.newPictures == 0) stillChecks + 1 else 0
        if (covers.isNotEmpty()) alertness.onFound(SystemClock.uptimeMillis())
        onScreenOf(look) { moved -> overlay.show(stay(covers, regions, moved) + covers.map { it.movedBy(-moved) }) }
    }

    /** Draws, unless another screen has opened since the [look]. Says how far the page has moved since then. */
    private fun onScreenOf(look: Look, draw: (Int) -> Unit) {
        main.post { if (screens == look.screen) draw(scrolled - look.scrolledBefore) }
    }

    /** The covers from before that stay although this look did not ask for them. */
    private fun stay(covers: List<Cover>, regions: List<ScreenRegion>, moved: Int): List<Cover> {
        val now = covers.map { it.movedBy(-moved).region }
        val before = overlay.covers.filter { cover -> now.none { it == cover.region } }
        if (!ScreenCapture.seesUnderCovers) return before
        // After a scroll other pictures may stand in the same place.
        if (moved != 0) return emptyList<Cover>().also { lingering.clear() }
        // A plain cover only hid what was not checked yet.
        val kept = lingering.keep(before.filter { it.mosaic != null }.map { it.region }, regions, now)
        return before.filter { it.region in kept }
    }

    private class Look(
        val window: ScreenRegion,
        val named: List<ScreenRegion>,
        val hidden: List<ScreenRegion>,
        val level: ShieldLevel,
        val scrolledBefore: Int,
        val screen: Int,
    )

    private fun loadChecker(): PictureChecker? {
        checker?.let { return it }
        return runCatching { PictureChecker(container.guardRules.loadScorer(), ::loadSecondLook) }
            .onSuccess { loaded ->
                checker = loaded
                container.guardStatus.update { it.copy(hasShieldFailed = false) }
            }
            .onFailure { error ->
                isBroken = true
                container.guardStatus.update { it.copy(hasShieldFailed = true) }
                container.events.record(ServiceEvent.SHIELD_FAILED, error.summary())
            }
            .getOrNull()
    }

    /** Without it the first model decides alone, as it did before there were two. */
    private fun loadSecondLook(): SecondLook? = runCatching { container.guardRules.loadSecondLook() }
        .onFailure { container.events.record(ServiceEvent.SHIELD_FAILED, it.summary()) }
        .getOrNull()

    companion object {
        private const val SAME = 0.6f
        private const val MINIMUM_SIDE_DP = 72
        private const val RETRY_DELAY = 350L
        private const val LONGEST_ANSWER = 1_000L
    }
}
