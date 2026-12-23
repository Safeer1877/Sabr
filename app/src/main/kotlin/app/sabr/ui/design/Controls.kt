package app.sabr.ui.design

import android.view.HapticFeedbackConstants
import android.view.View
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextFieldColors
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import app.sabr.ui.GlassColors
import app.sabr.ui.LocalGlass
import app.sabr.ui.Spacing
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/** The one strong action on a screen: a machined pill that sinks like a weighted key when pressed. */
@Composable
fun PrimaryButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true) {
    val glass = LocalGlass.current
    val interaction = remember { MutableInteractionSource() }
    val press = rememberPress(interaction)
    val feedback = rememberTapFeedback()
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .pressDepth(press)
            .then(
                if (enabled) {
                    Modifier.machined(CircleShape, glass, press)
                } else {
                    Modifier
                        .clip(CircleShape)
                        .background(glass.glassFill)
                        .bevel(CircleShape, glass)
                },
            )
            .clickable(
                interactionSource = interaction,
                indication = ripple(color = glass.onMachined),
                enabled = enabled,
                role = Role.Button,
            ) {
                feedback()
                onClick()
            }
            .heightIn(min = BUTTON_HEIGHT.dp)
            .padding(horizontal = Spacing.lg, vertical = Spacing.md),
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.titleMedium,
            color = if (enabled) glass.onMachined else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.4f),
            textAlign = TextAlign.Center,
        )
    }
}

/** A secondary action on frosted glass. */
@Composable
fun GlassButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    contentColor: Color = MaterialTheme.colorScheme.onSurface,
) {
    GlassSurface(
        modifier = modifier.heightIn(min = BUTTON_HEIGHT.dp),
        shape = CircleShape,
        strong = true,
        onClick = onClick,
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.titleMedium,
            color = contentColor,
            textAlign = TextAlign.Center,
            modifier = Modifier
                .align(Alignment.Center)
                .padding(horizontal = Spacing.lg, vertical = Spacing.md),
        )
    }
}

/** A quiet, text-only action such as "Another verse". */
@Composable
fun QuietButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    color: Color = MaterialTheme.colorScheme.onSurfaceVariant,
) {
    val feedback = rememberTapFeedback()
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .clip(CircleShape)
            .clickable(role = Role.Button) {
                feedback()
                onClick()
            }
            .defaultMinSize(minHeight = 48.dp)
            .padding(PaddingValues(horizontal = Spacing.md, vertical = Spacing.sm)),
    ) {
        Text(text = text, style = MaterialTheme.typography.labelLarge, color = color)
    }
}

/** A small round light, like the LED on a device. */
@Composable
fun Led(color: Color, modifier: Modifier = Modifier, lit: Boolean = true) {
    val glass = LocalGlass.current
    val glow by animateFloatAsState(if (lit) 1f else 0f, tween(LED_MILLIS), label = "led")
    Canvas(modifier = modifier.size(LED_SIZE.dp)) {
        val radius = size.minDimension / 2
        drawCircle(
            brush = Brush.radialGradient(
                listOf(color.copy(alpha = 0.55f * glow), Color.Transparent),
                radius = radius * 2.6f,
            ),
            radius = radius * 2.6f,
        )
        drawCircle(color = if (lit) color else glass.recessTop, radius = radius * 0.55f)
        drawCircle(
            color = Color.White.copy(alpha = 0.55f * glow),
            radius = radius * 0.2f,
            center = center - Offset(radius * 0.15f, radius * 0.15f),
        )
    }
}

/** A row of machined keys where exactly one is pressed in, like a selector on hardware. */
@Composable
fun <T> ChoicePills(
    options: List<T>,
    selected: T,
    label: @Composable (T) -> String,
    onSelect: (T) -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .selectableGroup()
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = Spacing.md, vertical = Spacing.sm),
        horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
    ) {
        options.forEach { option ->
            ChoicePill(text = label(option), isSelected = option == selected, onClick = { onSelect(option) })
        }
    }
}

@Composable
private fun ChoicePill(text: String, isSelected: Boolean, onClick: () -> Unit) {
    val glass = LocalGlass.current
    val interaction = remember { MutableInteractionSource() }
    val press = rememberPress(interaction)
    val feedback = rememberTapFeedback()
    val ink by animateColorAsState(
        if (isSelected) glass.onMachined else MaterialTheme.colorScheme.onSurfaceVariant,
        label = "pillInk",
    )
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .pressDepth(press)
            .then(
                if (isSelected) Modifier.machined(CircleShape, glass, press) else Modifier.recessed(CircleShape, glass),
            )
            .selectable(
                selected = isSelected,
                interactionSource = interaction,
                indication = ripple(),
                role = Role.RadioButton,
            ) {
                feedback()
                onClick()
            }
            .heightIn(min = 44.dp)
            .padding(horizontal = 18.dp, vertical = 10.dp),
    ) {
        Text(text = text, style = MaterialTheme.typography.labelLarge, color = ink)
    }
}

