package app.sabr.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import app.sabr.R
import app.sabr.content.ReflectionLibrary
import app.sabr.core.practice.Practice
import app.sabr.ui.LocalWindowColors
import app.sabr.ui.Spacing
import app.sabr.ui.design.rememberTapFeedback
import app.sabr.ui.today

/** The record of every remembrance: today, for how long, and ever. A tap puts one on the beads. */
@Composable
fun DhikrScreen(practice: Practice, reflections: ReflectionLibrary, onChoose: (Int?) -> Unit, onBack: () -> Unit) {
    val today = practice.on(today())
    BackHandler(onBack = onBack)
    ScreenColumn {
        ScreenHeader(stringResource(R.string.dhikr_title), onBack)
        val minutes = (today.dhikrSeconds + SECONDS_PER_MINUTE / 2) / SECONDS_PER_MINUTE
        Paragraph(
            when {
                today.dhikrCount == 0 -> stringResource(R.string.dhikr_none_today)
                minutes == 0 -> pluralStringResource(R.plurals.dhikr_today, today.dhikrCount, today.dhikrCount)
                else -> pluralStringResource(R.plurals.dhikr_today, today.dhikrCount, today.dhikrCount) + "\n" +
                    pluralStringResource(R.plurals.dhikr_minutes, minutes, minutes)
            },
        )
        SectionTitle(stringResource(R.string.dhikr_choose))
        DhikrRow(
            title = stringResource(R.string.dhikr_after_prayer),
            detail = stringResource(R.string.dhikr_after_prayer_detail),
            isSelected = !practice.beads.isOwn,
            onSelect = { onChoose(null) },
        )
        reflections.remembrances.forEachIndexed { index, remembrance ->
            val said = today.dhikr[remembrance.key] ?: 0
            val ever = practice.totalOf(remembrance.key)
            DhikrRow(
                title = remembrance.arabic,
                detail = if (ever == 0) {
                    remembrance.meaning.inLanguage(stringResource(R.string.content_language))
                        ?: stringResource(R.string.dhikr_not_yet)
                } else {
                    stringResource(R.string.dhikr_counts, said, ever)
                },
                latin = remembrance.transliteration.takeIf { needsTransliteration() },
                isSelected = practice.beads.isOwn && practice.beads.remembrance == index,
                onSelect = { onChoose(index) },
            )
        }
        Paragraph(stringResource(R.string.dhikr_private), Modifier.padding(top = Spacing.md))
    }
}

@Composable
private fun DhikrRow(title: String, detail: String, isSelected: Boolean, onSelect: () -> Unit, latin: String? = null) {
    val colors = LocalWindowColors.current
    val feedback = rememberTapFeedback()
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .selectable(isSelected, role = Role.RadioButton) {
                feedback()
                onSelect()
            }
            .padding(horizontal = Spacing.lg, vertical = 13.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Spacing.md),
    ) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
            Text(title, style = MaterialTheme.typography.titleLarge.copy(fontFamily = FontFamily.Default))
            latin?.let { Text(it, style = MaterialTheme.typography.titleMedium) }
            Text(detail, style = MaterialTheme.typography.bodyMedium, color = colors.inkSoft)
        }
        RadioButton(
            selected = isSelected,
            onClick = null,
            colors = RadioButtonDefaults.colors(selectedColor = colors.ink, unselectedColor = colors.inkSoft),
        )
    }
}

private const val SECONDS_PER_MINUTE = 60
