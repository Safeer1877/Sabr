package app.sabr.ui.screens

import android.hardware.GeomagneticField
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.content.getSystemService
import app.sabr.R
import app.sabr.core.prayer.City
import app.sabr.ui.LocalGlass
import app.sabr.ui.Spacing
import kotlin.math.abs
import kotlin.math.roundToInt

/** Points to the Ka'bah. The bearing is worked out from the city; the phone's compass turns the arrow. */
@Composable
fun QiblaScreen(city: City, qiblaDegrees: Double, onBack: () -> Unit) {
    val heading = rememberHeading(city)
    val glass = LocalGlass.current
    val ink = MaterialTheme.colorScheme.onSurfaceVariant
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
        Canvas(
            Modifier
                .padding(Spacing.lg)
                .size(DIAL.dp),
        ) { drawQibla(turn, ink, if (isFacing) glass.accent else glass.warning) }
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

@Suppress("MagicNumber")
private fun DrawScope.drawQibla(turn: Float, ink: Color, light: Color) {
    val radius = size.minDimension / 2
    drawCircle(ink.copy(alpha = 0.35f), radius = radius - 2.dp.toPx(), style = Stroke(2.dp.toPx()))
    drawLine(ink, Offset(center.x, 0f), Offset(center.x, 14.dp.toPx()), strokeWidth = 3.dp.toPx())
    rotate(turn) {
        val arrow = Path().apply {
            moveTo(center.x, center.y - radius * 0.78f)
            lineTo(center.x + radius * 0.24f, center.y + radius * 0.4f)
            lineTo(center.x, center.y + radius * 0.22f)
            lineTo(center.x - radius * 0.24f, center.y + radius * 0.4f)
            close()
        }
        drawPath(arrow, light)
    }
}

private const val DIAL = 260
private const val FACING_DEGREES = 5f
private const val HALF_TURN = 180f
private const val FULL_TURN = 360f
private const val MATRIX = 9
private const val AXES = 3
private const val ROTATION_VALUES = 4