/** A channel cut into the surface: darker at the top where the lip shades it, lighter below. */
fun Modifier.recessed(shape: Shape, glass: GlassColors): Modifier =
    clip(shape)
        .background(Brush.verticalGradient(listOf(glass.recessTop, glass.recessBottom)))
        .drawBehind {
            drawRect(Brush.verticalGradient(0f to glass.innerShade, INNER_LIP to Color.Transparent))
            drawGrain(glass.grainAlpha)
        }
        .bevel(shape, glass, rimTop = glass.rimBottom, rimBottom = glass.rimTop.copy(alpha = glass.rimTop.alpha * 0.5f))

/**
 * A physical toggle: a machined knob in a recessed channel, with an LED on the knob that glows
 * Sabr teal when it is on. The parent row owns the tap and its accessibility semantics.
 */
@Composable
fun SabrSwitch(checked: Boolean, modifier: Modifier = Modifier, enabled: Boolean = true) {
    val glass = LocalGlass.current
    val position by animateFloatAsState(
        if (checked) 1f else 0f,
        spring(dampingRatio = 0.55f, stiffness = 500f),
        label = "switch",
    )
    val width = SWITCH_WIDTH.dp
    val knob = SWITCH_KNOB.dp
    val travel = width - knob - SWITCH_INSET.dp * 2
    Box(
        modifier = modifier
            .size(width, SWITCH_HEIGHT.dp)
            .then(if (enabled) Modifier else Modifier.focusDepth(0.4f))
            .recessed(CircleShape, glass),
        contentAlignment = Alignment.CenterStart,
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .padding(start = SWITCH_INSET.dp)
                .offset { IntOffset((travel * position).roundToPx(), 0) }
                .size(knob)
                .machined(CircleShape, glass),
        ) {
            Led(glass.accent, lit = checked, modifier = Modifier.size(10.dp))
        }
    }
}

/**
 * Protection's own switch, large enough to feel like hardware. Turning it on is one tap.
 * Turning it off needs the finger held down while the knob is pushed across against resistance,
 * so it cannot be flicked off in a weak moment; even then the countdown still follows. TalkBack
 * users get the same result from a double tap, because the countdown is the real safeguard.
 */
@Composable
fun ProtectionSwitch(
    isOn: Boolean,
    onTurnOn: () -> Unit,
    onTurnOff: () -> Unit,
    stateText: String,
    actionLabel: String,
    modifier: Modifier = Modifier,
) {
    val glass = LocalGlass.current
    val view = LocalView.current
    val scope = rememberCoroutineScope()
    val hold = remember { Animatable(0f) }
    val position by animateFloatAsState(
        if (isOn) 1f else 0f,
        spring(dampingRatio = 0.5f, stiffness = 300f),
        label = "protectionSwitch",
    )
    val shown = (position - hold.value * HOLD_TRAVEL).coerceIn(0f, 1f)
    val width = BIG_WIDTH.dp
    val knob = BIG_KNOB.dp
    val travel = width - knob - BIG_INSET.dp * 2
    Box(
        contentAlignment = Alignment.CenterStart,
        modifier = modifier
            .size(width, BIG_HEIGHT.dp)
            .recessed(CircleShape, glass)
            .semantics(mergeDescendants = true) {
                role = Role.Switch
                stateDescription = stateText
                onClick(label = actionLabel) {
                    if (isOn) onTurnOff() else onTurnOn()
                    true
                }
            }
            .holdGesture(isOn, HoldGesture(scope, hold, view, onTurnOn, onTurnOff)),
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            if (hold.value > 0f) {
                drawRoundRect(
                    color = glass.warning.copy(alpha = 0.18f * hold.value),
                    cornerRadius = CornerRadius(size.height / 2),
                    size = size.copy(width = size.width * hold.value),
                )
            }
        }
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .padding(start = BIG_INSET.dp)
                .offset { IntOffset((travel * shown).roundToPx(), 0) }
                .size(knob)
                .machined(CircleShape, glass),
        ) {
            Led(glass.accent, lit = isOn && hold.value < 1f, modifier = Modifier.size(14.dp))
        }
    }
}

private class HoldGesture(
    val scope: CoroutineScope,
    val hold: Animatable<Float, AnimationVector1D>,
    val view: View,
    val onTurnOn: () -> Unit,
    val onTurnOff: () -> Unit,
)

/** One tap turns on; turning off needs the finger held until the knob has been pushed across. */
private fun Modifier.holdGesture(isOn: Boolean, gesture: HoldGesture): Modifier = pointerInput(isOn) {
    awaitEachGesture {
        awaitFirstDown()
        gesture.view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
        if (!isOn) {
            if (waitForUpOrCancellation() != null) gesture.onTurnOn()
            return@awaitEachGesture
        }
        var finished = false
        val job: Job = gesture.scope.launch {
            launch { gesture.hold.animateTo(1f, tween(HOLD_MILLIS, easing = LinearEasing)) }
            // The animation ends at once on a phone with animations off, but the hold must still be a hold.
            delay(HOLD_MILLIS.toLong())
            finished = true
            gesture.view.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
            gesture.onTurnOff()
        }
        waitForUpOrCancellation()
        if (!finished) job.cancel()
        gesture.scope.launch { gesture.hold.animateTo(0f, spring(dampingRatio = 0.45f, stiffness = 400f)) }
    }
}

