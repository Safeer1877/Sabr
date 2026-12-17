package app.sabr.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.dp
import app.sabr.R
import app.sabr.content.ReflectionLibrary
import app.sabr.ui.Spacing
import app.sabr.ui.TestTags

@Composable
fun VerseCard(library: ReflectionLibrary, modifier: Modifier = Modifier) {
    val verses = library.verses
    if (verses.isEmpty()) return
    var index by rememberSaveable { mutableIntStateOf(0) }
    val verse = verses[index % verses.size]
    Card(
        modifier = modifier.fillMaxWidth().testTag(TestTags.VERSE),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
    ) {
        Column(modifier = Modifier.padding(Spacing.lg), verticalArrangement = Arrangement.spacedBy(Spacing.md)) {
            Text(
                text = verse.arabic,
                style = MaterialTheme.typography.headlineSmall.copy(
                    textDirection = TextDirection.Rtl,
                    textAlign = TextAlign.Right,
                ),
                modifier = Modifier.fillMaxWidth(),
            )
            Text(text = verse.meaning, style = MaterialTheme.typography.bodyLarge)
            Text(
                text = listOf(
                    stringResource(R.string.reflection_reference, verse.reference),
                    stringResource(R.string.reflection_attribution),
                ).joinToString(SEPARATOR),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            TextButton(onClick = { index += 1 }, modifier = Modifier.align(Alignment.End)) {
                Text(stringResource(R.string.reflection_next))
            }
        }
    }
}

@Composable
fun TasbihCounter(library: ReflectionLibrary, modifier: Modifier = Modifier) {
    val remembrances = library.remembrances
    if (remembrances.isEmpty()) return
    var index by rememberSaveable { mutableIntStateOf(0) }
    var count by rememberSaveable { mutableIntStateOf(0) }
    val remembrance = remembrances[index % remembrances.size]
    Column(
        modifier = modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(Spacing.sm),
    ) {
        Text(text = remembrance.arabic, style = MaterialTheme.typography.headlineMedium, textAlign = TextAlign.Center)
        Text(
            text = remembrance.transliteration,
            style = MaterialTheme.typography.titleMedium,
            textAlign = TextAlign.Center,
        )
        Text(
            text = remembrance.meaning,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
        Surface(
            onClick = { count += 1 },
            shape = CircleShape,
            color = MaterialTheme.colorScheme.primaryContainer,
            modifier = Modifier.size(TASBIH_SIZE.dp).testTag(TestTags.TASBIH),
        ) {
            Box(contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = stringResource(R.string.tasbih_count, count),
                        style = MaterialTheme.typography.displaySmall,
                    )
                    Text(text = stringResource(R.string.tasbih_tap), style = MaterialTheme.typography.labelMedium)
                }
            }
        }
        TextButton(onClick = {
            index += 1
            count = 0
        }) {
            Text(stringResource(R.string.tasbih_next))
        }
    }
}

private const val TASBIH_SIZE = 128
private const val SEPARATOR = " · "
