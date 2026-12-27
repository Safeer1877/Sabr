@file:Suppress("MagicNumber") // Places in a picture, in dp of a card that is 380 wide.

package app.sabr.ui.feed

import android.graphics.Bitmap
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.sp
import androidx.core.graphics.createBitmap
import app.sabr.core.hadith.inParts
import app.sabr.core.quran.ayahInParts
import app.sabr.ui.reading.isLatin
import app.sabr.ui.reading.quranStyle
import app.sabr.ui.screens.keepingMarks
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext

/** What a picture says, and how it looks. Without [arabic] or without [meaning] the other stands alone. */
class PictureWords(
    val arabic: String?,
    val meaning: String?,
    val source: String,
    val credit: String = "",
    val isQuran: Boolean = false,
    val sign: String? = null,
)

/** Every letter the painter writes with. */
class PictureLetters(val usual: TextStyle, val isLatin: Boolean)

/**
 * Paints words as a picture that can be sent to others. They are always there to the last one, with their
 * source. What is too long goes on in a second picture. Every picture has a drawing of its own: two that are
 * painted at the same time must never share one, or the phone ends the app.
 *
 * The drawing and the measuring take long, and are done away from the screen. The words are written on the
 * screen's own thread and nowhere else: Compose has a single pen for all text of the app, and a picture that is
 * written while the screen writes too loses lines of an ayah to it.
 */
