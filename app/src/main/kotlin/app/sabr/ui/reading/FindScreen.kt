package app.sabr.ui.reading

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import app.sabr.R
import app.sabr.content.BookLibrary
import app.sabr.core.hadith.Hadith
import app.sabr.core.quran.Quran
import app.sabr.core.quran.Sura
import app.sabr.core.quran.Translation
import app.sabr.core.quran.surasNamed
import app.sabr.ui.LocalWindowColors
import app.sabr.ui.Spacing
import app.sabr.ui.TestTags
import app.sabr.ui.design.SoftButton
import app.sabr.ui.design.edgeFade
import app.sabr.ui.screens.Paragraph
import app.sabr.ui.screens.ScreenHeader
import app.sabr.ui.screens.SectionTitle
import kotlinx.coroutines.delay

/** What was found for a question. */
class Found(val question: String, val suras: List<Sura>, val ayahs: List<Int>, val hadiths: List<Hadith>) {
    val isEmpty: Boolean get() = suras.isEmpty() && ayahs.isEmpty() && hadiths.isEmpty()
}

/** What the page searches in, and in which words. */
class FindPlace(
    val books: BookLibrary,
    val quran: Quran,
    val translationKey: String?,
    val translation: Translation?,
    val language: String,
)

class FindActions(
    val onQuestion: (String) -> Unit = {},
    val onAyah: (Int) -> Unit = {},
    val isKept: (Hadith) -> Boolean = { false },
    val onKeep: (Hadith) -> Unit = {},
    val onBack: () -> Unit = {},
)

/** Finds a sura by its name, or an ayah by its place, its words or its meaning. */
@Composable
fun FindScreen(place: FindPlace, question: String, actions: FindActions) =
    SearchPage(place, question, isHadith = false, actions)

/** Finds what the Prophet, peace be upon him, said about something. */
@Composable
fun AskScreen(place: FindPlace, question: String, actions: FindActions) =
    SearchPage(place, question, isHadith = true, actions)

@Composable
private fun SearchPage(place: FindPlace, question: String, isHadith: Boolean, actions: FindActions) {
    var found by remember { mutableStateOf<Found?>(null) }
    var opened by rememberSaveable { mutableStateOf<Int?>(null) }
    LaunchedEffect(question, isHadith, place.translation) {
        if (question.isNotEmpty()) delay(TYPING_MILLIS)
        found = place.find(question, isHadith)
    }
    BackHandler(onBack = actions.onBack)
    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing)) {
            ScreenHeader(stringResource(if (isHadith) R.string.ask_title else R.string.find_title), actions.onBack)
            SearchField(
                question,
                stringResource(if (isHadith) R.string.find_hint_hadith else R.string.find_hint_quran),
                Modifier.testTag(TestTags.FIND_FIELD),
                actions.onQuestion,
            )
            Results(place, found, question, isHadith, actions) { opened = it.id }
        }
        HadithSheet(place, opened, actions) { opened = null }
    }
}

private suspend fun FindPlace.find(question: String, isHadith: Boolean): Found = when {
    isHadith && question.isBlank() -> Found(question, emptyList(), emptyList(), emptyList())
    isHadith -> Found(question, emptyList(), emptyList(), books.hadiths(language).find(question))
    question.isBlank() -> Found(question, quran.suras, emptyList(), emptyList())
    else -> Found(question, quran.surasNamed(question), books.search(translationKey).ayahs(question), emptyList())
}

@Composable
private fun Results(
    place: FindPlace,
    found: Found?,
    question: String,
    isHadith: Boolean,
    actions: FindActions,
    onHadith: (Hadith) -> Unit,
) {
    if (found == null) return Waiting()
    LazyColumn(Modifier.fillMaxSize().edgeFade(top = 10.dp), contentPadding = PaddingValues(bottom = Spacing.xl)) {
        if (question.isBlank()) {
            // The hadiths have a place of their own for the needs.
            if (!isHadith) {
                item { TopicPills(actions.onQuestion) }
                item { SectionTitle(stringResource(R.string.find_suras)) }
            }
        }
        if (isHadith) item { Paragraph(stringResource(R.string.hadith_note)) }
        if (found.isEmpty && found.question.isNotBlank()) item { Paragraph(stringResource(R.string.find_nothing)) }
        items(found.suras, key = { "s${it.number}" }) { SuraRow(it) { actions.onAyah(it.first) } }
        items(found.ayahs, key = { "a$it" }) { ayah ->
            AyahRow(place.quran, ayah, place.translation?.get(ayah)?.text) { actions.onAyah(ayah) }
        }
        items(found.hadiths, key = { "h${it.id}" }) { HadithRow(it) { onHadith(it) } }
    }
}

