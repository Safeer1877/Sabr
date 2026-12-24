package app.sabr.guard

import android.accessibilityservice.AccessibilityService
import android.graphics.PixelFormat
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.view.WindowManager.LayoutParams
import android.widget.Button
import android.widget.TextView
import androidx.core.content.getSystemService
import app.sabr.R
import app.sabr.core.guard.ScreenRegion
import app.sabr.ui.MainActivity

/**
 * Hides a web page but leaves the browser's own bar free, so the user can always go somewhere else.
 * It covers instead of closing the browser, because a page that reopens would otherwise lock the
 * user out of every other tab.
 */
class PageCover(private val service: AccessibilityService) {

    private val windows = service.getSystemService<WindowManager>()
    private var view: View? = null
    private var shownRegion: ScreenRegion? = null

    fun show(region: ScreenRegion, reason: CoverReason) {
        val current = view
        if (current != null && shownRegion == region) {
            explain(current, reason)
            return
        }
        clear()
        val created = View.inflate(service, R.layout.page_cover, null)
        explain(created, reason)
        created.findViewById<Button>(R.id.page_cover_back).setOnClickListener {
            service.performGlobalAction(AccessibilityService.GLOBAL_ACTION_BACK)
        }
        if (runCatching { windows?.addView(created, over(region)) }.isSuccess) {
            view = created
            shownRegion = region
        }
    }

    private fun explain(cover: View, reason: CoverReason) {
        cover.findViewById<TextView>(R.id.page_cover_message).setText(reason.message)
        cover.findViewById<Button>(R.id.page_cover_mistake).apply {
            visibility = if (reason.site == null) View.GONE else View.VISIBLE
            setOnClickListener { reason.site?.let { service.startActivity(MainActivity.unlockIntent(service, it)) } }
        }
    }

    fun clear() {
        view?.let { runCatching { windows?.removeViewImmediate(it) } }
        view = null
        shownRegion = null
    }

    private fun over(region: ScreenRegion) = LayoutParams(
        region.width,
        region.height,
        region.left,
        region.top,
        LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
        LayoutParams.FLAG_NOT_FOCUSABLE or LayoutParams.FLAG_LAYOUT_IN_SCREEN or LayoutParams.FLAG_LAYOUT_NO_LIMITS,
        PixelFormat.OPAQUE,
    ).apply { gravity = Gravity.TOP or Gravity.START }

    companion object {
        /** The page is on whichever side of the address bar has more room. */
        fun pageBeside(bar: ScreenRegion, window: ScreenRegion): ScreenRegion {
            val isBarOnTop = bar.top - window.top < window.bottom - bar.bottom
            return if (isBarOnTop) window.copy(top = bar.bottom) else window.copy(bottom = bar.top)
        }
    }
}
