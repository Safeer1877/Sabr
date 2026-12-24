package app.sabr.guard

import android.accessibilityservice.AccessibilityService
import android.graphics.Rect
import android.os.Handler
import android.os.SystemClock
import android.view.accessibility.AccessibilityNodeInfo
import app.sabr.AppContainer
import app.sabr.core.guard.CheckPace
import app.sabr.core.guard.Hiccups
import app.sabr.core.guard.RegionPlanner
import app.sabr.core.guard.ScreenRegion
import app.sabr.core.guard.ShieldLevel
import app.sabr.system.ServiceEvent
import app.sabr.system.summary

/**
 * Finds the pictures on the screen, asks the model about them and covers the explicit ones.
 *
 * Before Android 14 a screenshot also contains Sabr's own covers, so a covered place looks harmless.
 * There a cover stays until the content moves or the screen changes, instead of being asked about again.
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
    fun nextLook(): Long = CheckPace.nextLook(stillChecks, strain.isHigh)

    fun check(root: AccessibilityNodeInfo, level: ShieldLevel) {
        if (isBroken) return
        val startedAt = SystemClock.uptimeMillis()
        val hidesFirst = level == ShieldLevel.STRICT && ScreenCapture.seesUnderCovers
        val rest = restsUntil - startedAt
        if (rest > 0 && !hidesFirst) return requestCheck(rest)
        val window = Rect().also { bounds -> root.window?.getBoundsInScreen(bounds) ?: root.getBoundsInScreen(bounds) }.toRegion()
        val pictures = ScreenReader(root, root.packageName.toString()).pictures()
        val regions = RegionPlanner.plan(window, pictures, minimumSide)
        if (hidesFirst) hideUnchecked(regions.filter { it in pictures })
        if (rest > 0) return requestCheck(rest)
        val readingCost = SystemClock.uptimeMillis() - startedAt
        val scrolledBefore = scrolled
        val screenBefore = screens
        val question = ++asked
        worker.postDelayed({ if (answered < question) onFailed() }, LONGEST_ANSWER)
        capture.take(root.windowId, window) { result ->
            answered = question
            if (result is CaptureResult.Taken) hiccups.end()
            when (result) {
                is CaptureResult.Taken -> if (screens == screenBefore) {
                    val judgedAt = SystemClock.uptimeMillis()
                    judge(result.capture, regions, level, scrolledBefore)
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

    /** Android gave no picture, or no answer at all, which it now and then forgets to give. */
    private fun onFailed() {
        if (hiccups.isPassing()) requestCheck(RETRY_DELAY) else clear()
    }

    override fun close() {
        checker?.close()
        checker = null
    }

    private fun hideUnchecked(pictures: List<ScreenRegion>) {
        val unchecked = pictures.filter { it !in checked }
        if (unchecked.isEmpty()) return
        main.post { overlay.show(overlay.covers + unchecked.map { Cover(it, null) }) }
    }

    private fun judge(capture: Capture, regions: List<ScreenRegion>, level: ShieldLevel, scrolledBefore: Int) {
        val checker = loadChecker() ?: return
        val verdict = checker.judge(capture, regions, level)
        capture.bitmap.recycle()
        checked = regions.toSet()
        stillChecks = if (verdict.newPictures == 0) stillChecks + 1 else 0
        val moved = scrolled - scrolledBefore
        main.post {
            val kept = if (ScreenCapture.seesUnderCovers) emptyList() else overlay.covers
            overlay.show(
                kept + verdict.covers.map { it.movedBy(-moved) }.filter { cover -> kept.none { it.region == cover.region } },
            )
        }
    }

    private fun loadChecker(): PictureChecker? {
        checker?.let { return it }
        return runCatching { PictureChecker(container.guardRules.loadScorer()) }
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

    companion object {
        private const val MINIMUM_SIDE_DP = 72
        private const val RETRY_DELAY = 350L
        private const val LONGEST_ANSWER = 1_000L
    }
}
