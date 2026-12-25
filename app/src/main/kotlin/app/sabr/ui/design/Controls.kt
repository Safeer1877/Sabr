package app.sabr.ui.design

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
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextFieldColors
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import app.sabr.core.touch.Feelings
import app.sabr.core.window.Water
import app.sabr.ui.LocalWindowColors
import app.sabr.ui.Spacing
import app.sabr.ui.WindowColors
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancelChildren
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** The one strong action on a screen: solid ink. */
@Composable
fun PrimaryButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true) {
    val colors = LocalWindowColors.current
    ButtonFace(
        text = text,
        onClick = onClick,
        fill = if (enabled) colors.ink else colors.groove,
        content = if (enabled) colors.onInk else colors.inkSoft,
        modifier = modifier,
        enabled = enabled,
    )
}

/** Something else that can be done here: a shade of the window itself. */
@Composable
fun SoftButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val colors = LocalWindowColors.current
    ButtonFace(text, onClick, fill = colors.groove, content = colors.ink, modifier = modifier)
}

@Composable
private fun ButtonFace(
    text: String,
    onClick: () -> Unit,
    fill: Color,
    content: Color,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    val interaction = remember { MutableInteractionSource() }
    val press = rememberPress(interaction)
    val feedback = rememberTapFeedback()
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .pressDepth(press)
            .clip(MaterialTheme.shapes.medium)
            .background(fill)
            .clickable(interaction, ripple(color = content), enabled, role = Role.Button) {
                feedback()
                onClick()
            }
            .heightIn(min = BUTTON_HEIGHT.dp)
            .padding(horizontal = Spacing.lg, vertical = 12.dp),
    ) {
        Text(text, style = MaterialTheme.typography.titleMedium, color = content, textAlign = TextAlign.Center)
    }
}

/** A quiet, text-only action such as "Another verse". */
@Composable
fun QuietButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    color: Color = LocalWindowColors.current.ink,
) {
    val feedback = rememberTapFeedback()
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .clip(MaterialTheme.shapes.small)
            .clickable(role = Role.Button) {
                feedback()
                onClick()
            }
            .defaultMinSize(minHeight = 48.dp)
            .padding(horizontal = Spacing.sm, vertical = Spacing.sm),
    ) {
        Text(text, style = MaterialTheme.typography.labelLarge, color = color, textAlign = TextAlign.Center)
    }
}

/** A few choices of which exactly one is made. */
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
            .padding(horizontal = Spacing.lg, vertical = Spacing.sm),
        horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
    ) {
        options.forEach { option ->
            ChoicePill(text = label(option), isSelected = option == selected, onClick = { onSelect(option) })
        }
    }
}

/** Several choices, of which any number can be made. */
@Composable
fun <T> TogglePills(
    options: List<T>,
    chosen: Set<T>,
    label: @Composable (T) -> String,
    onChange: (Set<T>) -> Unit,
    modifier: Modifier = Modifier,
) {
    FlowRow(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = Spacing.lg, vertical = Spacing.sm),
        horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
        verticalArrangement = Arrangement.spacedBy(Spacing.sm),
    ) {
        options.forEach { option ->
            val isChosen = option in chosen
            ChoicePill(label(option), isChosen, Role.Checkbox) {
                onChange(if (isChosen) chosen - option else chosen + option)
            }
        }
    }
}

/** The same choices on as many lines as they need, for a question whose answers should all be in view. */
@Composable
fun <T> ChoiceLines(
    options: List<T>,
    selected: T?,
    label: @Composable (T) -> String,
    onSelect: (T) -> Unit,
    modifier: Modifier = Modifier,
    alignment: Alignment.Horizontal = Alignment.CenterHorizontally,
) {
    FlowRow(
        modifier = modifier
            .fillMaxWidth()
            .selectableGroup()
            .padding(vertical = Spacing.sm),
        horizontalArrangement = Arrangement.spacedBy(Spacing.sm, alignment),
        verticalArrangement = Arrangement.spacedBy(Spacing.sm),
    ) {
        options.forEach { option ->
            ChoicePill(text = label(option), isSelected = option == selected, onClick = { onSelect(option) })
        }
    }
}

