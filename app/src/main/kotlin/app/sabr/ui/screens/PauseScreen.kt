package app.sabr.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import app.sabr.R
import app.sabr.content.ReflectionLibrary
import app.sabr.core.prayer.PrayerName
import app.sabr.prayer.label
import app.sabr.ui.LocalWindowColors
import app.sabr.ui.Spacing
import app.sabr.ui.design.PrimaryButton
import app.sabr.ui.design.QuietButton
import app.sabr.ui.window.StageSpace

/** [prayer] is null at night. */
@Composable
fun PauseScreen(
    prayer: PrayerName?,
    until: String,
    reflections: ReflectionLibrary,
    onPrayed: () -> Unit,
    onClose: () -> Unit,
    isJumuah: Boolean = false,
) {
    ScreenColumn(
        sideMargin = Spacing.lg,
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(Spacing.md),
    ) {
        StageSpace()
        Text(
            text = prayer?.let {
                stringResource(R.string.pause_prayer_title, stringResource(if (isJumuah) R.string.prayer_jumuah else it.label()))
            }
                ?: stringResource(R.string.pause_night_title),
            style = MaterialTheme.typography.headlineMedium,
            color = MaterialTheme.colorScheme.onSurface,
            textAlign = TextAlign.Center,
            modifier = Modifier.semantics { heading() },
        )
        Text(
            text = stringResource(
                if (prayer != null) R.string.pause_prayer_detail else R.string.pause_night_detail,
                until,
            ),
            style = MaterialTheme.typography.bodyLarge,
            color = LocalWindowColors.current.inkSoft,
            textAlign = TextAlign.Center,
        )
        PrimaryButton(stringResource(R.string.pause_close), onClick = onClose, modifier = Modifier.fillMaxWidth())
        if (prayer != null) QuietButton(stringResource(R.string.pause_prayed), onClick = onPrayed)
        VersePassage(reflections)
    }
}
