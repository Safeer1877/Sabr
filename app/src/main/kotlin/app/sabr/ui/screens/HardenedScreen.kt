package app.sabr.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.core.content.getSystemService
import app.sabr.R
import app.sabr.ui.SabrUiState
import app.sabr.ui.Spacing
import app.sabr.ui.design.QuietButton

@Composable
fun HardenedScreen(state: SabrUiState, onToggle: (Boolean) -> Unit, onBack: () -> Unit) {
    val context = LocalContext.current
    val command = stringResource(R.string.hardened_setup_command)
    val copiedMessage = stringResource(R.string.hardened_copied)
    BackHandler(onBack = onBack)
    ScreenColumn {
        ScreenHeader(stringResource(R.string.hardened_title), onBack)
        Paragraph(stringResource(R.string.hardened_intro))
        Paragraph(stringResource(R.string.hardened_exit))
        GlassGroup(modifier = Modifier.padding(vertical = Spacing.sm)) {
            SwitchRow(
                title = stringResource(R.string.hardened_switch),
                detail = stringResource(
                    if (state.isDeviceOwner) R.string.hardened_ready else R.string.hardened_not_ready,
                ),
                checked = state.settings.hardenedMode && state.isDeviceOwner,
                enabled = state.isDeviceOwner && state.settings.isOn,
                onCheckedChange = onToggle,
            )
        }
        SectionTitle(stringResource(R.string.hardened_setup_title))
        Paragraph(stringResource(R.string.hardened_setup_step_accounts))
        Paragraph(stringResource(R.string.hardened_setup_step_debugging))
        Paragraph(stringResource(R.string.hardened_setup_step_command))
        GlassGroup(modifier = Modifier.padding(vertical = Spacing.sm)) {
            Text(
                text = command,
                fontFamily = FontFamily.Monospace,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.padding(start = Spacing.md, end = Spacing.md, top = Spacing.md),
            )
            QuietButton(
                text = stringResource(R.string.hardened_copy),
                onClick = {
                    context.getSystemService<ClipboardManager>()?.setPrimaryClip(
                        ClipData.newPlainText(command, command),
                    )
                    Toast.makeText(context, copiedMessage, Toast.LENGTH_SHORT).show()
                },
                modifier = Modifier.padding(start = Spacing.xs, bottom = Spacing.xs),
            )
        }
        Paragraph(stringResource(R.string.hardened_setup_step_return))
    }
}
