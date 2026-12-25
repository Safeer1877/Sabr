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
import app.sabr.R
import app.sabr.core.hadith.inParts
import app.sabr.ui.reading.isLatin

/** What a picture says. With [arabic] the words of the original stand above their meaning. */
class PictureWords(val words: CardWords, val arabic: String?)

/**
 * Paints a hadith as a picture that can be sent to others. The hadith is always there to its last word, with
 * its source and how sound it is. One that is too long goes on in a second picture.
 */
class PicturePainter(
    private val measurer: TextMeasurer,
    private val style: TextStyle,
    private val arabicStyle: TextStyle,
    private val signs: Map<String, Path>,
    private val isLatin: Boolean,
    private val credit: (Int) -> String,
) {
    internal class Page(val arabic: TextLayoutResult?, val text: TextLayoutResult?)

    fun paint(words: PictureWords, scene: LivingScene, shape: PictureShape): List<Bitmap> {
        val pages = pagesOf(words, shape)
        return pages.mapIndexed { index, page ->
            val part = if (pages.size > 1) "${index + 1}/${pages.size}" else null
            paint(page, words.words, scene, shape, part)
        }
    }

    /** The largest letters with which everything fits on one picture, or else the smallest on several. */
    internal fun pagesOf(words: PictureWords, shape: PictureShape): List<Page> {
        val room = roomIn(shape)
        SIZES.forEach { size ->
            val page = Page(words.arabic?.let { arabic(it, size) }, text(words.words.hadith.text, size))
            if (page.height() <= room) return listOf(page)
        }
        val arabic = words.arabic?.let { fit(it, room, ::arabic) }.orEmpty()
        val texts = fit(words.words.hadith.text, room, ::text)
        return arabic.map { Page(it, null) } + texts.map { Page(null, it) }
    }

    /**
     * Cuts only at the end of a sentence, into as few parts as fit. One long sentence is never cut, so for
     * it the letters become smaller than anywhere else.
     */
    private fun fit(text: String, room: Float, measure: (String, Int) -> TextLayoutResult): List<TextLayoutResult> {
        SMALLER.forEach { size ->
            var most = text.length
            while (most > SHORTEST_PART) {
                val parts = inParts(text, most).map { measure(it, size) }
                if (parts.all { it.size.height <= room }) return parts
                most = most * 4 / 5
            }
        }
        return inParts(text, SHORTEST_PART).map { measure(it, SMALLER.last()) }
    }

    internal fun Page.height(): Float =
        (arabic?.size?.height ?: 0) + (text?.size?.height ?: 0) + if (arabic != null && text != null) BETWEEN * UNIT else 0f

    /** Apps lay their own buttons over the top and the foot of a story, so nothing may stand there. */
    internal fun roomIn(shape: PictureShape): Float = shape.high - (topOf(shape) + footOf(shape)) * UNIT

    private fun topOf(shape: PictureShape) = if (shape == PictureShape.STORY) 164f else 92f
    private fun footOf(shape: PictureShape) = if (shape == PictureShape.STORY) 172f else 106f

    private fun text(text: String, size: Int) = measurer.measure(
        withSpoken(text),
        style.copy(
            color = CARD_INK,
            fontSize = size.sp,
            lineHeight = (size * if (isLatin) LATIN_LINE else ARABIC_LINE).sp,
            textAlign = TextAlign.Center,
            textDirection = TextDirection.Content,
            shadow = SHADE,
        ),
        constraints = WIDTH,
        density = DENSITY,
    )

    private fun arabic(text: String, size: Int) = measurer.measure(
        withSpoken(text),
        arabicStyle.copy(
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

    private fun small(text: String, color: Color, size: Int = 12) = measurer.measure(
        text,
        style.copy(color = color, fontSize = size.sp, lineHeight = (size * 1.6f).sp, textAlign = TextAlign.Center),
        constraints = WIDTH,
        density = DENSITY,
    )

    private fun paint(page: Page, words: CardWords, scene: LivingScene, shape: PictureShape, part: String?): Bitmap {
        val picture = createBitmap(shape.wide, shape.high)
        val size = Size(shape.wide.toFloat(), shape.high.toFloat())
        CanvasDrawScope().draw(DENSITY, LayoutDirection.Ltr, Canvas(picture.asImageBitmap()), size) {
            with(scene) { draw(MOMENT) }
            veil(scene.kind)
            var top = topOf(shape) * UNIT + (roomIn(shape) - page.height()) / 2
            signs[words.subject]?.let {
                drawSign(
                    it,
                    34 * UNIT,
                    Offset(center.x, topOf(shape) * UNIT - 36 * UNIT),
                    CARD_LIGHT,
                )
            }
            page.arabic?.let {
                drawText(it, topLeft = Offset((size.width - it.size.width) / 2, top))
                top += it.size.height + BETWEEN * UNIT
            }
            page.text?.let { drawText(it, topLeft = Offset((size.width - it.size.width) / 2, top)) }
            foot(words, shape, part)
        }
        return picture
    }

    /** As large as it can be in one line, also after ten thousand days. */
    internal fun numberOf(days: Int): TextLayoutResult {
        val sizes = NUMBERS.asSequence().map { small("%,d".format(days), CARD_INK, it) }
        return sizes.firstOrNull { it.lineCount == 1 } ?: sizes.last()
    }

    /** The days with Sabr as a picture: only the number, and nothing of what was done in them. */
    fun paintDays(days: Int, words: String): Bitmap {
        val shape = PictureShape.STORY
        val picture = createBitmap(shape.wide, shape.high)
        val size = Size(shape.wide.toFloat(), shape.high.toFloat())
        CanvasDrawScope().draw(DENSITY, LayoutDirection.Ltr, Canvas(picture.asImageBitmap()), size) {
            with(LivingScene(SceneKind.NIGHT, days)) { draw(MOMENT) }
            veil(SceneKind.NIGHT)
            val lines = listOf(numberOf(days), small(words, CARD_INK, WORDS))
            var top = (size.height - lines.sumOf { it.size.height }) / 2
            lines.forEach {
                drawText(it, topLeft = Offset((size.width - it.size.width) / 2, top))
                top += it.size.height
            }
            val name = small("Sabr", CARD_LIGHT, NAME)
            drawText(name, topLeft = Offset((size.width - name.size.width) / 2, size.height - footOf(shape) * UNIT))
        }
        return picture
    }

    private fun DrawScope.foot(words: CardWords, shape: PictureShape, part: String?) {
        var top = size.height - (footOf(shape) - 14) * UNIT
        listOfNotNull(
            small(listOfNotNull(words.source, part).joinToString("  "), CARD_INK),
            small(credit(words.hadith.id), CARD_INK.copy(alpha = 0.8f), 9),
            small("Sabr", CARD_LIGHT, 15),
        ).forEach {
            drawText(it, topLeft = Offset((size.width - it.size.width) / 2, top))
            top += it.size.height + 4 * UNIT
        }
    }

    private companion object {
        /** Pixels for one dp of a card that is as wide as a phone. */
        const val UNIT = 1080f / 380f
        val DENSITY = Density(UNIT, 1f)
        val WIDTH = Constraints.fixedWidth((328 * UNIT).toInt())
        val SIZES = listOf(30, 27, 24, 22, 20, 18, 16, 15, 14)
        val SMALLER = listOf(14, 13, 12, 11, 10, 9)
        val SHADE = Shadow(Color.Black.copy(alpha = 0.45f), Offset(0f, UNIT), 9f * UNIT)
        const val BETWEEN = 22f
        val NUMBERS = listOf(110, 96, 84, 72, 60)
        const val WORDS = 24
        const val NAME = 18
        const val SHORTEST_PART = 80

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
        PicturePainter(
            measurer,
            style,
            style,
            Signs.of(context),
            isLatin,
        ) { context.getString(R.string.hadith_credit, it) }
    }
}
