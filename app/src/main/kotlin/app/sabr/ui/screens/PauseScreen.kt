package app.sabr.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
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
import app.sabr.ui.Spacing
import app.sabr.ui.design.PrimaryButton
import app.sabr.ui.design.QuietButton

/** [prayer] is null at night. */
@Composable
fun PauseScreen(
    prayer: PrayerName?,
    until: String,
    reflections: ReflectionLibrary,
    onPrayed: () -> Unit,
    onClose: () -> Unit,
) {
    ScreenColumn(
        modifier = Modifier.padding(horizontal = Spacing.md),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(Spacing.lg),
    ) {
        Text(
            text = prayer?.let { stringResource(R.string.pause_prayer_title, stringResource(it.label())) }
                ?: stringResource(R.string.pause_night_title),
            style = MaterialTheme.typography.displaySmall,
            color = MaterialTheme.colorScheme.onSurface,
            textAlign = TextAlign.Center,
            modifier = Modifier
                .padding(top = Spacing.xl)
                .semantics { heading() },
        )
        Text(
            text = stringResource(
                if (prayer != null) R.string.pause_prayer_detail else R.string.pause_night_detail,
                until,
            ),
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
        VerseCard(reflections)
        PrimaryButton(stringResource(R.string.pause_close), onClick = onClose, modifier = Modifier.fillMaxWidth())
        if (prayer != null) QuietButton(stringResource(R.string.pause_prayed), onClick = onPrayed)
    }
}
