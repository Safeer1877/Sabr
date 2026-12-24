package app.sabr.core.window

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.cos

/** A weight on a spring: it moves to [target] with a little life, and comes to rest. */
internal class Spring(start: Float, private val stiffness: Float, private val damping: Float) {
    var value = start
        private set
    var target = start
    private var speed = 0f

    val isResting: Boolean get() = abs(target - value) < REST && abs(speed) < REST

    fun push(amount: Float) {
        speed += amount
    }

    fun step(seconds: Float) {
        val parts = ceil(seconds / STEP).toInt().coerceAtLeast(1)
        repeat(parts) {
            speed += ((target - value) * stiffness - speed * damping) * seconds / parts
            value += speed * seconds / parts
        }
        if (isResting) settle()
    }

    fun settle() {
        value = target
        speed = 0f
    }

    private companion object {
        const val STEP = 0.008f
        const val REST = 0.0008f
    }
}

/** A line of digits. A digit that changes rolls over like the wheel of a counter. */
internal class Wheels {
    class Wheel(var shown: Char, var before: Char?, var progress: Float, var wait: Float) {
        /** 0 while the old digit still faces front, 1 when the new one does; it swings a little past. */
        val turn: Float
            get() = if (progress >= 1f) 1f else 1f - (1f - progress).let { it * it * it } * cos(progress * SWING)
    }

    var all: List<Wheel> = emptyList()
        private set
    private var text = ""

    val isResting: Boolean get() = all.all { it.progress >= 1f }

    fun show(new: String, rolls: Boolean) {
        if (new == text) return
        val isFirst = text.isEmpty()
        val old = all.takeLast(new.length)
        text = new
        all = new.mapIndexed { index, digit ->
            val wheel = old.getOrNull(index - (new.length - old.size))
            when {
                !rolls || isFirst || wheel == null -> Wheel(digit, null, 1f, 0f)
                wheel.shown == digit -> wheel
                else -> Wheel(digit, wheel.shown, 0f, (new.length - 1 - index) * STAGGER)
            }
        }
    }

    fun step(seconds: Float) = all.filter { it.progress < 1f }.forEach {
        if (it.wait > 0f) it.wait -= seconds else it.progress = (it.progress + seconds / ROLL_SECONDS).coerceAtMost(1f)
    }

    private companion object {
        const val STAGGER = 0.09f
        const val ROLL_SECONDS = 0.75f
        const val SWING = 5.5f
    }
}

internal const val TURN = (2 * PI).toFloat()

internal fun mix(a: Float, b: Float, amount: Float): Float = a + (b - a) * amount

@Suppress("MagicNumber") // 3x² - 2x³, the usual soft start and end.
internal fun smooth(amount: Float): Float = amount.coerceIn(0f, 1f).let { it * it * (3f - 2f * it) }
