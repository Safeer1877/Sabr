package app.sabr.ui.design

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.SwitchColors
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextFieldColors
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import app.sabr.ui.LocalGlass
import app.sabr.ui.Spacing

/**
 * The one strong action on a screen: a raised pill of pine with a lit top edge and a tinted
 * shadow. It sinks when pressed and gives a light tap.
 */
@Composable
fun PrimaryButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true) {
    val scheme = MaterialTheme.colorScheme
    val glass = LocalGlass.current
    val interaction = remember { MutableInteractionSource() }
    val pressScale = rememberPressScale(interaction, pressedScale = 0.96f)
    val feedback = rememberTapFeedback()
    val fill = if (enabled) {
        Brush.verticalGradient(listOf(lerp(scheme.primary, Color.White, 0.14f), scheme.primary))
    } else {
        Brush.verticalGradient(listOf(glass.glassFillStrong, glass.glassFill))
    }
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .pressDepth(pressScale)
            .then(if (enabled) Modifier.softShadow(CircleShape, scheme.primary.copy(alpha = 0.4f), 16.dp) else Modifier)
            .clip(CircleShape)
            .background(fill)
            .border(
                width = 1.dp,
                brush = Brush.verticalGradient(
                    listOf(Color.White.copy(alpha = if (enabled) 0.45f else 0.2f), Color.Transparent),
                ),
                shape = CircleShape,
            )
            .clickable(
                interactionSource = interaction,
                indication = ripple(color = scheme.onPrimary),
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
            color = if (enabled) scheme.onPrimary else scheme.onSurface.copy(alpha = 0.4f),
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
    contentColor: Color = MaterialTheme.colorScheme.primary,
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
    color: Color = MaterialTheme.colorScheme.primary,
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

/** A row of pills where exactly one is chosen, like a segmented control. */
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
            .padding(horizontal = Spacing.md, vertical = Spacing.xs),
        horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
    ) {
        options.forEach { option ->
            ChoicePill(text = label(option), isSelected = option == selected, onClick = { onSelect(option) })
        }
    }
}

@Composable
private fun ChoicePill(text: String, isSelected: Boolean, onClick: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val glass = LocalGlass.current
    val interaction = remember { MutableInteractionSource() }
    val pressScale = rememberPressScale(interaction, pressedScale = 0.94f)
    val feedback = rememberTapFeedback()
    val fill by animateColorAsState(if (isSelected) scheme.primary else glass.glassFillStrong, label = "pillFill")
    val ink by animateColorAsState(if (isSelected) scheme.onPrimary else scheme.onSurface, label = "pillInk")
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .pressDepth(pressScale)
            .clip(CircleShape)
            .background(fill)
            .border(1.dp, if (isSelected) Color.White.copy(alpha = 0.3f) else glass.rimLight, CircleShape)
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

@Composable
fun sabrSwitchColors(): SwitchColors {
    val scheme = MaterialTheme.colorScheme
    val glass = LocalGlass.current
    return SwitchDefaults.colors(
        checkedThumbColor = scheme.onPrimary,
        checkedTrackColor = scheme.primary,
        checkedBorderColor = Color.Transparent,
        uncheckedThumbColor = scheme.outline,
        uncheckedTrackColor = glass.glassFillStrong,
        uncheckedBorderColor = scheme.outline.copy(alpha = 0.6f),
    )
}

@Composable
fun glassFieldColors(): TextFieldColors {
    val scheme = MaterialTheme.colorScheme
    val glass = LocalGlass.current
    return OutlinedTextFieldDefaults.colors(
        focusedContainerColor = glass.glassFillStrong,
        unfocusedContainerColor = glass.glassFill,
        errorContainerColor = glass.glassFill,
        focusedBorderColor = scheme.primary,
        unfocusedBorderColor = glass.rimLight,
    )
}

private const val BUTTON_HEIGHT = 56
