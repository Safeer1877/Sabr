package app.sabr.ui.reading

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.selectable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.dp
import app.sabr.R
import app.sabr.content.BookLibrary
import app.sabr.content.ReaderLook
import app.sabr.core.quran.TranslationInfo
import app.sabr.recitation.RecitationStore
import app.sabr.recitation.Reciter
import app.sabr.ui.LocalWindowColors
import app.sabr.ui.Spacing
import app.sabr.ui.design.edgeFade
import app.sabr.ui.design.fieldColors
import app.sabr.ui.design.rememberTapFeedback
import app.sabr.ui.screens.Paragraph
import app.sabr.ui.screens.ScreenColumn
import app.sabr.ui.screens.ScreenHeader
import app.sabr.ui.screens.SectionTitle
import app.sabr.ui.screens.SettingRow
import kotlinx.coroutines.launch
import java.io.IOException

/** Fetches translations one at a time and says how far it is. */
private class Fetching(private val books: BookLibrary) {
    var key by mutableStateOf<String?>(null)
        private set
    var part by mutableIntStateOf(0)
        private set
    var failed by mutableStateOf<String?>(null)
        private set

    /** Whether the translation is on the phone afterwards. */
    suspend fun fetch(wanted: String): Boolean {
        if (books.isHere(wanted)) return true
        if (key != null) return false
        key = wanted
        part = 0
        failed = null
        return try {
            books.fetch(wanted) { part = it }
            true
        } catch (_: IOException) {
            failed = wanted
            false
        } finally {
            key = null
        }
    }
}

/** Every language the meaning of the Qur'an can be read in. The ones on the phone come first. */
@Composable
fun TranslationsScreen(books: BookLibrary, selected: String?, onSelect: (String) -> Unit, onBack: () -> Unit) {
    var question by rememberSaveable { mutableStateOf("") }
    var removed by remember { mutableIntStateOf(0) }
    val fetching = remember { Fetching(books) }
    val scope = rememberCoroutineScope()
    val shown = remember(question, removed, fetching.key) {
        books.translations.filter { it.title.contains(question.trim(), ignoreCase = true) }
            .sortedByDescending { books.isHere(it.key) }
    }
    val choose = { key: String ->
        scope.launch { if (fetching.fetch(key)) onSelect(key) }
        Unit
    }
    BackHandler(onBack = onBack)
    Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing)) {
        ScreenHeader(stringResource(R.string.reader_meaning), onBack)
        SearchField(question, stringResource(R.string.translation_search)) { question = it }
        LazyColumn(Modifier.fillMaxSize().edgeFade(top = 10.dp), contentPadding = PaddingValues(bottom = Spacing.xl)) {
            item { Paragraph(stringResource(R.string.translation_intro)) }
            if (question.isBlank()) {
                item {
                    ChoiceRow(
                        title = stringResource(R.string.translation_none),
                        detail = stringResource(R.string.translation_none_detail),
                        isSelected = selected == null,
                        onSelect = { onSelect(ReaderLook.NONE) },
                    )
                }
            }
            items(shown, key = TranslationInfo::key) { info ->
                TranslationRow(info, books, fetching, info.key == selected, { choose(info.key) }) {
                    scope.launch {
                        books.remove(info.key)
                        if (info.key == selected) onSelect(ReaderLook.NONE)
                        removed++
                    }
                }
            }
        }
    }
}

@Composable
private fun TranslationRow(
    info: TranslationInfo,
    books: BookLibrary,
    fetching: Fetching,
    isSelected: Boolean,
    onSelect: () -> Unit,
    onRemove: () -> Unit,
) {
    val isComing = fetching.key == info.key
    ChoiceRow(
        title = info.title,
        detail = when {
            isComing -> stringResource(R.string.translation_coming, fetching.part)
            fetching.failed == info.key -> stringResource(R.string.translation_failed)
            books.isHere(info.key) -> stringResource(R.string.translation_here)
            else -> stringResource(R.string.translation_get)
        },
        isSelected = isSelected,
        onSelect = onSelect,
        trailing = when {
            isComing -> ({ Progress(fetching.part) })
            books.canRemove(info.key) -> (
                {
                    RoundButton(Icons.Filled.Delete, stringResource(R.string.translation_remove), onRemove)
                }
                )
            else -> null
        },
    )
}

@Composable
private fun Progress(part: Int) = CircularProgressIndicator(
    progress = { part / WHOLE },
    color = LocalWindowColors.current.ink,
    trackColor = LocalWindowColors.current.groove,
    modifier = Modifier.padding(4.dp),
)

/** Whose voice recites, and how much of the phone the recitations take. */
@Composable
fun RecitersScreen(selected: Reciter, store: RecitationStore, onSelect: (Reciter) -> Unit, onBack: () -> Unit) {
    var megabytes by remember { mutableIntStateOf(0) }
    val scope = rememberCoroutineScope()
    LaunchedEffect(store) { megabytes = store.megabytes() }
    BackHandler(onBack = onBack)
    ScreenColumn {
        ScreenHeader(stringResource(R.string.reader_voice), onBack)
        Paragraph(stringResource(R.string.voice_intro))
        Reciter.entries.forEach { reciter ->
            ChoiceRow(
                title = if (isLatin()) reciter.latin else reciter.arabic,
                detail = "",
                isSelected = reciter == selected,
                onSelect = { onSelect(reciter) },
            )
        }
        if (megabytes > 0) {
            SectionTitle(stringResource(R.string.voice_storage))
            SettingRow(
                title = stringResource(R.string.voice_clear),
                detail = stringResource(R.string.voice_clear_detail, megabytes),
                onClick = {
                    scope.launch {
                        store.clear()
                        megabytes = 0
                    }
                },
            )
        }
    }
}

@Composable
private fun ChoiceRow(
    title: String,
    detail: String,
    isSelected: Boolean,
    onSelect: () -> Unit,
    trailing: (@Composable () -> Unit)? = null,
) {
    val colors = LocalWindowColors.current
    val feedback = rememberTapFeedback()
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .selectable(isSelected, role = Role.RadioButton) {
                feedback()
                onSelect()
            }
            .heightIn(min = 64.dp)
            .padding(horizontal = Spacing.lg, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Spacing.md),
    ) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium.copy(textDirection = TextDirection.Content))
            if (detail.isNotEmpty()) {
                Text(detail, style = MaterialTheme.typography.bodyMedium, color = colors.inkSoft)
            }
        }
        trailing?.invoke()
        RadioButton(
            selected = isSelected,
            onClick = null,
            colors = RadioButtonDefaults.colors(selectedColor = colors.ink, unselectedColor = colors.inkSoft),
        )
    }
}

@Composable
fun SearchField(text: String, hint: String, modifier: Modifier = Modifier, onChange: (String) -> Unit) = TextField(
    value = text,
    onValueChange = { onChange(it.take(LONGEST_QUESTION)) },
    placeholder = { Text(hint) },
    singleLine = true,
    textStyle = MaterialTheme.typography.bodyLarge.copy(textDirection = TextDirection.Content),
    shape = MaterialTheme.shapes.medium,
    colors = fieldColors(),
    modifier = modifier
        .fillMaxWidth()
        .padding(horizontal = Spacing.lg, vertical = Spacing.sm),
)

private const val WHOLE = 100f
private const val LONGEST_QUESTION = 120
