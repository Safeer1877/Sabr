@file:Suppress("MagicNumber") // Drawings, in shares of the card's width and height.

package app.sabr.ui.feed

import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.PathOperation
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.lerp
import app.sabr.core.feed.FeedCard
import app.sabr.ui.reading.LanternShape
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin
import kotlin.random.Random

/** What moves behind a hadith. No living being is ever drawn. */
enum class SceneKind { NIGHT, DUNES, RAIN, GIRIH, LANTERNS, MOUNTAINS, SEA, GARDEN }

/** The scenes that fit a subject, the best first. */
private val scenes = mapOf(
    "desire" to listOf(SceneKind.SEA, SceneKind.NIGHT),
    "repentance" to listOf(SceneKind.RAIN, SceneKind.SEA),
    "patience" to listOf(SceneKind.DUNES, SceneKind.MOUNTAINS),
    "sadness" to listOf(SceneKind.RAIN, SceneKind.MOUNTAINS),
    "worry" to listOf(SceneKind.MOUNTAINS, SceneKind.SEA),
    "anger" to listOf(SceneKind.SEA, SceneKind.RAIN),
    "loneliness" to listOf(SceneKind.NIGHT, SceneKind.LANTERNS),
    "gratitude" to listOf(SceneKind.MOUNTAINS, SceneKind.GARDEN),
    "trust" to listOf(SceneKind.SEA, SceneKind.DUNES),
    "money" to listOf(SceneKind.DUNES, SceneKind.GIRIH),
    "parents" to listOf(SceneKind.LANTERNS, SceneKind.GARDEN),
    "marriage" to listOf(SceneKind.GARDEN, SceneKind.LANTERNS),
    "prayer" to listOf(SceneKind.NIGHT, SceneKind.GIRIH),
    "envy" to listOf(SceneKind.GIRIH, SceneKind.RAIN),
    "speech" to listOf(SceneKind.GIRIH, SceneKind.LANTERNS),
    "friends" to listOf(SceneKind.LANTERNS, SceneKind.DUNES),
    "heart" to listOf(SceneKind.GARDEN, SceneKind.RAIN),
    "death" to listOf(SceneKind.DUNES, SceneKind.NIGHT),
    "sickness" to listOf(SceneKind.RAIN, SceneKind.GARDEN),
    "kindness" to listOf(SceneKind.GARDEN, SceneKind.LANTERNS),
    "time" to listOf(SceneKind.DUNES, SceneKind.SEA),
    "quran" to listOf(SceneKind.LANTERNS, SceneKind.GIRIH),
    "alcohol" to listOf(SceneKind.SEA, SceneKind.MOUNTAINS),
    "fasting" to listOf(SceneKind.NIGHT, SceneKind.DUNES),
    "remembrance" to listOf(SceneKind.GIRIH, SceneKind.NIGHT),
    "supplication" to listOf(SceneKind.NIGHT, SceneKind.RAIN),
    "paradise" to listOf(SceneKind.GARDEN, SceneKind.MOUNTAINS),
    "charity" to listOf(SceneKind.RAIN, SceneKind.GARDEN),
    "manners" to listOf(SceneKind.GIRIH, SceneKind.LANTERNS),
    "prophet" to listOf(SceneKind.MOUNTAINS, SceneKind.NIGHT),
    "knowledge" to listOf(SceneKind.LANTERNS, SceneKind.GIRIH),
)

/** The scene for each of [subjects] in turn. The same hadith keeps its scene, unless the card before it has it. */
fun scenesFor(cards: List<FeedCard>): List<SceneKind> {
    val chosen = mutableListOf<SceneKind>()
    cards.forEach { card ->
        val fitting = scenes[card.subject].orEmpty().let { if (card.id % 3 == 0) it.reversed() else it }
        val all = fitting + SceneKind.entries.let { it.drop(card.id % it.size) + it }
        chosen += all.first { it != chosen.lastOrNull() }
    }
    return chosen
}

