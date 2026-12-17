package app.sabr.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.sp
import app.sabr.R
import app.sabr.ui.Spacing
import app.sabr.ui.TestTags
import app.sabr.ui.design.GlassSurface
import app.sabr.ui.design.PrimaryButton
import app.sabr.ui.design.SculptedText
import app.sabr.ui.design.rememberTapFeedback

@Composable
fun OnboardingScreen(consentDeclined: Boolean, onTurnOn: () -> Unit) {
    var consented by rememberSaveable { mutableStateOf(false) }
    ScreenColumn(horizontalAlignment = Alignment.CenterHorizontally) {
        SculptedText(
            text = stringResource(R.string.onboarding_wordmark),
            style = MaterialTheme.typography.displayLarge.copy(
                fontFamily = FontFamily.Default,
                fontSize = 112.sp,
                lineHeight = 150.sp,
            ),
            modifier = Modifier
                .padding(top = Spacing.lg)
                .clearAndSetSemantics { },
        )
        Text(
            text = stringResource(R.string.onboarding_title),
            style = MaterialTheme.typography.displaySmall,
            textAlign = TextAlign.Center,
            modifier = Modifier
                .padding(horizontal = Spacing.lg)
                .semantics { heading() },
        )
        Text(
            text = stringResource(R.string.onboarding_intro),
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(horizontal = Spacing.lg, vertical = Spacing.xs),
        )
        Column(modifier = Modifier.fillMaxWidth(), horizontalAlignment = Alignment.Start) {
            SectionTitle(stringResource(R.string.onboarding_how_title))
            GlassGroup {
                FactRow(Icons.Filled.Lock, stringResource(R.string.onboarding_how_filter))
                GroupDivider()
                FactRow(Icons.Filled.Search, stringResource(R.string.onboarding_how_safesearch))
                GroupDivider()
                FactRow(Icons.Filled.Favorite, stringResource(R.string.onboarding_how_patience))
            }
            SectionTitle(stringResource(R.string.onboarding_limits_title))
            GlassGroup { FactRow(Icons.Filled.Info, stringResource(R.string.onboarding_limits_text)) }
            SectionTitle(stringResource(R.string.onboarding_exit_title))
            GlassGroup { FactRow(Icons.Filled.Star, stringResource(R.string.onboarding_exit_text)) }
            ConsentRow(consented = consented, onChange = { consented = it })
            AnimatedVisibility(visible = consentDeclined, enter = fadeIn() + expandVertically()) {
                AlertCard(stringResource(R.string.onboarding_vpn_declined))
            }
            PrimaryButton(
                text = stringResource(R.string.onboarding_turn_on),
                onClick = onTurnOn,
                enabled = consented,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = Spacing.md, vertical = Spacing.md)
                    .testTag(TestTags.ONBOARDING_TURN_ON),
            )
        }
    }
}

@Composable
private fun FactRow(icon: ImageVector, text: String) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(Spacing.md),
        horizontalArrangement = Arrangement.spacedBy(Spacing.md),
        verticalAlignment = Alignment.Top,
    ) {
        IconTile(icon)
        Text(
            text = text,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.weight(1f),
        )
    }
}

@Composable
private fun ConsentRow(consented: Boolean, onChange: (Boolean) -> Unit) {
    val feedback = rememberTapFeedback()
    GlassSurface(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = Spacing.md, end = Spacing.md, top = Spacing.lg),
        shape = MaterialTheme.shapes.medium,
        strong = true,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .toggleable(
                    value = consented,
                    role = Role.Checkbox,
                    interactionSource = null,
                    indication = ripple(color = MaterialTheme.colorScheme.onSurface),
                ) {
                    feedback()
                    onChange(it)
                }
                .padding(Spacing.md)
                .testTag(TestTags.ONBOARDING_CONSENT),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Spacing.md),
        ) {
            Checkbox(
                checked = consented,
                onCheckedChange = null,
                colors = CheckboxDefaults.colors(
                    checkedColor = MaterialTheme.colorScheme.onSurface,
                    checkmarkColor = MaterialTheme.colorScheme.surface,
                    uncheckedColor = MaterialTheme.colorScheme.onSurfaceVariant,
                ),
            )
            Text(text = stringResource(R.string.onboarding_consent), style = MaterialTheme.typography.bodyLarge)
        }
    }
}