@Composable
private fun ChoicePill(text: String, isSelected: Boolean, role: Role = Role.RadioButton, onClick: () -> Unit) {
    val colors = LocalWindowColors.current
    val interaction = remember { MutableInteractionSource() }
    val press = rememberPress(interaction)
    val feedback = rememberTapFeedback()
    val fill by animateColorAsState(if (isSelected) colors.ink else colors.groove, label = "pill")
    val ink by animateColorAsState(if (isSelected) colors.onInk else colors.ink, label = "pillInk")
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .pressDepth(press)
            .clip(MaterialTheme.shapes.small)
            .background(fill)
            .then(
                if (role == Role.Checkbox) {
                    Modifier.toggleable(isSelected, interaction, ripple(), role = role) {
                        feedback()
                        onClick()
                    }
                } else {
                    Modifier.selectable(isSelected, interaction, ripple(), role = role) {
                        feedback()
                        onClick()
                    }
                },
            )
            .heightIn(min = 48.dp)
            .padding(horizontal = 18.dp, vertical = 10.dp),
    ) {
        Text(text = text, style = MaterialTheme.typography.labelLarge, color = ink)
    }
}

/**
 * A ball in a groove. Switched on, it rises out of the groove, floats above its own shadow and glows,
 * just as the number does. The row around it owns the tap and its accessibility semantics.
 */
@Composable
fun SabrSwitch(checked: Boolean, modifier: Modifier = Modifier, enabled: Boolean = true, isWaiting: Boolean = false) {
    val colors = LocalWindowColors.current
    val on by animateFloatAsState(
        when {
            !checked -> 0f
            isWaiting -> HALF_WAY
            else -> 1f
        },
        spring(dampingRatio = 0.5f, stiffness = 300f),
        label = "switch",
    )
    val side = readingSide()
    Canvas(
        modifier
            .size(SWITCH_WIDTH.dp, SWITCH_HEIGHT.dp)
            .graphicsLayer {
                alpha = if (enabled) 1f else 0.45f
                scaleX = side
            },
    ) { drawSwitch(on, colors) }
}

/** Which way "forward" is on the screen: 1 to the right, or -1 where text runs to the left. */
@Composable
private fun readingSide(): Float = if (LocalLayoutDirection.current == LayoutDirection.Rtl) -1f else 1f

@Suppress("MagicNumber")
private fun DrawScope.drawSwitch(on: Float, colors: WindowColors) {
    val lit = on.coerceIn(0f, 1f)
    val groove = 34.dp.toPx()
    val top = size.height - groove
    drawRoundRect(
        color = colors.ink.copy(alpha = 0.15f + 0.19f * lit),
        topLeft = Offset(0f, top),
        size = Size(size.width, groove),
        cornerRadius = CornerRadius(groove / 2),
    )
    val radius = 12.dp.toPx()
    val x = groove / 2 + (size.width - groove) * on
    val shadow = Offset(x, top + groove - 8.dp.toPx())
    val wide = radius * (1f - 0.1f * lit)
    drawOval(
        brush = Brush.radialGradient(
            listOf(Color.Black.copy(alpha = 0.2f + 0.28f * lit), Color.Transparent),
            shadow,
            wide,
        ),
        topLeft = shadow - Offset(wide, wide * 0.45f),
        size = Size(wide * 2, wide * 0.9f),
    )
    drawBall(Offset(x, top + groove / 2 - on * 6.dp.toPx()), radius, lit, colors)
}

/** The ball itself, dull while it rests and lit from within while it floats. */
@Suppress("MagicNumber")
internal fun DrawScope.drawBall(centre: Offset, radius: Float, lit: Float, colors: WindowColors) {
    val halo = radius * 2f
    drawCircle(
        Brush.radialGradient(
            0f to colors.light.copy(alpha = 0.75f * lit),
            1f to colors.light.copy(alpha = 0f),
            center = centre,
            radius = halo,
        ),
        halo,
        centre,
    )
    val dull = colors.inkSoft.copy(alpha = 0.55f).compositeOver(colors.ground)
    drawCircle(
        Brush.radialGradient(
            0f to lerp(dull, Color.White, lit),
            0.55f to lerp(dull, colors.light, lit),
            1f to lerp(dull, colors.rim, lit),
            center = centre - Offset(radius * 0.28f, radius * 0.48f),
            radius = radius * 1.6f,
        ),
        radius,
        centre,
    )
}