/**
 * One drawing that lives. [draw] shows it as it is after some seconds, always in the same way. What stands out
 * in it is at the right, or at the left when [draw] is told that the words begin at the right.
 */
class LivingScene(val kind: SceneKind, seed: Int) {
    private val chance = Random(seed)
    private val spots = FloatArray(SPOTS * 4) { chance.nextFloat() }
    private val turn = chance.nextFloat()
    private val path = Path()
    private val second = Path()
    private var measured = Size.Zero
    private val lantern = LanternShape()
    private val vines = List(2) { Path() }
    private val pattern = Path()

    private fun x(spot: Int) = spots[spot * 4]
    private fun y(spot: Int) = spots[spot * 4 + 1]
    private fun a(spot: Int) = spots[spot * 4 + 2]
    private fun b(spot: Int) = spots[spot * 4 + 3]

    fun DrawScope.draw(time: Float, isMirrored: Boolean = false) =
        if (isMirrored) scale(-1f, 1f, center) { drawScene(time) } else drawScene(time)

    private fun DrawScope.drawScene(time: Float) {
        when (kind) {
            SceneKind.NIGHT -> night(time)
            SceneKind.DUNES -> dunes(time)
            SceneKind.RAIN -> rain(time)
            SceneKind.GIRIH -> girih(time)
            SceneKind.LANTERNS -> lanterns(time)
            SceneKind.MOUNTAINS -> mountains(time)
            SceneKind.SEA -> sea(time)
            SceneKind.GARDEN -> garden(time)
        }
        measured = size
    }

    private fun DrawScope.sky(vararg colors: Long) = drawRect(Brush.verticalGradient(colors.map(::Color)))

    private fun DrawScope.glow(color: Color, centre: Offset, reach: Float, strength: Float) = drawCircle(
        Brush.radialGradient(
            0f to color.copy(alpha = strength),
            0.35f to color.copy(alpha = strength * 0.42f),
            1f to color.copy(alpha = 0f),
            center = centre,
            radius = reach,
        ),
        reach,
        centre,
    )

    private fun DrawScope.stars(time: Float, count: Int, lowest: Float) {
        repeat(count) { spot ->
            val shine = 0.45f + 0.55f * sin(time * (0.5f + a(spot)) + b(spot) * 7f)
            val radius = (0.5f + 1.3f * b(spot) * b(spot)) * unit
            drawCircle(
                CREAM.copy(alpha = (0.2f + 0.7f * shine).coerceIn(0.08f, 0.95f)),
                radius,
                Offset(x(spot) * size.width, y(spot) * size.height * lowest),
            )
        }
    }

    /** A dp on a card that is as wide as a phone, so that a picture to share looks the same as the card. */
    private val DrawScope.unit: Float get() = size.width / 380f

    private fun DrawScope.moon(centre: Offset, radius: Float) {
        path.reset()
        second.reset()
        path.addOval(Rect(centre, radius))
        second.addOval(Rect(centre + Offset(radius * 0.46f, -radius * 0.2f), radius * 0.86f))
        path.op(path, second, PathOperation.Difference)
        drawPath(path, Brush.linearGradient(listOf(Color(0xFFFFF6DF), Color(0xFFF3CF93)), centre - Offset(radius, 0f)))
    }

    private fun DrawScope.night(time: Float) {
        sky(0xFF070B26, 0xFF141C4F, 0xFF2F2F74, 0xFF6A4A86)
        stars(time, 74, 0.86f)
        val centre = Offset(size.width * (0.78f + 0.06f * turn), size.width * 0.16f)
        glow(Color(0xFFFFE3AE), centre, size.width * 0.5f, 0.32f + 0.04f * sin(time * 0.6f))
        moon(centre, size.width * 0.085f)
        // Now and then a star falls.
        val fall = (time + turn * 9f) % 9f
        if (fall < 1f) {
            val head = Offset(size.width * (0.72f - 0.5f * fall), size.height * (0.08f + 0.2f * fall))
            val tail = head + Offset(size.width * 0.15f, -size.height * 0.05f)
            drawLine(
                Brush.linearGradient(listOf(CREAM.copy(alpha = sin(fall * PI_F)), Color.Transparent), head, tail),
                head,
                tail,
                1.8f * unit,
                StrokeCap.Round,
            )
        }
        repeat(3) { cloud(time, it, Color(0xFFB9A7E0), 0.6f + 0.1f * it) }
        city(Color(0xFF0B0C2A))
    }

