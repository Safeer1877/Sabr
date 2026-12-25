@file:Suppress("MagicNumber") // The shape of a lantern, in shares of its width and height.

package app.sabr.ui.reading

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.dp
import app.sabr.ui.LocalWindowColors
import app.sabr.ui.WindowColors
import app.sabr.ui.design.rememberMotionEnabled
import kotlin.math.PI
import kotlin.math.sin

/** A hanging lantern whose glass fills with light from below, as high as [share]. Full, a flame burns in it. */
@Composable
fun Lantern(share: Float, isCurrent: Boolean, modifier: Modifier = Modifier) {
    val colors = LocalWindowColors.current
    val moves = rememberMotionEnabled()
    val filled = remember { Animatable(if (moves) 0f else share) }
    LaunchedEffect(share) { filled.animateTo(share, spring(dampingRatio = 0.7f, stiffness = 30f)) }
    val flicker = if (moves && (isCurrent || share >= 1f)) {
        rememberInfiniteTransition(label = "flame").animateFloat(
            0f,
            (2 * PI).toFloat(),
            infiniteRepeatable(tween(5_200, easing = LinearEasing)),
            label = "flicker",
        )
    } else {
        null
    }
    val shape = remember { LanternShape() }
    Canvas(modifier.clearAndSetSemantics {}) {
        val time = flicker?.value ?: 0f
        val breath = 1f + 0.05f * sin(time * 2) + 0.03f * sin(time * 5 + 1f)
        drawLantern(shape.on(size), filled.value, breath, isCurrent, colors)
    }
}

/** Built once for a size and then kept, because thirty of them may be on their way over the screen. */
internal class LanternShape {
    private var size = Size.Zero
    val glass = Path()
    val frame = Path()
    val ribs = Path()

    fun on(next: Size): LanternShape {
        if (next == size) return this
        size = next
        val (w, h) = next
        glass.reset()
        glass.run {
            moveTo(w * 0.24f, h * 0.36f)
            cubicTo(w * 0.08f, h * 0.5f, w * 0.14f, h * 0.7f, w * 0.3f, h * 0.86f)
            lineTo(w * 0.7f, h * 0.86f)
            cubicTo(w * 0.86f, h * 0.7f, w * 0.92f, h * 0.5f, w * 0.76f, h * 0.36f)
            close()
        }
        frame.reset()
        frame.run {
            // The roof, with the ring it hangs by.
            moveTo(w * 0.17f, h * 0.37f)
            cubicTo(w * 0.24f, h * 0.27f, w * 0.42f, h * 0.24f, w * 0.46f, h * 0.13f)
            lineTo(w * 0.54f, h * 0.13f)
            cubicTo(w * 0.58f, h * 0.24f, w * 0.76f, h * 0.27f, w * 0.83f, h * 0.37f)
            close()
            // The foot.
            moveTo(w * 0.25f, h * 0.855f)
            lineTo(w * 0.75f, h * 0.855f)
            lineTo(w * 0.7f, h * 0.905f)
            lineTo(w * 0.58f, h * 0.925f)
            lineTo(w * 0.5f, h * 0.985f)
            lineTo(w * 0.42f, h * 0.925f)
            lineTo(w * 0.3f, h * 0.905f)
            close()
        }
        ribs.reset()
        ribs.run {
            listOf(0.34f to 0.37f, 0.5f to 0.5f, 0.66f to 0.63f).forEach { (bulge, end) ->
                moveTo(w * (0.5f + (end - 0.5f) * 1.6f), h * 0.36f)
                quadraticTo(w * (0.5f + (bulge - 0.5f) * 1.9f), h * 0.6f, w * end, h * 0.86f)
            }
        }
        return this
    }
}

private fun DrawScope.drawLantern(
    shape: LanternShape,
    share: Float,
    breath: Float,
    isCurrent: Boolean,
    colors: WindowColors,
) {
    val filled = share.coerceIn(0f, 1f)
    val metal = if (colors.isDark) lerp(colors.ink, colors.light, 0.35f) else colors.ink
    val heart = Offset(center.x, size.height * 0.66f)
    val strength = (0.12f + 0.6f * filled + if (isCurrent) 0.14f else 0f) * breath
    val reach = size.height * (0.55f + 0.35f * filled) * breath
    drawCircle(
        Brush.radialGradient(
            0f to colors.light.copy(alpha = strength.coerceIn(0f, 0.85f)),
            1f to colors.light.copy(alpha = 0f),
            center = heart,
            radius = reach,
        ),
        reach,
        heart,
    )
    clipPath(shape.glass) {
        drawRect(colors.ink.copy(alpha = 0.12f))
        val top = size.height * (0.86f - 0.5f * filled)
        drawRect(
            Brush.verticalGradient(
                listOf(colors.light.copy(alpha = 0.55f), colors.light, lerp(colors.light, Color.White, 0.55f)),
                startY = top,
                endY = size.height * 0.86f,
            ),
            Offset(0f, top),
            Size(size.width, size.height - top),
        )
        if (filled > 0f) drawFlame(heart, filled, breath)
    }
    val line = (size.width * 0.028f).coerceAtLeast(1.dp.toPx())
    drawPath(shape.ribs, metal.copy(alpha = 0.55f), style = Stroke(line * 0.7f))
    drawPath(shape.glass, metal, style = Stroke(line))
    drawPath(shape.frame, metal)
    drawCircle(metal, size.width * 0.085f, Offset(center.x, size.height * 0.075f), style = Stroke(line * 1.2f))
}

private fun DrawScope.drawFlame(heart: Offset, filled: Float, breath: Float) {
    val high = size.height * 0.2f * filled * breath
    val wide = high * 0.42f
    val foot = heart + Offset(0f, high * 0.55f)
    val flame = Path().apply {
        moveTo(foot.x, foot.y)
        cubicTo(
            foot.x - wide * 1.3f,
            foot.y - high * 0.25f,
            foot.x - wide * 0.3f,
            foot.y - high * 0.6f,
            foot.x,
            foot.y - high,
        )
        cubicTo(foot.x + wide * 0.3f, foot.y - high * 0.6f, foot.x + wide * 1.3f, foot.y - high * 0.25f, foot.x, foot.y)
    }
    drawPath(flame, Color.White.copy(alpha = 0.95f * filled))
}
