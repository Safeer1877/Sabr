package app.sabr.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import app.sabr.R
import app.sabr.core.filter.Allowlist
import app.sabr.ui.Spacing

/**
 * The personal allowlist. The user types a site; Sabr never suggests sites from what was
 * blocked, because a list of recently blocked sites is both a privacy leak and a relapse
 * trigger (invariant P1).
 */
@Composable
fun AllowlistScreen(
    allowedHosts: Set<String>,
    onAllow: (String) -> Allowlist.Check,
    onRemove: (String) -> Unit,
    onBack: () -> Unit,
) {
    var input by rememberSaveable { mutableStateOf("") }
    var refusal by rememberSaveable { mutableStateOf<Int?>(null) }
    BackHandler(onBack = onBack)
    Column(
        modifier = Modifier
            .fillMaxSize()
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .verticalScroll(rememberScrollState())
            .padding(bottom = Spacing.xl),
    ) {
        ScreenHeader(stringResource(R.string.allowlist_title), onBack)
        Paragraph(stringResource(R.string.allowlist_intro))
        OutlinedTextField(
            value = input,
            onValueChange = {
                input = it
                refusal = null
            },
            label = { Text(stringResource(R.string.allowlist_field)) },
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
            isError = refusal != null,
            supportingText = refusal?.let { message -> { Text(stringResource(message)) } },
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = Spacing.md),
        )
        Button(
            onClick = {
                val check = onAllow(input)
                refusal = check.refusalMessage()
                if (refusal == null) input = ""
            },
            enabled = input.isNotBlank(),
            modifier = Modifier.padding(horizontal = Spacing.md, vertical = Spacing.sm),
        ) {
            Text(stringResource(R.string.allowlist_add))
        }
        UnlockedSites(allowedHosts, onRemove)
        Text(
            text = stringResource(R.string.allowlist_limits),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = Spacing.md, vertical = Spacing.sm),
        )
    }
}

@Composable
private fun UnlockedSites(allowedHosts: Set<String>, onRemove: (String) -> Unit) {
    SectionTitle(stringResource(R.string.allowlist_current))
    if (allowedHosts.isEmpty()) {
        Paragraph(stringResource(R.string.allowlist_empty))
    }
    allowedHosts.sorted().forEach { host ->
        SettingRow(
            title = host,
            detail = stringResource(R.string.allowlist_entry_detail),
            trailing = {
                TextButton(onClick = { onRemove(host) }) { Text(stringResource(R.string.allowlist_remove)) }
            },
        )
    }
}

private fun Allowlist.Check.refusalMessage(): Int? = when (this) {
    is Allowlist.Check.Allowed -> null
    Allowlist.Check.InvalidName -> R.string.allowlist_refused_invalid
    Allowlist.Check.AlreadyAllowed -> R.string.allowlist_refused_duplicate
    Allowlist.Check.TooMany -> R.string.allowlist_refused_full
    Allowlist.Check.SafeSearchHost -> R.string.allowlist_refused_safesearch
    Allowlist.Check.BypassHost -> R.string.allowlist_refused_bypass
    Allowlist.Check.FilterNotReady -> R.string.allowlist_refused_not_ready
}