    private fun DrawScope.cloud(time: Float, index: Int, color: Color, height: Float) {
        val wide = size.width * (0.7f + 0.4f * a(index))
        val along = ((x(index) + time * (0.004f + 0.004f * b(index))) % 1f) * (size.width + wide) - wide
        val high = size.height * 0.035f
        drawOval(
            Brush.radialGradient(
                listOf(color.copy(alpha = 0.2f), color.copy(alpha = 0f)),
                Offset(along + wide / 2, size.height * height),
                wide / 2,
            ),
            Offset(along, size.height * height - high),
            Size(wide, high * 2),
        )
    }

    /** Domes and two minarets against the sky, with a few windows that are lit. */
    private fun DrawScope.city(color: Color) {
        val (w, h) = size
        val ground = h * 0.965f
        path.reset()
        path.moveTo(0f, h)
        path.lineTo(0f, ground)
        path.dome(w * 0.02f, w * 0.17f, ground, h * 0.03f)
        path.minaret(w * 0.215f, w * 0.021f, ground, h * 0.13f)
        path.dome(w * 0.27f, w * 0.56f, ground - h * 0.022f, w * 0.14f)
        path.minaret(w * 0.6f, w * 0.021f, ground, h * 0.13f)
        path.dome(w * 0.68f, w * 0.8f, ground, h * 0.024f)
        path.dome(w * 0.85f, w * 0.98f, ground, h * 0.032f)
        path.lineTo(w, ground)
        path.lineTo(w, h)
        path.close()
        drawPath(path, color)
        repeat(
            6,
        ) {
            drawCircle(
                Color(0xFFFFC879).copy(alpha = 0.85f),
                1.5f * unit,
                Offset(w * (0.33f + 0.036f * it), h * 0.972f),
            )
        }
    }

    private fun Path.dome(from: Float, to: Float, ground: Float, high: Float) {
        val middle = (from + to) / 2
        lineTo(from, ground)
        cubicTo(
            from - high * 0.12f,
            ground - high * 0.7f,
            middle - high * 0.2f,
            ground - high * 0.86f,
            middle,
            ground - high * 1.25f,
        )
        cubicTo(middle + high * 0.2f, ground - high * 0.86f, to + high * 0.12f, ground - high * 0.7f, to, ground)
    }

    private fun Path.minaret(middle: Float, wide: Float, ground: Float, high: Float) {
        val top = ground - high
        lineTo(middle - wide / 2, ground)
        lineTo(middle - wide / 2, top)
        lineTo(middle - wide * 0.85f, top)
        lineTo(middle - wide * 0.85f, top - wide * 0.35f)
        lineTo(middle - wide * 0.4f, top - wide * 0.35f)
        lineTo(middle - wide * 0.4f, top - wide * 1.4f)
        lineTo(middle, top - wide * 2.8f)
        lineTo(middle + wide * 0.4f, top - wide * 1.4f)
        lineTo(middle + wide * 0.4f, top - wide * 0.35f)
        lineTo(middle + wide * 0.85f, top - wide * 0.35f)
        lineTo(middle + wide * 0.85f, top)
        lineTo(middle + wide / 2, top)
        lineTo(middle + wide / 2, ground)
    }

