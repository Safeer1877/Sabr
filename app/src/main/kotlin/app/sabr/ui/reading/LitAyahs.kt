package app.sabr.ui.reading

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.height
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.drawText
import androidx.compose.ui.unit.dp
import app.sabr.core.quran.Quran
import app.sabr.core.quran.WordPlace
import app.sabr.core.touch.Feelings
import app.sabr.core.touch.Pulse
import app.sabr.ui.LocalWindowColors
import app.sabr.ui.WindowColors
import app.sabr.ui.design.LocalTouch
import app.sabr.ui.design.rememberMotionEnabled

/** What the reader wants from the page: the light that goes with them, if they chose one, and what a tap does. */
class PageGuide(
    val light: ReadingLight,
    val isLit: Boolean,
    /** Turning pages needs the same movement as the light, so there the light waits for a finger that rests. */
    val waitsForHold: Boolean,
    val onAyah: (Int) -> Unit,
    /** The finger was lifted: the light may have come so low that the page should move on. */
    val onRest: () -> Unit = {},
)

/** Where every stretch of text on the screen lies, so that the page can follow the light. */
class LitLayouts {
    private val shown = mutableStateMapOf<Int, Pair<LitText, TextLayoutResult>>()

    /** The middle of the line at [place], from the top of its text. Null while that is not on the screen. */
    fun lineAt(place: WordPlace): Float? {
        val (lit, layout) = shown.values.firstOrNull { place.ayah in it.first.ayahs } ?: return null
        val end = lit.end(place).coerceIn(0, layout.layoutInput.text.length)
        val line = layout.getLineForOffset((end - 1).coerceAtLeast(0))
        return (layout.getLineTop(line) + layout.getLineBottom(line)) / 2
    }

    fun put(lit: LitText, layout: TextLayoutResult) {
        shown[lit.ayahs.first] = lit to layout
    }

    fun remove(lit: LitText) {
        shown -= lit.ayahs.first
    }
}

/**
 * Ayahs that light up word by word. What is still to come waits in a softer ink, which can be read just as
 * well. A finger drawn along a line takes the light with it; a tap brings it to a word; the sign at the end
 * of an ayah opens its meaning.
 */
@Composable
fun LitAyahs(
    quran: Quran,
    ayahs: IntRange,
    guide: PageGuide,
    layouts: LitLayouts,
    sizeSp: Int,
    modifier: Modifier,
    /** The ayah that is heard now, which stands on light. */
    recited: Int = 0,
) {
    val colors = LocalWindowColors.current
    val lit = remember(quran, ayahs) { LitText(quran, ayahs) }
    var layout by remember(lit) { mutableStateOf<TextLayoutResult?>(null) }
    val light = guide.light
    // Only the text that the light is in is drawn again when it moves.
    val first by remember(lit, light) { derivedStateOf { lit.end(light.begin) } }
    val last by remember(lit, light) { derivedStateOf { lit.end(light.place) } }
    val word by remember(lit, light) { derivedStateOf { lit.word(light.place) } }
    val glow = rememberGlow(word)
    DisposableEffect(lit) { onDispose { layouts.remove(lit) } }
    Text(
        lit.text,
        inlineContent = remember(sizeSp) { ayahSigns(sizeSp) },
        style = quranStyle(sizeSp),
        color = colors.ink.copy(alpha = AHEAD),
        onTextLayout = {
            layout = it
            layouts.put(lit, it)
        },
        modifier = modifier
            .drawWithContent {
                lit.whole(recited)?.let { heard ->
                    val path = layout?.getPathForRange(heard.first, heard.last)
                    if (path != null) drawPath(path, colors.light, alpha = RECITED)
                }
                drawContent()
                val shown = layout ?: return@drawWithContent
                val now = word
                val until = now?.first ?: last
                if (until > first) clipPath(shown.getPathForRange(first, until)) { drawText(shown, colors.ink) }
                if (now == null) return@drawWithContent
                val path = shown.getPathForRange(now.first, now.last)
                drawGlow(path.getBounds(), colors, glow())
                clipPath(path) { drawText(shown, colors.ink, alpha = glow().coerceIn(0f, 1f)) }
            }
            .readingFinger(guide, lit) { layout },
    )
}

