package app.sabr.ui.screens

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.res.vectorResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import app.sabr.R
import app.sabr.ui.LocalWindowColors
import app.sabr.ui.Spacing
import app.sabr.ui.WindowColors
import app.sabr.ui.design.SabrSwitch
import app.sabr.ui.design.rememberMotionEnabled

/** What the user is about to see from Android. */
sealed interface Sketch {
    /** A small window that asks something, with the [answer] to tap. */
    data class Question(val answer: String) : Sketch

    /** A way through Android's settings: rows to tap, and mostly a switch at the end. */
    data class Way(val rows: List<String>, val switch: String?) : Sketch

    /** The App info page of Sabr, with the menu in its corner and the [choice] in it. */
    data class Menu(val choice: String) : Sketch
}

/**
 * A small picture of what comes next, with a fingertip that shows where to tap. Someone who has never
 * been in the settings of a phone should recognise the place when they see it. The words next to it
 * say the same, so it is silent for a screen reader.
 */
@Composable
fun PhoneSketch(sketch: Sketch, modifier: Modifier = Modifier) {
    val moves = rememberMotionEnabled()
    val time = if (moves) {
        rememberInfiniteTransition(label = "sketch").animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(tween(LOOP_MILLIS, easing = LinearEasing), RepeatMode.Restart),
            label = "finger",
        )
    } else {
        remember { mutableFloatStateOf(STILL) }
    }
    val colors = LocalWindowColors.current
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = Spacing.xl, vertical = Spacing.md)
            .clip(MaterialTheme.shapes.large)
            .background(colors.groove)
            .clearAndSetSemantics { }
            .padding(vertical = Spacing.md),
    ) {
        when (sketch) {
            is Sketch.Question -> QuestionSketch(sketch.answer, time)
            is Sketch.Menu -> MenuSketch(sketch.choice, time)
            is Sketch.Way -> {
                val steps = sketch.rows.size + if (sketch.switch == null) 0 else 1
                sketch.rows.forEachIndexed { index, text ->
                    SketchRow(text, { time.value.within(index, steps) }) { Chevron() }
                }
                if (sketch.switch != null) {
                    SketchRow(sketch.switch, { time.value.within(steps - 1, steps) }) {
                        val isOn by remember(steps) {
                            derivedStateOf { !moves || time.value.within(steps - 1, steps) > TOUCHED }
                        }
                        SabrSwitch(checked = isOn)
                    }
                }
            }
        }
    }
}

/** Where [step] of [steps] is within the whole picture: 0 before it, 1 when it is over. */
private fun Float.within(step: Int, steps: Int): Float = (this * (steps + REST) - step).coerceIn(0f, 1f)

/** First the three dots are tapped, then what they open. */
@Composable
private fun MenuSketch(choice: String, time: State<Float>) {
    val colors = LocalWindowColors.current
    SketchRow(stringResource(R.string.app_name), { time.value.within(0, 2) }) {
        Text("⋮", style = MaterialTheme.typography.headlineSmall, modifier = Modifier.padding(horizontal = Spacing.sm))
    }
    val isOpen by remember { derivedStateOf { time.value == STILL || time.value.within(0, 2) > TOUCHED } }
    val shown by animateFloatAsState(if (isOpen) 1f else 0f, label = "menu")
    Text(
        choice,
        style = MaterialTheme.typography.titleMedium,
        color = colors.onInk,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = Spacing.md, vertical = Spacing.sm)
            .graphicsLayer { alpha = shown }
            .fingertip({ time.value.within(1, 2) }, colors)
            .clip(MaterialTheme.shapes.small)
            .background(colors.ink)
            .padding(horizontal = Spacing.lg, vertical = Spacing.md),
    )
}

@Composable
private fun ColumnScope.QuestionSketch(answer: String, time: State<Float>) {
    val colors = LocalWindowColors.current
    Row(
        Modifier.padding(horizontal = Spacing.lg),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
    ) {
        RowIcon(ImageVector.vectorResource(R.drawable.ic_focus))
        Text(stringResource(R.string.app_name), style = MaterialTheme.typography.titleMedium)
    }
    Column(
        Modifier.padding(horizontal = Spacing.lg, vertical = Spacing.md),
        verticalArrangement = Arrangement.spacedBy(Spacing.sm),
    ) {
        listOf(LONG_LINE, SHORT_LINE).forEach {
            Box(Modifier.fillMaxWidth(it).height(8.dp).clip(CircleShape).background(colors.ink.copy(alpha = GREY)))
        }
    }
    Box(Modifier.align(Alignment.End).padding(horizontal = Spacing.md)) {
        Text(
            answer,
            style = MaterialTheme.typography.titleMedium,
            color = colors.onInk,
            modifier = Modifier
                .fingertip({ time.value }, colors)
                .clip(MaterialTheme.shapes.small)
                .background(colors.ink)
                .padding(horizontal = Spacing.lg, vertical = Spacing.sm),
        )
    }
}

@Composable
private fun SketchRow(text: String, time: () -> Float, trailing: @Composable () -> Unit) {
    val colors = LocalWindowColors.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .fingertip(time, colors, atEnd = true)
            .padding(horizontal = Spacing.lg, vertical = Spacing.sm)
            .heightIn(min = 40.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(text, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
        trailing()
    }
}

/** A fingertip that comes, presses and leaves a small wave behind. */
@Suppress("MagicNumber") // The way of the finger, by eye.
private fun Modifier.fingertip(time: () -> Float, colors: WindowColors, atEnd: Boolean = false): Modifier =
    drawWithContent {
        drawContent()
        val now = time()
        if (now <= 0f || now >= 1f) return@drawWithContent
        val end = if (layoutDirection == LayoutDirection.Rtl) 44.dp.toPx() else size.width - 44.dp.toPx()
        val target = Offset(if (atEnd) end else size.width / 2, size.height * if (atEnd) 0.5f else 0.72f)
        val near = (now / TOUCHED).coerceAtMost(1f)
        val way = 1f - (1f - near) * (1f - near)
        val finger = target + Offset(26.dp.toPx(), 40.dp.toPx()) * (1f - way)
        val wave = ((now - TOUCHED) / (1f - TOUCHED)).coerceIn(0f, 1f)
        if (wave > 0f) {
            drawCircle(
                colors.light.copy(alpha = 0.8f * (1f - wave)),
                radius = (14f + 26f * wave).dp.toPx(),
                center = target,
                style = Stroke((3f * (1f - wave) + 0.5f).dp.toPx()),
            )
        }
        val shown = near.coerceAtMost(1f - wave)
        drawCircle(colors.light.copy(alpha = 0.3f * shown), radius = 13.dp.toPx(), center = finger)
        drawCircle(
            (if (atEnd) colors.ink else colors.onInk).copy(alpha = 0.6f * shown),
            13.dp.toPx(),
            finger,
            style = Stroke(1.5.dp.toPx()),
        )
    }

private const val LOOP_MILLIS = 4_200

/** The part of a step after which the finger has arrived. */
private const val TOUCHED = 0.45f

/** How long the finished picture stands still, in steps. */
private const val REST = 0.7f

/** The moment shown when nothing may move. */
private const val STILL = 0f
private const val LONG_LINE = 0.9f
private const val SHORT_LINE = 0.6f
private const val GREY = 0.22f