    private fun DrawScope.dunes(time: Float) {
        sky(0xFF22143F, 0xFF5B2650, 0xFFA54A4C, 0xFFD9824F)
        stars(time, 26, 0.3f)
        val sun = Offset(size.width * (0.44f + 0.34f * turn), size.height * 0.705f)
        glow(Color(0xFFFFD08A), sun, size.width * 0.75f, 0.6f)
        drawCircle(Color(0xFFFFC27A).copy(alpha = 0.75f), size.width * 0.075f, sun)
        dune(0.76f, 0.03f, 1.1f, turn * 6f, Color(0xFFB45A45) to Color(0xFF8C3E40))
        dune(0.815f, 0.045f, 0.8f, 2f + turn * 5f, Color(0xFF93433F) to Color(0xFF6A2B3C))
        dune(0.89f, 0.05f, 0.9f, 4.4f + turn * 4f, Color(0xFF6C2C3B) to Color(0xFF3D1831))
        // Sand that the wind takes along over the crests.
        repeat(46) { spot ->
            val along = (x(spot) + time * (0.03f + 0.05f * a(spot))) % 1f
            val lift = sin(along * 9f + time * 0.7f + b(spot) * 6f)
            val alpha = 0.5f * sin(along * PI_F) * (0.3f + 0.7f * b(spot))
            val at = Offset(along * size.width, size.height * (0.75f + 0.18f * y(spot) + 0.008f * lift))
            drawLine(
                Color(0xFFFFDCA6).copy(alpha = alpha),
                at,
                at + Offset(6f * unit * (0.4f + a(spot)), 0f),
                unit,
                StrokeCap.Round,
            )
        }
    }

    private fun DrawScope.dune(top: Float, high: Float, waves: Float, shift: Float, colors: Pair<Color, Color>) {
        val (w, h) = size
        path.reset()
        path.moveTo(0f, h)
        for (step in 0..STEPS) {
            val along = step / STEPS.toFloat()
            val wave = sin(along * PI_F * 2 * waves + shift)
            // Steep on the side away from the wind, long on the other.
            path.lineTo(along * w, h * (top - high * (wave + 0.32f * sin(along * PI_F * 4 * waves + shift * 2 + 0.7f))))
        }
        path.lineTo(w, h)
        path.close()
        drawPath(path, Brush.verticalGradient(colors.toList(), h * (top - high), h * (top + 0.14f)))
    }

    private fun DrawScope.rain(time: Float) {
        sky(0xFF0A1526, 0xFF15304A, 0xFF28526E, 0xFF1A3B55)
        glow(Color(0xFFB7DCF2), Offset(size.width * (0.3f + 0.4f * turn), 0f), size.width * 0.9f, 0.3f)
        val water = size.height * 0.8f
        drawRect(
            Brush.verticalGradient(listOf(Color(0xFF3B6E8A), Color(0xFF0E2539)), water, size.height),
            Offset(0f, water),
        )
        repeat(64) { spot ->
            val fast = 0.55f + 0.5f * a(spot)
            val fallen = (y(spot) + time * fast) % 1f
            val lands = water + (size.height - water) * b(spot) * 0.9f
            val long = size.height * (0.028f + 0.03f * a(spot))
            val foot = Offset(x(spot) * size.width - fallen * size.width * 0.05f, fallen * (lands + long))
            val shown = minOf(foot.y, lands)
            drawLine(
                Color(0xFFD5EDFA).copy(alpha = 0.16f + 0.34f * a(spot)),
                Offset(foot.x + 2f * unit, foot.y - long),
                Offset(foot.x, shown).takeIf { shown > foot.y - long } ?: return@repeat,
                (0.8f + 0.7f * a(spot)) * unit,
                StrokeCap.Round,
            )
        }
        repeat(22) { spot ->
            val age = (time * 0.55f + a(spot) * 5f) % 1f
            val depth = b(spot)
            val centre = Offset(x(spot) * size.width, water + (size.height - water) * (0.06f + 0.86f * depth))
            repeat(2) { ring ->
                val grown = (age - ring * 0.22f).coerceAtLeast(0f)
                val reach = size.width * 0.1f * (0.35f + 0.65f * depth) * grown
                val alpha = 0.55f * (1f - age) * if (grown > 0f) 1f else 0f
                drawOval(
                    Color(0xFFDFF3FC).copy(alpha = alpha),
                    centre - Offset(reach, reach * 0.3f),
                    Size(reach * 2, reach * 0.6f),
                    style = Stroke(unit),
                )
            }
        }
    }

