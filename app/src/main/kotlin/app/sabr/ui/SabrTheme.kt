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
 * The colours that Material's scheme has no slot for: the aurora behind every screen, the frosted
 * glass that sits on it, the light and dark rims that give the glass its depth, and the dawn-gold
 * accent used for the streak.
 */
@Immutable
data class GlassColors(
    val isDark: Boolean,
    val base: Color,
    val auroraTeal: Color,
    val auroraDawn: Color,
    val auroraSky: Color,
    val glassFill: Color,
    val glassFillStrong: Color,
    val sheen: Color,
    val rimLight: Color,
    val rimDark: Color,
    val shadow: Color,
    val accent: Color,
    val touchGlow: Color,
    val orbOn: Color,
    val orbOff: Color,
    val orbAlert: Color,
)

private object Palette {
    val Pine = Color(0xFF1E5C51)
    val PineBright = Color(0xFF8FDCC8)
    val Mist = Color(0xFFE9F0EE)
    val DeepSea = Color(0xFF071417)
    val InkGreen = Color(0xFF10231F)
    val Foam = Color(0xFFE4EEEB)
    val Rose = Color(0xFFB3364A)
    val RoseLight = Color(0xFFFF9AA8)
    val Dawn = Color(0xFFB7832F)
    val DawnLight = Color(0xFFE9C27A)
}

private val LightGlass = GlassColors(
    isDark = false,
    base = Palette.Mist,
    auroraTeal = Color(0x998ED1C1),
    auroraDawn = Color(0x8CF6D7A4),
    auroraSky = Color(0x80C3CCF0),
    glassFill = Color(0x94FFFFFF),
    glassFillStrong = Color(0xC7FFFFFF),
    sheen = Color(0x66FFFFFF),
    rimLight = Color(0xF2FFFFFF),
    rimDark = Color(0x170E3B34),
    shadow = Color(0x2E0E3B34),
    accent = Palette.Dawn,
    touchGlow = Color(0xFF2A8A78),
    orbOn = Color(0xFF2A8A78),
    orbOff = Color(0xFF8A9A97),
    orbAlert = Color(0xFFC2475B),
)

private val DarkGlass = GlassColors(
    isDark = true,
    base = Palette.DeepSea,
    auroraTeal = Color(0x8C1C6B5E),
    auroraDawn = Color(0x5C7A5A22),
    auroraSky = Color(0x8C2B2E73),
    glassFill = Color(0x14FFFFFF),
    glassFillStrong = Color(0x21FFFFFF),
    sheen = Color(0x14FFFFFF),
    rimLight = Color(0x47FFFFFF),
    rimDark = Color(0x59000000),
    shadow = Color(0x80000000),
    accent = Palette.DawnLight,
    touchGlow = Color(0xFF8FDCC8),
    orbOn = Color(0xFF23806E),
    orbOff = Color(0xFF4E5D5A),
    orbAlert = Color(0xFFB8445A),
)

private val LightScheme = lightColorScheme(
    primary = Palette.Pine,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFCDEBE3),
    onPrimaryContainer = Color(0xFF0B2F29),
    secondary = Palette.Dawn,
    background = Palette.Mist,
    onBackground = Palette.InkGreen,
    surface = Palette.Mist,
    onSurface = Palette.InkGreen,
    onSurfaceVariant = Color(0xFF4A5E59),
    surfaceContainer = Color(0xFFF1F6F4),
    surfaceContainerHigh = Color(0xFFF5F9F8),
    outline = Color(0xFF8FA39E),
    outlineVariant = Color(0xFFCBD8D4),
    error = Palette.Rose,
    onError = Color.White,
    errorContainer = Color(0xFFF9DADF),
)

private val DarkScheme = darkColorScheme(
    primary = Palette.PineBright,
    onPrimary = Color(0xFF04221C),
    primaryContainer = Color(0xFF134A41),
    onPrimaryContainer = Color(0xFFC9F2E6),
    secondary = Palette.DawnLight,
    background = Palette.DeepSea,
    onBackground = Palette.Foam,
    surface = Palette.DeepSea,
    onSurface = Palette.Foam,
    onSurfaceVariant = Color(0xFFA3B5B0),
    surfaceContainer = Color(0xFF0F2125),
    surfaceContainerHigh = Color(0xFF13272C),
    outline = Color(0xFF5E716C),
    outlineVariant = Color(0xFF26373A),
    error = Palette.RoseLight,
    onError = Color(0xFF4A0E18),
    errorContainer = Color(0xFF5B1A25),
)

val Manrope = FontFamily(
    Font(R.font.manrope_regular, FontWeight.Normal),
    Font(R.font.manrope_medium, FontWeight.Medium),
    Font(R.font.manrope_semibold, FontWeight.SemiBold),
    Font(R.font.manrope_extrabold, FontWeight.ExtraBold),
)

private fun TextStyle.manrope(weight: FontWeight, tracking: Float = 0f) =
    copy(fontFamily = Manrope, fontWeight = weight, letterSpacing = tracking.sp)

private val SabrTypography: Typography = Typography().run {
    copy(
        displayLarge = displayLarge.manrope(FontWeight.ExtraBold, tracking = -2f),
        displayMedium = displayMedium.manrope(FontWeight.ExtraBold, tracking = -1.5f),
        displaySmall = displaySmall.manrope(FontWeight.ExtraBold, tracking = -1f),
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
