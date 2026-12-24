package app.sabr.ui.design

import android.graphics.Bitmap
import android.os.Build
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
import androidx.compose.ui.draw.BlurredEdgeTreatment
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.ClipOp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.ImageShader
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathOperation
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.addOutline
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.changedToDownIgnoreConsumed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.sabr.ui.GlassColors
import app.sabr.ui.LocalGlass
import kotlinx.coroutines.launch
import kotlin.random.Random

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

/**
 * A fine, fixed grain, like anodised aluminium or frosted acrylic. It is generated once on the
 * phone from a fixed seed, so it never changes and needs no image file.
 */
private val grainBrush: ShaderBrush by lazy {
    val random = Random(GRAIN_SEED)
    val pixels = IntArray(GRAIN_SIZE * GRAIN_SIZE) {
        val level = random.nextInt(CHANNEL_LEVELS)
        OPAQUE or (level shl RED_SHIFT) or (level shl GREEN_SHIFT) or level
    }
    val bitmap = Bitmap.createBitmap(pixels, GRAIN_SIZE, GRAIN_SIZE, Bitmap.Config.ARGB_8888)
    ShaderBrush(ImageShader(bitmap.asImageBitmap(), TileMode.Repeated, TileMode.Repeated))
}

fun DrawScope.drawGrain(alpha: Float) {
    drawRect(grainBrush, alpha = alpha, blendMode = BlendMode.Overlay)
}

/** The stage: a spotlight from above the centre, falling off into the edges, with a fine grain. */
@Composable
fun StudioBackground(modifier: Modifier = Modifier, content: @Composable BoxScope.() -> Unit) {
    val glass = LocalGlass.current
    Box(
        modifier = modifier
            .fillMaxSize()
            .background(glass.stageEdge)
            .drawBehind {
                drawRect(
                    Brush.radialGradient(
                        0f to glass.stageCenter,
                        0.55f to glass.stageCenter.copy(alpha = 0.6f),
                        1f to glass.stageEdge.copy(alpha = 0f),
                        center = Offset(size.width / 2, size.height * 0.18f),
                        radius = size.maxDimension * 0.85f,
                    ),
                )
                drawGrain(glass.grainAlpha)
            },
        content = content,
    )
}

/** How far a control is pushed in, from 0 (resting) to 1 (pressed), on a snappy spring. */
@Composable
fun rememberPress(interaction: MutableInteractionSource): State<Float> {
    val pressed by interaction.collectIsPressedAsState()
    return animateFloatAsState(
        targetValue = if (pressed) 1f else 0f,
        animationSpec = spring(dampingRatio = 0.6f, stiffness = 900f),
        label = "press",
    )
}

/** A pressed control moves down a hair and shrinks a touch, like a weighted mechanical switch. */
fun Modifier.pressDepth(press: State<Float>): Modifier = graphicsLayer {
    val amount = press.value
    translationY = amount * PRESS_TRAVEL.dp.toPx()
    val scale = 1f - amount * PRESS_SHRINK
    scaleX = scale
    scaleY = scale
}

/**
 * The shadow every raised thing casts under the overhead light: a tight contact shadow that
 * anchors it and a wide, soft one that lifts it. Pressing tightens both. On glass the shadow is
 * kept outside the shape so it never muddies the frosting.
 */
fun Modifier.depthShadow(
    shape: Shape,
    glass: GlassColors,
    press: State<Float>? = null,
    outsideOnly: Boolean = false,
    lift: Float = 1f,
): Modifier = drawBehind {
    val pressed = press?.value ?: 0f
    val ambient = lift * (1f - pressed * PRESS_TIGHTEN)
    val shadows: DrawScope.(Path?) -> Unit = { hole ->
        softLayers(
            shape,
            glass.ambientShadow,
            SoftEdge(AMBIENT_DROP.dp.toPx() * ambient, AMBIENT_INSET.dp.toPx(), AMBIENT_BLUR.dp.toPx() * ambient),
            hole,
        )
        softLayers(
            shape,
            glass.contactShadow,
            SoftEdge(CONTACT_DROP.dp.toPx() * (1f - pressed / 2), 0f, CONTACT_BLUR.dp.toPx()),
            hole,
        )
    }
    if (outsideOnly) {
        val cutout = Path().apply { addOutline(shape.createOutline(size, layoutDirection, this@drawBehind)) }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            clipPath(cutout, ClipOp.Difference) { shadows(null) }
        } else {
            // Inside a layer that moves, such as a button's, Android 8 also cuts whatever is drawn with a
            // clip at the edges of the button. There the hole is taken out of each shadow layer instead.
            shadows(cutout)
        }
    } else {
        shadows(null)
    }
}

private class SoftEdge(val offsetY: Float, val inset: Float, val blur: Float)

