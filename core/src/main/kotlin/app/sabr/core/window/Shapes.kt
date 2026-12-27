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
    fun fine(longest: Float): Mesh = Refining(this, longest).run()
}

/**
 * Splits the triangles of a [solid] until no edge is longer than [longest]. A phone does this while someone waits
 * for the page, tens of thousands of times for one letter, so it works on plain numbers and makes no objects.
 */
private class Refining(solid: Mesh, private val longest: Float) {
    private var corners = solid.corners.copyOf(solid.corners.size * 2)
    private var written = solid.corners.size
    private var waiting = IntArray(solid.triangles.size * 2) {
        if (it < solid.triangles.size) solid.triangles[it].toInt() and Shape.UNSIGNED else 0
    }
    private var left = solid.triangles.size
    private var done = ShortArray(solid.triangles.size * 2)
    private var finished = 0
    private val middles = Middles()

    fun run(): Mesh {
        while (left > 0) {
            left -= Shape.TRIANGLE
            val a = waiting[left]
            val b = waiting[left + 1]
            val c = waiting[left + 2]
            split(a, b, c, middle(a, b), middle(b, c), middle(c, a))
        }
        check(written / Shape.CORNER <= Shape.UNSIGNED) { "Too fine to draw" }
        return Mesh(corners.copyOf(written), done.copyOf(finished))
    }

    /** The corner halfway between two others, or [NONE] where the edge is short enough. */
    private fun middle(a: Int, b: Int): Int {
        val from = a * Shape.CORNER
        val to = b * Shape.CORNER
        var length = 0.0
        for (i in 0 until SPACE) {
            val side = corners[from + i] - corners[to + i]
            length += (side * side).toDouble()
        }
        if (length <= longest * longest) return NONE
        val edge = minOf(a, b).toLong() shl Int.SIZE_BITS or maxOf(a, b).toLong()
        return middles.getOrPut(edge, written / Shape.CORNER) {
            if (written + Shape.CORNER > corners.size) corners = corners.copyOf(corners.size * 2)
            for (i in 0 until Shape.CORNER) corners[written++] = (corners[from + i] + corners[to + i]) / 2
        }
    }

    /** The parts of a triangle whose edges have the middles [ab], [bc] and [ca], where they are long. */
    @Suppress("LongParameterList") // Three corners, and the middle of each side.
    private fun split(a: Int, b: Int, c: Int, ab: Int, bc: Int, ca: Int) {
        when ((if (ab != NONE) AB else 0) or (if (bc != NONE) BC else 0) or (if (ca != NONE) CA else 0)) {
            AB or BC or CA -> {
                later(a, ab, ca)
                later(ab, b, bc)
                later(ca, bc, c)
                later(ab, bc, ca)
            }
            AB or BC -> {
                later(ab, b, bc)
                later(a, ab, bc)
                later(a, bc, c)
            }
            AB or CA -> {
                later(a, ab, ca)
                later(ab, b, c)
                later(ab, c, ca)
            }
            BC or CA -> {
                later(c, ca, bc)
                later(ca, a, b)
                later(ca, b, bc)
            }
            AB -> {
                later(a, ab, c)
                later(ab, b, c)
            }
            BC -> {
                later(a, b, bc)
                later(a, bc, c)
            }
            CA -> {
                later(a, b, ca)
                later(ca, b, c)
            }
            else -> finish(a, b, c)
        }
    }

    private fun later(a: Int, b: Int, c: Int) {
        if (left + Shape.TRIANGLE > waiting.size) waiting = waiting.copyOf(waiting.size * 2)
        waiting[left++] = a
        waiting[left++] = b
        waiting[left++] = c
    }

    private fun finish(a: Int, b: Int, c: Int) {
        if (finished + Shape.TRIANGLE > done.size) done = done.copyOf(done.size * 2)
        done[finished++] = a.toShort()
        done[finished++] = b.toShort()
        done[finished++] = c.toShort()
    }

    private companion object {
        const val SPACE = 3
        const val NONE = -1
        const val AB = 1
        const val BC = 2
        const val CA = 4
    }
}

/** Which corner lies in the middle of an edge. A table of plain numbers; an edge is never zero. */
private class Middles {
    private var edges = LongArray(FIRST_SIZE)
    private var corners = IntArray(FIRST_SIZE)
    private var count = 0

    /** The corner that is known for [edge]. If there is none, [make] makes it, and it is [next]. */
    inline fun getOrPut(edge: Long, next: Int, make: () -> Unit): Int {
        val known = place(edge)
        if (edges[known] == edge) return corners[known]
        make()
        put(known, edge, next)
        return next
    }

    /** Where [edge] is, or the free place where it belongs. */
    private fun place(edge: Long): Int {
        var at = (edge * SPREAD ushr HIGH_BITS).toInt() and edges.size - 1
        while (edges[at] != 0L && edges[at] != edge) at = at + 1 and edges.size - 1
        return at
    }

    private fun put(at: Int, edge: Long, corner: Int) {
        edges[at] = edge
        corners[at] = corner
        if (++count * 2 > edges.size) grow()
    }

    private fun grow() {
        val oldEdges = edges
        val oldCorners = corners
        edges = LongArray(oldEdges.size * 2)
        corners = IntArray(oldEdges.size * 2)
        oldEdges.forEachIndexed { index, edge ->
            if (edge == 0L) return@forEachIndexed
            val at = place(edge)
            edges[at] = edge
            corners[at] = oldCorners[index]
        }
    }

    private companion object {
        /** A power of two, like every size after it. */
        const val FIRST_SIZE = 4_096

        /** The golden ratio in 64 bits, which scatters numbers that lie close together. */
        const val SPREAD = -7_046_029_254_386_353_131L
        const val HIGH_BITS = 32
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
