package app.sabr.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.sabr.R

/** How the user wants Sabr to look. Stored by [AppearanceStore]; never part of the signed protection settings. */
enum class ThemeMode { SYSTEM, LIGHT, DARK }

/**
 * The studio Sabr is lit in. One light hangs above the centre of the screen: highlights sit on
 * top edges, shadows fall downward. Everything is monochrome except two small lights, like the
 * LEDs on a well-made device: Sabr teal while protection is on, and amber when something needs the
 * user's attention.
 */
@Immutable
data class GlassColors(
    val isDark: Boolean,
    val stageCenter: Color,
    val stageEdge: Color,
    val glassFill: Color,
    val glassFillStrong: Color,
    val rimTop: Color,
    val rimBottom: Color,
    val machinedTop: Color,
    val machinedBottom: Color,
    val onMachined: Color,
    val recessTop: Color,
    val recessBottom: Color,
    val contactShadow: Color,
    val ambientShadow: Color,
    val innerShade: Color,
    val digitTop: Color,
    val digitBottom: Color,
    val accent: Color,
    val warning: Color,
    val touchGlow: Color,
    val grainAlpha: Float,
)

private object Palette {
    val Obsidian = Color(0xFF111318)
    val Charcoal = Color(0xFF1B1F27)
    val Graphite = Color(0xFF1C2029)
    val Void = Color(0xFF090B0F)
    val StudioWhite = Color(0xFFF5F7FA)
    val StudioEdge = Color(0xFFDCE1E8)
    val Paper = Color(0xFFF2F4F7)
    val Amber = Color(0xFFFFB547)
    val AmberDeep = Color(0xFFC77A12)
    val TealLed = Color(0xFF5FE0C3)
    val TealDeep = Color(0xFF1F8A74)
    val Rose = Color(0xFFB3364A)
    val RoseLight = Color(0xFFFF9AA8)
}

private val LightGlass = GlassColors(
    isDark = false,
    stageCenter = Palette.StudioWhite,
    stageEdge = Palette.StudioEdge,
    glassFill = Color(0x8CFFFFFF),
    glassFillStrong = Color(0xD9FFFFFF),
    rimTop = Color(0xF2FFFFFF),
    rimBottom = Color(0x1A111318),
    machinedTop = Color(0xFF2A2F3A),
    machinedBottom = Palette.Obsidian,
    onMachined = Palette.Paper,
    recessTop = Color(0xFFC9D0DA),
    recessBottom = Color(0xFFE8ECF1),
    contactShadow = Color(0x4D0B0D12),
    ambientShadow = Color(0x330B0D12),
    innerShade = Color(0x12000000),
    digitTop = Color(0xFF3A404D),
    digitBottom = Palette.Obsidian,
    accent = Palette.TealDeep,
    warning = Palette.AmberDeep,
    touchGlow = Palette.Obsidian,
    grainAlpha = 0.035f,
)

private val DarkGlass = GlassColors(
    isDark = true,
    stageCenter = Palette.Graphite,
    stageEdge = Palette.Void,
    glassFill = Color(0x0FFFFFFF),
    glassFillStrong = Color(0x1AFFFFFF),
    rimTop = Color(0x8CFFFFFF),
    rimBottom = Color(0x0FFFFFFF),
    machinedTop = Color(0xFF353B47),
    machinedBottom = Color(0xFF181B22),
    onMachined = Palette.Paper,
    recessTop = Color(0xFF07080B),
    recessBottom = Color(0xFF1A1E26),
    contactShadow = Color(0x9E000000),
    ambientShadow = Color(0x80000000),
    innerShade = Color(0x73000000),
    digitTop = Color(0xFFFFFFFF),
    digitBottom = Color(0xFF8E97A8),
    accent = Palette.TealLed,
    warning = Palette.Amber,
    touchGlow = Color.White,
    grainAlpha = 0.04f,
)

private val LightScheme = lightColorScheme(
    primary = Palette.Obsidian,
    onPrimary = Palette.Paper,
    primaryContainer = Color(0xFFE6EAF0),
    onPrimaryContainer = Palette.Obsidian,
    secondary = Palette.TealDeep,
    background = Palette.StudioWhite,
    onBackground = Palette.Obsidian,
    surface = Palette.StudioWhite,
    onSurface = Palette.Obsidian,
    onSurfaceVariant = Color(0xFF5B6472),
    surfaceContainer = Color(0xFFEDF0F4),
    surfaceContainerHigh = Color(0xFFF7F8FA),
    outline = Color(0xFF9AA3B0),
    outlineVariant = Color(0xFFD5DAE1),
    error = Palette.Rose,
    onError = Color.White,
    errorContainer = Color(0xFFF6DDE1),
)