    private fun DrawScope.girih(time: Float) {
        sky(0xFF081B36, 0xFF0D2F52, 0xFF123A5C, 0xFF0A2140)
        if (measured != size) star8Lattice()
        val centre = Offset(
            size.width * (0.5f + 0.42f * sin(time * 0.21f + turn * 6f)),
            size.height * (0.5f + 0.44f * cos(time * 0.17f + turn * 4f)),
        )
        val gold = Color(0xFFF2C078)
        drawPath(pattern, gold.copy(alpha = 0.13f), style = Stroke(1.1f * unit))
        drawPath(
            pattern,
            Brush.radialGradient(
                0f to Color(0xFFFFE9BF).copy(alpha = 0.95f),
                0.4f to gold.copy(alpha = 0.5f),
                1f to gold.copy(alpha = 0f),
                center = centre,
                radius = size.width * (0.62f + 0.05f * sin(time * 0.8f)),
            ),
            style = Stroke(1.7f * unit, join = StrokeJoin.Round),
        )
        glow(gold, centre, size.width * 0.6f, 0.15f)
    }

    /** Stars of eight points in rows, joined at their tips, as on the walls of Fez and Granada. */
    private fun DrawScope.star8Lattice() {
        pattern.reset()
        val cell = size.width / 3f
        val rows = (size.height / cell).toInt() + 2
        val top = (size.height - rows * cell) / 2
        for (row in 0..rows) {
            for (column in 0..3) {
                val centre = Offset(column * cell, top + row * cell)
                star(centre, cell * 0.5f, cell * 0.383f)
                star(centre, cell * 0.25f, cell * 0.19f)
                star(centre + Offset(cell / 2, cell / 2), cell * 0.207f, cell * 0.146f)
                for (side in 0 until 8) {
                    val angle = PI_F / 4 * side + PI_F / 8
                    val way = Offset(cos(angle), sin(angle))
                    pattern.moveTo(centre + way * (cell * 0.19f))
                    pattern.lineTo(centre + way * (cell * 0.383f))
                }
            }
        }
    }

    private fun star(centre: Offset, tip: Float, dent: Float) {
        for (point in 0 until 16) {
            val angle = PI_F / 8 * point
            val at = centre + Offset(cos(angle), sin(angle)) * if (point % 2 == 0) tip else dent
            if (point == 0) pattern.moveTo(at) else pattern.lineTo(at)
        }
        pattern.close()
    }

    private fun Path.moveTo(at: Offset) = moveTo(at.x, at.y)
    private fun Path.lineTo(at: Offset) = lineTo(at.x, at.y)

    private fun DrawScope.lanterns(time: Float) {
        sky(0xFF170B28, 0xFF3A173D, 0xFF6B2A40, 0xFF8F4038)
        val gold = Color(0xFFFFC46B)
        // Sparks rise from below.
        repeat(34) { spot ->
            val risen = (y(spot) + time * (0.012f + 0.02f * a(spot))) % 1f
            val sway = 0.02f * sin(time * 0.6f + b(spot) * 9f)
            val alpha = sin(risen * PI_F) * (0.25f + 0.5f * a(spot))
            val at = Offset(size.width * (x(spot) + sway), size.height * (1f - risen))
            drawCircle(gold.copy(alpha = alpha * 0.25f), 4.5f * unit, at)
            drawCircle(Color(0xFFFFE6B8).copy(alpha = alpha), 1.3f * unit, at)
        }
        val hangs = listOf(0.62f to 0.03f, 0.775f to 0.1f, 0.92f to 0.05f)
        hangs.forEachIndexed { index, (along, down) ->
            val wide = size.width * (0.095f + 0.03f * a(index))
            val body = Size(wide, wide * 1.4f)
            val swing = 2.6f * sin(time * (0.55f + 0.2f * b(index)) + index * 1.7f)
            val hook = Offset(size.width * along, 0f)
            withTransform({ rotate(swing, hook) }) { hanging(hook.x, size.width * down, body, time + index * 2f, gold) }
        }
    }

