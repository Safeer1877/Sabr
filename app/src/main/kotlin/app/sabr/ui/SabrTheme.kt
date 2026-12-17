package app.sabr.ui

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp

private object SabrPalette {
    val Pine = Color(0xFF1F4D45)
    val PineLight = Color(0xFF9BD0C3)
    val Sand = Color(0xFFFBF8F3)
    val SandDeep = Color(0xFFEFE8DC)
    val Night = Color(0xFF111513)
    val NightRaised = Color(0xFF1B211E)
    val Clay = Color(0xFF9A4A2F)
    val ClayLight = Color(0xFFFFB59C)
    val Ink = Color(0xFF1A1C1B)
    val Mist = Color(0xFFE2E3E0)
}

private val LightScheme = lightColorScheme(
    primary = SabrPalette.Pine,
    onPrimary = SabrPalette.Sand,
    background = SabrPalette.Sand,
    surface = SabrPalette.Sand,
    surfaceContainer = SabrPalette.SandDeep,
    onSurface = SabrPalette.Ink,
    error = SabrPalette.Clay,
)

private val DarkScheme = darkColorScheme(
    primary = SabrPalette.PineLight,
    onPrimary = SabrPalette.Night,
    background = SabrPalette.Night,
    surface = SabrPalette.Night,
    surfaceContainer = SabrPalette.NightRaised,
    onSurface = SabrPalette.Mist,
    error = SabrPalette.ClayLight,
)

object Spacing {
    val xs = 4.dp
    val sm = 8.dp
    val md = 16.dp
    val lg = 24.dp
    val xl = 32.dp
}

@Composable
fun SabrTheme(content: @Composable () -> Unit) {
    val dark = isSystemInDarkTheme()
    val context = LocalContext.current
    val scheme: ColorScheme = when {
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && dark -> dynamicDarkColorScheme(context)
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> dynamicLightColorScheme(context)
        dark -> DarkScheme
        else -> LightScheme
    }
    MaterialTheme(colorScheme = scheme, content = content)
}
