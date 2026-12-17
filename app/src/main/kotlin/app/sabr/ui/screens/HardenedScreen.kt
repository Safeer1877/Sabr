package app.sabr.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.core.content.getSystemService
import app.sabr.R
import app.sabr.ui.SabrUiState
import app.sabr.ui.Spacing

@Composable
fun HardenedScreen(state: SabrUiState, onToggle: (Boolean) -> Unit, onBack: () -> Unit) {
    val context = LocalContext.current
    val command = stringResource(R.string.hardened_setup_command)
    val copiedMessage = stringResource(R.string.hardened_copied)
    BackHandler(onBack = onBack)
    Column(
        modifier = Modifier
            .fillMaxSize()
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .verticalScroll(rememberScrollState())
            .padding(bottom = Spacing.xl),
    ) {
        ScreenHeader(stringResource(R.string.hardened_title), onBack)
        Paragraph(stringResource(R.string.hardened_intro))
        Paragraph(stringResource(R.string.hardened_exit))
        SettingRow(
            title = stringResource(R.string.hardened_switch),
            detail = stringResource(if (state.isDeviceOwner) R.string.hardened_ready else R.string.hardened_not_ready),
            trailing = {
                Switch(
                    checked = state.settings.hardenedMode && state.isDeviceOwner,
                    enabled = state.isDeviceOwner && state.settings.isOn,
                    onCheckedChange = onToggle,
                )
            },
        )
        SectionTitle(stringResource(R.string.hardened_setup_title))
        Paragraph(stringResource(R.string.hardened_setup_step_accounts))
        Paragraph(stringResource(R.string.hardened_setup_step_debugging))
        Paragraph(stringResource(R.string.hardened_setup_step_command))
        Card(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = Spacing.md),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
        ) {
            Text(text = command, fontFamily = FontFamily.Monospace, modifier = Modifier.padding(Spacing.md))
            TextButton(
                onClick = {
                    context.getSystemService<ClipboardManager>()?.setPrimaryClip(
                        ClipData.newPlainText(command, command),
                    )
                    Toast.makeText(context, copiedMessage, Toast.LENGTH_SHORT).show()
                },
                modifier = Modifier.padding(start = Spacing.sm),
            ) {
                Text(stringResource(R.string.hardened_copy))
            }
        }
        Paragraph(stringResource(R.string.hardened_setup_step_return))
    }
}
