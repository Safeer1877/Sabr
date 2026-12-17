package app.sabr.ui.design

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.sabr.ui.GlassColors
import app.sabr.ui.LocalGlass

/**
 * Sabr's signature: a glass sphere lit from inside. It breathes slowly while protection is on,
 * which is the only motion on screen that no finger started.
 */
@Composable
fun GlassOrb(
    hue: Color,
    modifier: Modifier = Modifier,
    size: Dp = 220.dp,
    breathing: Boolean = true,
    content: @Composable BoxScope.() -> Unit = {},
) {
    val motion = rememberMotionEnabled()
    val color by animateColorAsState(hue, tween(COLOR_MILLIS), label = "orbHue")
    val breath = if (breathing && motion) {
        val transition = rememberInfiniteTransition(label = "orbBreath")
        transition.animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(tween(BREATH_MILLIS, easing = FastOutSlowInEasing), RepeatMode.Reverse),
            label = "orbBreathValue",
        ).value
    } else {
        0f
    }
    Box(modifier = modifier.size(size), contentAlignment = Alignment.Center) {
        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    val scale = 1f + breath * BREATH_SCALE
                    scaleX = scale
                    scaleY = scale
                },
        ) {
            drawOrb(color, glowStrength = 0.35f + breath * 0.25f)
        }
        content()
    }
}

// The numbers below are proportions of the sphere, read as a drawing, not as tunable settings.
@Suppress("MagicNumber")
private fun DrawScope.drawOrb(hue: Color, glowStrength: Float) {
    val radius = size.minDimension * ORB_FRACTION
    val center = this.center
    // The halo the sphere casts onto the aurora.
    drawCircle(
        brush = Brush.radialGradient(
            0.55f to hue.copy(alpha = glowStrength),
            1f to Color.Transparent,
            center = center,
            radius = size.minDimension / 2,
        ),
        radius = size.minDimension / 2,
    )
    // A grounding shadow so the sphere sits on the page instead of floating flat.
    drawOval(
        brush = Brush.radialGradient(
            listOf(Color.Black.copy(alpha = 0.22f), Color.Transparent),
            center = Offset(center.x, center.y + radius * 0.92f),
            radius = radius * 0.8f,
        ),
        topLeft = Offset(center.x - radius * 0.8f, center.y + radius * 0.72f),
        size = Size(radius * 1.6f, radius * 0.4f),
    )
    // The body: lit at the upper left, deepening toward the lower right.
    drawCircle(
        brush = Brush.radialGradient(
            0f to lerp(hue, Color.White, 0.55f),
            0.45f to hue,
            1f to lerp(hue, Color.Black, 0.5f),
            center = Offset(center.x - radius * 0.35f, center.y - radius * 0.4f),
            radius = radius * 1.55f,
        ),
        radius = radius,
    )
    // Light bouncing back up inside the glass at the bottom edge.
    drawCircle(
        brush = Brush.radialGradient(
            listOf(lerp(hue, Color.White, 0.4f).copy(alpha = 0.55f), Color.Transparent),
            center = Offset(center.x + radius * 0.2f, center.y + radius * 0.85f),
            radius = radius * 0.6f,
        ),
        radius = radius,
    )
    // The specular highlight, the glint that makes it read as glass.
    drawOval(
        brush = Brush.radialGradient(
            listOf(Color.White.copy(alpha = 0.75f), Color.White.copy(alpha = 0f)),
            center = Offset(center.x - radius * 0.38f, center.y - radius * 0.5f),
            radius = radius * 0.42f,
        ),
        topLeft = Offset(center.x - radius * 0.78f, center.y - radius * 0.8f),
        size = Size(radius * 0.8f, radius * 0.55f),
    )
    // The rim: bright where light strikes it, almost gone on the far side.
    drawCircle(
        brush = Brush.linearGradient(
            listOf(Color.White.copy(alpha = 0.8f), Color.White.copy(alpha = 0.05f), Color.White.copy(alpha = 0.3f)),
            start = Offset(center.x - radius, center.y - radius),
            end = Offset(center.x + radius, center.y + radius),
        ),
        radius = radius - 1f,
        style = Stroke(width = 2f),
    )
}

