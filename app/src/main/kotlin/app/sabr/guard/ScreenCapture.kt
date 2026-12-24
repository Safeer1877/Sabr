package app.sabr.guard

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.AccessibilityService.ScreenshotResult
import android.accessibilityservice.AccessibilityService.TakeScreenshotCallback
import android.graphics.Bitmap
import android.os.Build
import android.view.Display
import androidx.annotation.RequiresApi
import app.sabr.core.guard.ScreenRegion
import java.util.concurrent.Executor

/** A picture of the screen in memory, and where on the screen its top left corner is. */
class Capture(val bitmap: Bitmap, val left: Int, val top: Int)

sealed interface CaptureResult {
    class Taken(val capture: Capture) : CaptureResult

    /** Asked too soon; Android limits how often it allows this. */
    data object TooSoon : CaptureResult

    /** Android could not do it this time. That says nothing about what is on the screen. */
    data object Failed : CaptureResult

    /** The app forbids it, as banking apps do. Sabr respects that and sees nothing. */
    data object NotAllowed : CaptureResult
}

/** Takes screenshots that never leave memory. Before Android 11 it is never allowed. */
class ScreenCapture(private val service: AccessibilityService, private val executor: Executor) {

    fun take(windowId: Int, window: ScreenRegion, onResult: (CaptureResult) -> Unit) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            service.takeScreenshotOfWindow(windowId, executor, callback(window.left, window.top, onResult))
        } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            service.takeScreenshot(Display.DEFAULT_DISPLAY, executor, callback(0, 0, onResult))
        } else {
            onResult(CaptureResult.NotAllowed)
        }
    }

    @RequiresApi(Build.VERSION_CODES.R)
    private fun callback(left: Int, top: Int, onResult: (CaptureResult) -> Unit) = object : TakeScreenshotCallback {
        override fun onSuccess(screenshot: ScreenshotResult) {
            val copy = screenshot.hardwareBuffer.use { buffer ->
                Bitmap.wrapHardwareBuffer(buffer, screenshot.colorSpace)?.let { hardware ->
                    hardware.copy(Bitmap.Config.ARGB_8888, false).also { hardware.recycle() }
                }
            }
            onResult(copy?.let { CaptureResult.Taken(Capture(it, left, top)) } ?: CaptureResult.Failed)
        }

        override fun onFailure(errorCode: Int) {
            val result = when {
                errorCode == AccessibilityService.ERROR_TAKE_SCREENSHOT_INTERVAL_TIME_SHORT -> CaptureResult.TooSoon
                isRefusal(errorCode) -> CaptureResult.NotAllowed
                else -> CaptureResult.Failed
            }
            onResult(result)
        }
    }

    @RequiresApi(Build.VERSION_CODES.R)
    private fun isRefusal(errorCode: Int): Boolean =
        errorCode == AccessibilityService.ERROR_TAKE_SCREENSHOT_NO_ACCESSIBILITY_ACCESS ||
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE &&
            errorCode == AccessibilityService.ERROR_TAKE_SCREENSHOT_SECURE_WINDOW

    companion object {
        /** From Android 14 one window can be captured without Sabr's own covers on top of it. */
        val seesUnderCovers: Boolean get() = Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE
        val isSupported: Boolean get() = Build.VERSION.SDK_INT >= Build.VERSION_CODES.R
    }
}
