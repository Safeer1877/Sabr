package app.sabr.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import app.sabr.R
import app.sabr.content.ReflectionLibrary
import app.sabr.ui.LocalGlass
import app.sabr.ui.Spacing
import app.sabr.ui.design.GlassOrb
import app.sabr.ui.design.PrimaryButton

@Composable
fun CalmScreen(reflections: ReflectionLibrary, onDone: () -> Unit) {
    BackHandler(onBack = onDone)
    ScreenColumn(
        modifier = Modifier.padding(horizontal = Spacing.md),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(Spacing.lg),
    ) {
        // Breathe with the orb: it swells and settles over about eight seconds.
        GlassOrb(
            hue = LocalGlass.current.orbOn,
            size = 160.dp,
            modifier = Modifier
                .padding(top = Spacing.md)
                .clearAndSetSemantics { },
        )
        Text(
            text = stringResource(R.string.calm_title),
            style = MaterialTheme.typography.headlineMedium,
            textAlign = TextAlign.Center,
            modifier = Modifier.semantics { heading() },
        )
        Text(
            text = stringResource(R.string.calm_subtitle),
            style = MaterialTheme.typography.bodyLarge,
            textAlign = TextAlign.Center,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        VerseCard(reflections)
        TasbihCounter(reflections)
        PrimaryButton(stringResource(R.string.calm_back), onClick = onDone, modifier = Modifier.fillMaxWidth())
    }
}