/**
 * The countdown dial: a glass track with a lit arc that fills from dawn gold to pine as the wait
 * completes, and a small bead of light at its tip.
 */
@Composable
fun CountdownDial(fraction: Float, modifier: Modifier = Modifier, content: @Composable BoxScope.() -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val glass = LocalGlass.current
    val progress by animateFloatAsState(
        fraction.coerceIn(0f, 1f),
        tween(TICK_MILLIS, easing = LinearEasing),
        label = "dial",
    )
    Box(modifier = modifier, contentAlignment = Alignment.Center) {
        val accent = glass.accent
        val primary = scheme.primary
        Canvas(modifier = Modifier.fillMaxSize()) { drawDial(progress, glass, accent, primary) }
        content()
    }
}

@Suppress("MagicNumber")
private fun DrawScope.drawDial(progress: Float, glass: GlassColors, accent: Color, primary: Color) {
    val stroke = DIAL_STROKE.dp.toPx()
    val inset = stroke / 2 + 6.dp.toPx()
    val arcSize = Size(size.width - inset * 2, size.height - inset * 2)
    val topLeft = Offset(inset, inset)
    val radius = arcSize.width / 2
    drawCircle(
        brush = Brush.radialGradient(
            listOf(glass.glassFillStrong, glass.glassFill),
            center = Offset(center.x, center.y - radius * 0.3f),
            radius = radius,
        ),
        radius = radius - stroke / 2,
    )
    drawArc(
        color = glass.glassFillStrong,
        startAngle = 0f,
        sweepAngle = FULL_TURN,
        useCenter = false,
        topLeft = topLeft,
        size = arcSize,
        style = Stroke(stroke),
    )
    drawCircle(
        color = glass.rimLight,
        radius = radius + stroke / 2,
        style = Stroke(1.dp.toPx()),
    )
    drawCircle(
        color = glass.rimDark,
        radius = radius - stroke / 2,
        style = Stroke(1.dp.toPx()),
    )
    drawProgress(FULL_TURN * progress, topLeft, arcSize, accent, primary)
}

@Suppress("MagicNumber")
private fun DrawScope.drawProgress(
    sweep: Float,
    topLeft: Offset,
    arcSize: Size,
    accent: Color,
    primary: Color,
) {
    if (sweep <= 0f) return
    val stroke = DIAL_STROKE.dp.toPx()
    rotate(START_ANGLE) {
        drawArc(
            brush = Brush.sweepGradient(listOf(accent, primary, primary)),
            startAngle = 0f,
            sweepAngle = sweep,
            useCenter = false,
            topLeft = topLeft,
            size = arcSize,
            style = Stroke(stroke, cap = StrokeCap.Round),
        )
    }
    val radius = arcSize.width / 2
    val angle = Math.toRadians((START_ANGLE + sweep).toDouble())
    val tip = Offset(
        center.x + radius * kotlin.math.cos(angle).toFloat(),
        center.y + radius * kotlin.math.sin(angle).toFloat(),
    )
    drawCircle(
        brush = Brush.radialGradient(
            listOf(Color.White.copy(alpha = 0.9f), primary.copy(alpha = 0f)),
            center = tip,
            radius = stroke * 1.4f,
        ),
        radius = stroke * 1.4f,
        center = tip,
    )
}

private const val ORB_FRACTION = 0.34f
private const val BREATH_MILLIS = 4_200
private const val BREATH_SCALE = 0.035f
private const val COLOR_MILLIS = 700
private const val TICK_MILLIS = 1_000
private const val DIAL_STROKE = 14
private const val FULL_TURN = 360f
private const val START_ANGLE = -90f
