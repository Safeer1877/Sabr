package app.sabr.core.window

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import kotlin.math.sqrt

class WaterTest {

    private val shapes = Shapes.read(File("../app/src/main/assets/window/shapes.bin").readBytes())

    @Test
    fun `old drops die away and no more than the shaders can read are kept`() {
        var drops = emptyList<Drop>()
        repeat(30) { drops = Water.fall(drops, Drop(1f, 2f, it * 100 * MILLI, 1f)) }
        assertEquals(Water.MOST, drops.size)
        assertEquals(2_900 * MILLI, drops.last().atNanos)
        assertTrue(Water.alive(drops, 6_000 * MILLI).isEmpty())
    }

    @Test
    fun `the shaders get place, age and weight, and zeros where there is no drop`() {
        val numbers = Water.numbers(listOf(Drop(10f, 20f, 0, 0.5f)), 1_500 * MILLI)
        assertEquals(listOf(10f, 20f, 1.5f, 0.5f), numbers.take(4))
        assertTrue(numbers.drop(4).all { it == 0f })
    }

    @Test
    fun `the window moves while there are rings, and rests once they are gone`() {
        val motion = WindowMotion(shapes)
        val scene = Scene(day = "7", stars = 7, drops = listOf(Drop(200f, 700f, 0, 1f)))
        repeat(600) { motion.step(scene, 411f, 891f, 0.05f, 1_000 * MILLI) }
        assertTrue(motion.isMoving)
        motion.step(scene, 411f, 891f, 0.05f, 3_000 * MILLI)
        assertFalse(motion.isMoving)
    }

    @Test
    fun `a fine shape has no long edge and no seam that was not there before`() {
        shapes.forEach { (name, shape) ->
            val solid = shape.solid()
            val fine = solid.fine(LONGEST)
            assertTrue(
                "$name has a long edge",
                fine.edges().keys.all { (a, b) -> fine.distance(a, b) <= LONGEST + 0.01 },
            )
            // A shape may have a seam of its own, such as where two outlines touch. It must stay as long as it was.
            assertEquals("$name is torn", solid.seam(), fine.seam(), 0.5)
        }
    }

    /** Every edge is walked once each way by the two triangles beside it, so what is left over is a seam. */
    private fun Mesh.edges(): Map<Pair<Int, Int>, Int> {
        val edges = HashMap<Pair<Int, Int>, Int>()
        triangles.map { it.toInt() and 0xFFFF }.chunked(3).forEach { (a, b, c) ->
            for ((from, to) in listOf(a to b, b to c, c to a)) {
                edges.merge(minOf(from, to) to maxOf(from, to), if (from < to) 1 else -1, Int::plus)
            }
        }
        return edges
    }

    private fun Mesh.seam(): Double = edges().filterValues { it != 0 }.keys.sumOf { (a, b) -> distance(a, b) }

    private fun Mesh.distance(a: Int, b: Int): Double =
        sqrt((0..2).sumOf { ((corners[a * 6 + it] - corners[b * 6 + it]).toDouble()).let { side -> side * side } })

    private companion object {
        const val MILLI = 1_000_000L
        const val LONGEST = 70f
    }
}