/** Comes up when the light reaches another word. */
@Composable
private fun rememberGlow(word: IntRange?): () -> Float {
    val moves = rememberMotionEnabled()
    val glow = remember { Animatable(1f) }
    val last = remember { arrayOf(word) }
    LaunchedEffect(word) {
        if (word == last[0] || word == null || !moves) return@LaunchedEffect
        last[0] = word
        glow.snapTo(DIM)
        glow.animateTo(1f, tween(KINDLE_MILLIS, easing = LinearOutSlowInEasing))
    }
    return { glow.value }
}

private fun DrawScope.drawGlow(word: Rect, colors: WindowColors, strength: Float) {
    if (word.isEmpty) return
    // The line is much higher than its letters, because the signs above them need the room.
    val box = Rect(
        word.left,
        word.top + word.height * ABOVE,
        word.right,
        word.bottom - word.height * BELOW,
    ).inflate(3.dp.toPx())
    val round = CornerRadius(10.dp.toPx())
    drawRoundRect(colors.light.copy(alpha = GLOW * strength), box.topLeft, box.size, round)
    val base = box.bottom + 1.dp.toPx()
    drawLine(
        if (colors.isDark) colors.light else colors.ink,
        Offset(box.right - round.x / 2, base),
        Offset(box.right - round.x / 2 - (box.width - round.x) * strength, base),
        2.dp.toPx(),
        StrokeCap.Round,
    )
}

@Composable
private fun Modifier.readingFinger(guide: PageGuide, lit: LitText, layout: () -> TextLayoutResult?): Modifier {
    val touch = LocalTouch.current
    val current by rememberUpdatedState(guide)
    return this
        .pointerInput(lit) {
            detectTapGestures { at ->
                val shown = layout() ?: return@detectTapGestures
                val (place, isSign) = lit.at(shown.getOffsetForPosition(at))
                if (isSign) {
                    touch.play(Feelings.tap)
                    current.onAyah(place.ayah)
                } else {
                    current.light.isRunning = false
                    touch.play(current.light.moveTo(place).feeling())
                }
            }
        }
        .pointerInput(lit, guide.waitsForHold) {
            val finger = Finger(lit, layout, viewConfiguration.touchSlop) { place ->
                current.light.isRunning = false
                touch.play(current.light.moveTo(place).feeling())
            }
            if (current.waitsForHold) {
                detectDragGesturesAfterLongPress(
                    onDragStart = finger::down,
                    onDragEnd = { current.onRest() },
                ) { change, _ -> finger.move(change.position) }
            } else {
                detectHorizontalDragGestures(
                    onDragStart = finger::down,
                    onDragEnd = { current.onRest() },
                ) { change, _ -> finger.move(change.position) }
            }
        }
}

/** Follows one line at a time, although no finger moves quite straight, and never runs backwards by accident. */
private class Finger(
    private val lit: LitText,
    private val layout: () -> TextLayoutResult?,
    private val slop: Float,
    private val onPlace: (WordPlace) -> Unit,
) {
    private var line = 0
    private var from = Offset.Zero
    private var furthest: WordPlace? = null

    fun down(at: Offset) {
        val shown = layout() ?: return
        line = shown.getLineForVerticalPosition(at.y)
        from = at
        furthest = null
    }

    fun move(to: Offset) {
        val shown = layout() ?: return
        // A line is read from right to left. The other way nothing happens.
        if (furthest == null && from.x - to.x < slop) return
        val top = shown.getLineTop(line)
        val high = shown.getLineBottom(line) - top
        if (to.y < top - high * LOOSE || to.y > top + high * (1 + LOOSE)) line = shown.getLineForVerticalPosition(to.y)
        val middle = (shown.getLineTop(line) + shown.getLineBottom(line)) / 2
        val end = (shown.getLineEnd(line, visibleEnd = true) - 1).coerceAtLeast(0)
        val place = lit.at(shown.getOffsetForPosition(Offset(to.x, middle)).coerceAtMost(end)).first
        val last = furthest
        if (last != null && place <= last) return
        furthest = place
        onPlace(place)
    }
}

fun Step.feeling(): List<Pulse> = when (this) {
    Step.NONE -> emptyList()
    Step.WORD -> Feelings.word
    Step.AYAH -> Feelings.ayah
    Step.PAGE -> Feelings.page
}

/** What is still to come is quieter, but can be read ahead. */
private const val AHEAD = 0.58f
private const val DIM = 0.25f
private const val KINDLE_MILLIS = 190
private const val GLOW = 0.34f
private const val ABOVE = 0.16f
private const val BELOW = 0.12f
private const val LOOSE = 0.55f
