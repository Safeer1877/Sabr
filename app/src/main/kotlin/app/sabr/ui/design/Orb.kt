package app.sabr.ui.design

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import app.sabr.ui.GlassColors
import app.sabr.ui.LocalGlass
import kotlin.math.cos
import kotlin.math.sin

/**
 * Text sculpted out of the studio: lit from the top, darker toward its base, with a chamfer of
 * light along its upper edge, a tight contact shadow and a wide soft one beneath. Used for the
 * streak and the countdown, the numbers that matter most.
 */
@Composable
fun SculptedText(text: String, style: TextStyle, modifier: Modifier = Modifier) {
    val glass = LocalGlass.current
    Box(modifier = modifier, contentAlignment = Alignment.Center) {
        Text(
            text = text,
            textAlign = TextAlign.Center,
            style = style.copy(color = glass.contactShadow),
            modifier = Modifier.offset(y = 2.dp),
        )
        Text(
            text = text,
            textAlign = TextAlign.Center,
            style = style.copy(color = Color.White.copy(alpha = if (glass.isDark) 0.55f else 0.9f)),
            modifier = Modifier.offset(y = (-1).dp),
        )
        Text(
            text = text,
            textAlign = TextAlign.Center,
            style = style.copy(
                brush = Brush.verticalGradient(listOf(glass.digitTop, glass.digitBottom)),
                shadow = Shadow(glass.ambientShadow, offset = Offset(0f, AMBIENT_DROP), blurRadius = AMBIENT_BLUR),
            ),
        )
    }
}

/**
 * The countdown dial: a channel cut into a frosted face, with a lit arc that fills as the wait
 * completes and a small Sabr-teal light at its tip.
 */
@Composable
fun CountdownDial(fraction: Float, modifier: Modifier = Modifier, content: @Composable BoxScope.() -> Unit) {
    val glass = LocalGlass.current
    val ink = MaterialTheme.colorScheme.onSurface
    val progress by animateFloatAsState(
        fraction.coerceIn(0f, 1f),
        tween(TICK_MILLIS, easing = LinearEasing),
        label = "dial",
    )
    Box(modifier = modifier, contentAlignment = Alignment.Center) {
        Canvas(modifier = Modifier.fillMaxSize()) { drawDial(progress, glass, ink) }
        content()
    }
}

@Suppress("MagicNumber")
private fun DrawScope.drawDial(progress: Float, glass: GlassColors, ink: Color) {
    val stroke = DIAL_STROKE.dp.toPx()
    val inset = stroke / 2 + 8.dp.toPx()
    val arcSize = Size(size.width - inset * 2, size.height - inset * 2)
    val topLeft = Offset(inset, inset)
    val radius = arcSize.width / 2
    // Soft lift under the whole dial.
    drawCircle(
        brush = Brush.radialGradient(
            listOf(glass.ambientShadow, Color.Transparent),
            center = Offset(center.x, center.y + radius * 0.12f),
            radius = radius + stroke * 2.2f,
        ),
        radius = radius + stroke * 2.2f,
        center = Offset(center.x, center.y + radius * 0.12f),
    )
    // The frosted face.
    drawCircle(
        brush = Brush.verticalGradient(
            listOf(glass.glassFillStrong, glass.glassFill),
            startY = center.y - radius,
            endY = center.y + radius,
        ),
        radius = radius + stroke / 2,
    )
    // The channel, shaded at the top where its lip blocks the light.
    drawCircle(
        brush = Brush.verticalGradient(
            listOf(glass.recessTop, glass.recessBottom),
            startY = center.y - radius,
            endY = center.y + radius,
        ),
        radius = radius,
        style = Stroke(stroke),
    )
    drawCircle(
        brush = Brush.verticalGradient(listOf(glass.rimTop, glass.rimBottom), startY = 0f, endY = size.height),
        radius = radius + stroke / 2 + 1.dp.toPx(),
        style = Stroke(1.dp.toPx()),
    )
    drawProgress(FULL_TURN * progress, topLeft, arcSize, ink, glass.accent)
}

@Suppress("MagicNumber")
private fun DrawScope.drawProgress(sweep: Float, topLeft: Offset, arcSize: Size, ink: Color, led: Color) {
    if (sweep <= 0f) return
    val stroke = (DIAL_STROKE - 4).dp.toPx()
    rotate(START_ANGLE) {
        drawArc(
            brush = Brush.sweepGradient(listOf(ink.copy(alpha = 0.25f), ink.copy(alpha = 0.9f))),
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
    val tip = Offset(center.x + radius * cos(angle).toFloat(), center.y + radius * sin(angle).toFloat())
    drawCircle(
        brush = Brush.radialGradient(
            listOf(led.copy(alpha = 0.6f), Color.Transparent),
            center = tip,
            radius = stroke * 1.8f,
        ),
        radius = stroke * 1.8f,
        center = tip,
    )
    drawCircle(color = led, radius = stroke * 0.32f, center = tip)
}

private const val AMBIENT_DROP = 24f
private const val AMBIENT_BLUR = 48f
private const val TICK_MILLIS = 1_000
private const val DIAL_STROKE = 14
private const val FULL_TURN = 360f
private const val START_ANGLE = -90f