/** What the way to turning focus off needs to know. */
class HoldAction(
    val stateText: String,
    val actionLabel: String,
    val onHeld: (Float) -> Unit,
    val onDone: () -> Unit,
    /** Called again and again while the finger stays down, with its place in the window and how far the hold is. */
    val onPulse: (Offset, Float) -> Unit = { _, _ -> },
)

/**
 * Turning focus off needs the finger held down. The number sinks while it is, and rings run out from the
 * finger over the whole window, so it cannot be done
 * by accident or in a weak second; even then the countdown still follows. TalkBack users get the same
 * from a double tap, because the countdown is the real safeguard.
 */
@Composable
fun HoldToTurnOff(text: String, action: HoldAction, modifier: Modifier = Modifier) {
    val colors = LocalWindowColors.current
    val touch = LocalTouch.current
    val scope = rememberCoroutineScope()
    val hold = remember { Animatable(0f) }
    var corner by remember { mutableStateOf(Offset.Zero) }
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .heightIn(min = 52.dp)
            .semantics(mergeDescendants = true) {
                role = Role.Switch
                stateDescription = action.stateText
                onClick(label = action.actionLabel) {
                    action.onDone()
                    true
                }
            }
            .onGloballyPositioned { corner = it.positionInRoot() }
            .holdGesture(HoldGesture(scope, hold, touch, action) { corner })
            .drawBehind { drawHold(hold.value, colors.ink) }
            .padding(horizontal = Spacing.md),
    ) {
        Text(text, style = MaterialTheme.typography.labelLarge, color = colors.inkSoft, textAlign = TextAlign.Center)
    }
}

/** A line grows from the middle for as long as the finger stays down. */
@Suppress("MagicNumber")
private fun DrawScope.drawHold(held: Float, ink: Color) {
    if (held <= 0f) return
    val width = size.width * 0.62f * held
    val height = 3.dp.toPx()
    drawRoundRect(
        ink,
        topLeft = Offset((size.width - width) / 2, size.height - 7.dp.toPx()),
        size = Size(width, height),
        cornerRadius = CornerRadius(height / 2),
    )
}

private class HoldGesture(
    val scope: CoroutineScope,
    val hold: Animatable<Float, AnimationVector1D>,
    val touch: Touch,
    val action: HoldAction,
    val corner: () -> Offset,
)

private fun Modifier.holdGesture(gesture: HoldGesture): Modifier = pointerInput(Unit) {
    awaitEachGesture {
        val finger = awaitFirstDown().position
        var finished = false
        val job: Job = gesture.scope.launch {
            launch {
                gesture.hold.animateTo(1f, tween(HOLD_MILLIS, easing = LinearEasing)) { gesture.action.onHeld(value) }
            }
            launch {
                while (true) {
                    // Every ring that goes out is felt, and each a little more than the last.
                    gesture.touch.play(Feelings.drop(gesture.hold.value))
                    gesture.action.onPulse(gesture.corner() + finger, gesture.hold.value)
                    delay(Water.EVERY_MILLIS)
                }
            }
            // The animation ends at once on a phone with animations off, but the hold must still be a hold.
            delay(HOLD_MILLIS.toLong())
            finished = true
            gesture.touch.play(Feelings.decided)
            gesture.action.onDone()
            coroutineContext.cancelChildren()
        }
        waitForUpOrCancellation()
        if (!finished) job.cancel()
        gesture.scope.launch { gesture.hold.animateTo(0f, spring(stiffness = 400f)) { gesture.action.onHeld(value) } }
    }
}

/**
 * A slide-to-confirm switch: the ball must be dragged across the whole groove. Letting go early
 * springs it back. TalkBack users confirm with a double tap.
 */
