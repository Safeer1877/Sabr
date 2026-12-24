package app.sabr.core.window

/** A drop that fell on the glass: where, in dp from the top left corner, when, and how heavy it was. */
data class Drop(val x: Float, val y: Float, val atNanos: Long, val weight: Float)

/**
 * The glass as still water. Every drop sends one group of rings outward, and the rings of many drops
 * run through each other. The window's own pictures and the words on top of it are bent by the same
 * numbers, written once more in each shader, so that all of it moves as one surface.
 */
object Water {
    /** As many drops as a shader looks at. */
    const val MOST = 8

    /** After this many seconds the rings of a drop have died away. */
    const val LIFE = 2.6f

    /** How often a finger that is held down lets a drop fall. */
    const val EVERY_MILLIS = 380L

    private const val NANOS = 1_000_000_000f
    private const val NUMBERS = 4

    /** A new list with [drop] on the water, without those that have died away. */
    fun fall(drops: List<Drop>, drop: Drop): List<Drop> = (alive(drops, drop.atNanos) + drop).takeLast(MOST)

    fun alive(drops: List<Drop>, nowNanos: Long): List<Drop> = drops.filter { age(it, nowNanos) < LIFE }

    /** What the shaders read: x, y, age in seconds and weight of every drop. A weight of 0 is no drop. */
    fun numbers(drops: List<Drop>, nowNanos: Long): FloatArray {
        val numbers = FloatArray(MOST * NUMBERS)
        alive(drops, nowNanos).takeLast(MOST).forEachIndexed { index, drop ->
            floatArrayOf(drop.x, drop.y, age(drop, nowNanos), drop.weight).copyInto(numbers, index * NUMBERS)
        }
        return numbers
    }

    /** A drop that is a little ahead of the clock of the frame has only just fallen. */
    private fun age(drop: Drop, nowNanos: Long): Float = ((nowNanos - drop.atNanos) / NANOS).coerceAtLeast(0f)
}