private fun DrawScope.softLayers(shape: Shape, color: Color, edge: SoftEdge, hole: Path?) {
    for (layer in 1..SHADOW_LAYERS) {
        val fraction = layer / SHADOW_LAYERS.toFloat()
        val grow = -edge.inset + edge.blur * fraction
        val width = (size.width + grow * 2).coerceAtLeast(1f)
        val height = (size.height + grow * 2).coerceAtLeast(1f)
        val outline = shape.createOutline(Size(width, height), layoutDirection, this)
        val place = Offset((size.width - width) / 2, (size.height - height) / 2 + edge.offsetY)
        val shade = color.copy(alpha = color.alpha * (LAYER_FALLOFF - fraction) * LAYER_WEIGHT)
        if (hole == null) {
            translate(place.x, place.y) { drawOutline(outline, shade) }
        } else {
            val whole = Path().apply {
                addOutline(outline)
                translate(place)
            }
            drawPath(Path.combine(PathOperation.Difference, whole, hole), shade)
        }
    }
}

/**
 * The bevel inside every raised surface: a crisp highlight where the top edge catches the light,
 * and a shade along the bottom that gives it thickness.
 */
fun Modifier.bevel(
    shape: Shape,
    glass: GlassColors,
    rimTop: Color = glass.rimTop,
    rimBottom: Color = glass.rimBottom,
): Modifier = drawBehind {
    // Behind the content: a shade over it would dim the lowest line of text on every card.
    drawRect(Brush.verticalGradient(SHADE_START to Color.Transparent, 1f to glass.innerShade))
}.border(width = 1.dp, brush = Brush.verticalGradient(listOf(rimTop, rimBottom)), shape = shape)

/** Frosted glass: a translucent pane with a directional rim, grain, bevel and soft shadow. */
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
    val press = rememberPress(interaction)
    val feedback = rememberTapFeedback()
    val fill = when {
        tint != Color.Unspecified -> tint
        strong -> glass.glassFillStrong
        else -> glass.glassFill
    }
    val sheen = Color.White.copy(alpha = if (glass.isDark) 0.06f else 0.35f)
    Box(
        modifier = modifier
            .then(if (onClick != null) Modifier.pressDepth(press) else Modifier)
            .then(if (shadow) Modifier.depthShadow(shape, glass, press, outsideOnly = true, lift = 0.7f) else Modifier)
            .clip(shape)
            .background(fill)
            .drawBehind {
                drawRect(Brush.verticalGradient(0f to sheen, 0.5f to Color.Transparent))
                drawGrain(glass.grainAlpha)
            }
            .bevel(shape, glass)
            .then(
                if (onClick != null) {
                    Modifier.clickable(
                        interactionSource = interaction,
                        indication = ripple(color = MaterialTheme.colorScheme.onSurface),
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

/**
 * A machined part: solid graphite, lit from above, with grain, bevel and the full shadow stack.
 * Used for the controls the finger presses.
 */
fun Modifier.machined(shape: Shape, glass: GlassColors, press: State<Float>? = null): Modifier =
    depthShadow(shape, glass, press)
        .clip(shape)
        .background(Brush.verticalGradient(listOf(glass.machinedTop, glass.machinedBottom)))
        .drawBehind { drawGrain(glass.grainAlpha * 2) }
        .bevel(shape, glass, rimTop = Color.White.copy(alpha = 0.32f), rimBottom = Color.White.copy(alpha = 0.03f))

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

/** Fades scrolling content out softly at the top and bottom edges instead of cutting it off. */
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

private class Glow(val center: Offset, val progress: Animatable<Float, AnimationVector1D>)

private fun newGlow(center: Offset) = Glow(center, Animatable(0f))

/**
 * A faint ring of light that spreads from wherever a finger lands, on every screen. It only
 * watches touches and never consumes them, so every control underneath still gets its tap.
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
                    val radius = maxRadius * (0.1f + 0.9f * progress)
                    drawCircle(
                        brush = Brush.radialGradient(
                            listOf(glass.touchGlow.copy(alpha = 0.10f * fade), Color.Transparent),
                            center = glow.center,
                            radius = radius,
                        ),
                        radius = radius,
                        center = glow.center,
                    )
                    drawCircle(
                        color = glass.touchGlow.copy(alpha = 0.28f * fade),
                        radius = radius,
                        center = glow.center,
                        style = Stroke(width = (1f + 1.5f * fade).dp.toPx()),
                    )
                }
            },
        content = content,
    )
}

private const val SHADOW_LAYERS = 6
private const val LAYER_WEIGHT = 0.42f
private const val LAYER_FALLOFF = 1.15f
private const val AMBIENT_DROP = 22
private const val AMBIENT_INSET = 12
private const val AMBIENT_BLUR = 40
private const val CONTACT_DROP = 2
private const val CONTACT_BLUR = 4
private const val PRESS_TIGHTEN = 0.6f
private const val PRESS_TRAVEL = 1.5f
private const val PRESS_SHRINK = 0.015f
private const val SHADE_START = 0.6f
private const val RECEDE_SHRINK = 0.05f
private const val RECEDE_FADE = 0.4f
private const val RECEDE_BLUR = 6f
private const val HALF = 0.5f
private const val GLOW_MILLIS = 650
private const val GLOW_RADIUS = 110
private const val GRAIN_SIZE = 96
private const val GRAIN_SEED = 7
private const val CHANNEL_LEVELS = 256
private const val OPAQUE = -0x1000000
private const val RED_SHIFT = 16
private const val GREEN_SHIFT = 8
