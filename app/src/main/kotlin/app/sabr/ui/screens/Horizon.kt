package app.sabr.ui.screens

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Matrix
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import app.sabr.R
import app.sabr.core.touch.Feelings
import app.sabr.core.window.Horizon
import app.sabr.ui.Destination
import app.sabr.ui.LocalWindowColors
import app.sabr.ui.TestTags
import app.sabr.ui.WindowColors
import app.sabr.ui.design.rememberFeeling
import app.sabr.ui.design.rememberMotionEnabled
import kotlin.math.abs
import kotlin.math.exp

/** The five places in Sabr. Everything else is one step inside one of them. */
enum class Tab(val destination: Destination, val label: Int, internal val silhouette: String) {
    HOME(
        Destination.HOME,
        R.string.tab_home,
        "M2.5 24V12.5L12 4.5l9.5 8V24h-6.5v-6a3 3 0 0 0-6 0v6Z",
    ),
    PRAYER(
        Destination.PRAYER,
        R.string.tab_prayer,
        "M1.5 24V6.5L3.5 2.5l2 4V15h1.3c-.3-3.7 2.7-5.7 5.9-8.5 3.2 2.8 6.2 4.8 5.9 8.5H22.5v9h-7v-3.2" +
            "a2.8 2.8 0 0 0-5.6 0V24Z",
    ),
    QURAN(
        Destination.QURAN,
        R.string.tab_quran,
        "M11 7.2C8.6 5.2 5.2 4.4 1.2 4.6V20.4c4-.2 7.4.7 9.8 3.2ZM13 7.2c2.4-2 5.8-2.8 9.8-2.6V20.4c-4-.2-7.4.7-9.8 3.2Z",
    ),
    HADITH(
        Destination.HADITH,
        R.string.tab_hadith,
        "M12 1a2.1 2.1 0 0 1 .9 4L18.6 9H20v2.4h-1.1l-1 9.6H19v3H5v-3h1.1l-1-9.6H4V9h1.4L11.1 5A2.1 2.1 0 0 1 12 1Z" +
            "M12 12.2c-1.5 2-2.3 3.1-2.3 4.5a2.3 2.3 0 0 0 4.6 0c0-1.4-.8-2.5-2.3-4.5Z",
    ),
    HEART(
        Destination.HEART,
        R.string.tab_heart,
        "M12 24C5.5 18.8 1.5 15.3 1.5 10.7c0-3.4 2.6-5.9 5.7-5.9 1.9 0 3.7.9 4.8 2.5 1.1-1.6 2.9-2.5 4.8-2.5 " +
            "3.1 0 5.7 2.5 5.7 5.9 0 4.6-4 8.1-10.5 13.3Z",
    ),
}

/** What the horizon does when it is touched. [onDrag] gets the place under the finger, from 0 to 4. */
class HorizonActions(val onOpen: (Tab) -> Unit, val onDrag: (Float) -> Unit = {}, val onDragEnd: () -> Unit = {})

/**
 * The five places stand on the horizon, and the dawn is behind the one the user is in. It moves with
 * [position] as the pages do, and a finger can also be drawn along the ground from place to place.
 */
@Composable
fun HorizonBar(
    selected: Tab,
    position: () -> Float,
    isOn: Boolean,
    actions: HorizonActions,
    modifier: Modifier = Modifier,
) {
    val colors = LocalWindowColors.current
    val isRightToLeft = LocalLayoutDirection.current == LayoutDirection.Rtl
    val silhouettes = remember { Tab.entries.map { PathParser().parsePathString(it.silhouette).toPath() } }
    val power by animateFloatAsState(if (isOn) 1f else 0f, spring(stiffness = 60f), label = "dawn")
    val hop = rememberHop(selected)
    Box(modifier.fillMaxWidth()) {
        Canvas(Modifier.matchParentSize()) {
            val places = Places(position(), isRightToLeft, size.width)
            drawGround(places, colors, power)
            silhouettes.forEachIndexed { index, path ->
                val jump = if (index == selected.ordinal) hop() else 0f
                drawSilhouette(path, places.stand(index, jump, density), places, colors, power)
            }
        }
        Row(
            modifier = Modifier
                .navigationBarsPadding()
                .height(HORIZON_HEIGHT.dp)
                .pointerInput(isRightToLeft) {
                    detectHorizontalDragGestures(
                        onDragEnd = actions.onDragEnd,
                        onDragCancel = actions.onDragEnd,
                    ) { change, _ ->
                        val along = change.position.x / size.width
                        val place = (if (isRightToLeft) 1f - along else along) * Tab.entries.size - HALF
                        actions.onDrag(place.coerceIn(0f, Tab.entries.size - 1f))
                    }
                }
                .selectableGroup(),
        ) {
            Tab.entries.forEach { tab -> TabItem(tab, isSelected = tab == selected, position, actions.onOpen) }
        }
    }
}

