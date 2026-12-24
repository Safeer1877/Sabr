package app.sabr.ui.reading

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.text.InlineTextContent
import androidx.compose.foundation.text.appendInlineContent
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.Placeholder
import androidx.compose.ui.text.PlaceholderVerticalAlign
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import app.sabr.core.quran.Quran
import app.sabr.ui.Alexandria
import app.sabr.ui.LocalWindowColors
import app.sabr.ui.screens.keepingMarks
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * The sign that closes an ayah, with its number inside. The font has one too, but whether the number gets
 * inside it differs between versions of Android, so Sabr draws its own.
 */
fun ayahSigns(sizeSp: Int): Map<String, InlineTextContent> = mapOf(
    SIGN to InlineTextContent(Placeholder(WIDE.em, WIDE.em, PlaceholderVerticalAlign.TextCenter)) { number ->
        Sign(number, sizeSp)
    },
)

/** The words of an ayah and the sign that closes it. The sign never begins a line on its own. */
fun AnnotatedString.Builder.appendAyah(quran: Quran, ayah: Int) {
    append(quran.words(ayah).keepingMarks())
    append('\u00A0')
    appendInlineContent(SIGN, quran.inSura(ayah).toString().map { it + EASTERN }.joinToString(""))
}

@Composable
private fun Sign(number: String, sizeSp: Int) {
    val ink = LocalWindowColors.current.ink
    Box(contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) { drawRosette(ink) }
        val size = sizeSp * if (number.length > 2) SMALL_NUMBER else NUMBER
        Text(
            number,
            style = TextStyle(fontFamily = Alexandria, fontWeight = FontWeight.SemiBold, fontSize = size.sp),
            maxLines = 1,
            softWrap = false,
        )
    }
}

/** A ring between eight small leaves. */
@Suppress("MagicNumber")
private fun DrawScope.drawRosette(ink: Color) {
    val ring = size.minDimension * 0.38f
    drawCircle(ink.copy(alpha = 0.75f), ring, style = Stroke(1.dp.toPx()))
    repeat(8) { index ->
        val angle = (index * PI / 4).toFloat()
        val away = ring + size.minDimension * 0.055f
        drawCircle(
            ink,
            size.minDimension * if (index % 2 == 0) 0.045f else 0.028f,
            center + Offset(cos(angle), sin(angle)) * away,
        )
    }
}

private const val SIGN = "ayah"
private const val WIDE = 1.35f
private const val NUMBER = 0.46f
private const val SMALL_NUMBER = 0.37f

/** From a Western digit to the same one as the mushaf writes it. */
private const val EASTERN = 0x0660 - 0x30