    private fun DrawScope.hanging(along: Float, down: Float, body: Size, time: Float, gold: Color) {
        val breath = 1f + 0.07f * sin(time * 2.1f) + 0.04f * sin(time * 5.3f)
        val heart = Offset(along, down + body.height * 0.64f)
        drawLine(gold.copy(alpha = 0.6f), Offset(along, 0f), Offset(along, down + body.height * 0.03f), 1.2f * unit)
        glow(gold, heart, body.height * 1.7f * breath, 0.5f)
        translate(along - body.width / 2, down) {
            val shape = lantern.on(body)
            drawPath(
                shape.glass,
                Brush.radialGradient(
                    listOf(Color(0xFFFFF3D2), gold, Color(0xFFD9703F)),
                    Offset(body.width / 2, body.height * 0.66f),
                    body.height * 0.42f * breath,
                ),
            )
            val metal = Color(0xFF3B1620)
            drawPath(shape.ribs, metal.copy(alpha = 0.75f), style = Stroke(1.2f * unit))
            drawPath(shape.glass, metal, style = Stroke(1.7f * unit))
            drawPath(shape.frame, metal)
        }
    }

    private fun DrawScope.mountains(time: Float) {
        sky(0xFF141A45, 0xFF3F3673, 0xFF9A5A7E, 0xFFE39A78)
        stars(time, 30, 0.3f)
        val sun = Offset(size.width * (0.32f + 0.36f * turn), size.height * (0.72f - 0.012f * sin(time * 0.15f)))
        glow(Color(0xFFFFD9A0), sun, size.width * 0.8f, 0.62f)
        drawCircle(Color(0xFFFFCFA0).copy(alpha = 0.75f), size.width * 0.06f, sun)
        ridge(0.7f, 0.11f, 0, Color(0xFF8D5A86))
        mist(time, 0.755f, 0)
        ridge(0.78f, 0.1f, 40, Color(0xFF5E4079))
        mist(time, 0.825f, 1)
        ridge(0.86f, 0.085f, 80, Color(0xFF39295F))
        mist(time, 0.9f, 2)
        ridge(0.94f, 0.06f, 120, Color(0xFF1A163D))
    }

    private fun DrawScope.ridge(top: Float, high: Float, from: Int, color: Color) {
        path.reset()
        path.moveTo(0f, size.height)
        // Large peaks with smaller ones on them, and none like the next.
        for (step in 0..RIDGE) {
            val along = step / RIDGE.toFloat()
            val lift = peak(along * 1.7f + x(from) * 3f) + 0.42f * peak(along * 4.3f + y(from) * 3f) +
                0.2f * peak(along * 9.1f + a(from) * 3f) + 0.08f * peak(along * 23f + b(from) * 3f)
            path.lineTo(size.width * along, size.height * (top - high * (lift - 0.55f)))
        }
        path.lineTo(size.width, size.height)
        path.close()
        drawPath(
            path,
            Brush.verticalGradient(listOf(color, color.copy(alpha = 0.86f)), size.height * (top - high), size.height),
        )
    }

    /** Up and down in straight lines between 0 and 1. */
    private fun peak(at: Float): Float = 1f - abs((at % 1f) * 2 - 1f)

