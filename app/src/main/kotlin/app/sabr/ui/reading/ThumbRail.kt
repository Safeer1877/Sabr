package app.sabr.ui.reading

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.systemGestureExclusion
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.AwaitPointerEventScope
import androidx.compose.ui.input.pointer.PointerId
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import app.sabr.R
import app.sabr.core.quran.ThumbWalk
import app.sabr.core.touch.Feelings
import app.sabr.ui.LocalWindowColors
import app.sabr.ui.TestTags
import app.sabr.ui.WindowColors
import app.sabr.ui.design.LocalTouch
import app.sabr.ui.design.drawBall
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlin.math.abs

/** What the thumb does on the bar just now. */
private enum class Thumb { AWAY, RESTING, SLIDING }

/**
 * The bar below the page, where the thumb already is while a phone is held. Sliding along it takes the light
 * from word to word without a finger ever lying on the words. A thumb that rests lets the light go on by
 * itself until it is lifted, and a tap is one word more. When the light [goesByItself], a tap starts it and
 * stops it.
 */
@Composable
fun ThumbRail(light: ReadingLight, goesByItself: Boolean, modifier: Modifier = Modifier) {
    val colors = LocalWindowColors.current
    val touch = LocalTouch.current
    val density = LocalDensity.current
    val rail = remember(light, density) { Rail(light, with(density) { WORD.dp.toPx() }) }
    val alone by rememberUpdatedState(goesByItself)
    LaunchedEffect(rail, touch) { rail.walk { touch.play(it.feeling()) } }
    LaunchedEffect(rail, rail.thumb) {
        if (rail.thumb != Thumb.RESTING || alone) return@LaunchedEffect
        delay(HOLD_MILLIS)
        rail.letGo()
        touch.play(Feelings.kept)
    }
    val lit by animateFloatAsState(if (rail.thumb != Thumb.AWAY || light.isRunning) 1f else REST, label = "lit")
    val at by animateFloatAsState(rail.offset, spring(stiffness = STIFF), label = "thumb")
    val label = stringResource(
        when {
            !goesByItself -> R.string.light_next
            light.isRunning -> R.string.light_rest
            else -> R.string.light_go
        },
    )
    Canvas(
        modifier
            .padding(horizontal = SIDE.dp)
            .fillMaxWidth()
            .height(HIGH.dp)
            // The bar reaches near the edge, where Android would take the thumb for the wish to go back.
            .systemGestureExclusion()
            .clip(MaterialTheme.shapes.medium)
            .background(colors.groove)
            .testTag(TestTags.THUMB_RAIL)
            .semantics {
                contentDescription = label
                role = Role.Button
                onClick {
                    rail.tap(alone)
                    true
                }
            }
            .pointerInput(rail) {
                awaitEachGesture {
                    val down = awaitFirstDown()
                    down.consume()
                    rail.down()
                    follow(down.id, rail)
                    if (rail.up()) {
                        touch.play(Feelings.tap)
                        rail.tap(alone)
                    }
                }
            },
    ) {
        val sign = if (!goesByItself) Sign.NONE else if (light.isRunning) Sign.PAUSE else Sign.GO
        drawRail(at, lit, sign, colors)
    }
}

/** Reads a thumb until it is lifted. The first way it goes, along the bar or up and down, is the one that counts. */
private suspend fun AwaitPointerEventScope.follow(id: PointerId, rail: Rail) {
    var isAlong: Boolean? = null
    var way = Offset.Zero
    while (true) {
        val change = awaitPointerEvent().changes.firstOrNull { it.id == id } ?: return
        if (!change.pressed) return
        val moved = change.positionChange()
        change.consume()
        way += moved
        if (isAlong == null) {
            if (way.getDistance() < viewConfiguration.touchSlop) continue
            isAlong = abs(way.x) >= abs(way.y)
        }
        // Arabic goes to the left, and a page goes up.
        rail.slide(if (isAlong) moved.x else moved.y)
    }
}

/** What the thumb asks of the light. */
@Stable
private class Rail(private val light: ReadingLight, perWord: Float) {
    private val walk = ThumbWalk(perWord)
    private var asked by mutableIntStateOf(0)
    private var wentOn = false
    var thumb by mutableStateOf(Thumb.AWAY)
        private set

    /** How far the thumb is from where it came down. */
    var offset by mutableFloatStateOf(0f)
        private set

