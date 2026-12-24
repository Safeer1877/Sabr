package app.sabr.core.window

import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/** A solid, ready to draw: place and outward direction of every corner (6 numbers), and its triangles. */
class Mesh(val corners: FloatArray, val triangles: ShortArray) {

    /**
     * The same solid without an edge longer than [longest], so that a wave can run through it. Two
     * triangles that share an edge also share its new middle, so nothing tears.
     */
    fun fine(longest: Float): Mesh {
        val corners = corners.toMutableList()
        val middles = HashMap<Long, Int>()
        fun middle(a: Int, b: Int): Int? {
            val sides = (0 until SPACE).map { corners[a * Shape.CORNER + it] - corners[b * Shape.CORNER + it] }
            if (sides.sumOf { (it * it).toDouble() } <= longest * longest) return null
            return middles.getOrPut(minOf(a, b).toLong() shl Int.SIZE_BITS or maxOf(a, b).toLong()) {
                repeat(
                    Shape.CORNER,
                ) { corners += (corners[a * Shape.CORNER + it] + corners[b * Shape.CORNER + it]) / 2 }
                corners.size / Shape.CORNER - 1
            }
        }
        val waiting = ArrayDeque(triangles.map { it.toInt() and Shape.UNSIGNED }.chunked(Shape.TRIANGLE))
        val done = ArrayList<Short>()
        while (waiting.isNotEmpty()) {
            val (a, b, c) = waiting.removeLast()
            val parts = split(a, b, c, middle(a, b), middle(b, c), middle(c, a))
            if (parts.size == 1) parts[0].mapTo(done) { it.toShort() } else waiting += parts
        }
        check(corners.size / Shape.CORNER <= Shape.UNSIGNED) { "Too fine to draw" }
        return Mesh(corners.toFloatArray(), done.toShortArray())
    }

    /** The parts of a triangle whose edges have the middles [ab], [bc] and [ca], where they are long. */
    @Suppress("LongParameterList") // Three corners, and the middle of each side.
    private fun split(a: Int, b: Int, c: Int, ab: Int?, bc: Int?, ca: Int?): List<List<Int>> = when {
        ab != null && bc != null && ca != null ->
            listOf(listOf(a, ab, ca), listOf(ab, b, bc), listOf(ca, bc, c), listOf(ab, bc, ca))
        ab != null && bc != null -> listOf(listOf(ab, b, bc), listOf(a, ab, bc), listOf(a, bc, c))
        ab != null && ca != null -> listOf(listOf(a, ab, ca), listOf(ab, b, c), listOf(ab, c, ca))
        bc != null && ca != null -> listOf(listOf(c, ca, bc), listOf(ca, a, b), listOf(ca, b, bc))
        ab != null -> listOf(listOf(a, ab, c), listOf(ab, b, c))
        bc != null -> listOf(listOf(a, b, bc), listOf(a, bc, c))
        ca != null -> listOf(listOf(a, b, ca), listOf(ca, b, c))
        else -> listOf(listOf(a, b, c))
    }

    private companion object {
        const val SPACE = 3
    }
}

