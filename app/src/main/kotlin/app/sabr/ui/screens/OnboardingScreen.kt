package app.sabr.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import app.sabr.R
import app.sabr.ui.Spacing
import app.sabr.ui.TestTags

@Composable
fun OnboardingScreen(consentDeclined: Boolean, onTurnOn: () -> Unit) {
    var consented by rememberSaveable { mutableStateOf(false) }
    Column(
        modifier = Modifier
            .fillMaxSize()
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .verticalScroll(rememberScrollState())
            .padding(vertical = Spacing.lg),
        verticalArrangement = Arrangement.spacedBy(Spacing.xs),
    ) {
        Text(
            text = stringResource(R.string.onboarding_title),
            style = MaterialTheme.typography.displaySmall,
            modifier = Modifier.padding(horizontal = Spacing.md).semantics { heading() },
        )
        Paragraph(stringResource(R.string.onboarding_intro))
        SectionTitle(stringResource(R.string.onboarding_how_title))
        Paragraph(stringResource(R.string.onboarding_how_filter))
        Paragraph(stringResource(R.string.onboarding_how_safesearch))
        Paragraph(stringResource(R.string.onboarding_how_patience))
        SectionTitle(stringResource(R.string.onboarding_limits_title))
        Paragraph(stringResource(R.string.onboarding_limits_text))
        SectionTitle(stringResource(R.string.onboarding_exit_title))
        Paragraph(stringResource(R.string.onboarding_exit_text))
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .toggleable(value = consented, role = Role.Checkbox, onValueChange = { consented = it })
                .padding(Spacing.md)
                .testTag(TestTags.ONBOARDING_CONSENT),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Spacing.md),
        ) {
            Checkbox(checked = consented, onCheckedChange = null)
            Text(text = stringResource(R.string.onboarding_consent), style = MaterialTheme.typography.bodyLarge)
        }
        if (consentDeclined) {
            Text(
                text = stringResource(R.string.onboarding_vpn_declined),
                color = MaterialTheme.colorScheme.error,
                modifier = Modifier.padding(horizontal = Spacing.md),
            )
        }
        Button(
            onClick = onTurnOn,
            enabled = consented,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = Spacing.md, vertical = Spacing.sm)
                .testTag(TestTags.ONBOARDING_TURN_ON),
        ) {
            Text(stringResource(R.string.onboarding_turn_on))
        }
    }
}