@Composable
fun SlideToConfirm(label: String, onConfirm: () -> Unit, modifier: Modifier = Modifier) {
    val colors = LocalWindowColors.current
    val view = LocalView.current
    val touch = LocalTouch.current
    val scope = rememberCoroutineScope()
    val drag = remember { Animatable(0f) }
    val density = LocalDensity.current
    val side = readingSide()
    BoxWithConstraints(
        contentAlignment = Alignment.CenterStart,
        modifier = modifier
            .fillMaxWidth()
            .height(SLIDE_HEIGHT.dp)
            .clip(CircleShape)
            .background(colors.groove)
            .semantics(mergeDescendants = true) {
                role = Role.Button
                onClick(label = label) {
                    onConfirm()
                    true
                }
            },
    ) {
        val travelPx = with(density) { (maxWidth - SLIDE_HEIGHT.dp).toPx() }.coerceAtLeast(1f)
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge,
            color = colors.ink,
            textAlign = TextAlign.Center,
            modifier = Modifier
                .fillMaxWidth()
                .graphicsLayer { alpha = 1f - drag.value / travelPx }
                .padding(horizontal = SLIDE_HEIGHT.dp),
        )
        Canvas(
            modifier = Modifier
                .graphicsLayer {
                    translationX = drag.value * side
                }
                .size(SLIDE_HEIGHT.dp)
                .slideGesture(travelPx, SlideGesture(scope, drag, view, touch, onConfirm)),
        ) {
            val radius = size.minDimension / 2 - 6.dp.toPx()
            drawBall(center, radius, lit = 0.35f + 0.65f * drag.value / travelPx, colors)
        }
    }
}

private class SlideGesture(
    val scope: CoroutineScope,
    val drag: Animatable<Float, AnimationVector1D>,
    val view: View,
    val touch: Touch,
    val onConfirm: () -> Unit,
)

private fun Modifier.slideGesture(travelPx: Float, gesture: SlideGesture): Modifier = pointerInput(travelPx) {
    val drag = gesture.drag
    detectHorizontalDragGestures(
        onDragEnd = {
            gesture.scope.launch {
                if (drag.value >= travelPx * CONFIRM_AT) {
                    drag.animateTo(travelPx, spring(stiffness = 600f))
                    gesture.touch.play(Feelings.decided)
                    gesture.onConfirm()
                } else {
                    drag.animateTo(0f, spring(dampingRatio = 0.5f, stiffness = 400f))
                }
            }
        },
        onDragCancel = { gesture.scope.launch { drag.animateTo(0f, spring()) } },
    ) { change, amount ->
        change.consume()
        val forward = if (gesture.view.layoutDirection == View.LAYOUT_DIRECTION_RTL) -amount else amount
        gesture.scope.launch {
            val before = drag.value
            drag.snapTo((before + forward).coerceIn(0f, travelPx))
            val notch = { at: Float -> (at / travelPx * NOTCHES).toInt() }
            if (notch(before) != notch(drag.value)) gesture.touch.play(Feelings.bead(notch(drag.value), NOTCHES))
        }
    }
}

/** A place to write, cut into the window. */
@Composable
fun fieldColors(): TextFieldColors {
    val colors = LocalWindowColors.current
    return TextFieldDefaults.colors(
        focusedContainerColor = colors.groove,
        unfocusedContainerColor = colors.groove,
        errorContainerColor = colors.groove,
        focusedIndicatorColor = Color.Transparent,
        unfocusedIndicatorColor = Color.Transparent,
        errorIndicatorColor = Color.Transparent,
        focusedLabelColor = colors.ink,
        unfocusedLabelColor = colors.inkSoft,
        cursorColor = colors.ink,
    )
}

private const val BUTTON_HEIGHT = 60
private const val SWITCH_WIDTH = 58
private const val SWITCH_HEIGHT = 42
private const val HOLD_MILLIS = 1_600
private const val SLIDE_HEIGHT = 68
private const val CONFIRM_AT = 0.85f

/** A switch that was turned on but cannot work yet stands in the middle, and its light is weak. */
private const val HALF_WAY = 0.45f

/** How often the slide is felt on its way to the end. */
private const val NOTCHES = 9
