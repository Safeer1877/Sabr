package app.sabr.core.window

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import kotlin.math.sqrt

class WindowMotionTest {

    private val shapes = Shapes.read(File("../app/src/main/assets/window/shapes.bin").readBytes())

    @Test
    fun `every digit the app can show is in the shapes file`() {
        val digits = ('0'..'9') + ('\u0660'..'\u0669') + "\u06F4\u06F5\u06F6\u06F7".toList() + ':'
        digits.forEach { digit ->
            val shape = shapes[digit.toString()]
            assertTrue("No shape for '$digit'", shape != null && shape.width > 0)
        }
    }

    @Test
    fun `every subject comes to rest, so that nothing is drawn while nothing moves`() {
        val subjects = listOf(
            Subject.Places,
            Subject.Nothing,
            Subject.Number("6:59"),
            Subject.Word,
            Subject.Arches,
            Subject.Needle(0.2f, isFacing = false),
            Subject.Doorway,
            Subject.Moon,
        )
        subjects.forEach { subject ->
            val motion = WindowMotion(shapes)
            motion.run(Scene(Light.FAJR, subject = subject, day = "23", stars = 23, layers = listOf(true, false)))
            assertFalse("$subject never rests", motion.isMoving)
        }
    }

    @Test
    fun `a change of light, day or page starts the drawing again, and it rests again`() {
        val first = Scene(Light.FAJR, day = "9", stars = 9, spins = 0)
        val changes = listOf(
            first.copy(light = Light.ASR),
            first.copy(day = "10"),
            first.copy(isOn = false),
            first.copy(spins = 1),
            first.copy(isLookOpen = true),
            first.copy(subject = Subject.Nothing),
            first.copy(held = 0.5f),
        )
        changes.forEach { change ->
            val motion = WindowMotion(shapes).apply { run(first) }
            motion.step(change, WIDTH, HEIGHT, FRAME, 0)
            assertTrue("$change does not move", motion.isMoving)
            motion.run(change)
            assertFalse("$change never rests", motion.isMoving)
        }
    }

    @Test
    fun `the string of beads stays in the room that a page leaves for it`() {
        for (room in listOf(180f, 220f, 300f)) {
            val place = ScenePlace(page = 4f, stage = room, top = 34f)
            val scene = Scene(
                Light.FAJR,
                subject = Subject.Places,
                beads = "12",
                beadSteps = 12,
                beadsLit = 12,
                place = place,
            )
            val pose = WindowMotion(shapes).apply { run(scene) }.step(scene, WIDTH, HEIGHT, FRAME, 0)
            // The fourteenth number of a matrix is how far down it moves, and the first three are its size.
            val tops = pose.solids.filter { it.shape == "bead" }.map { bead ->
                val at = bead.model
                at[13] - sqrt(at[0] * at[0] + at[1] * at[1] + at[2] * at[2])
            }
            assertEquals(33, tops.size)
            assertTrue("The beads reach ${tops.min()} in $room", tops.min() >= place.top)
        }
    }

    @Test
    fun `breathing keeps moving, but not where the user turned animations off`() {
        val breath = Scene(Light.ISHA, subject = Subject.Breath(0))
        assertTrue(WindowMotion(shapes).apply { run(breath) }.isMoving)

        val still = WindowMotion(shapes)
        still.step(breath.copy(moves = false), WIDTH, HEIGHT, FRAME, 0)
        assertFalse(still.isMoving)
    }

    @Test
    fun `one frame is enough for any change where animations are off`() {
        val scene = Scene(Light.FAJR, day = "9", moves = false)
        val motion = WindowMotion(shapes)
        motion.step(scene, WIDTH, HEIGHT, FRAME, 0)
        motion.step(
            scene.copy(light = Light.WARD, day = "10", subject = Subject.Number("0:42")),
            WIDTH,
            HEIGHT,
            FRAME,
            0,
        )
        assertFalse(motion.isMoving)
    }

    @Test
    fun `the breath is four seconds in, one held and six out`() {
        fun at(seconds: Double) = Breathing.step((seconds * 1_000_000_000).toLong())
        assertEquals(Breathing.Step.IN, at(0.0))
        assertEquals(Breathing.Step.IN, at(3.9))
        assertEquals(Breathing.Step.HOLD, at(4.5))
        assertEquals(Breathing.Step.OUT, at(5.1))
        assertEquals(Breathing.Step.OUT, at(10.9))
        assertEquals(Breathing.Step.IN, at(11.1))
    }

    @Test
    fun `digits roll only where they changed`() {
        val wheels = Wheels().apply { show("119", rolls = true) }
        assertTrue(wheels.isResting)
        wheels.show("120", rolls = true)
        assertEquals(listOf(false, true, true), wheels.all.map { it.progress < 1f })
        repeat(200) { wheels.step(FRAME) }
        assertTrue(wheels.isResting)
        assertEquals("120", wheels.all.joinToString("") { it.shown.toString() })
    }

    /** Ten seconds, which is longer than anything should take to settle. */
    private fun WindowMotion.run(scene: Scene) = repeat(600) { step(scene, WIDTH, HEIGHT, FRAME, it * 16_666_667L) }

    private companion object {
        const val WIDTH = 400f
        const val HEIGHT = 860f
        const val FRAME = 1 / 60f
    }
}