/** A small jump of the place that was just reached, however it was reached, which the finger also feels. */
@Composable
private fun rememberHop(selected: Tab): () -> Float {
    val moves = rememberMotionEnabled()
    val feel = rememberFeeling(Feelings.place)
    val hop = remember { Animatable(0f) }
    val last = remember { arrayOf(selected) }
    LaunchedEffect(selected) {
        if (last[0] == selected) return@LaunchedEffect
        last[0] = selected
        feel()
        if (moves) hop.animateTo(0f, spring(dampingRatio = HOP_DAMPING, stiffness = HOP_STIFFNESS), HOP_SPEED)
    }
    return { hop.value }
}

@Composable
private fun RowScope.TabItem(tab: Tab, isSelected: Boolean, position: () -> Float, onOpen: (Tab) -> Unit) {
    // Five words share one line, so they grow only as far as there is room for them.
    val density = LocalDensity.current
    val letters = Density(density.density, density.fontScale.coerceAtMost(LARGEST_LABEL))
    Box(
        contentAlignment = Alignment.TopCenter,
        modifier = Modifier
            .weight(1f)
            .fillMaxHeight()
            .selectable(
                selected = isSelected,
                role = Role.Tab,
                interactionSource = null,
                indication = null,
            ) { onOpen(tab) }
            .testTag(TestTags.tab(tab.name)),
    ) {
        CompositionLocalProvider(LocalDensity provides letters) {
            Text(
                stringResource(tab.label),
                style = MaterialTheme.typography.labelMedium,
                fontWeight = if (isSelected) FontWeight.ExtraBold else FontWeight.SemiBold,
                color = LocalWindowColors.current.groundInk,
                maxLines = 1,
                modifier = Modifier
                    .padding(top = LABEL_TOP.dp)
                    .graphicsLayer { alpha = LABEL_FAR + (1f - LABEL_FAR) * nearness(position(), tab.ordinal) },
            )
        }
    }
}

/** 1 for the place the user is in, 0 for every place that is at least one step away. */
private fun nearness(position: Float, index: Int): Float {
    val near = (1f - abs(position - index)).coerceIn(0f, 1f)
    return near * near * (SMOOTH - 2f * near)
}

/** Where one place stands, how near the user is to it, and how high it jumps. */
private class Stand(val x: Float, val y: Float, val near: Float, val hop: Float)

/** Where on the drawn horizon everything stands, in pixels. */
private class Places(val position: Float, private val isRightToLeft: Boolean, val width: Float) {
    val dawn = centre(position)

    fun centre(index: Float): Float {
        val along = (index + HALF) * width / Tab.entries.size
        return if (isRightToLeft) width - along else along
    }

    fun stand(index: Int, hop: Float, density: Float): Stand {
        val x = centre(index.toFloat())
        return Stand(x, line(x, density), nearness(position, index), hop)
    }

    /** The horizon, with a low hill of its own under the place the user is in. */
    fun line(x: Float, density: Float): Float {
        val near = (x - dawn) / (width / Tab.entries.size * HILL_WIDTH)
        return (Horizon.lineAt(x / density, width / density) - HILL_HEIGHT * exp(-near * near)) * density
    }
}

