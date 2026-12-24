package app.sabr.ui.screens

import android.hardware.GeomagneticField
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.core.content.getSystemService
import app.sabr.R
import app.sabr.core.prayer.City
import app.sabr.core.window.Subject
import app.sabr.ui.Spacing
import app.sabr.ui.window.LocalWindowStage
import app.sabr.ui.window.StageSpace
import kotlin.math.abs
import kotlin.math.roundToInt

/** Points to the Ka'bah. The bearing is worked out from the city; the phone's compass turns the arrow. */
@Composable
fun QiblaScreen(city: City, qiblaDegrees: Double, onBack: () -> Unit) {
    val heading = rememberHeading(city)
    val stage = LocalWindowStage.current
    DisposableEffect(stage) { onDispose { stage.needle = null } }
    BackHandler(onBack = onBack)
    ScreenColumn(horizontalAlignment = Alignment.CenterHorizontally) {
        ScreenHeader(stringResource(R.string.qibla_title), onBack)
        Text(
            stringResource(R.string.qibla_bearing, qiblaDegrees.roundToInt(), city.name),
            style = MaterialTheme.typography.titleMedium,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(horizontal = Spacing.lg),
        )
        if (heading == null) {
            Paragraph(stringResource(R.string.qibla_no_compass))
            return@ScreenColumn
        }
        val turn = (qiblaDegrees.toFloat() - heading + HALF_TURN).mod(FULL_TURN) - HALF_TURN
        val isFacing = abs(turn) <= FACING_DEGREES
        val haptics = LocalHapticFeedback.current
        LaunchedEffect(isFacing) { if (isFacing) haptics.performHapticFeedback(HapticFeedbackType.LongPress) }
        SideEffect { stage.needle = Subject.Needle(turn, isFacing) }
        StageSpace(share = NEEDLE_SHARE)
        Text(
            stringResource(
                when {
                    isFacing -> R.string.qibla_facing
                    turn > 0 -> R.string.qibla_turn_right
                    else -> R.string.qibla_turn_left
                },
            ),
            style = MaterialTheme.typography.headlineSmall,
        )
        Paragraph(stringResource(R.string.qibla_note))
    }
}

/** Where the top of the phone points, in degrees from true north. Null without a compass. */
@Composable
private fun rememberHeading(city: City): Float? {
    val context = LocalContext.current
    var heading by remember { mutableStateOf<Float?>(null) }
    DisposableEffect(city) {
        val sensors = context.getSystemService<SensorManager>()
        val declination = city.declination()
        val listener = object : SensorEventListener {
            private val matrix = FloatArray(MATRIX)
            private val orientation = FloatArray(AXES)

            override fun onSensorChanged(event: SensorEvent) {
                SensorManager.getRotationMatrixFromVector(matrix, event.values.copyOf(ROTATION_VALUES))
                SensorManager.getOrientation(matrix, orientation)
                heading = Math.toDegrees(orientation[0].toDouble()).toFloat() + declination
            }

            override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
        }
        sensors?.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR)
            ?.let { sensors.registerListener(listener, it, SensorManager.SENSOR_DELAY_UI) }
        onDispose { sensors?.unregisterListener(listener) }
    }
    return heading
}

/** How far the magnetic needle is from true north at the city. */
private fun City.declination(): Float =
    GeomagneticField(latitude.toFloat(), longitude.toFloat(), 0f, System.currentTimeMillis()).declination

/** The header above it already takes a part of the screen. */
private const val NEEDLE_SHARE = 0.4f
private const val FACING_DEGREES = 5f
private const val HALF_TURN = 180f
private const val FULL_TURN = 360f
private const val MATRIX = 9
private const val AXES = 3
private const val ROTATION_VALUES = 4
