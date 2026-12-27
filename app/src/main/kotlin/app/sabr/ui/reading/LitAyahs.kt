package app.sabr.ui.reading

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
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
import androidx.compose.ui.geometry.lerp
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
    val onAyah: (Int) -> Unit,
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
 * well. The light is led from below the page, so that no finger hides the words; a tap brings it to a word,
 * and the sign at the end of an ayah opens its meaning.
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
    val glow = rememberGlow(word) { layout }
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
                drawGlow(glow.box(path.getBounds()), colors)
                clipPath(path) { drawText(shown, colors.ink, alpha = glow.arrived) }
            }
            .tapOnWords(guide, lit) { layout },
    )
}

/** The light on its way from one word to the next. */
@Stable
private class Glow {
    private var from: Rect? = null
    private var to: Rect? = null
    private val way = Animatable(1f)

    /** How far it has come to the word it goes to. */
    val arrived: Float get() = way.value.coerceIn(0f, 1f)

    /** Where it lies now, on its way to [target]. */
    fun box(target: Rect): Rect = from?.let { lerp(it, target, arrived) } ?: target

    suspend fun goTo(target: Rect, isSmooth: Boolean) {
        val now = to?.let(::box)
        to = target
        // It glides along a line. On the next line it comes up anew, because no eye goes back across the page.
        from = now?.takeIf { it.top == target.top } ?: target.copy(left = target.right)
        if (!isSmooth) {
            from = target
            way.snapTo(1f)
            return
        }
        way.snapTo(0f)
        way.animateTo(1f, tween(GLIDE_MILLIS, easing = LinearOutSlowInEasing))
    }
}

@Composable
private fun rememberGlow(word: IntRange?, layout: () -> TextLayoutResult?): Glow {
    val moves = rememberMotionEnabled()
    val glow = remember { Glow() }
    val last = remember { arrayOf(word) }
    LaunchedEffect(word) {
        val shown = layout()
        if (word == null || shown == null) return@LaunchedEffect
        val target = shown.getPathForRange(word.first, word.last).getBounds()
        glow.goTo(target, isSmooth = moves && word != last[0])
        last[0] = word
    }
    return glow
}

private fun DrawScope.drawGlow(word: Rect, colors: WindowColors) {
    if (word.isEmpty) return
    // The line is much higher than its letters, because the signs above them need the room.
    val box = Rect(
        word.left,
        word.top + word.height * ABOVE,
        word.right,
        word.bottom - word.height * BELOW,
    ).inflate(3.dp.toPx())
    val round = CornerRadius(10.dp.toPx())
    drawRoundRect(colors.light.copy(alpha = GLOW), box.topLeft, box.size, round)
    val base = box.bottom + 1.dp.toPx()
    drawLine(
        if (colors.isDark) colors.light else colors.ink,
        Offset(box.right - round.x / 2, base),
        Offset(box.left + round.x / 2, base),
        2.dp.toPx(),
        StrokeCap.Round,
    )
}

@Composable
private fun Modifier.tapOnWords(guide: PageGuide, lit: LitText, layout: () -> TextLayoutResult?): Modifier {
    val touch = LocalTouch.current
    val current by rememberUpdatedState(guide)
    return pointerInput(lit) {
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
}

fun Step.feeling(): List<Pulse> = when (this) {
    Step.NONE -> emptyList()
    Step.WORD -> Feelings.word
    Step.AYAH -> Feelings.ayah
    Step.PAGE -> Feelings.page
}

/** What is still to come is quieter, but can be read ahead. */
private const val AHEAD = 0.58f
private const val GLIDE_MILLIS = 170
private const val GLOW = 0.34f
private const val ABOVE = 0.16f
private const val BELOW = 0.12f