/** What people need help with, ready to be tapped. */
@Composable
private fun TopicPills(onChoose: (String) -> Unit) {
    SectionTitle(stringResource(R.string.find_topics))
    Row(
        modifier = Modifier
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = Spacing.lg, vertical = Spacing.xs),
        horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
    ) {
        TopicName.entries.filterNot { it.isForHadiths }.forEach { topic ->
            val name = stringResource(topic.label)
            SoftButton(name, { onChoose(name) })
        }
    }
}

@Composable
private fun SuraRow(sura: Sura, onOpen: () -> Unit) {
    val colors = LocalWindowColors.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(role = Role.Button, onClick = onOpen)
            .padding(horizontal = Spacing.lg, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
    ) {
        Text(
            stringResource(R.string.tasbih_count, sura.number),
            style = MaterialTheme.typography.titleMedium,
            color = colors.inkSoft,
            modifier = Modifier.width(44.dp),
        )
        Column(Modifier.weight(1f)) {
            Text(sura.name(), style = MaterialTheme.typography.titleMedium)
            val length = pluralStringResource(R.plurals.sura_ayahs, sura.ayahs, sura.ayahs)
            Text(
                if (isLatin()) stringResource(R.string.sura_detail, sura.english, length) else length,
                style = MaterialTheme.typography.bodyMedium,
                color = colors.inkSoft,
            )
        }
        if (isLatin()) Text(sura.arabic, style = quranStyle(SURA_SIZE))
    }
}

/**
 * The needs that can be tapped, under the keys of the app's own lists. Those that are [isForHadiths] are only
 * in the list of the hadiths: no ayahs have been chosen for them.
 */
enum class TopicName(val label: Int, val isForHadiths: Boolean = false) {
    DESIRE(R.string.topic_desire),
    REPENTANCE(R.string.topic_repentance),
    PATIENCE(R.string.topic_patience),
    SADNESS(R.string.topic_sadness),
    WORRY(R.string.topic_worry),
    ANGER(R.string.topic_anger),
    LONELINESS(R.string.topic_loneliness),
    GRATITUDE(R.string.topic_gratitude),
    TRUST(R.string.topic_trust),
    MONEY(R.string.topic_money),
    PARENTS(R.string.topic_parents),
    MARRIAGE(R.string.topic_marriage),
    PRAYER(R.string.topic_prayer),
    ENVY(R.string.topic_envy),
    SPEECH(R.string.topic_speech),
    FRIENDS(R.string.topic_friends),
    HEART(R.string.topic_heart),
    DEATH(R.string.topic_death),
    SICKNESS(R.string.topic_sickness),
    KINDNESS(R.string.topic_kindness),
    TIME(R.string.topic_time),
    QURAN(R.string.topic_quran),
    ALCOHOL(R.string.topic_alcohol),
    FASTING(R.string.topic_fasting),
    REMEMBRANCE(R.string.topic_remembrance, isForHadiths = true),
    SUPPLICATION(R.string.topic_supplication, isForHadiths = true),
    PARADISE(R.string.topic_paradise, isForHadiths = true),
    CHARITY(R.string.topic_charity, isForHadiths = true),
    MANNERS(R.string.topic_manners, isForHadiths = true),
    PROPHET(R.string.topic_prophet, isForHadiths = true),
    KNOWLEDGE(R.string.topic_knowledge, isForHadiths = true),
    ;

    /** Its name in the list of topics. */
    val key: String get() = name.lowercase()

    companion object {
        fun of(key: String): TopicName? = entries.firstOrNull { it.key == key }
    }
}

private const val TYPING_MILLIS = 260L
private const val SURA_SIZE = 21