/** The flat outline a solid is made from. Units are thousandths of a letter's height. */
@Suppress("LongParameterList") // Exactly what the file holds, in its order.
class Shape internal constructor(
    private val bevel: Float,
    private val half: Float,
    val left: Float,
    val bottom: Float,
    val right: Float,
    val top: Float,
    private val contours: IntArray,
    /** x, y and the outward direction x, y of every point. */
    private val points: FloatArray,
    private val face: ShortArray,
) {
    val width: Float get() = right - left

    /** Sweeps a round edge along the outline, from the front face round to the back face. */
    fun solid(): Mesh {
        val rings = List(EDGE_STEPS + 1) { it * QUARTER / EDGE_STEPS }.let { front ->
            front.map { Ring(sin(it), cos(it), 1f) } + front.asReversed().map { Ring(sin(it), -cos(it), -1f) }
        }
        val count = points.size / POINT
        val corners = FloatArray(rings.size * count * CORNER)
        var at = 0
        for (ring in rings) {
            for (i in points.indices step POINT) {
                val nx = points[i + 2]
                val ny = points[i + 2 + 1]
                corners[at++] = points[i] + nx * bevel * ring.out
                corners[at++] = points[i + 1] + ny * bevel * ring.out
                corners[at++] = ring.side * (half - bevel) + ring.forward * bevel
                corners[at++] = nx * ring.out
                corners[at++] = ny * ring.out
                corners[at++] = ring.forward
            }
        }
        return Mesh(corners, edges(rings.size, count) + faces(back = (rings.size - 1) * count))
    }

    private fun edges(rings: Int, count: Int): ShortArray {
        val triangles = ShortArray((rings - 1) * count * QUAD)
        var at = 0
        for (ring in 0 until rings - 1) {
            var start = ring * count
            for (length in contours) {
                for (corner in 0 until length * QUAD) {
                    val side = corner % QUAD
                    val point = start + (corner / QUAD + ALONG[side]) % length
                    triangles[at++] = (point + OUTWARD[side] * count).toShort()
                }
                start += length
            }
        }
        return triangles
    }

    private fun faces(back: Int): ShortArray = face + ShortArray(face.size) {
        // The back face is seen from behind, so its triangles run the other way round.
        val mirrored = it - it % TRIANGLE + (TRIANGLE - it % TRIANGLE) % TRIANGLE
        (back + (face[mirrored].toInt() and UNSIGNED)).toShort()
    }

    private class Ring(val out: Float, val forward: Float, val side: Float)

    internal companion object {
        /** The two triangles between two points and the same two points one ring further. */
        private val ALONG = intArrayOf(0, 0, 1, 1, 0, 1)
        private val OUTWARD = intArrayOf(0, 1, 0, 0, 1, 1)

        const val POINT = 4
        const val CORNER = 6
        const val TRIANGLE = 3
        const val UNSIGNED = 0xFFFF
        private const val QUAD = 6
        private const val EDGE_STEPS = 9
        private const val QUARTER = (PI / 2).toFloat()
    }
}

/** Reads the file that scripts/window/shapes.py writes. */
object Shapes {
    private const val MAGIC = "SWS1"
    private const val TENTHS = 10f
    private const val TEN_THOUSANDTHS = 10_000f
    private const val BYTE = 0xFF

    fun read(bytes: ByteArray): Map<String, Shape> {
        val data = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
        require(data.text(MAGIC.length) == MAGIC) { "Not a file of shapes" }
        return List(data.short.toInt()) { data.text(data.get().toInt() and BYTE) to data.shape() }.toMap()
    }

    /** A round bead of radius one. */
    fun bead(): Mesh {
        val corners = ArrayList<Float>()
        val triangles = ArrayList<Short>()
        for (i in 0..BEAD_RINGS) {
            val down = (i * PI / BEAD_RINGS).toFloat()
            for (j in 0..BEAD_STEPS) {
                val round = (j * 2 * PI / BEAD_STEPS).toFloat()
                val place = listOf(sin(down) * cos(round), cos(down), sin(down) * sin(round))
                corners += place
                corners += place
            }
        }
        for (i in 0 until BEAD_RINGS) {
            for (j in 0 until BEAD_STEPS) {
                val here = i * (BEAD_STEPS + 1) + j
                val below = here + BEAD_STEPS + 1
                listOf(here, here + 1, below, here + 1, below + 1, below).mapTo(triangles) { it.toShort() }
            }
        }
        return Mesh(corners.toFloatArray(), triangles.toShortArray())
    }

    private fun ByteBuffer.shape(): Shape {
        val sizes = FloatArray(Shape.CORNER) { float }
        var next = 0
        fun size() = sizes[next++]
        val contours = IntArray(short.toInt()) { short.toInt() and Shape.UNSIGNED }
        val points =
            FloatArray(contours.sum() * Shape.POINT) { short / if (it % Shape.POINT < 2) TENTHS else TEN_THOUSANDTHS }
        return Shape(size(), size(), size(), size(), size(), size(), contours, points, ShortArray(int) { short })
    }

    private fun ByteBuffer.text(length: Int): String = String(ByteArray(length).also(::get))

    private const val BEAD_RINGS = 18
    private const val BEAD_STEPS = 24
}
