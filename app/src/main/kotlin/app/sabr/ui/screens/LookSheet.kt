package app.sabr.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.sabr.R
import app.sabr.core.window.Light
import app.sabr.core.window.Material
import app.sabr.ui.LocalWindowColors
import app.sabr.ui.Look
import app.sabr.ui.OnGround
import app.sabr.ui.Spacing
import app.sabr.ui.TestTags
import app.sabr.ui.color
import app.sabr.ui.design.PrimaryButton
import app.sabr.ui.design.rememberTapFeedback
import kotlinx.coroutines.launch

/** The look the user chose, the light that is showing now, and the way to change it. */
class LookChoice(val look: Look, val light: Light, val onChange: (Look) -> Unit)

/**
 * Where the light is chosen. The window above the sheet changes at once, so there is nothing to
 * imagine and nothing to confirm.
 */
@Composable
fun BoxScope.LookSheet(isOpen: Boolean, choice: LookChoice, day: String, onSpin: () -> Unit, onClose: () -> Unit) {
    BackHandler(enabled = isOpen, onBack = onClose)
    if (isOpen) {
        Box(
            Modifier
                .fillMaxSize()
                .pointerInput(onClose) { detectTapGestures { onClose() } },
        )
    }
    val slide = spring<IntOffset>(dampingRatio = 0.82f, stiffness = Spring.StiffnessMediumLow)
    AnimatedVisibility(
        visible = isOpen,
        enter = slideInVertically(slide) { it },
        exit = slideOutVertically(slide) { it },
        modifier = Modifier.align(Alignment.BottomCenter),
    ) {
        OnGround {
            CompositionLocalProvider(LocalContentColor provides LocalWindowColors.current.ink) {
                SheetContent(choice, day, onSpin, onClose)
            }
        }
    }
}

@Composable
private fun SheetContent(choice: LookChoice, day: String, onSpin: () -> Unit, onClose: () -> Unit) {
    val colors = LocalWindowColors.current
    val scope = rememberCoroutineScope()
    val pulled = remember { Animatable(0f) }
    val highest = with(LocalDensity.current) {
        LocalWindowInfo.current.containerSize.height.toDp() * HIGHEST
    }
    Column(
        modifier = Modifier
            .graphicsLayer { translationY = pulled.value }
            .fillMaxWidth()
            .heightIn(max = highest)
            .clip(RoundedCornerShape(topStart = 34.dp, topEnd = 34.dp))
            .background(colors.ground)
            // A tap on the sheet itself must not reach the window behind it.
            .pointerInput(Unit) { detectTapGestures { } }
            .verticalScroll(rememberScrollState())
            .navigationBarsPadding()
            .padding(bottom = Spacing.lg),
    ) {
        Text(
            stringResource(R.string.look_title),
            style = MaterialTheme.typography.headlineSmall,
            modifier = Modifier
                .fillMaxWidth()
                .pointerInput(Unit) {
                    detectVerticalDragGestures(
                        onDragEnd = {
                            if (pulled.value > PULL.dp.toPx()) onClose() else scope.launch { pulled.animateTo(0f) }
                        },
                        onDragCancel = { scope.launch { pulled.animateTo(0f) } },
                    ) { _, amount -> scope.launch { pulled.snapTo((pulled.value + amount).coerceAtLeast(0f)) } }
                }
                .padding(start = Spacing.lg, end = Spacing.lg, top = Spacing.lg, bottom = Spacing.md)
                .semantics { heading() },
        )
        Lights(choice, day)
        SwitchRow(
            title = stringResource(R.string.look_follow),
            detail = stringResource(R.string.look_follow_detail),
            checked = choice.look.followsSky,
            onCheckedChange = {
                choice.onChange(choice.look.copy(followsSky = it, light = choice.light, material = null))
            },
        )
        Materials(choice, onSpin)
        PrimaryButton(
            stringResource(R.string.after_off_done),
            onClose,
            Modifier
                .fillMaxWidth()
                .padding(start = Spacing.lg, end = Spacing.lg, top = Spacing.lg),
        )
    }
}

@Composable
private fun Lights(choice: LookChoice, day: String) {
    val feedback = rememberTapFeedback()
    Row(
        modifier = Modifier
            .selectableGroup()
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = Spacing.lg),
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Light.entries.forEach { light ->
            val isSelected = light == choice.light
            Column(
                modifier = Modifier
                    .width(88.dp)
                    .selectable(isSelected, interactionSource = null, indication = null, role = Role.RadioButton) {
                        feedback()
                        // Its own material suits a light best, so choosing the light chooses that too.
                        choice.onChange(Look(light))
                    }
                    .testTag(TestTags.light(light.name)),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                LittleWindow(light, day, isSelected)
                Text(
                    stringResource(light.label()),
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = if (isSelected) FontWeight.ExtraBold else FontWeight.SemiBold,
                )
            }
        }
    }
}