    fun down() {
        thumb = Thumb.RESTING
        wentOn = false
        walk.stop()
    }

    fun slide(way: Float) {
        thumb = Thumb.SLIDING
        light.isRunning = false
        offset += way
        walk.slide(-way)
        asked = walk.ahead
    }

    /** The thumb rests, so the light goes on by itself. */
    fun letGo() {
        wentOn = true
        light.isRunning = true
    }

    /** Whether it was only a tap. */
    fun up(): Boolean {
        val isTap = thumb == Thumb.RESTING && !wentOn
        if (wentOn) light.isRunning = false
        thumb = Thumb.AWAY
        offset = 0f
        walk.lift()
        return isTap
    }

    fun tap(goesByItself: Boolean) {
        if (goesByItself) {
            light.isRunning = !light.isRunning
        } else {
            walk.step()
            asked = walk.ahead
        }
    }

    /** Takes the light to where the thumb wants it, one word after the other. */
    suspend fun walk(onStep: (Step) -> Unit) {
        while (true) {
            snapshotFlow { asked }.first { it != 0 }
            while (true) {
                val wait = ThumbWalk.millisFor(walk.ahead)
                val way = walk.take()
                val next = (if (way > 0) light.next() else light.previous()).takeIf { way != 0 } ?: break
                onStep(light.moveTo(next))
                delay(wait)
            }
            // At an end of the Qur'an there is nowhere to go. Anywhere else the thumb may already be on its way to
            // the next word, and that way has to count.
            if (walk.ahead != 0) walk.stop()
            asked = 0
        }
    }
}

private enum class Sign { NONE, GO, PAUSE }

/** A string of small marks that goes with the thumb, the light that is led, and the way it goes. */
@Suppress("MagicNumber")
private fun DrawScope.drawRail(offset: Float, lit: Float, sign: Sign, colors: WindowColors) {
    val gap = WORD.dp.toPx()
    val radius = 15.dp.toPx()
    val home = size.width - 46.dp.toPx()
    val ball = Offset((home + offset).coerceIn(radius * 2, size.width - radius * 2), center.y)
    var x = home + offset % gap - gap * (home / gap).toInt() - gap
    while (x < size.width) {
        val edge = (minOf(x, size.width - x) / (gap * 1.6f)).coerceIn(0f, 1f)
        val near = 1f - (abs(x - ball.x) / (gap * 3f)).coerceIn(0f, 1f)
        val color = colors.ink.copy(alpha = edge * (0.22f + 0.5f * near * lit))
        if (abs(x - ball.x) > radius * 1.5f) drawCircle(color, (2f + 1.2f * near * lit).dp.toPx(), Offset(x, center.y))
        x += gap
    }
    drawBall(ball, radius * (0.86f + 0.14f * lit), lit, colors)
    val ink = colors.ground.takeIf { colors.isDark } ?: colors.ink
    val stroke = Stroke(2.4.dp.toPx(), cap = StrokeCap.Round)
    val s = 5.dp.toPx()
    when (sign) {
        Sign.NONE -> repeat(2) {
            val left = ball.x - s * 0.9f + it * s
            val arrow = Path().apply {
                moveTo(left + s * 0.7f, ball.y - s)
                lineTo(left - s * 0.3f, ball.y)
                lineTo(left + s * 0.7f, ball.y + s)
            }
            drawPath(arrow, ink, alpha = if (it == 0) 0.9f else 0.45f, style = stroke)
        }
        Sign.GO -> drawPath(
            Path().apply {
                moveTo(ball.x + s * 0.8f, ball.y - s * 1.1f)
                lineTo(ball.x - s * 1.1f, ball.y)
                lineTo(ball.x + s * 0.8f, ball.y + s * 1.1f)
                close()
            },
            ink,
        )
        Sign.PAUSE -> listOf(-0.6f, 0.6f).forEach {
            val along = ball.x + it * s
            drawLine(ink, Offset(along, ball.y - s), Offset(along, ball.y + s), stroke.width, StrokeCap.Round)
        }
    }
}

/** A sweep of the thumb over the bar is about a line of the page. */
private const val WORD = 34
private const val HIGH = 72
private const val SIDE = 14
private const val HOLD_MILLIS = 480L
private const val REST = 0.72f
private const val STIFF = 700f
