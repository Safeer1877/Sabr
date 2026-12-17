package app.sabr.ui.design

import android.provider.Settings
import android.view.HapticFeedbackConstants
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.ClipOp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.addOutline
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.isSpecified
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.changedToDownIgnoreConsumed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.sabr.ui.LocalGlass
import kotlinx.coroutines.launch

/** False when the user turned animations off in Android's accessibility or developer settings. */
@Composable
fun rememberMotionEnabled(): Boolean {
    val resolver = LocalContext.current.contentResolver
    return remember(resolver) {
        Settings.Global.getFloat(resolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) != 0f
    }
}

/** A light tap the finger can feel. It follows the phone's own touch-feedback setting. */
@Composable
fun rememberTapFeedback(): () -> Unit {
    val view = LocalView.current
    return remember(view) {
        val tap: () -> Unit = { view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP) }
        tap
    }
}

/** The still aurora that every screen floats on: three soft pools of teal, dawn and sky light. */
@Composable
fun AuroraBackground(modifier: Modifier = Modifier, content: @Composable BoxScope.() -> Unit) {
    val glass = LocalGlass.current
    Box(
        modifier = modifier
            .fillMaxSize()
            .background(glass.base)
            .drawBehind {
                val reach = size.maxDimension
                pool(glass.auroraTeal, Offset(size.width * 0.05f, size.height * 0.06f), reach * 0.62f)
                pool(glass.auroraDawn, Offset(size.width * 1.0f, size.height * 0.38f), reach * 0.5f)
                pool(glass.auroraSky, Offset(size.width * 0.2f, size.height * 0.98f), reach * 0.6f)
            },
        content = content,
    )
}

private fun DrawScope.pool(color: Color, center: Offset, radius: Float) {
    drawRect(Brush.radialGradient(listOf(color, color.copy(alpha = 0f)), center = center, radius = radius))
}

/** How far a pressed surface sinks: a little smaller, as if the finger pushed it into the page. */
@Composable
fun rememberPressScale(interaction: MutableInteractionSource, pressedScale: Float = 0.97f): State<Float> {
    val pressed by interaction.collectIsPressedAsState()
    return animateFloatAsState(
        targetValue = if (pressed) pressedScale else 1f,
        animationSpec = spring(dampingRatio = 0.5f, stiffness = 700f),
        label = "pressDepth",
    )
}

fun Modifier.pressDepth(scale: State<Float>): Modifier = graphicsLayer {
    scaleX = scale.value
    scaleY = scale.value
}

/**
 * A soft shadow drawn only outside [shape], so it never greys out the frosted glass above it.
 * It is stacked from a few fading outlines, which works the same on every Android version.
 */
fun Modifier.softShadow(shape: Shape, color: Color, depth: Dp = 14.dp): Modifier = drawBehind {
    val outline = shape.createOutline(size, layoutDirection, this)
    val cutout = Path().apply { addOutline(outline) }
    val spread = depth.toPx()
    clipPath(cutout, ClipOp.Difference) {
        for (layer in 1..SHADOW_LAYERS) {
            val fraction = layer / SHADOW_LAYERS.toFloat()
            val grow = spread * fraction
            val layerOutline = shape.createOutline(
                Size(size.width + grow * 2, size.height + grow * 2),
                layoutDirection,
                this,
            )
            translate(left = -grow, top = -grow + spread * 0.45f) {
                drawPath(
                    Path().apply { addOutline(layerOutline) },
                    color.copy(alpha = color.alpha * (1f - fraction) / SHADOW_LAYERS * 2.2f),
                )
            }
        }
    }
}

/**
 * Frosted glass: a translucent fill with a soft sheen, a rim that is bright at the top and dark
 * at the bottom, and a shadow underneath. With [onClick] it ripples, sinks when pressed and gives
 * a light tap of feedback.
 */