    private fun DrawScope.mist(time: Float, height: Float, index: Int) {
        repeat(3) { part ->
            val spot = index * 3 + part
            val wide = size.width * (0.9f + 0.5f * a(spot))
            val along = ((x(spot) + time * (0.006f + 0.005f * b(spot))) % 1f) * (size.width + wide) - wide
            withTransform({ scale(1f, 0.09f, Offset(along + wide / 2, size.height * height)) }) {
                glow(Color(0xFFFFDCC8), Offset(along + wide / 2, size.height * height), wide / 2, 0.42f)
            }
        }
    }

    private fun DrawScope.sea(time: Float) {
        sky(0xFF050F26, 0xFF0B2A4A, 0xFF16506E, 0xFF0A2E4B)
        stars(time, 46, 0.5f)
        val line = size.height * 0.66f
        val moon = Offset(size.width * (0.62f + 0.2f * turn), size.width * 0.17f)
        glow(Color(0xFFDDF1FF), moon, size.width * 0.55f, 0.4f)
        drawCircle(Color(0xFFF4FAFF), size.width * 0.052f, moon)
        drawRect(
            Brush.verticalGradient(listOf(Color(0xFF1F6483), Color(0xFF061A30)), line, size.height),
            Offset(0f, line),
        )
        // The way of light that the moon lays on the water.
        repeat(74) { spot ->
            val depth = b(spot) * b(spot)
            val spread = size.width * (0.03f + 0.17f * depth)
            val shine = sin(time * (1.1f + 1.4f * a(spot)) + x(spot) * 9f).coerceAtLeast(0f)
            val at = Offset(moon.x + (x(spot) * 2 - 1f) * spread, line + (size.height - line) * depth)
            val half = size.width * (0.008f + 0.035f * depth) * (0.5f + a(spot))
            drawLine(
                Color(0xFFE4F5FF).copy(alpha = 0.75f * shine),
                at - Offset(half, 0f),
                at + Offset(half, 0f),
                (0.9f + 1.6f * depth) * unit,
                StrokeCap.Round,
            )
        }
        repeat(4) { swell ->
            val depth = (swell + 1) / 5f
            wave(time, line + (size.height - line) * depth, depth, swell)
        }
    }

    private fun DrawScope.wave(time: Float, height: Float, depth: Float, index: Int) {
        val high = size.height * (0.003f + 0.011f * depth)
        path.reset()
        path.moveTo(0f, size.height)
        for (step in 0..STEPS) {
            val along = step / STEPS.toFloat()
            val swell = sin(along * PI_F * (5f - 2.4f * depth) + time * (0.35f + 0.25f * depth) + index * 2f)
            val small = 0.35f * sin(along * PI_F * 11f - time * 0.8f + index)
            path.lineTo(along * size.width, height - high * (swell + small))
        }
        path.lineTo(size.width, size.height)
        path.close()
        val deep = lerp(Color(0xFF12496A), Color(0xFF04142A), depth)
        drawPath(
            path,
            Brush.verticalGradient(listOf(deep.copy(alpha = 0.62f), deep.copy(alpha = 0.2f)), height, size.height),
        )
    }