@Suppress("MagicNumber") // The light and shadow of the horizon, by eye.
private fun DrawScope.drawGround(places: Places, colors: WindowColors, power: Float) {
    val steps = 64
    val line = Path()
    for (step in 0..steps) {
        val x = size.width * step / steps
        val y = places.line(x, density)
        if (step == 0) line.moveTo(x, y) else line.lineTo(x, y)
    }
    val ground = Path().apply {
        addPath(line)
        lineTo(size.width, size.height)
        lineTo(0f, size.height)
        close()
    }
    val dawn = Offset(places.dawn, places.line(places.dawn, density))
    drawDawn(dawn, size.width * 0.2f, colors, power)
    drawPath(ground, colors.ground)
    clipPath(ground) {
        val reach = size.width * 0.24f
        scale(1f, 34.dp.toPx() / reach, dawn) {
            val glow = colors.light.copy(alpha = if (colors.isDark) 0.275f * power else 0.5f)
            drawCircle(Brush.radialGradient(listOf(glow, glow.copy(alpha = 0f)), dawn, reach), reach, dawn)
        }
    }
    val far = colors.groundInk.copy(alpha = 0.12f)
    val edge = Brush.horizontalGradient(
        listOf(far, colors.light, far),
        startX = places.dawn - size.width * 0.42f,
        endX = places.dawn + size.width * 0.42f,
    )
    drawPath(line, edge, style = Stroke(2.dp.toPx()))
}

/** The light that stands behind the place the user is in, above the ground. */
@Suppress("MagicNumber")
private fun DrawScope.drawDawn(dawn: Offset, reach: Float, colors: WindowColors, power: Float) {
    val strength = (if (colors.isDark) 0.5f else 0.75f) * (0.35f + 0.65f * power)
    scale(1f, 54.dp.toPx() / reach, dawn) {
        drawCircle(
            Brush.radialGradient(
                0f to colors.light.copy(alpha = strength),
                0.35f to colors.light.copy(alpha = strength * 0.42f),
                0.7f to colors.light.copy(alpha = strength * 0.1f),
                1f to colors.light.copy(alpha = 0f),
                center = dawn,
                radius = reach,
            ),
            reach,
            dawn,
        )
    }
}

/** One place, and its shadow, which falls away from the dawn over the ground in front of it. */
@Suppress("MagicNumber")
private fun DrawScope.drawSilhouette(
    path: Path,
    stand: Stand,
    places: Places,
    colors: WindowColors,
    power: Float,
) {
    val near = stand.near
    val hop = stand.hop
    val up = (near * 5.5f + hop.coerceAtLeast(-0.6f) * 6f).dp.toPx()
    // It stretches a little on its way up and gives way when it lands.
    val stretch = 1f + hop * 0.07f
    val x = stand.x
    val y = stand.y
    val scale = (1.08f + near * 0.2f) * density
    val away = ((x - places.dawn) / size.width * 2.4f).coerceIn(-1.3f, 1.3f)
    val shade = if (colors.isDark) Color.Black else colors.groundInk
    val strength = (0.16f + 0.34f * near) * (0.55f + 0.45f * power)
    withTransform({
        translate(x + away * up, y + up * 0.35f)
        transform(
            Matrix().apply {
                this[1, 0] = -away * 1.1f
                this[1, 1] = -0.78f - near * 0.1f
            },
        )
        scale(scale, scale, Offset.Zero)
        translate(-12f, -24f)
    }) {
        drawPath(
            path,
            Brush.verticalGradient(0f to shade.copy(alpha = 0f), 1f to shade.copy(alpha = strength), endY = 24f),
        )
    }
    withTransform({
        translate(x, y - up)
        scale(scale / stretch, scale * stretch, Offset.Zero)
        translate(-12f, -24f)
    }) {
        val ink = colors.groundInk
        val lit = lerp(ink, colors.light, 0.45f * near * power * if (colors.isDark) 1f else 0f)
        drawPath(path, Brush.verticalGradient(0.35f to ink, 1f to lit, endY = 24f), alpha = 0.55f + 0.45f * near)
    }
}

/** From the top of the light above the horizon down to the labels, without the phone's own bar. */
const val HORIZON_HEIGHT = 112
private const val LABEL_TOP = 69
private const val LABEL_FAR = 0.72f
private const val HALF = 0.5f
private const val SMOOTH = 3f

/** In dp, and in parts of the room one place has. */
private const val HILL_HEIGHT = 3f
private const val HILL_WIDTH = 0.62f
private const val HOP_DAMPING = 0.38f
private const val HOP_STIFFNESS = 420f
private const val HOP_SPEED = 26f

/** How much larger than usual the words below the horizon become, whatever the phone is set to. */
private const val LARGEST_LABEL = 1.25f
