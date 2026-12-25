package app.sabr.ui.design

import android.content.Context
import android.media.AudioAttributes
import android.os.Build
import android.os.SystemClock
import android.os.VibrationAttributes
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.provider.Settings
import androidx.annotation.RequiresApi
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.core.content.edit
import androidx.core.content.getSystemService
import app.sabr.core.touch.Knock
import app.sabr.core.touch.Pulse
import app.sabr.core.touch.TouchStrength

/**
 * Lets the finger feel what happens on the glass. It uses the phone's finer knocks where the phone has
 * them, and short vibrations of the same rhythm where not. The phone's own setting for touch feedback
 * always has the last word.
 */
@Stable
class Touch(context: Context?) {
    private val app = context?.applicationContext
    private val prefs = app?.getSharedPreferences(FILE, Context.MODE_PRIVATE)
    private val vibrator = app?.vibrator()?.takeIf { it.hasVibrator() }
    private val hasKnocks = vibrator != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && knowsKnocks(vibrator)
    private var lastAt = 0L

    val isThere: Boolean get() = vibrator != null

    var strength by mutableStateOf(
        TouchStrength.entries.find { it.name == prefs?.getString(KEY, null) } ?: TouchStrength.FULL,
    )
        private set

    fun choose(next: TouchStrength) {
        strength = next
        prefs?.edit { putString(KEY, next.name) }
    }

    fun play(feeling: List<Pulse>) {
        if (feeling.isEmpty()) return
        val motor = vibrator ?: return
        val now = SystemClock.uptimeMillis()
        if (strength == TouchStrength.OFF || now - lastAt < LEAST_GAP || !isAllowed()) return
        lastAt = now
        val effect = when {
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && hasKnocks -> knocks(feeling)
            motor.hasAmplitudeControl() -> buzzes(feeling)
            // A motor that knows only on and off would growl at every word.
            feeling.all { it.knock == Knock.GRAIN } -> return
            else -> VibrationEffect.createOneShot(SHORTEST, VibrationEffect.DEFAULT_AMPLITUDE)
        }
        runCatching { motor.start(effect) }
    }

    fun stop() {
        runCatching { vibrator?.cancel() }
    }

    /** From Android 13 on the system itself drops touch feedback that the user does not want. */
    @Suppress("DEPRECATION")
    private fun isAllowed(): Boolean = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU ||
        Settings.System.getInt(app?.contentResolver, Settings.System.HAPTIC_FEEDBACK_ENABLED, 1) != 0

    @RequiresApi(Build.VERSION_CODES.S)
    private fun knocks(feeling: List<Pulse>): VibrationEffect =
        feeling.fold(VibrationEffect.startComposition()) { all, pulse ->
            val scale = (pulse.strength * strength.share).coerceIn(LEAST, 1f)
            all.addPrimitive(pulse.knock.primitive(), scale, pulse.after)
        }.compose()

    private fun buzzes(feeling: List<Pulse>): VibrationEffect {
        val times = feeling.flatMap { listOf(it.after.toLong(), it.knock.millis) }
        val strengths = feeling.flatMap {
            listOf(0, (it.strength * strength.share * MOST_AMPLITUDE).toInt().coerceIn(1, MOST_AMPLITUDE))
        }
        return VibrationEffect.createWaveform(times.toLongArray(), strengths.toIntArray(), -1)
    }

    private fun Vibrator.start(effect: VibrationEffect) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            vibrate(effect, VibrationAttributes.createForUsage(VibrationAttributes.USAGE_TOUCH))
        } else {
            @Suppress("DEPRECATION")
            vibrate(
                effect,
                AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ASSISTANCE_SONIFICATION).build(),
            )
        }
    }

    private companion object {
        const val FILE = "sabr_touch"
        const val KEY = "strength"

        /** Knocks that follow each other faster than this melt into a buzz. */
        const val LEAST_GAP = 24L
        const val LEAST = 0.05f
        const val SHORTEST = 12L
        const val MOST_AMPLITUDE = 255

        fun Context.vibrator(): Vibrator? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            getSystemService<VibratorManager>()?.defaultVibrator
        } else {
            getSystemService<Vibrator>()
        }

        @RequiresApi(Build.VERSION_CODES.S)
        fun knowsKnocks(vibrator: Vibrator): Boolean =
            Knock.entries.all { vibrator.areAllPrimitivesSupported(it.primitive()) }

        @RequiresApi(Build.VERSION_CODES.S)
        fun Knock.primitive(): Int = when (this) {
            Knock.GRAIN -> VibrationEffect.Composition.PRIMITIVE_LOW_TICK
            Knock.TICK -> VibrationEffect.Composition.PRIMITIVE_TICK
            Knock.CLICK -> VibrationEffect.Composition.PRIMITIVE_CLICK
            Knock.THUD -> VibrationEffect.Composition.PRIMITIVE_THUD
            Knock.RISE -> VibrationEffect.Composition.PRIMITIVE_QUICK_RISE
        }
    }
}

/** How long a plain motor has to run for it. */
@Suppress("MagicNumber")
private val Knock.millis: Long
    get() = when (this) {
        Knock.GRAIN -> 6
        Knock.TICK -> 9
        Knock.CLICK -> 14
        Knock.THUD -> 26
        Knock.RISE -> 60
    }

/** Nothing is felt where nobody provides a [Touch], as in the tests that draw the screens. */
val LocalTouch = staticCompositionLocalOf { Touch(null) }
