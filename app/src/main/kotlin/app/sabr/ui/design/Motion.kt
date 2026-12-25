package app.sabr.ui.design

import android.provider.Settings
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.BlurredEdgeTreatment
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.sabr.core.touch.Feelings
import app.sabr.core.touch.Pulse

/** False when the user turned animations off in Android's accessibility or developer settings. */
@Composable
fun rememberMotionEnabled(): Boolean {
    val resolver = LocalContext.current.contentResolver
    return remember(resolver) {
        Settings.Global.getFloat(resolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) != 0f
    }
}

/** A light tap the finger can feel. */
@Composable
fun rememberTapFeedback(): () -> Unit = rememberFeeling(Feelings.tap)

/** Lets the finger feel [feeling], as strongly as the user likes it. */
@Composable
fun rememberFeeling(feeling: List<Pulse>): () -> Unit {
    val touch = LocalTouch.current
    return remember(touch, feeling) { { touch.play(feeling) } }
}

/** How far a control is pushed in, from 0 (resting) to 1 (pressed). It springs back with a little life. */
@Composable
fun rememberPress(interaction: MutableInteractionSource): State<Float> {
    val pressed by interaction.collectIsPressedAsState()
    return animateFloatAsState(
        targetValue = if (pressed) 1f else 0f,
        animationSpec = spring(dampingRatio = 0.45f, stiffness = 700f),
        label = "press",
    )
}

/** A pressed control shrinks a touch under the finger. */
fun Modifier.pressDepth(press: State<Float>): Modifier = graphicsLayer {
    val scale = 1f - press.value * PRESS_SHRINK
    scaleX = scale
    scaleY = scale
}

/**
 * Camera focus: 0 is the sharp focal plane; towards 1 a thing recedes, blurring, shrinking a
 * little and fading. The blur itself needs Android 12; older phones get the fade and scale only.
 */
fun Modifier.focusDepth(amount: Float): Modifier = if (amount <= 0f) {
    this
} else {
    graphicsLayer {
        val scale = 1f - amount * RECEDE_SHRINK
        scaleX = scale
        scaleY = scale
        alpha = 1f - amount * RECEDE_FADE
    }.blur((amount * RECEDE_BLUR).dp, BlurredEdgeTreatment.Unbounded)
}

/** Lets a page melt away at its top and bottom edge instead of being cut off. */
fun Modifier.edgeFade(top: Dp = 24.dp, bottom: Dp = 40.dp): Modifier = graphicsLayer {
    compositingStrategy = CompositingStrategy.Offscreen
}.drawWithContent {
    drawContent()
    val height = size.height.coerceAtLeast(1f)
    drawRect(
        Brush.verticalGradient(
            0f to Color.Transparent,
            (top.toPx() / height).coerceIn(0f, HALF) to Color.Black,
            (1f - bottom.toPx() / height).coerceIn(HALF, 1f) to Color.Black,
            1f to Color.Transparent,
        ),
        blendMode = BlendMode.DstIn,
    )
}

private const val PRESS_SHRINK = 0.035f
private const val RECEDE_SHRINK = 0.05f
private const val RECEDE_FADE = 0.4f
private const val RECEDE_BLUR = 6f
private const val HALF = 0.5f

/**
 * A part of a page comes forward out of the glass as it is scrolled into view: from faint and a little
 * smaller to its full size, once it stands a [REVEALED_AT] of the screen above the bottom.
 */
@Composable
fun Modifier.comesForward(): Modifier {
    if (!rememberMotionEnabled()) return this
    val screen = LocalWindowInfo.current.containerSize.height
    var top by remember { mutableFloatStateOf(0f) }
    return onGloballyPositioned { top = it.positionInRoot().y }.graphicsLayer {
        val near = ((screen - top) / (screen * REVEALED_AT)).coerceIn(0f, 1f)
        val eased = near * near * (3 - 2 * near)
        alpha = eased
        scaleX = 1f - (1f - eased) * REVEAL_SHRINK
        scaleY = scaleX
        translationY = (1f - eased) * REVEAL_RISE.dp.toPx()
    }
}

private const val REVEALED_AT = 0.26f
private const val REVEAL_SHRINK = 0.14f
private const val REVEAL_RISE = 28