class PicturePainter(
    private val measurer: TextMeasurer,
    private val letters: PictureLetters,
    private val signs: Map<String, Path>,
) {
    internal class Page(val arabic: TextLayoutResult?, val text: TextLayoutResult?)

    /** Stops between two steps when nobody waits for the picture any more. */
    suspend fun paint(words: PictureWords, look: PictureLook, shape: PictureShape): List<Bitmap> =
        withContext(oneAtATime) { pagesOf(words, shape) { ensureActive() } }.let { pages ->
            pages.mapIndexed { index, page ->
                val part = if (pages.size > 1) "${index + 1}/${pages.size}" else null
                writeOn(ground(look, shape), shape) { write(page, words, shape, part) }
            }
        }

    /** The drawing alone, before anything is written on it. */
    private suspend fun ground(look: PictureLook, shape: PictureShape): Bitmap = withContext(oneAtATime) {
        ensureActive()
        createBitmap(shape.wide, shape.high).also { picture ->
            picture.draw(shape) {
                with(LivingScene(look.kind, look.seed)) { draw(MOMENT) }
                veil(look.kind)
            }
        }
    }

    private suspend fun writeOn(ground: Bitmap, shape: PictureShape, write: DrawScope.() -> Unit): Bitmap =
        withContext(Dispatchers.Main.immediate) { ground.apply { draw(shape, write) } }

    private fun Bitmap.draw(shape: PictureShape, what: DrawScope.() -> Unit) = CanvasDrawScope().draw(
        DENSITY,
        LayoutDirection.Ltr,
        Canvas(asImageBitmap()),
        Size(shape.wide.toFloat(), shape.high.toFloat()),
        what,
    )

    /** The largest letters with which everything fits on one picture, or else the smallest on several. */
    internal fun pagesOf(words: PictureWords, shape: PictureShape, onStep: () -> Unit = {}): List<Page> {
        val room = roomIn(shape)
        val original = { text: String, size: Int -> if (words.isQuran) ayah(text, size) else arabic(text, size) }
        SIZES.forEach { size ->
            onStep()
            // The meaning of an ayah stands back behind its own words.
            val below = if (words.isQuran && words.arabic != null) maxOf(size * 2 / 3, SMALLEST_MEANING) else size
            val page = Page(words.arabic?.let { original(it, size) }, words.meaning?.let { text(it, below) })
            if (page.height() <= room) return listOf(page)
        }
        onStep()
        val cut = if (words.isQuran) ::ayahInParts else ::inParts
        val sizes = if (words.isQuran) QURAN_PARTS else SMALLER
        val arabic = words.arabic?.let { fit(it, room, sizes, cut, original) }.orEmpty()
        onStep()
        val texts = words.meaning?.let { fit(it, room, SMALLER, ::inParts, ::text) }.orEmpty()
        return arabic.map { Page(it, null) } + texts.map { Page(null, it) }
    }

    /**
     * Cuts only where [cut] allows it, into as few parts as fit. One long sentence is never cut, so for it
     * the letters become smaller than anywhere else.
     */
    private fun fit(
        text: String,
        room: Float,
        sizes: List<Int>,
        cut: (String, Int) -> List<String>,
        measure: (String, Int) -> TextLayoutResult,
    ): List<TextLayoutResult> {
        SIZES.forEach { size -> measure(text, size).takeIf { it.size.height <= room }?.let { return listOf(it) } }
        sizes.forEach { size ->
            var most = text.length
            while (most > SHORTEST_PART) {
                val parts = cut(text, most).map { measure(it, size) }
                if (parts.all { it.size.height <= room }) return parts
                most = most * 4 / 5
            }
        }
        return cut(text, SHORTEST_PART).map { measure(it, sizes.last()) }
    }

    internal fun Page.height(): Float =
        (arabic?.size?.height ?: 0) + (text?.size?.height ?: 0) + if (arabic != null && text != null) BETWEEN * UNIT else 0f

    /** Apps lay their own buttons over the top and the foot of a story, so nothing may stand there. */
    internal fun roomIn(shape: PictureShape): Float = shape.high - (topOf(shape) + footOf(shape)) * UNIT

    private fun topOf(shape: PictureShape) = if (shape == PictureShape.STORY) 164f else 92f
    private fun footOf(shape: PictureShape) = if (shape == PictureShape.STORY) 172f else 106f

    private fun text(text: String, size: Int) = measurer.measure(
        withSpoken(text),
        letters.usual.copy(
            color = CARD_INK,
            fontSize = size.sp,
            lineHeight = (size * if (letters.isLatin) LATIN_LINE else ARABIC_LINE).sp,
            textAlign = TextAlign.Center,
            textDirection = TextDirection.Content,
            shadow = SHADE,
        ),
        constraints = WIDTH,
        density = DENSITY,
    )

    private fun arabic(text: String, size: Int) = measurer.measure(
        withSpoken(text),
        letters.usual.copy(
            color = CARD_INK,
            fontSize = (size * 1.08f).sp,
            lineHeight = (size * 1.08f * ARABIC_LINE).sp,
            textAlign = TextAlign.Center,
            textDirection = TextDirection.Rtl,
            shadow = SHADE,
        ),
        constraints = WIDTH,
        density = DENSITY,
    )

    /** The words of the Qur'an, in the letters and with the room between the lines they have in the reader. */
    private fun ayah(text: String, size: Int) = measurer.measure(
        text.keepingMarks(),
        quranStyle(size).copy(color = CARD_INK, textAlign = TextAlign.Center, shadow = SHADE),
        constraints = WIDTH,
        density = DENSITY,
    )

    private fun small(text: String, color: Color, size: Int = 12) = measurer.measure(
        text,
        letters.usual.copy(
            color = color,
            fontSize = size.sp,
            lineHeight = (size * 1.6f).sp,
            textAlign = TextAlign.Center,
        ),
        constraints = WIDTH,
        density = DENSITY,
    )

    private fun DrawScope.write(page: Page, words: PictureWords, shape: PictureShape, part: String?) {
        var top = topOf(shape) * UNIT + (roomIn(shape) - page.height()) / 2
        signs[words.sign]?.let {
            drawSign(it, 34 * UNIT, Offset(center.x, topOf(shape) * UNIT - 36 * UNIT), CARD_LIGHT)
        }
        listOfNotNull(page.arabic, page.text).forEach {
            drawText(it, topLeft = Offset((size.width - it.size.width) / 2, top))
            top += it.size.height + BETWEEN * UNIT
        }
        foot(words, shape, part)
    }

    /** As large as it can be in one line, also after ten thousand days. */
    internal fun numberOf(days: Int): TextLayoutResult {
        val sizes = NUMBERS.asSequence().map { small("%,d".format(days), CARD_INK, it) }
        return sizes.firstOrNull { it.lineCount == 1 } ?: sizes.last()
    }

    suspend fun paintDays(days: Int, words: String, look: PictureLook, shape: PictureShape): Bitmap =
        writeOn(ground(look, shape), shape) {
            val lines = listOf(numberOf(days), small(words, CARD_INK, WORDS))
            var top = (size.height - lines.sumOf { it.size.height }) / 2
            lines.forEach {
                drawText(it, topLeft = Offset((size.width - it.size.width) / 2, top))
                top += it.size.height
            }
            val name = small("Sabr", CARD_LIGHT, NAME)
            drawText(name, topLeft = Offset((size.width - name.size.width) / 2, size.height - footOf(shape) * UNIT))
        }

    private fun DrawScope.foot(words: PictureWords, shape: PictureShape, part: String?) {
        var top = size.height - (footOf(shape) - 14) * UNIT
        listOfNotNull(
            small(listOfNotNull(words.source, part).joinToString("  "), CARD_INK),
            words.credit.takeIf { it.isNotEmpty() }?.let { small(it, CARD_INK.copy(alpha = 0.8f), 9) },
            small("Sabr", CARD_LIGHT, 15),
        ).forEach {
            drawText(it, topLeft = Offset((size.width - it.size.width) / 2, top))
            top += it.size.height + 4 * UNIT
        }
    }

    private companion object {
        /** Whoever taps quickly through the choices gets one picture after the other, not all of them at once. */
        val oneAtATime = Dispatchers.Default.limitedParallelism(1)

        /** Pixels for one dp of a card that is as wide as a phone. */
        const val UNIT = 1080f / 380f
        val DENSITY = Density(UNIT, 1f)
        val WIDTH = Constraints.fixedWidth((328 * UNIT).toInt())
        val SIZES = listOf(30, 27, 24, 22, 20, 18, 16, 15, 14)

        /** The words of the Qur'an rather go on in one more picture than become small. */
        val QURAN_PARTS = listOf(18, 16, 14, 12)
        val SMALLER = listOf(14, 13, 12, 11, 10, 9)
        val SHADE = Shadow(Color.Black.copy(alpha = 0.45f), Offset(0f, UNIT), 9f * UNIT)
        const val BETWEEN = 22f
        val NUMBERS = listOf(110, 96, 84, 72, 60)
        const val WORDS = 24
        const val NAME = 18
        const val SHORTEST_PART = 80
        const val SMALLEST_MEANING = 13

        /** The second of its life at which a drawing is taken. */
        const val MOMENT = 6f
    }
}

@Composable
fun rememberPicturePainter(): PicturePainter {
    val context = LocalContext.current
    val measurer = rememberTextMeasurer(cacheSize = 0)
    val style = MaterialTheme.typography.titleLarge
    val isLatin = isLatin()
    return remember(context, measurer, style, isLatin) {
        PicturePainter(measurer, PictureLetters(style, isLatin), Signs.of(context))
    }
}
