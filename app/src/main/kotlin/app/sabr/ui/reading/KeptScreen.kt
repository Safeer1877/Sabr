package app.sabr.ui.reading

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import app.sabr.R
import app.sabr.core.hadith.Hadiths
import app.sabr.core.practice.Practice
import app.sabr.core.practice.SavedKind
import app.sabr.ui.Spacing
import app.sabr.ui.design.edgeFade
import app.sabr.ui.screens.Paragraph
import app.sabr.ui.screens.ScreenHeader

/** What the user kept, the newest first. Something let go here stays in the list until the page is left. */
@Composable
fun KeptScreen(
    place: FindPlace,
    practice: Practice,
    onToggle: (SavedKind, Int) -> Unit,
    actions: FindActions,
) {
    val hadiths by produceState<Hadiths?>(null, place.language) { value = place.books.hadiths(place.language) }
    val shown = remember { practice.saved.asReversed() }
    var opened by rememberSaveable { mutableStateOf<Int?>(null) }
    BackHandler(onBack = actions.onBack)
    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing)) {
            ScreenHeader(stringResource(R.string.kept_title), actions.onBack)
            if (shown.isEmpty()) Paragraph(stringResource(R.string.kept_empty))
            LazyColumn(
                Modifier.fillMaxSize().edgeFade(top = 10.dp),
                contentPadding = PaddingValues(bottom = Spacing.xl),
            ) {
                items(shown, key = { "${it.kind}${it.id}" }) { kept ->
                    Row {
                        Box(Modifier.weight(1f)) {
                            if (kept.kind == SavedKind.AYAH) {
                                AyahRow(place.quran, kept.id, place.translation?.get(kept.id)?.text) {
                                    actions.onAyah(kept.id)
                                }
                            } else {
                                hadiths?.get(kept.id)?.let { HadithRow(it) { opened = it.id } }
                            }
                        }
                        KeepButton(
                            practice.isSaved(kept.kind, kept.id),
                            { onToggle(kept.kind, kept.id) },
                            Modifier.padding(top = 6.dp, end = 10.dp),
                        )
                    }
                }
            }
        }
        HadithSheet(place, opened, actions) { opened = null }
    }
}