    private fun DrawScope.garden(time: Float) {
        sky(0xFF200B2A, 0xFF481841, 0xFF7A2C50, 0xFF4A1A3E)
        glow(Color(0xFFFFB9A0), Offset(size.width / 2, size.height * 0.5f), size.width * 0.9f, 0.22f)
        if (measured != size) growVines()
        val gold = Color(0xFFF6C58E)
        val grown = (0.35f + time / 5f).coerceAtMost(1f)
        vines.forEachIndexed { index, vine ->
            // The lower one stands behind the names of those who passed the words on.
            val strength = if (index == 0) 1f else 0.45f
            val measure = PathMeasure().apply { setPath(vine, false) }
            path.reset()
            measure.getSegment(0f, measure.length * grown, path)
            drawPath(path, gold.copy(alpha = 0.75f * strength), style = Stroke(1.8f * unit, cap = StrokeCap.Round))
            repeat(LEAVES) { leaf ->
                val along = (leaf + 0.6f) / LEAVES
                val opened = ((grown - along) * 6f).coerceIn(0f, 1f)
                if (opened > 0f) {
                    val at = measure.getPosition(measure.length * along)
                    val way = measure.getTangent(measure.length * along)
                    val sway = 0.1f * sin(time * 0.7f + leaf + index)
                    val side = if (leaf % 2 == 0) 1f else -1f
                    leaf(
                        at,
                        atan2(way.y, way.x) + side * 0.9f + sway,
                        size.width * (0.07f - 0.035f * along) * opened,
                        (if (leaf % 3 == 0) Color(0xFFE79A84) else gold).copy(alpha = strength),
                    )
                }
            }
            if (grown > 0.94f) {
                blossom(
                    measure.getPosition(measure.length),
                    size.width * if (index == 0) 0.075f else 0.055f,
                    time + index,
                    strength,
                )
            }
        }
        // Petals that fall.
        repeat(16) { spot ->
            val fallen = (y(spot) + time * (0.022f + 0.02f * a(spot))) % 1f
            val at = Offset(size.width * (x(spot) + 0.05f * sin(time * 0.5f + b(spot) * 8f)), size.height * fallen)
            val alpha = 0.8f * sin(fallen * PI_F)
            leaf(at, time * 0.4f + b(spot) * 7f, size.width * 0.028f, Color(0xFFFFC2C2).copy(alpha = alpha))
        }
    }

    /** From two corners a stem that rolls itself up, as in the margins of old books. The rest belongs to the words. */
    private fun DrawScope.growVines() = vines.forEachIndexed { index, vine ->
        val isTop = index == 1
        val reach = size.width * if (isTop) 0.2f else 0.27f
        vine.reset()
        for (step in 0..STEPS * 2) {
            val along = step / (STEPS * 2f)
            // First out of the corner, then in a spiral around one place.
            val angle = PI_F * (1.1f + 2.9f * along)
            val wide = reach * (1.05f - 0.85f * along.pow(0.8f))
            val x = reach * 0.4f + wide * cos(angle)
            val y = reach * 0.42f + wide * sin(angle) * 1.05f
            val at = Offset(size.width - x, if (isTop) y else size.height - y)
            if (step == 0) vine.moveTo(at) else vine.lineTo(at)
        }
    }

    private fun DrawScope.leaf(at: Offset, angle: Float, long: Float, color: Color) {
        val way = Offset(cos(angle), sin(angle))
        val side = Offset(-way.y, way.x)
        val tip = at + way * long
        val left = at + way * (long * 0.45f) + side * (long * 0.34f)
        val right = at + way * (long * 0.45f) - side * (long * 0.34f)
        second.reset()
        second.moveTo(at)
        second.quadraticTo(left.x, left.y, tip.x, tip.y)
        second.quadraticTo(right.x, right.y, at.x, at.y)
        drawPath(second, color)
    }

    private fun DrawScope.blossom(at: Offset, radius: Float, time: Float, strength: Float) {
        val outer = Color(0xFFD9657B).copy(alpha = 0.9f * strength)
        val inner = Color(0xFFFFB3A8).copy(alpha = 0.92f * strength)
        repeat(8) { leaf(at, PI_F / 4 * (it + 0.5f), radius * 1.55f, outer) }
        repeat(8) { leaf(at, PI_F / 4 * it + 0.08f * sin(time * 0.6f), radius * 1.25f, inner) }
        drawCircle(Color(0xFFFFE7B5).copy(alpha = strength), radius * 0.26f, at)
    }

    private companion object {
        const val SPOTS = 160
        const val STEPS = 36
        const val LEAVES = 17
        const val RIDGE = 120
        const val PI_F = PI.toFloat()
        val CREAM = Color(0xFFFFF8EA)
    }
}