private val DarkScheme = darkColorScheme(
    primary = Palette.Paper,
    onPrimary = Palette.Obsidian,
    primaryContainer = Palette.Charcoal,
    onPrimaryContainer = Palette.Paper,
    secondary = Palette.TealLed,
    background = Palette.Void,
    onBackground = Palette.Paper,
    surface = Palette.Void,
    onSurface = Palette.Paper,
    onSurfaceVariant = Color(0xFF8E97A8),
    surfaceContainer = Color(0xFF151820),
    surfaceContainerHigh = Color(0xFF1B1F27),
    outline = Color(0xFF4A5160),
    outlineVariant = Color(0xFF262B35),
    error = Palette.RoseLight,
    onError = Color(0xFF4A0E18),
    errorContainer = Color(0xFF3B161D),
)

val Manrope = FontFamily(
    Font(R.font.manrope_regular, FontWeight.Normal),
    Font(R.font.manrope_medium, FontWeight.Medium),
    Font(R.font.manrope_semibold, FontWeight.SemiBold),
    Font(R.font.manrope_extrabold, FontWeight.ExtraBold),
)

private const val TABULAR = "tnum"

private fun TextStyle.manrope(weight: FontWeight, tracking: Float = 0f) =
    copy(fontFamily = Manrope, fontWeight = weight, letterSpacing = tracking.sp)

private val SabrTypography: Typography = Typography().run {
    copy(
        displayLarge = displayLarge.manrope(FontWeight.ExtraBold, tracking = -2f).copy(fontFeatureSettings = TABULAR),
        displayMedium = displayMedium.manrope(
            FontWeight.ExtraBold,
            tracking = -1.5f,
        ).copy(fontFeatureSettings = TABULAR),
        displaySmall = displaySmall.manrope(FontWeight.ExtraBold, tracking = -1f).copy(fontFeatureSettings = TABULAR),
        headlineLarge = headlineLarge.manrope(FontWeight.ExtraBold, tracking = -0.8f),
        headlineMedium = headlineMedium.manrope(FontWeight.ExtraBold, tracking = -0.6f),
        headlineSmall = headlineSmall.manrope(FontWeight.SemiBold, tracking = -0.3f),
        titleLarge = titleLarge.manrope(FontWeight.SemiBold, tracking = -0.2f),
        titleMedium = titleMedium.manrope(FontWeight.SemiBold),
        titleSmall = titleSmall.manrope(FontWeight.SemiBold),
        bodyLarge = bodyLarge.manrope(FontWeight.Normal).copy(lineHeight = 26.sp),
        bodyMedium = bodyMedium.manrope(FontWeight.Normal).copy(lineHeight = 21.sp),
        bodySmall = bodySmall.manrope(FontWeight.Normal),
        labelLarge = labelLarge.manrope(FontWeight.SemiBold, tracking = 0.1f),
        labelMedium = labelMedium.manrope(FontWeight.Medium),
        labelSmall = labelSmall.manrope(FontWeight.Medium),
    )
}

private val SabrShapes = Shapes(
    extraSmall = RoundedCornerShape(10.dp),
    small = RoundedCornerShape(14.dp),
    medium = RoundedCornerShape(20.dp),
    large = RoundedCornerShape(28.dp),
    extraLarge = RoundedCornerShape(36.dp),
)

val LocalGlass = staticCompositionLocalOf { LightGlass }

object Spacing {
    val xs = 4.dp
    val sm = 8.dp
    val md = 16.dp
    val lg = 24.dp
    val xl = 32.dp
}

fun ThemeMode.isDark(systemDark: Boolean): Boolean = when (this) {
    ThemeMode.SYSTEM -> systemDark
    ThemeMode.LIGHT -> false
    ThemeMode.DARK -> true
}

@Composable
fun SabrTheme(mode: ThemeMode = ThemeMode.SYSTEM, content: @Composable () -> Unit) {
    val dark = mode.isDark(isSystemInDarkTheme())
    CompositionLocalProvider(LocalGlass provides if (dark) DarkGlass else LightGlass) {
        MaterialTheme(
            colorScheme = if (dark) DarkScheme else LightScheme,
            typography = SabrTypography,
            shapes = SabrShapes,
            content = content,
        )
    }
}