/** A small view into the same window in another light. */
@Composable
private fun LittleWindow(light: Light, day: String, isSelected: Boolean) {
    val shape = RoundedCornerShape(24.dp)
    val chosen by animateFloatAsState(if (isSelected) 1f else 0f, spring(dampingRatio = 0.5f), label = "chosen")
    val ink = LocalWindowColors.current.ink
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .fillMaxWidth()
            .height(130.dp)
            .border(3.dp, ink.copy(alpha = chosen.coerceIn(0f, 1f)), RoundedCornerShape(27.dp))
            .padding(3.dp)
            .graphicsLayer {
                val scale = 1f - 0.07f * chosen
                scaleX = scale
                scaleY = scale
            }
            .clip(shape),
    ) {
        Canvas(Modifier.fillMaxSize()) { drawLittleWindow(light) }
        Text(
            day,
            color = light.colors.solid.color,
            fontWeight = FontWeight.Black,
            fontSize = if (day.length > 2) 27.sp else 40.sp,
            textAlign = TextAlign.Center,
            maxLines = 1,
            modifier = Modifier.clearAndSetSemantics { },
        )
    }
}

@Suppress("MagicNumber")
private fun DrawScope.drawLittleWindow(light: Light) {
    val colors = light.colors
    drawRect(
        Brush.verticalGradient(
            0f to colors.skyTop.color,
            0.58f to colors.skyMiddle.color,
            1f to colors.skyBottom.color,
        ),
    )
    val glow = colors.light.color.copy(alpha = if (light.isDark) 0.7f else 1f)
    val centre = Offset(size.width / 2, size.height * 0.47f)
    scale(1f, 0.9f, centre) {
        drawCircle(
            Brush.radialGradient(listOf(glow, glow.copy(alpha = 0f)), centre, size.width * 0.58f),
            size.width * 0.58f,
            centre,
        )
    }
    val rim = colors.rimOne.color.copy(alpha = 0.6f)
    val edge = 12.dp.toPx()
    val clear = Color.Transparent
    drawRect(
        Brush.horizontalGradient(0f to rim, edge / size.width to clear, 1f - edge / size.width to clear, 1f to rim),
    )
    drawRect(
        Brush.verticalGradient(0f to rim, edge / size.height to clear, 1f - edge / size.height to clear, 1f to rim),
    )
}

@Composable
private fun Materials(choice: LookChoice, onSpin: () -> Unit) {
    val colors = LocalWindowColors.current
    val feedback = rememberTapFeedback()
    Text(
        stringResource(R.string.look_material),
        style = MaterialTheme.typography.titleMedium,
        modifier = Modifier.padding(start = Spacing.lg, end = Spacing.lg, top = Spacing.sm, bottom = 10.dp),
    )
    Row(
        modifier = Modifier
            .padding(horizontal = Spacing.lg)
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(colors.groove)
            .padding(4.dp)
            .selectableGroup(),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Material.entries.forEach { material ->
            val isSelected = material == (choice.look.material ?: choice.light.material)
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(14.dp))
                    .background(if (isSelected) colors.ink else Color.Transparent)
                    .selectable(isSelected, role = Role.RadioButton) {
                        feedback()
                        choice.onChange(choice.look.copy(material = material))
                        onSpin()
                    }
                    .heightIn(min = 48.dp),
            ) {
                Text(
                    stringResource(material.label()),
                    style = MaterialTheme.typography.labelLarge,
                    color = if (isSelected) colors.onInk else colors.ink,
                )
            }
        }
    }
}

private fun Light.label(): Int = when (this) {
    Light.FAJR -> R.string.prayer_fajr
    Light.DUHA -> R.string.light_duha
    Light.ASR -> R.string.prayer_asr
    Light.MAGHRIB -> R.string.prayer_maghrib
    Light.ISHA -> R.string.prayer_isha
    Light.WARD -> R.string.light_ward
    Light.LULU -> R.string.light_lulu
}

private fun Material.label(): Int = when (this) {
    Material.PORCELAIN -> R.string.material_porcelain
    Material.PEARL -> R.string.material_pearl
    Material.EMBER -> R.string.material_ember
}

private const val HIGHEST = 0.73f
private const val PULL = 90
