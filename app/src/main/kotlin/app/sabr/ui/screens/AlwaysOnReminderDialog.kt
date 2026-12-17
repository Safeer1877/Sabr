package app.sabr.ui.screens

import android.content.Intent
import android.provider.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import app.sabr.R

@Composable
fun AlwaysOnReminderDialog(mentionsLockdown: Boolean, onDismiss: () -> Unit) {
    val context = LocalContext.current
    AlertDialog(
        onDismissRequest = onDismiss,
        shape = MaterialTheme.shapes.extraLarge,
        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
        title = { Text(stringResource(R.string.after_off_title)) },
        text = {
            Text(
                stringResource(
                    if (mentionsLockdown) R.string.after_off_always_on_lockdown else R.string.after_off_always_on,
                ),
            )
        },
        confirmButton = {
            TextButton(
                onClick = {
                    context.openFirstAvailable(listOf(Intent(Settings.ACTION_VPN_SETTINGS)))
                    onDismiss()
                },
            ) {
                Text(stringResource(R.string.after_off_open_settings))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.after_off_done)) }
        },
    )
}
