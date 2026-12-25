package app.sabr.guard

import android.graphics.Rect
import android.view.accessibility.AccessibilityNodeInfo
import app.sabr.core.guard.ScreenQuery
import app.sabr.core.guard.ScreenRegion

/** Answers the short-video rules from one window's accessibility tree. */
class ScreenReader(private val root: AccessibilityNodeInfo, private val packageName: String) : ScreenQuery {

    override fun shows(viewId: String): Boolean = nodes(viewId).any { it.isVisibleToUser }

    override fun isSelected(viewId: String): Boolean = nodes(viewId).any { it.isVisibleToUser && it.isSelected }

    /**
     * Looks at every view itself. Android's search by text finds nothing in the many apps that draw
     * their views with Compose or a similar toolkit.
     */
    override fun isSelectedLabel(label: String): Boolean = visibleNodes.any { node ->
        node.isSelected && (isLabel(node.contentDescription, label) || isLabel(node.text, label))
    }

    /** The browser's address and where its bar is. Null while the user is typing in it. */
    fun address(viewIds: List<String>): AddressBar? {
        val bar = viewIds.firstNotNullOfOrNull { id -> nodes(id).firstOrNull { it.isVisibleToUser } } ?: return null
        val text = bar.text?.toString().orEmpty()
        return if (bar.isFocused || text.isBlank()) null else AddressBar(text, bar.region())
    }

    /** Everything that is written on the screen. */
    fun texts(): List<String> =
        visibleNodes.flatMap { listOfNotNull(it.text, it.contentDescription) }.map(CharSequence::toString)

    /** Where pictures and videos are drawn, as far as the app says. */
    fun pictures(): List<ScreenRegion> = visibleNodes.filter(::isPicture).map { it.region() }

    /** What is on the screen, from the outside in, up to a limit that keeps a check short. */
    private val visibleNodes: List<AccessibilityNodeInfo> by lazy {
        val found = mutableListOf<AccessibilityNodeInfo>()
        val queue = ArrayDeque(listOf(root))
        var visited = 0
        while (queue.isNotEmpty() && visited < MAX_NODES) {
            val node = queue.removeFirst()
            visited++
            if (!node.isVisibleToUser) continue
            found += node
            for (index in 0 until node.childCount) node.getChild(index)?.let(queue::addLast)
        }
        found
    }

    private fun isPicture(node: AccessibilityNodeInfo): Boolean {
        val type = node.className?.toString().orEmpty()
        return pictureTypes.any(type::endsWith)
    }

    private fun nodes(viewId: String): List<AccessibilityNodeInfo> =
        root.findAccessibilityNodeInfosByViewId("$packageName:id/$viewId").orEmpty()
            .ifEmpty { root.findAccessibilityNodeInfosByViewId(viewId).orEmpty() }

    /** Labels often read "Reels" or "Reels, tab 3 of 5", but "Reels about cats" is something else. */
    private fun isLabel(text: CharSequence?, label: String): Boolean {
        val value = text?.toString().orEmpty()
        return value.equals(label, ignoreCase = true) || commas.any { value.startsWith("$label$it", ignoreCase = true) }
    }

    private companion object {
        const val MAX_NODES = 1_200
        val commas = listOf(",", "،")
        val pictureTypes = listOf("ImageView", "widget.Image", "VideoView", "SurfaceView", "TextureView", "ImageButton")
    }
}

data class AddressBar(val text: String, val region: ScreenRegion)

fun AccessibilityNodeInfo.region(): ScreenRegion = Rect().also(::getBoundsInScreen).toRegion()

fun Rect.toRegion(): ScreenRegion = ScreenRegion(left, top, right, bottom)
