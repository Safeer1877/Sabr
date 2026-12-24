package app.sabr.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import app.sabr.R
import app.sabr.core.cooldown.Cooldown
import app.sabr.ui.LocalWindowColors
import app.sabr.ui.Spacing
import app.sabr.ui.design.ChoiceLines
import kotlin.math.roundToInt

/** A few usual lengths for the wait, and any other the user likes. */
@Composable
internal fun WaitChoice(minutes: Int, alignment: Alignment.Horizontal = Alignment.Start, onSelect: (Int) -> Unit) {
    var isOwnOpen by rememberSaveable { mutableStateOf(false) }
    val isOwn = minutes !in Cooldown.USUAL_MINUTES
    ChoiceLines(
        options = Cooldown.USUAL_MINUTES + OWN,
        selected = if (isOwn) OWN else minutes,
        label = {
            when {
                it != OWN -> stringResource(R.string.strength_cooldown_minutes, it)
                isOwn -> stringResource(R.string.wait_own_minutes, minutes)
                else -> stringResource(R.string.wait_own)
            }
        },
        onSelect = { if (it == OWN) isOwnOpen = true else onSelect(it) },
        modifier = Modifier.padding(horizontal = Spacing.lg),
        alignment = alignment,
    )
    if (isOwnOpen) {
        OwnWaitDialog(minutes, onDismiss = { isOwnOpen = false }) {
            isOwnOpen = false
            onSelect(it)
        }
    }
}

@Composable
private fun OwnWaitDialog(minutes: Int, onDismiss: () -> Unit, onSave: (Int) -> Unit) {
    var chosen by rememberSaveable { mutableIntStateOf(minutes) }
    val colors = LocalWindowColors.current
    val title = stringResource(R.string.wait_own_title)
    AlertDialog(
        onDismissRequest = onDismiss,
        shape = MaterialTheme.shapes.extraLarge,
        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
        title = { Text(title) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                Text(
                    stringResource(R.string.strength_cooldown_minutes, chosen),
                    style = MaterialTheme.typography.displaySmall,
                    color = colors.ink,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth(),
                )
                Slider(
                    value = chosen.toFloat(),
                    onValueChange = { chosen = it.roundToInt() },
                    valueRange = Cooldown.MINIMUM_MINUTES.toFloat()..Cooldown.MAXIMUM_MINUTES.toFloat(),
                    steps = Cooldown.MAXIMUM_MINUTES - Cooldown.MINIMUM_MINUTES - 1,
                    colors = SliderDefaults.colors(
                        thumbColor = colors.ink,
                        activeTrackColor = colors.ink,
                        inactiveTrackColor = colors.groove,
                        activeTickColor = colors.ink,
                        inactiveTickColor = colors.groove,
                    ),
                    modifier = Modifier.semantics { contentDescription = title },
                )
                Text(
                    stringResource(R.string.wait_own_detail),
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.inkSoft,
                )
            }
        },
        confirmButton = { TextButton({ onSave(chosen) }) { Text(stringResource(R.string.save)) } },
        dismissButton = { TextButton(onDismiss) { Text(stringResource(R.string.cancel)) } },
    )
}

private const val OWN = 0
