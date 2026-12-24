package app.sabr.ui.window

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.PowerManager
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.getSystemService
import androidx.lifecycle.compose.LifecycleResumeEffect

/** Feels how the phone leans, so the number turns with the hand like something real behind the glass. */
@Composable
fun FeelTilt(stage: WindowStage, isOn: Boolean) {
    val context = LocalContext.current
    LifecycleResumeEffect(isOn) {
        val sensors = context.getSystemService<SensorManager>()
        val listener = TiltListener { x, y ->
            stage.tiltX = x
            stage.tiltY = y
        }
        if (isOn) {
            sensors?.getDefaultSensor(Sensor.TYPE_GRAVITY)
                ?.let { sensors.registerListener(listener, it, SensorManager.SENSOR_DELAY_GAME) }
        }
        onPauseOrDispose {
            sensors?.unregisterListener(listener)
            stage.tiltX = 0f
            stage.tiltY = 0f
        }
    }
}

/** However the phone is held, that soon counts as straight; only a change from there tilts the number. */
private class TiltListener(private val onTilt: (Float, Float) -> Unit) : SensorEventListener {
    private var restX = Float.NaN
    private var restY = Float.NaN

    override fun onSensorChanged(event: SensorEvent) {
        val (x, y) = event.values
        if (restX.isNaN()) {
            restX = x
            restY = y
        }
        restX += (x - restX) * SETTLE
        restY += (y - restY) * SETTLE
        onTilt(-(x - restX).tilt(), (y - restY).tilt())
    }

    private fun Float.tilt() = (this / SensorManager.GRAVITY_EARTH * GAIN).coerceIn(-MOST, MOST)

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit

    private companion object {
        const val SETTLE = 0.006f
        const val GAIN = 1.5f
        const val MOST = 0.55f
    }
}

/** The number also leans towards a finger that moves over the glass. It only watches; every tap goes through. */
fun Modifier.leanToFinger(stage: WindowStage): Modifier = pointerInput(stage) {
    awaitEachGesture {
        awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
        do {
            val event = awaitPointerEvent(PointerEventPass.Initial)
            val finger = event.changes.first()
            stage.leanX = (finger.position.x / size.width - MIDDLE) * LEAN
            stage.leanY = (finger.position.y / size.height - MIDDLE) * LEAN
        } while (event.changes.any { it.pressed })
        stage.leanX = 0f
        stage.leanY = 0f
    }
}

/** True while the phone saves its battery; the air then stands still. */
@Composable
fun rememberSavesPower(): Boolean {
    val context = LocalContext.current
    var saves by remember { mutableStateOf(context.savesPower()) }
    LifecycleResumeEffect(Unit) {
        saves = context.savesPower()
        onPauseOrDispose { }
    }
    return saves
}

private fun Context.savesPower() = getSystemService<PowerManager>()?.isPowerSaveMode == true

private const val MIDDLE = 0.5f
private const val LEAN = 0.9f
