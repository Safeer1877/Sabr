package app.sabr.ui.window

import android.os.Build
import android.view.RoundedCorner
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.LifecycleResumeEffect
import app.sabr.core.window.Scene
import app.sabr.core.window.Subject
import app.sabr.ui.Alexandria
import app.sabr.ui.LocalWindowColors
import app.sabr.ui.WindowColors
import app.sabr.ui.color
import app.sabr.ui.design.rememberMotionEnabled
import app.sabr.ui.screens.Tab

/**
 * The window every screen is seen through, with the screen's own content on top. [scene] is read
 * whenever something it depends on changes. Where the phone cannot draw in three dimensions, and in
 * pictures made without a phone, the same place is painted flat.
 */
@Composable
fun SabrWindow(
    stage: WindowStage,
    scene: () -> Scene,
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit,
) {
    var canDraw by remember { mutableStateOf(!isPreview()) }
    val moves = rememberMotionEnabled()
    val drifts = !rememberSavesPower()
    val corner = rememberCorner()
    val whole = remember(scene, moves, drifts, corner) {
        {
            scene().copy(moves = moves, drifts = drifts, corner = corner)
        }
    }
    FeelTilt(stage, isOn = canDraw && moves && drifts)
    CompositionLocalProvider(LocalWindowStage provides stage) {
        Box(modifier.fillMaxSize().leanToFinger(stage)) {
            if (canDraw && !LocalInspectionMode.current) {
                LiveWindow(whole, onFailed = { canDraw = false })
            } else {
                PaintedWindow(whole)
            }
            Box(Modifier.fillMaxSize().underWater(stage, moves), content = content)
        }
    }
}

@Composable
private fun LiveWindow(scene: () -> Scene, onFailed: () -> Unit) {
    var window by remember { mutableStateOf<WindowView?>(null) }
    var hasDrawn by remember { mutableStateOf(false) }
    AndroidView(
        factory = { context ->
            WindowView(context, scene(), onFailed, onFirstFrame = { hasDrawn = true }).also { window = it }
        },
        modifier = Modifier.fillMaxSize(),
    )
    // The same sky lies over the window until its first picture is ready, so nothing flashes.
    AnimatedVisibility(visible = !hasDrawn, enter = EnterTransition.None, exit = fadeOut(tween(COVER_MILLIS))) {
        PaintedWindow({ scene().copy(subject = Subject.Nothing) })
    }
    val view = window ?: return
    LaunchedEffect(view, scene) { snapshotFlow(scene).collect { view.scene = it } }
    LifecycleResumeEffect(view) {
        view.onResume()
        onPauseOrDispose { view.onPause() }
    }
}

/** Robolectric draws the screens for a person to look at, but has no graphics chip. */
private fun isPreview(): Boolean = Build.FINGERPRINT == "robolectric"

/** How round the phone's own corners are, so the light runs along them. Android tells since version 12. */
@Composable
private fun rememberCorner(): Float {
    val view = LocalView.current
    val density = LocalDensity.current.density
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return USUAL_CORNER
    val radius = view.rootWindowInsets?.getRoundedCorner(RoundedCorner.POSITION_TOP_LEFT)?.radius ?: return USUAL_CORNER
    return (radius / density).coerceAtLeast(LEAST_CORNER)
}

/** The same sky and light without the third dimension. */
@Composable
private fun PaintedWindow(scene: () -> Scene) {
    val colors = LocalWindowColors.current
    val measurer = rememberTextMeasurer()
    Canvas(Modifier.fillMaxSize()) { paintWindow(scene(), colors, measurer) }
}

@Suppress("MagicNumber") // The places and sizes of the drawn window, by eye.
private fun DrawScope.paintWindow(scene: Scene, colors: WindowColors, measurer: TextMeasurer) {
    val light = scene.light.colors
    drawRect(
        Brush.verticalGradient(0f to light.skyTop.color, 0.55f to light.skyMiddle.color, 1f to light.skyBottom.color),
    )
    glow(Offset(size.width * 0.12f, size.height * 0.3f), size.width, light.cloudOne.color.copy(alpha = 0.5f))
    glow(Offset(size.width * 0.9f, size.height * 0.62f), size.width, light.cloudTwo.color.copy(alpha = 0.4f))
    val centre = Offset(size.width / 2, (scene.place.middle - scene.place.scroll * 0.55f) * density)
    val shown = (1f - scene.place.scroll / (scene.place.stage * 0.62f)).coerceIn(0f, 1f)
    val strength = if (scene.subject is Subject.Nothing) 0.15f else 0.85f
    if (scene.isOn) glow(centre, size.width * 0.5f, light.light.color.copy(alpha = strength * shown))
    val text = when (val subject = scene.subject) {
        is Subject.Places -> listOf(
            scene.day,
            scene.sun?.time.orEmpty(),
            "",
            "",
            scene.beads,
        )[scene.place.page.toInt().coerceIn(0, 4)]
        is Subject.Number -> subject.text
        else -> ""
    }
    if (scene.subject is Subject.Places && scene.place.page.toInt() == Tab.QURAN.ordinal) {
        val leaf = 6.5.dp.toPx()
        withTransform({
            translate(centre.x, centre.y)
            scale(leaf, leaf, Offset.Zero)
            translate(-12f, -14f)
        }) { drawPath(PathParser().parsePathString(Tab.QURAN.silhouette).toPath(), colors.solid, alpha = shown) }
    }
    if (text.isNotEmpty()) number(text, centre, colors.solid.copy(alpha = shown), measurer)
}

@Suppress("MagicNumber") // How the light falls off, by eye.
private fun DrawScope.glow(centre: Offset, radius: Float, color: Color) = scale(1f, GLOW_HEIGHT, centre) {
    drawCircle(
        Brush.radialGradient(
            0f to color,
            0.4f to color.copy(alpha = color.alpha * 0.45f),
            0.7f to color.copy(alpha = color.alpha * 0.12f),
            1f to color.copy(alpha = 0f),
            center = centre,
            radius = radius,
        ),
        radius,
        centre,
    )
}

private fun DrawScope.number(text: String, centre: Offset, color: Color, measurer: TextMeasurer) {
    val style =
        TextStyle(color = color, fontFamily = Alexandria, fontWeight = FontWeight.Black, fontSize = NUMBER_SIZE.sp)
    val laid = measurer.measure(text, style, softWrap = false, maxLines = 1)
    val fit = (size.width * NUMBER_WIDTH / laid.size.width).coerceAtMost(1f)
    scale(fit, centre) {
        drawText(laid, topLeft = centre - Offset(laid.size.width / 2f, laid.size.height / 2f))
    }
}

private const val COVER_MILLIS = 500
private const val USUAL_CORNER = 34f
private const val LEAST_CORNER = 14f
private const val GLOW_HEIGHT = 1.1f
private const val NUMBER_SIZE = 170
private const val NUMBER_WIDTH = 0.8f
