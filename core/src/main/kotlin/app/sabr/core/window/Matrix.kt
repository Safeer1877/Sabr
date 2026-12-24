package app.sabr.core.window

import kotlin.math.cos
import kotlin.math.sin

/** Small 4 by 4 matrices, stored column by column as graphics chips expect them. */
internal object Matrix {
    private const val SIDE = 4
    private const val CELLS = 16
    private const val LAST = 12

    fun times(a: FloatArray, b: FloatArray): FloatArray = FloatArray(CELLS) { cell ->
        val row = cell % SIDE
        val column = cell - row
        (0 until SIDE).fold(0f) { sum, i -> sum + a[row + i * SIDE] * b[column + i] }
    }

    fun chain(vararg steps: FloatArray): FloatArray = steps.reduce(::times)

    fun move(x: Float, y: Float, z: Float = 0f): FloatArray = scale(1f).also {
        it[LAST] = x
        it[LAST + 1] = y
        it[LAST + 2] = z
    }

    fun scale(x: Float, y: Float = x, z: Float = x): FloatArray =
        floatArrayOf(x, 0f, 0f, 0f, 0f, y, 0f, 0f, 0f, 0f, z, 0f, 0f, 0f, 0f, 1f)

    fun turnX(angle: Float): FloatArray {
        val c = cos(angle)
        val s = sin(angle)
        return floatArrayOf(1f, 0f, 0f, 0f, 0f, c, s, 0f, 0f, -s, c, 0f, 0f, 0f, 0f, 1f)
    }

    fun turnY(angle: Float): FloatArray {
        val c = cos(angle)
        val s = sin(angle)
        return floatArrayOf(c, 0f, -s, 0f, 0f, 1f, 0f, 0f, s, 0f, c, 0f, 0f, 0f, 0f, 1f)
    }

    fun turnZ(angle: Float): FloatArray {
        val c = cos(angle)
        val s = sin(angle)
        return floatArrayOf(c, s, 0f, 0f, -s, c, 0f, 0f, 0f, 0f, 1f, 0f, 0f, 0f, 0f, 1f)
    }
}
