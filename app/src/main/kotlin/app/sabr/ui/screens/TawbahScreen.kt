package app.sabr.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Star
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import app.sabr.R
import app.sabr.content.ReflectionLibrary
import app.sabr.core.journey.Trigger
import app.sabr.ui.Spacing
import app.sabr.ui.design.ChoicePills
import app.sabr.ui.design.PrimaryButton

/**
 * After a slip: no shame and no lost streak, only the way back. The user may note what led to it, or
 * not; Sabr never asks for details, because a sin Allah has covered is not Sabr's to uncover.
 */
@Composable
fun TawbahScreen(reflections: ReflectionLibrary, onDone: (Trigger?) -> Unit, onBack: () -> Unit) {
    var trigger by rememberSaveable { mutableStateOf<Trigger?>(null) }
    BackHandler(onBack = onBack)
    ScreenColumn {
        ScreenHeader(stringResource(R.string.tawbah_title), onBack)
        VerseCard(reflections, Modifier.padding(horizontal = Spacing.md), startAt = MERCY_VERSE)
        SectionTitle(stringResource(R.string.tawbah_steps_title))
        GlassGroup {
            FactRow(Icons.Filled.Close, stringResource(R.string.tawbah_step_stop))
            GroupDivider()
            FactRow(Icons.Filled.Favorite, stringResource(R.string.tawbah_step_regret))
            GroupDivider()
            FactRow(Icons.Filled.Star, stringResource(R.string.tawbah_step_pray))
            GroupDivider()
            FactRow(Icons.Filled.Lock, stringResource(R.string.tawbah_step_conceal))
        }
        SectionTitle(stringResource(R.string.tawbah_trigger_title))
        Paragraph(stringResource(R.string.tawbah_trigger_detail))
        ChoicePills(
            options = Trigger.entries,
            selected = trigger,
            label = { choice -> choice?.let { stringResource(it.label()) }.orEmpty() },
            onSelect = { trigger = if (trigger == it) null else it },
        )
        PrimaryButton(
            text = stringResource(R.string.tawbah_done),
            onClick = { onDone(trigger) },
            modifier = Modifier
                .fillMaxWidth()
                .padding(Spacing.md),
        )
    }
}

private const val MERCY_VERSE = "39:53"
