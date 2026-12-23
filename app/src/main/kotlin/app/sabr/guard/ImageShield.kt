package app.sabr.guard

import android.accessibilityservice.AccessibilityService
import android.graphics.Rect
import android.os.Handler
import android.view.accessibility.AccessibilityNodeInfo
import app.sabr.AppContainer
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
    private var lastCovered: List<ScreenRegion> = emptyList()
    private var quietChecks = 0

    /** Distance scrolled and screens opened so far. Compared across a check to spot what moved meanwhile. */
    @Volatile
    private var scrolled = 0

    @Volatile
    private var screens = 0

    fun onScrolled(deltaY: Int) {
        quietChecks = 0
        if (deltaY == 0 && !ScreenCapture.seesUnderCovers) return overlay.clear()
        scrolled += deltaY
        overlay.scrollBy(deltaY)
    }

    fun onNewScreen() {
        screens++
        quietChecks = 0
        overlay.clear()
    }

    fun clear() {
        checked = emptySet()
        main.post(overlay::clear)
    }

    /** Checks less often while nothing on the screen changes, to spare the battery. */
    fun quietDelay(): Long = if (quietChecks < STILL_CHECKS) ACTIVE_DELAY else QUIET_DELAY

    fun check(root: AccessibilityNodeInfo, level: ShieldLevel) {
        if (isBroken) return
        val window = Rect().also { bounds -> root.window?.getBoundsInScreen(bounds) ?: root.getBoundsInScreen(bounds) }.toRegion()
        val pictures = ScreenReader(root, root.packageName.toString()).pictures()
        val regions = RegionPlanner.plan(window, pictures, minimumSide)
        if (level == ShieldLevel.STRICT && ScreenCapture.seesUnderCovers) {
            hideUnchecked(
                regions.filter { it in pictures },
            )
        }
        val scrolledBefore = scrolled
        val screenBefore = screens
        capture.take(root.windowId, window) { result ->
            when (result) {
                is CaptureResult.Taken -> if (screens == screenBefore) {
                    judge(
                        result.capture,
                        regions,
                        level,
                        scrolledBefore,
                    )
                }
                CaptureResult.TooSoon -> requestCheck(RETRY_DELAY)
                CaptureResult.NotAllowed -> clear()
            }
        }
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
        val covers = checker.covers(capture, regions, level)
        capture.bitmap.recycle()
        checked = regions.toSet()
        val covered = covers.map { it.region }
        quietChecks = if (covered == lastCovered) quietChecks + 1 else 0
        lastCovered = covered
        val moved = scrolled - scrolledBefore
        main.post {
            val kept = if (ScreenCapture.seesUnderCovers) emptyList() else overlay.covers
            overlay.show(
                kept + covers.map { it.movedBy(-moved) }.filter { cover -> kept.none { it.region == cover.region } },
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
        private const val STILL_CHECKS = 3
        private const val ACTIVE_DELAY = 1_000L
        private const val QUIET_DELAY = 3_000L
        private const val RETRY_DELAY = 350L
    }
}