@Composable
fun GlassSurface(
    modifier: Modifier = Modifier,
    shape: Shape = MaterialTheme.shapes.large,
    strong: Boolean = false,
    tint: Color = Color.Unspecified,
    shadow: Boolean = true,
    onClick: (() -> Unit)? = null,
    onClickLabel: String? = null,
    role: Role = Role.Button,
    content: @Composable BoxScope.() -> Unit,
) {
    val glass = LocalGlass.current
    val interaction = remember { MutableInteractionSource() }
    val pressScale = rememberPressScale(interaction)
    val feedback = rememberTapFeedback()
    val fill = when {
        tint.isSpecified -> tint
        strong -> glass.glassFillStrong
        else -> glass.glassFill
    }
    Box(
        modifier = modifier
            .then(if (onClick != null) Modifier.pressDepth(pressScale) else Modifier)
            .then(if (shadow) Modifier.softShadow(shape, glass.shadow) else Modifier)
            .clip(shape)
            .background(fill)
            .drawBehind {
                drawRect(Brush.verticalGradient(0f to glass.sheen, 0.55f to Color.Transparent))
            }
            .border(
                width = 1.dp,
                brush = Brush.linearGradient(
                    0f to glass.rimLight,
                    0.45f to glass.rimLight.copy(alpha = glass.rimLight.alpha * 0.25f),
                    1f to glass.rimDark,
                    start = Offset.Zero,
                    end = Offset(0f, Float.POSITIVE_INFINITY),
                ),
                shape = shape,
            )
            .then(
                if (onClick != null) {
                    Modifier.clickable(
                        interactionSource = interaction,
                        indication = ripple(color = MaterialTheme.colorScheme.primary),
                        role = role,
                        onClickLabel = onClickLabel,
                    ) {
                        feedback()
                        onClick()
                    }
                } else {
                    Modifier
                },
            ),
        content = content,
    )
}

private class Glow(val center: Offset, val progress: Animatable<Float, AnimationVector1D>)

private fun newGlow(center: Offset) = Glow(center, Animatable(0f))

/**
 * A ring of light that spreads from wherever a finger lands, on every screen. It only watches
 * touches and never consumes them, so every button underneath still gets its tap.
 */
@Composable
fun TouchGlowLayer(modifier: Modifier = Modifier, content: @Composable BoxScope.() -> Unit) {
    val glass = LocalGlass.current
    val motion = rememberMotionEnabled()
    val glows = remember { mutableStateListOf<Glow>() }
    val scope = rememberCoroutineScope()
    Box(
        modifier = modifier
            .fillMaxSize()
            .pointerInput(motion) {
                if (!motion) return@pointerInput
                awaitPointerEventScope {
                    while (true) {
                        val event = awaitPointerEvent(PointerEventPass.Initial)
                        event.changes.filter { it.changedToDownIgnoreConsumed() }.forEach { change ->
                            val glow = newGlow(change.position)
                            glows += glow
                            scope.launch {
                                glow.progress.animateTo(1f, tween(GLOW_MILLIS, easing = FastOutSlowInEasing))
                                glows.remove(glow)
                            }
                        }
                    }
                }
            }
            .drawWithContent {
                drawContent()
                val maxRadius = GLOW_RADIUS.dp.toPx()
                glows.forEach { glow ->
                    val progress = glow.progress.value
                    val fade = 1f - progress
                    val radius = maxRadius * (0.12f + 0.88f * progress)
                    drawCircle(
                        brush = Brush.radialGradient(
                            listOf(glass.touchGlow.copy(alpha = 0.16f * fade), Color.Transparent),
                            center = glow.center,
                            radius = radius,
                        ),
                        radius = radius,
                        center = glow.center,
                    )
                    drawCircle(
                        color = glass.touchGlow.copy(alpha = 0.38f * fade),
                        radius = radius,
                        center = glow.center,
                        style = Stroke(width = (1.5f + 2.5f * fade).dp.toPx()),
                    )
                }
            },
        content = content,
    )
}

private const val SHADOW_LAYERS = 5
private const val GLOW_MILLIS = 650
private const val GLOW_RADIUS = 120
