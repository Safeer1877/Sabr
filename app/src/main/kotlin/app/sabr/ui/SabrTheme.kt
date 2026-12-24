package app.sabr.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.graphics.get
import app.sabr.R
import app.sabr.core.window.Light

/** A colour from the shared themes, which are plain 0xRRGGBB numbers. */
internal val Int.color: Color get() = Color(OPAQUE or toLong())

/** The colours the screens need of the light they are seen in. */
@Immutable
data class WindowColors(
    val isDark: Boolean,
    val ink: Color,
    val inkSoft: Color,
    val onInk: Color,
    val ground: Color,
    val groundInk: Color,
    val light: Color,
    val rim: Color,
    val solid: Color,
    val solidDeep: Color,
    val alarm: Color,
) {
    /** Ink so thin that the window shows through: for grooves and fields. */
    val groove: Color get() = ink.copy(alpha = GROOVE)
}

private fun Light.windowColors() = WindowColors(
    isDark = isDark,
    ink = colors.ink.color,
    inkSoft = colors.inkSoft.color,
    onInk = colors.onInk.color,
    ground = colors.ground.color,
    groundInk = colors.groundInk.color,
    light = colors.light.color,
    rim = colors.rimOne.color,
    solid = colors.solid.color,
    solidDeep = colors.solidDeep.color,
    alarm = colors.alarm.color,
)

val LocalWindowColors = compositionLocalOf { Light.FAJR.windowColors() }

/** One family for every word, in Latin, Arabic and Urdu letters alike. */
@OptIn(ExperimentalTextApi::class)
private fun alexandria(weight: FontWeight) = Font(
    R.font.alexandria,
    weight,
    variationSettings = FontVariation.Settings(FontVariation.weight(weight.weight)),
)

val Alexandria = FontFamily(
    alexandria(FontWeight.Medium),
    alexandria(FontWeight.SemiBold),
    alexandria(FontWeight.Bold),
    alexandria(FontWeight.ExtraBold),
    alexandria(FontWeight.Black),
)

/** Digits of one width, so that a time does not shake as it runs. */
private const val TABULAR = "tnum"

private fun text(size: Int, line: Int, weight: FontWeight, tracking: Float = 0f) = TextStyle(
    fontFamily = Alexandria,
    fontWeight = weight,
    fontSize = size.sp,
    lineHeight = line.sp,
    letterSpacing = tracking.sp,
    fontFeatureSettings = TABULAR,
)

@Suppress("MagicNumber") // The sizes of the type.
private val SabrTypography = Typography(
    displayLarge = text(56, 64, FontWeight.ExtraBold, -1.5f),
    displayMedium = text(44, 52, FontWeight.ExtraBold, -1f),
    displaySmall = text(32, 41, FontWeight.ExtraBold, -0.6f),
    headlineLarge = text(30, 39, FontWeight.ExtraBold, -0.5f),
    headlineMedium = text(27, 35, FontWeight.ExtraBold, -0.4f),
    headlineSmall = text(23, 31, FontWeight.Bold, -0.2f),
    titleLarge = text(21, 28, FontWeight.Bold, -0.2f),
    titleMedium = text(17, 23, FontWeight.Bold),
    titleSmall = text(15, 21, FontWeight.Bold),
    bodyLarge = text(16, 25, FontWeight.Medium),
    bodyMedium = text(15, 22, FontWeight.Medium),
    bodySmall = text(13, 19, FontWeight.Medium),
    labelLarge = text(15, 20, FontWeight.SemiBold),
    labelMedium = text(13, 18, FontWeight.SemiBold),
    labelSmall = text(12, 16, FontWeight.SemiBold),
)

private val SabrShapes = Shapes(
    extraSmall = RoundedCornerShape(10.dp),
    small = RoundedCornerShape(15.dp),
    medium = RoundedCornerShape(21.dp),
    large = RoundedCornerShape(26.dp),
    extraLarge = RoundedCornerShape(34.dp),
)

object Spacing {
    val xs = 4.dp
    val sm = 8.dp
    val md = 16.dp

    /** The margin at both sides of every page. */
    val lg = 24.dp
    val xl = 32.dp
}

/** Material's own parts, such as dialogs and progress, in the colours of [colors]. */
private fun WindowColors.scheme() = (if (isDark) darkColorScheme() else lightColorScheme()).copy(
    primary = ink,
    onPrimary = onInk,
    primaryContainer = ink,
    onPrimaryContainer = onInk,
    secondary = ink,
    onSecondary = onInk,
    background = ground,
    onBackground = ink,
    surface = ground,
    onSurface = ink,
    surfaceVariant = ground,
    onSurfaceVariant = inkSoft,
    surfaceContainer = ground,
    surfaceContainerHigh = ground,
    surfaceContainerHighest = groundInk.copy(alpha = GROOVE).compositeOver(ground),
    outline = inkSoft,
    outlineVariant = groove,
    error = alarm,
    onError = ground,
)

@Composable
fun SabrTheme(light: Light = Light.FAJR, content: @Composable () -> Unit) {
    val colors = turningTo(remember(light) { light.windowColors() })
    CompositionLocalProvider(LocalWindowColors provides colors) {
        MaterialTheme(
            colorScheme = remember(colors) { colors.scheme() },
            typography = SabrTypography,
            shapes = SabrShapes,
            content = content,
        )
    }
}

/** When the light changes, words and controls turn with the sky instead of jumping ahead of it. */
@Composable
private fun turningTo(target: WindowColors): WindowColors {
    val shown = remember { arrayOf(target) }
    val from = remember(target) { shown[0] }
    val progress = remember(target) { Animatable(if (from == target) 1f else 0f) }
    LaunchedEffect(target) { progress.animateTo(1f, tween(TURN_MILLIS)) }
    val now = if (progress.value >= 1f) target else from.towards(target, progress.value)
    SideEffect { shown[0] = now }
    return now
}

private fun WindowColors.towards(other: WindowColors, part: Float) = WindowColors(
    isDark = other.isDark,
    ink = lerp(ink, other.ink, part),
    inkSoft = lerp(inkSoft, other.inkSoft, part),
    onInk = lerp(onInk, other.onInk, part),
    ground = lerp(ground, other.ground, part),
    groundInk = lerp(groundInk, other.groundInk, part),
    light = lerp(light, other.light, part),
    rim = lerp(rim, other.rim, part),
    solid = lerp(solid, other.solid, part),
    solidDeep = lerp(solidDeep, other.solidDeep, part),
    alarm = lerp(alarm, other.alarm, part),
)

/** For a sheet laid over the window: the same words and controls, in the colours of the ground. */
@Composable
fun OnGround(content: @Composable () -> Unit) {
    val colors = LocalWindowColors.current
    val onGround = remember(colors) {
        colors.copy(
            ink = colors.groundInk,
            inkSoft = colors.groundInk.copy(alpha = SOFT).compositeOver(colors.ground),
            onInk = colors.ground,
        )
    }
    CompositionLocalProvider(LocalWindowColors provides onGround) {
        MaterialTheme(remember(onGround) { onGround.scheme() }, SabrShapes, SabrTypography, content)
    }
}

private const val TURN_MILLIS = 700
private const val OPAQUE = 0xFF000000
private const val GROOVE = 0.14f
private const val SOFT = 0.74f
