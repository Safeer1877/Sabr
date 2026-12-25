package app.sabr.ui.feed

import android.content.Context
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.unit.dp

/** The small drawings of the needs, from the app's own file, in a box of [BOX] by [BOX]. */
object Signs {
    const val BOX = 24f
    private var all: Map<String, Path> = emptyMap()

    fun of(context: Context): Map<String, Path> {
        if (all.isEmpty()) {
            all = context.assets.open("hadith/signs.tsv").bufferedReader().useLines { lines ->
                lines.filter { it.isNotEmpty() && !it.startsWith("#") }
                    .map { it.split('\t') }
                    .associate { (key, path) -> key to PathParser().parsePathString(path).toPath() }
            }
        }
        return all
    }

    val keep: ImageVector by lazy { bookmark(isFilled = false) }
    val kept: ImageVector by lazy { bookmark(isFilled = true) }

    /** The ribbon that lies in a book. */
    private fun bookmark(isFilled: Boolean): ImageVector {
        val black = SolidColor(Color.Black)
        return ImageVector.Builder("bookmark", BOX.dp, BOX.dp, BOX, BOX).addPath(
            RIBBON,
            fill = black.takeIf { isFilled },
            stroke = black,
            strokeLineWidth = LINE,
            strokeLineJoin = StrokeJoin.Round,
        ).build()
    }

    private val RIBBON = PathParser().parsePathString(
        "M7 3.6L17 3.6C17.8 3.6 18.4 4.2 18.4 5L18.4 20.4L12 15.8L5.6 20.4L5.6 5C5.6 4.2 6.2 3.6 7 3.6Z",
    ).toNodes()
    private const val LINE = 1.9f
}

/** Draws a sign over the whole of [size] around the middle. */
fun DrawScope.drawSign(sign: Path, size: Float, centre: Offset, color: Color, line: Float = SIGN_LINE) {
    withTransform({
        translate(centre.x - size / 2, centre.y - size / 2)
        scale(size / Signs.BOX, size / Signs.BOX, Offset.Zero)
    }) { drawPath(sign, color, style = Stroke(line, cap = StrokeCap.Round, join = StrokeJoin.Round)) }
}

private const val SIGN_LINE = 1.6f
