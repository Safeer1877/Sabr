package app.sabr

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.toSize
import kotlin.math.abs
import kotlin.math.sign

/**
 * Moves a page until something on it can be seen. The library's own way asks a page to move and looks again at
 * once, without letting time pass. Where time only passes when it is told to, as in the walk, the page never
 * moves and it asks for ever.
 */
class Scroller(private val compose: Rule, private val settle: () -> Unit) {

    fun bring(what: SemanticsMatcher) {
        repeat(TRIES) {
            val node = compose.onAllNodes(what).onFirst().fetchSemanticsNode()
            val page = node.page() ?: return
            val way = way(Rect(node.positionInRoot, node.size.toSize()), page.layoutInfo.coordinates.boundsInRoot())
            if (abs(way.x) < NEAR && abs(way.y) < NEAR) return
            page.move(way)
        }
    }

    /** Rows of a long list are only there once one scrolls to them. */
    fun find(what: SemanticsMatcher) {
        repeat(LONG) {
            if (compose.onAllNodes(what).fetchSemanticsNodes().isNotEmpty()) return bring(what)
            val page = compose.onAllNodes(hasScrollToNodeAction()).onFirst().fetchSemanticsNode()
            page.move(Offset(0f, page.size.height * PART))
        }
        throw AssertionError("A person would not find ${what.description} on this page")
    }

    private fun SemanticsNode.page() =
        generateSequence(parent) { it.parent }.firstOrNull { SemanticsActions.ScrollBy in it.config }

    private fun SemanticsNode.move(way: Offset) {
        val sideways = config.getOrElseNullable(SemanticsProperties.HorizontalScrollAxisRange) { null }
        val isTurned = (sideways?.reverseScrolling == true) != (layoutInfo.layoutDirection == LayoutDirection.Rtl)
        compose.runOnUiThread {
            config[SemanticsActions.ScrollBy].action?.invoke(if (isTurned) -way.x else way.x, way.y)
        }
        settle()
    }

    private fun way(what: Rect, view: Rect) = Offset(
        least(what.left - view.left, what.right - view.right),
        least(what.top - view.top, what.bottom - view.bottom),
    )

    /** The shorter way to one of the two edges, or none when it lies between them. */
    private fun least(one: Float, other: Float): Float = when {
        sign(one) != sign(other) -> 0f
        abs(one) < abs(other) -> one
        else -> other
    }

    private companion object {
        const val TRIES = 8
        const val LONG = 60

        /** Of a pixel or two there is nothing to see. */
        const val NEAR = 2f
        const val PART = 0.8f
    }
}
