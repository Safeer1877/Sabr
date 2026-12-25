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
import app.sabr.core.guard.Pause
import app.sabr.prayer.label
import app.sabr.ui.LocalWindowColors
import app.sabr.ui.Spacing
import app.sabr.ui.design.PrimaryButton
import app.sabr.ui.design.QuietButton
import app.sabr.ui.window.StageSpace

/** Why something was closed. [pause] is null at the door that the user asked Sabr to hold. */
@Composable
fun PauseScreen(
    pause: Pause?,
    until: String,
    reflections: ReflectionLibrary,
    onPrayed: () -> Unit,
    onOpenGuard: () -> Unit,
    onClose: () -> Unit,
) {
    ScreenColumn(
        sideMargin = Spacing.lg,
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(Spacing.md),
    ) {
        StageSpace()
        Text(
            text = when (pause) {
                is Pause.Prayer -> stringResource(
                    R.string.pause_prayer_title,
                    stringResource(if (pause.isJumuah) R.string.prayer_jumuah else pause.name.label()),
                )
                is Pause.Night -> stringResource(R.string.pause_night_title)
                is Pause.DayDone -> stringResource(R.string.pause_day_title)
                null -> stringResource(R.string.pause_door_title)
            },
            style = MaterialTheme.typography.headlineMedium,
            color = MaterialTheme.colorScheme.onSurface,
            textAlign = TextAlign.Center,
            modifier = Modifier.semantics { heading() },
        )
        Text(
            text = when (pause) {
                is Pause.Prayer -> stringResource(R.string.pause_prayer_detail, until)
                is Pause.Night -> stringResource(R.string.pause_night_detail, until)
                is Pause.DayDone -> stringResource(R.string.pause_day_detail)
                null -> stringResource(R.string.pause_door_detail)
            },
            style = MaterialTheme.typography.bodyLarge,
            color = LocalWindowColors.current.inkSoft,
            textAlign = TextAlign.Center,
        )
        PrimaryButton(stringResource(R.string.pause_close), onClick = onClose, modifier = Modifier.fillMaxWidth())
        if (pause is Pause.Prayer) QuietButton(stringResource(R.string.pause_prayed), onClick = onPrayed)
        if (pause == null) QuietButton(stringResource(R.string.pause_door_open), onClick = onOpenGuard)
        VersePassage(reflections)
    }
}