/**
 * A slide-to-confirm switch: the knob must be dragged across the whole channel. Letting go early
 * springs it back. TalkBack users confirm with a double tap.
 */
@Composable
fun SlideToConfirm(label: String, onConfirm: () -> Unit, modifier: Modifier = Modifier) {
    val glass = LocalGlass.current
    val view = LocalView.current
    val scope = rememberCoroutineScope()
    val drag = remember { Animatable(0f) }
    val density = LocalDensity.current
    BoxWithConstraints(
        contentAlignment = Alignment.CenterStart,
        modifier = modifier
            .fillMaxWidth()
            .height(SLIDE_HEIGHT.dp)
            .recessed(CircleShape, glass)
            .semantics(mergeDescendants = true) {
                role = Role.Button
                onClick(label = label) {
                    onConfirm()
                    true
                }
            },
    ) {
        val travelPx = with(density) { (maxWidth - SLIDE_KNOB.dp - SLIDE_INSET.dp * 2).toPx() }.coerceAtLeast(1f)
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 1f - drag.value / travelPx),
            textAlign = TextAlign.Center,
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = SLIDE_KNOB.dp),
        )
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .padding(start = SLIDE_INSET.dp)
                .offset { IntOffset(drag.value.roundToInt(), 0) }
                .size(SLIDE_KNOB.dp)
                .machined(CircleShape, glass)
                .slideGesture(travelPx, SlideGesture(scope, drag, view, onConfirm)),
        ) {
            Canvas(modifier = Modifier.size(18.dp)) { drawChevron(glass.onMachined) }
        }
    }
}

private class SlideGesture(
    val scope: CoroutineScope,
    val drag: Animatable<Float, AnimationVector1D>,
    val view: View,
    val onConfirm: () -> Unit,
)

private fun Modifier.slideGesture(travelPx: Float, gesture: SlideGesture): Modifier = pointerInput(travelPx) {
    val drag = gesture.drag
    detectHorizontalDragGestures(
        onDragEnd = {
            gesture.scope.launch {
                if (drag.value >= travelPx * CONFIRM_AT) {
                    drag.animateTo(travelPx, spring(stiffness = 600f))
                    gesture.view.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
                    gesture.onConfirm()
                } else {
                    drag.animateTo(0f, spring(dampingRatio = 0.5f, stiffness = 400f))
                }
            }
        },
        onDragCancel = { gesture.scope.launch { drag.animateTo(0f, spring()) } },
    ) { change, amount ->
        change.consume()
        gesture.scope.launch { drag.snapTo((drag.value + amount).coerceIn(0f, travelPx)) }
    }
}

private fun DrawScope.drawChevron(color: Color) {
    val width = 2.dp.toPx()
    val mid = size.height / 2
    val tip = Offset(size.width * CHEVRON_TIP, mid)
    drawLine(color, Offset(size.width * CHEVRON_BACK, mid - size.height * CHEVRON_SPREAD), tip, width)
    drawLine(color, Offset(size.width * CHEVRON_BACK, mid + size.height * CHEVRON_SPREAD), tip, width)
}

@Composable
fun glassFieldColors(): TextFieldColors {
    val scheme = MaterialTheme.colorScheme
    val glass = LocalGlass.current
    return OutlinedTextFieldDefaults.colors(
        focusedContainerColor = glass.glassFillStrong,
        unfocusedContainerColor = glass.glassFill,
        errorContainerColor = glass.glassFill,
        focusedBorderColor = scheme.onSurface,
        unfocusedBorderColor = glass.rimBottom,
        cursorColor = glass.accent,
    )
}

private const val BUTTON_HEIGHT = 56
private const val LED_SIZE = 12
private const val LED_MILLIS = 500
private const val INNER_LIP = 0.35f
private const val SWITCH_WIDTH = 58
private const val SWITCH_HEIGHT = 34
private const val SWITCH_KNOB = 28
private const val SWITCH_INSET = 3
private const val BIG_WIDTH = 196
private const val BIG_HEIGHT = 84
private const val BIG_KNOB = 72
private const val BIG_INSET = 6
private const val HOLD_MILLIS = 1_600
private const val HOLD_TRAVEL = 0.85f
private const val SLIDE_HEIGHT = 64
private const val SLIDE_KNOB = 54
private const val SLIDE_INSET = 5
private const val CONFIRM_AT = 0.85f
private const val CHEVRON_TIP = 0.65f
private const val CHEVRON_BACK = 0.3f
private const val CHEVRON_SPREAD = 0.3f
